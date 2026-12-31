import crypto from "node:crypto";
import JSZip from "jszip";
import { AsyncMutex } from "../asyncMutex.js";
import type { SqlDatabase, SqlExecutor } from "../db/database.js";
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
import { AppError, BadRequestError, NotFoundError, ValidationError } from "../errors.js";
import type { ReleaseStorage } from "../storage/releaseStorage.js";
import {
  buildPublishedSnapshot,
  loadPublishedDataset,
} from "./publishedDataset.js";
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

interface PublishOptions {
  bump: SemVerBump;
  notes?: string;
  versionOverride?: string;
  releasedAtOverride?: string;
}

interface ReleasePackageBinary {
  version: string;
  sha256: string;
  sizeBytes: number;
  buffer: Buffer;
}

interface PersistReleaseParams {
  version: string;
  releasedAt: string;
  stopsBuf: Buffer;
  directionsBuf: Buffer;
  routesBuf: Buffer;
  counts: DatasetCountsDto;
  notes: string;
  rollbackFromVersion: string | null;
}

interface ExtractedRollbackPayload {
  stopsBuf: Buffer;
  directionsBuf: Buffer;
  routesBuf: Buffer;
  counts: DatasetCountsDto;
}

function sha256Hex(buffer: Buffer): string {
  return crypto.createHash("sha256").update(buffer).digest("hex");
}

async function buildPackageZip(
  entries: Record<(typeof BUNDLE_ORDER)[number], Buffer>,
): Promise<Buffer> {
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

async function buildReleaseArchive(params: PersistReleaseParams): Promise<{
  storageKey: string;
  zipBuffer: Buffer;
  zipSha256: string;
  zipSizeBytes: number;
}> {
  const storageKey = `baseline-${params.version}.zip`;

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

  return {
    storageKey,
    zipBuffer,
    zipSha256: sha256Hex(zipBuffer),
    zipSizeBytes: zipBuffer.length,
  };
}

export class ReleaseService {
  private readonly validationService: ValidationService;
  private readonly releaseMutex = new AsyncMutex();

  constructor(
    private readonly db: SqlDatabase,
    private readonly releaseStorage: ReleaseStorage,
    validationService?: ValidationService,
  ) {
    this.validationService = validationService ?? new ValidationService(db);
  }

  private rowToPublicDto(row: ReleaseRow): PublicReleaseDto {
    const publicUrl = this.releaseStorage.getPublicUrl?.(row.storage_key) ?? null;
    return {
      version: row.version,
      releasedAt: row.released_at,
      sizeBytes: row.size_bytes,
      sha256: row.sha256,
      url: publicUrl ?? `/api/releases/${row.version}/package.zip`,
      notes: row.notes,
      rollbackFromVersion: row.rollback_from_version,
      counts: JSON.parse(row.counts_json) as DatasetCountsDto,
    };
  }

  private rowToAdminDto(row: ReleaseRow): AdminReleaseDto {
    return {
      ...this.rowToPublicDto(row),
      isActive: row.is_active === 1,
    };
  }

  async getActiveVersion(): Promise<string | null> {
    const row = await this.db.queryOne<{ version: string }>(
      "SELECT version FROM dataset_releases WHERE is_active = 1 LIMIT 1",
    );
    return row?.version ?? null;
  }

  async getLatestRelease(): Promise<PublicReleaseDto | null> {
    const row = await this.db.queryOne<ReleaseRow>(
      "SELECT * FROM dataset_releases WHERE is_active = 1 LIMIT 1",
    );
    return row ? this.rowToPublicDto(row) : null;
  }

  async listReleases(): Promise<AdminReleaseDto[]> {
    const rows = await this.db.queryAll<ReleaseRow>(
      "SELECT * FROM dataset_releases ORDER BY created_at DESC",
    );
    rows.sort((a, b) => {
      const cmp = compareSemVer(b.version, a.version);
      if (cmp !== 0) return cmp;
      return b.created_at.localeCompare(a.created_at);
    });
    return rows.map((row) => this.rowToAdminDto(row));
  }

  async getReleasePackage(version: string): Promise<ReleasePackageBinary | null> {
    const row = await this.db.queryOne<ReleaseRow>(
      "SELECT * FROM dataset_releases WHERE version = ?",
      [version],
    );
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

  private async getHighestSemVer(
    executor: SqlExecutor = this.db,
  ): Promise<string | null> {
    const rows = await executor.queryAll<{ version: string }>(
      "SELECT version FROM dataset_releases",
    );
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

  private async resolvePublishVersion(
    tx: SqlExecutor,
    options: PublishOptions,
  ): Promise<string> {
    if (options.versionOverride !== undefined) {
      if (!parseSemVer(options.versionOverride)) {
        throw new BadRequestError(
          `Phiên bản SemVer không hợp lệ: ${options.versionOverride}`,
        );
      }
      const existing = await tx.queryOne<{ version: string }>(
        "SELECT version FROM dataset_releases WHERE version = ?",
        [options.versionOverride],
      );
      if (existing) {
        throw new BadRequestError(
          `Phiên bản ${options.versionOverride} đã tồn tại.`,
        );
      }
      return options.versionOverride;
    }

    const highest = await this.getHighestSemVer(tx);
    return highest ? bumpSemVer(highest, options.bump) : "1.0.0";
  }

  async publishRelease(options: PublishOptions): Promise<AdminReleaseDto> {
    return this.releaseMutex.run(async () => {
      const { stops, directions, routes, counts, nextVersion } =
        await this.db.withTransaction(async (tx) => {
          const dataset = await loadPublishedDataset(tx);
          const report = this.validationService.validateDataset(dataset);
          if (!report.valid) {
            throw new ValidationError(report);
          }

          const snapshot = buildPublishedSnapshot(dataset);
          const resolvedVersion = await this.resolvePublishVersion(tx, options);
          return {
            ...snapshot,
            nextVersion: resolvedVersion,
          };
        });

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

  private async extractRollbackPayload(
    targetRow: ReleaseRow,
  ): Promise<ExtractedRollbackPayload> {
    const targetZip = await this.releaseStorage.read(targetRow.storage_key);
    if (!targetZip) {
      throw new NotFoundError(
        `Tệp gói nén của bản phát hành ${targetRow.version} không còn tồn tại trong kho lưu trữ.`,
        "RELEASE_PACKAGE_MISSING",
      );
    }

    const actualSha256 = sha256Hex(targetZip);
    if (actualSha256 !== targetRow.sha256) {
      throw new AppError(
        500,
        "RELEASE_PACKAGE_CORRUPTED",
        `Gói nén của bản phát hành ${targetRow.version} bị lỗi toàn vẹn SHA-256 (kỳ vọng ${targetRow.sha256}, thực tế ${actualSha256}).`,
      );
    }

    const zip = await JSZip.loadAsync(targetZip);
    const stopsEntry = zip.file("stops.json");
    const directionsEntry = zip.file("directions.json");
    const routesEntry = zip.file("routes.json");
    if (!stopsEntry || !directionsEntry || !routesEntry) {
      throw new BadRequestError(
        `Gói nén của bản phát hành ${targetRow.version} thiếu tệp dữ liệu bắt buộc.`,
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

    return {
      stopsBuf,
      directionsBuf,
      routesBuf,
      counts: {
        routes: parsedRoutes.length,
        directions: parsedDirections.length,
        stops: parsedStops.length,
        stopVisits: parsedDirections.reduce((sum, dir) => sum + dir.stopIds.length, 0),
      },
    };
  }

  async rollbackRelease(targetVersion: string, notes?: string): Promise<AdminReleaseDto> {
    return this.releaseMutex.run(async () => {
      const targetRow = await this.db.queryOne<ReleaseRow>(
        "SELECT * FROM dataset_releases WHERE version = ?",
        [targetVersion],
      );
      if (!targetRow) {
        throw new NotFoundError(
          `Không tìm thấy bản phát hành ${targetVersion}`,
          "RELEASE_NOT_FOUND",
        );
      }

      const payload = await this.extractRollbackPayload(targetRow);
      const highest = await this.getHighestSemVer();
      const newVersion = highest ? bumpSemVer(highest, "patch") : "1.0.0";

      return this.persistAndActivateRelease({
        version: newVersion,
        releasedAt: formatReleasedAtIsoOffset(),
        stopsBuf: payload.stopsBuf,
        directionsBuf: payload.directionsBuf,
        routesBuf: payload.routesBuf,
        counts: payload.counts,
        notes: notes?.trim() || `Rollback to ${targetVersion}`,
        rollbackFromVersion: targetVersion,
      });
    });
  }

  private async publishLatestWithRetry(publicDto: PublicReleaseDto): Promise<void> {
    if (!this.releaseStorage.publishLatest) {
      return;
    }
    try {
      await this.releaseStorage.publishLatest(publicDto);
    } catch {
      await this.releaseStorage.publishLatest(publicDto);
    }
  }

  async syncActiveReleaseToPublisher(): Promise<boolean> {
    if (!this.releaseStorage.publishLatest) {
      return false;
    }
    return this.releaseMutex.run(async () => {
      const latest = await this.getLatestRelease();
      if (!latest) {
        return false;
      }
      await this.publishLatestWithRetry(latest);
      return true;
    });
  }

  private async activateReleaseInDb(
    params: PersistReleaseParams,
    archive: { storageKey: string; zipSha256: string; zipSizeBytes: number },
  ): Promise<AdminReleaseDto> {
    const createdAt = new Date().toISOString();
    const countsJson = JSON.stringify(params.counts);

    await this.db.withTransaction(async (tx) => {
      await tx.execute("UPDATE dataset_releases SET is_active = 0 WHERE is_active = 1");
      await tx.execute(
        `INSERT INTO dataset_releases (
          version, released_at, size_bytes, sha256, storage_key,
          notes, rollback_from_version, counts_json, is_active, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?)`,
        [
          params.version,
          params.releasedAt,
          archive.zipSizeBytes,
          archive.zipSha256,
          archive.storageKey,
          params.notes,
          params.rollbackFromVersion,
          countsJson,
          createdAt,
        ],
      );
    });

    return this.rowToAdminDto({
      version: params.version,
      released_at: params.releasedAt,
      size_bytes: archive.zipSizeBytes,
      sha256: archive.zipSha256,
      storage_key: archive.storageKey,
      notes: params.notes,
      rollback_from_version: params.rollbackFromVersion,
      counts_json: countsJson,
      is_active: 1,
      created_at: createdAt,
    });
  }

  private async persistAndActivateRelease(
    params: PersistReleaseParams,
  ): Promise<AdminReleaseDto> {
    const existingRelease = await this.db.queryOne<{ version: string }>(
      "SELECT version FROM dataset_releases WHERE version = ?",
      [params.version],
    );
    if (existingRelease) {
      throw new BadRequestError(
        `Phiên bản ${params.version} đã tồn tại.`,
        "RELEASE_ALREADY_EXISTS",
      );
    }

    const archive = await buildReleaseArchive(params);
    await this.releaseStorage.save(archive.storageKey, archive.zipBuffer);
    const activated = await this.activateReleaseInDb(params, archive);

    if (this.releaseStorage.publishLatest) {
      const { isActive: _isActive, ...publicDto } = activated;
      await this.publishLatestWithRetry(publicDto);
    }

    return activated;
  }
}
