import crypto from "node:crypto";
import type { DatabaseSync } from "node:sqlite";
import JSZip from "jszip";
import { withTransaction } from "../db/database.js";
import {
  bumpSemVer,
  compareSemVer,
  formatReleasedAtIsoOffset,
  parseSemVer,
} from "../domain/text.js";
import type {
  AdminReleaseDto,
  DatasetCountsDto,
  DatasetManifestDto,
  PublicReleaseDto,
  SemVerBump,
  SnapshotDirectionDto,
  SnapshotRouteDto,
  SnapshotStopDto,
} from "../domain/types.js";
import { BadRequestError, NotFoundError, ValidationError } from "../errors.js";
import type { ReleaseStorage } from "../storage/releaseStorage.js";
import { ValidationService } from "./validationService.js";

const FIXED_ZIP_DATE = new Date(Date.UTC(2026, 0, 1, 0, 0, 0));
const DATA_FILES = ["stops.json", "directions.json", "routes.json"] as const;
const BUNDLE_ORDER = ["manifest.json", ...DATA_FILES] as const;

interface ReleaseRow {
  version: string;
  released_at: string;
  size_bytes: number;
  sha256: string;
  storage_key: string;
  notes: string;
  rollback_from_version: string | null;
  counts_json: string;
  is_active: number;
  created_at: string;
}

interface ExportRouteRow {
  id: number;
  route_no: string;
  name: string;
  type: string;
  operator: string;
  fare_vnd: number;
  headway_min: number;
  headway_max: number;
  start_minutes: number;
  end_minutes: number;
  time_of_trip: string;
  total_trip: string;
  timetable_in: string;
  timetable_out: string;
}

interface ExportDirectionRow {
  id: string;
  route_id: number;
  direction: 0 | 1;
  name: string;
}

interface ExportVisitRow {
  direction_id: string;
  station_order: number;
  stop_id: number;
  path_points: string;
}

interface ExportStopRow {
  id: number;
  name: string;
  address: string;
  lat: number;
  lng: number;
  search_key: string;
}

function sha256Hex(buffer: Buffer): string {
  return crypto.createHash("sha256").update(buffer).digest("hex");
}

async function buildPackageZip(entries: Record<(typeof BUNDLE_ORDER)[number], Buffer>): Promise<Buffer> {
  const zip = new JSZip();
  for (const name of BUNDLE_ORDER) {
    zip.file(name, entries[name], {
      date: FIXED_ZIP_DATE,
      compression: "DEFLATE",
      compressionOptions: { level: 9 },
      unixPermissions: 0o644,
    });
  }
  return zip.generateAsync({
    type: "nodebuffer",
    compression: "DEFLATE",
    compressionOptions: { level: 9 },
    platform: "UNIX",
  });
}

function rowToPublicDto(row: ReleaseRow): PublicReleaseDto {
  return {
    version: row.version,
    releasedAt: row.released_at,
    sizeBytes: row.size_bytes,
    sha256: row.sha256,
    url: `/api/releases/${row.version}/package.zip`,
    notes: row.notes,
    rollbackFromVersion: row.rollback_from_version,
    counts: JSON.parse(row.counts_json) as DatasetCountsDto,
  };
}

function rowToAdminDto(row: ReleaseRow): AdminReleaseDto {
  return {
    ...rowToPublicDto(row),
    isActive: row.is_active === 1,
  };
}

export interface PublishOptions {
  bump: SemVerBump;
  notes?: string;
  versionOverride?: string;
  releasedAtOverride?: string;
}

export interface ReleasePackageBinary {
  version: string;
  sha256: string;
  sizeBytes: number;
  buffer: Buffer;
}

export class ReleaseService {
  private readonly validationService: ValidationService;
  private releaseLock: Promise<void> = Promise.resolve();

  constructor(
    private readonly db: DatabaseSync,
    private readonly releaseStorage: ReleaseStorage,
    validationService?: ValidationService,
  ) {
    this.validationService = validationService ?? new ValidationService(db);
  }

  private async withReleaseLock<T>(fn: () => Promise<T>): Promise<T> {
    const previous = this.releaseLock;
    let release!: () => void;
    this.releaseLock = new Promise<void>((resolve) => {
      release = resolve;
    });
    await previous;
    try {
      return await fn();
    } finally {
      release();
    }
  }

  getActiveVersion(): string | null {
    const row = this.db
      .prepare("SELECT version FROM dataset_releases WHERE is_active = 1 LIMIT 1")
      .get() as { version: string } | undefined;
    return row?.version ?? null;
  }

  getLatestRelease(): PublicReleaseDto | null {
    const row = this.db
      .prepare("SELECT * FROM dataset_releases WHERE is_active = 1 LIMIT 1")
      .get() as unknown as ReleaseRow | undefined;
    return row ? rowToPublicDto(row) : null;
  }

  listReleases(): AdminReleaseDto[] {
    const rows = this.db
      .prepare("SELECT * FROM dataset_releases ORDER BY created_at DESC")
      .all() as unknown as ReleaseRow[];
    rows.sort((a, b) => {
      const cmp = compareSemVer(b.version, a.version);
      if (cmp !== 0) return cmp;
      return b.created_at.localeCompare(a.created_at);
    });
    return rows.map(rowToAdminDto);
  }

  async getReleasePackage(version: string): Promise<ReleasePackageBinary | null> {
    const row = this.db
      .prepare("SELECT * FROM dataset_releases WHERE version = ?")
      .get(version) as unknown as ReleaseRow | undefined;
    if (!row) {
      return null;
    }
    const buffer = await this.releaseStorage.read(row.storage_key);
    if (!buffer) {
      return null;
    }
    return {
      version: row.version,
      sha256: row.sha256,
      sizeBytes: row.size_bytes,
      buffer,
    };
  }

  private getHighestSemVer(): string | null {
    const rows = this.db
      .prepare("SELECT version FROM dataset_releases")
      .all() as Array<{ version: string }>;
    if (rows.length === 0) {
      return null;
    }
    let highest = rows[0]!.version;
    for (let i = 1; i < rows.length; i += 1) {
      if (compareSemVer(rows[i]!.version, highest) > 0) {
        highest = rows[i]!.version;
      }
    }
    return highest;
  }

  async publishRelease(options: PublishOptions): Promise<AdminReleaseDto> {
    return this.withReleaseLock(async () => {
      const { stops, directions, routes, counts, nextVersion } = withTransaction(
        this.db,
        () => {
          const report = this.validationService.validatePublishedDataset();
          if (!report.valid) {
            throw new ValidationError(report);
          }

          const snapshot = this.readSnapshotData();

          let resolvedVersion: string;
          if (options.versionOverride !== undefined) {
            if (!parseSemVer(options.versionOverride)) {
              throw new BadRequestError(
                `Phiên bản SemVer không hợp lệ: ${options.versionOverride}`,
              );
            }
            const existing = this.db
              .prepare("SELECT version FROM dataset_releases WHERE version = ?")
              .get(options.versionOverride);
            if (existing) {
              throw new BadRequestError(`Phiên bản ${options.versionOverride} đã tồn tại.`);
            }
            resolvedVersion = options.versionOverride;
          } else {
            const highest = this.getHighestSemVer();
            resolvedVersion = highest ? bumpSemVer(highest, options.bump) : "1.0.0";
          }

          return {
            ...snapshot,
            nextVersion: resolvedVersion,
          };
        },
      );

      const stopsBuf = Buffer.from(JSON.stringify(stops) + "\n", "utf8");
      const directionsBuf = Buffer.from(JSON.stringify(directions) + "\n", "utf8");
      const routesBuf = Buffer.from(JSON.stringify(routes) + "\n", "utf8");

      return this.persistAndActivateRelease({
        version: nextVersion,
        releasedAt: options.releasedAtOverride ?? formatReleasedAtIsoOffset(),
        stopsBuf,
        directionsBuf,
        routesBuf,
        counts,
        notes: (options.notes ?? "").trim(),
        rollbackFromVersion: null,
      });
    });
  }

  async rollbackRelease(targetVersion: string, notes?: string): Promise<AdminReleaseDto> {
    return this.withReleaseLock(async () => {
      const targetRow = this.db
        .prepare("SELECT * FROM dataset_releases WHERE version = ?")
        .get(targetVersion) as unknown as ReleaseRow | undefined;
      if (!targetRow) {
        throw new NotFoundError(
          `Không tìm thấy bản phát hành ${targetVersion}`,
          "RELEASE_NOT_FOUND",
        );
      }

      const targetZip = await this.releaseStorage.read(targetRow.storage_key);
      if (!targetZip) {
        throw new NotFoundError(
          `Tệp gói nén của bản phát hành ${targetVersion} không còn tồn tại trong kho lưu trữ.`,
          "RELEASE_PACKAGE_MISSING",
        );
      }

      const zip = await JSZip.loadAsync(targetZip);
      const stopsEntry = zip.file("stops.json");
      const directionsEntry = zip.file("directions.json");
      const routesEntry = zip.file("routes.json");
      if (!stopsEntry || !directionsEntry || !routesEntry) {
        throw new BadRequestError(
          `Gói nén của bản phát hành ${targetVersion} thiếu tệp dữ liệu bắt buộc.`,
        );
      }

      const stopsBuf = await stopsEntry.async("nodebuffer");
      const directionsBuf = await directionsEntry.async("nodebuffer");
      const routesBuf = await routesEntry.async("nodebuffer");

      const parsedStops = JSON.parse(stopsBuf.toString("utf8")) as SnapshotStopDto[];
      const parsedDirections = JSON.parse(
        directionsBuf.toString("utf8"),
      ) as SnapshotDirectionDto[];
      const parsedRoutes = JSON.parse(routesBuf.toString("utf8")) as SnapshotRouteDto[];

      const counts: DatasetCountsDto = {
        routes: parsedRoutes.length,
        directions: parsedDirections.length,
        stops: parsedStops.length,
        stopVisits: parsedDirections.reduce((sum, dir) => sum + dir.stopIds.length, 0),
      };

      const highest = this.getHighestSemVer();
      const newVersion = highest ? bumpSemVer(highest, "patch") : "1.0.0";

      return this.persistAndActivateRelease({
        version: newVersion,
        releasedAt: formatReleasedAtIsoOffset(),
        stopsBuf,
        directionsBuf,
        routesBuf,
        counts,
        notes: notes?.trim() || `Rollback to ${targetVersion}`,
        rollbackFromVersion: targetVersion,
      });
    });
  }

  private async persistAndActivateRelease(params: {
    version: string;
    releasedAt: string;
    stopsBuf: Buffer;
    directionsBuf: Buffer;
    routesBuf: Buffer;
    counts: DatasetCountsDto;
    notes: string;
    rollbackFromVersion: string | null;
  }): Promise<AdminReleaseDto> {
    const storageKey = `baseline-${params.version}.zip`;
    if (await this.releaseStorage.exists(storageKey)) {
      throw new BadRequestError(
        `Tệp gói phát hành ${storageKey} đã tồn tại trong kho lưu trữ.`,
        "RELEASE_STORAGE_CONFLICT",
      );
    }

    const files: DatasetManifestDto["files"] = {
      "stops.json": { sizeBytes: params.stopsBuf.length, sha256: sha256Hex(params.stopsBuf) },
      "directions.json": {
        sizeBytes: params.directionsBuf.length,
        sha256: sha256Hex(params.directionsBuf),
      },
      "routes.json": {
        sizeBytes: params.routesBuf.length,
        sha256: sha256Hex(params.routesBuf),
      },
    };

    const manifest: DatasetManifestDto = {
      version: params.version,
      releasedAt: params.releasedAt,
      sizeBytes:
        files["stops.json"].sizeBytes +
        files["directions.json"].sizeBytes +
        files["routes.json"].sizeBytes,
      files,
      counts: params.counts,
    };

    const manifestBuf = Buffer.from(JSON.stringify(manifest, null, 2) + "\n", "utf8");
    const zipBuffer = await buildPackageZip({
      "manifest.json": manifestBuf,
      "stops.json": params.stopsBuf,
      "directions.json": params.directionsBuf,
      "routes.json": params.routesBuf,
    });

    const zipSha256 = sha256Hex(zipBuffer);
    const zipSizeBytes = zipBuffer.length;
    const createdAt = new Date().toISOString();

    await this.releaseStorage.save(storageKey, zipBuffer);

    return withTransaction(this.db, () => {
      this.db.prepare("UPDATE dataset_releases SET is_active = 0 WHERE is_active = 1").run();
      this.db
        .prepare(
          `INSERT INTO dataset_releases (
            version, released_at, size_bytes, sha256, storage_key,
            notes, rollback_from_version, counts_json, is_active, created_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?)`,
        )
        .run(
          params.version,
          params.releasedAt,
          zipSizeBytes,
          zipSha256,
          storageKey,
          params.notes,
          params.rollbackFromVersion,
          JSON.stringify(params.counts),
          createdAt,
        );

      const inserted = this.db
        .prepare("SELECT * FROM dataset_releases WHERE version = ?")
        .get(params.version) as unknown as ReleaseRow;
      return rowToAdminDto(inserted);
    });
  }

  private readSnapshotData(): {
    stops: SnapshotStopDto[];
    directions: SnapshotDirectionDto[];
    routes: SnapshotRouteDto[];
    counts: DatasetCountsDto;
  } {
    const routeRows = this.db
      .prepare(
        `SELECT id, route_no, name, type, operator, fare_vnd, headway_min, headway_max,
                start_minutes, end_minutes, time_of_trip, total_trip, timetable_in, timetable_out
         FROM routes
         WHERE status = 'PUBLISHED'
         ORDER BY id ASC`,
      )
      .all() as unknown as ExportRouteRow[];

    const directionRows = this.db
      .prepare(
        `SELECT d.id, d.route_id, d.direction, d.name
         FROM directions d
         INNER JOIN routes r ON r.id = d.route_id
         WHERE r.status = 'PUBLISHED'
         ORDER BY d.route_id ASC, d.direction ASC`,
      )
      .all() as unknown as ExportDirectionRow[];

    const visitRows = this.db
      .prepare(
        `SELECT v.direction_id, v.station_order, v.stop_id, v.path_points
         FROM stop_visits v
         INNER JOIN directions d ON d.id = v.direction_id
         INNER JOIN routes r ON r.id = d.route_id
         WHERE r.status = 'PUBLISHED'
         ORDER BY v.direction_id ASC, v.station_order ASC`,
      )
      .all() as unknown as ExportVisitRow[];

    // Only export stops referenced by at least one PUBLISHED direction (zero orphan stops).
    const stopRows = this.db
      .prepare(
        `SELECT DISTINCT s.id, s.name, s.address, s.lat, s.lng, s.search_key
         FROM stops s
         INNER JOIN stop_visits v ON v.stop_id = s.id
         INNER JOIN directions d ON d.id = v.direction_id
         INNER JOIN routes r ON r.id = d.route_id
         WHERE r.status = 'PUBLISHED'
         ORDER BY s.id ASC`,
      )
      .all() as unknown as ExportStopRow[];

    const stopMap = new Map<number, ExportStopRow>();
    const stops: SnapshotStopDto[] = stopRows.map((row) => {
      stopMap.set(row.id, row);
      return {
        id: row.id,
        name: row.name,
        address: row.address,
        lat: row.lat,
        lng: row.lng,
        searchKey: row.search_key,
      };
    });

    const visitsByDirection = new Map<string, ExportVisitRow[]>();
    for (const visit of visitRows) {
      const list = visitsByDirection.get(visit.direction_id) ?? [];
      list.push(visit);
      visitsByDirection.set(visit.direction_id, list);
    }

    const dirIdsByRoute = new Map<number, string[]>();
    let totalStopVisits = 0;

    const directions: SnapshotDirectionDto[] = directionRows.map((dir) => {
      const dirVisits = visitsByDirection.get(dir.id) ?? [];
      totalStopVisits += dirVisits.length;
      const stationOrders = dirVisits.map((v) => v.station_order);
      const stopIds = dirVisits.map((v) => v.stop_id);
      const segments = dirVisits.map((v, idx) => ({
        pathPoints: idx === 0 ? "" : v.path_points.trim(),
      }));
      const firstStop = stopMap.get(stopIds[0]!);
      const lastStop = stopMap.get(stopIds[stopIds.length - 1]!);
      const terminalName =
        firstStop && lastStop ? `${firstStop.name} → ${lastStop.name}` : dir.name;

      const list = dirIdsByRoute.get(dir.route_id) ?? [];
      list.push(dir.id);
      dirIdsByRoute.set(dir.route_id, list);

      return {
        id: dir.id,
        routeId: dir.route_id,
        direction: dir.direction,
        name: terminalName,
        stationOrders,
        stopIds,
        segments,
      };
    });

    const routes: SnapshotRouteDto[] = routeRows.map((row) => {
      const dirIds = dirIdsByRoute.get(row.id) ?? [];
      return {
        id: row.id,
        routeNo: row.route_no,
        name: row.name,
        type: row.type,
        operator: row.operator,
        fareVnd: row.fare_vnd,
        headwayMinutes: [row.headway_min, row.headway_max],
        operatingHours: {
          startMinutes: row.start_minutes,
          endMinutes: row.end_minutes,
        },
        timeOfTrip: row.time_of_trip,
        totalTrip: row.total_trip,
        timetableIn: row.timetable_in,
        timetableOut: row.timetable_out,
        directionIds: [dirIds[0]!, dirIds[1]!],
      };
    });

    return {
      stops,
      directions,
      routes,
      counts: {
        routes: routes.length,
        directions: directions.length,
        stops: stops.length,
        stopVisits: totalStopVisits,
      },
    };
  }
}
