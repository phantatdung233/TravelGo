import fs from "node:fs";
import path from "node:path";
import type { SqlDatabase, SqlParam, SqlStatement } from "../db/database.js";
import {
  computePolylineLengthMeters,
  parsePathPoints,
  searchKey,
  TRIP_TIME_REGEX,
} from "../domain/text.js";
import type { DatasetCountsDto } from "../domain/types.js";
import { ReleaseService } from "../services/releaseService.js";
import type { ReleaseStorage } from "../storage/releaseStorage.js";

const REGULAR_TYPE_PREFIXES = ["Phổ thông", "Công nhân"] as const;
const INITIAL_VERSION = "1.0.0";
const INITIAL_RELEASE_NOTES = "Initial baseline release";
const STOP_ROWS_PER_INSERT = 100;
const ROUTE_ROWS_PER_INSERT = 50;
const DIRECTION_ROWS_PER_INSERT = 100;
const VISIT_ROWS_PER_INSERT = 100;
const MAX_STATEMENTS_PER_BATCH = 50;
const MAX_VISIT_STATEMENTS_PER_BATCH = 35;

interface RawStationRow {
  StationId: number;
  StationName: string;
  Address: string;
  Lat: number;
  Lng: number;
  RouteId: number;
  StationDirection: number;
  StationOrder: number;
  pathPoints?: string | null;
}

interface RawRouteScheduleRow {
  RouteId: number;
  TimeTableIn: string;
  TimeTableOut: string;
}

interface RawRouteInfoRow {
  RouteId: number;
  RouteNo: string;
  RouteName: string;
  Type?: string;
  NormalTicket?: string;
  Headway?: string;
  OperationTime?: string;
  TimeOfTrip?: string;
  Orgs?: string;
  TotalTrip?: string;
}

export interface NormalizedStop {
  id: number;
  name: string;
  address: string;
  lat: number;
  lng: number;
  searchKey: string;
}

export interface NormalizedDirection {
  id: string;
  routeId: number;
  direction: 0 | 1;
  name: string;
  stationOrders: number[];
  stopIds: number[];
  segments: Array<{ pathPoints: string }>;
}

export interface NormalizedRoute {
  id: number;
  routeNo: string;
  name: string;
  type: string;
  operator: string;
  fareVnd: number;
  headwayMin: number;
  headwayMax: number;
  startMinutes: number;
  endMinutes: number;
  timeOfTrip: string;
  totalTrip: string;
  timetableIn: string;
  timetableOut: string;
  directionIds: [string, string];
}

export interface NormalizedBaseline {
  stops: NormalizedStop[];
  directions: NormalizedDirection[];
  routes: NormalizedRoute[];
  counts: DatasetCountsDto;
}

function readJsonUtf8Sig<T>(filePath: string): T {
  const raw = fs.readFileSync(filePath, "utf8").replace(/^\uFEFF/, "");
  return JSON.parse(raw) as T;
}

function parseFareVnd(value?: string): number | null {
  if (!value) return null;
  const match = /^(\d+|\d{1,3}(?:,\d{3})+)\s*VN[ĐD]$/.exec(value.trim());
  if (!match?.[1]) return null;
  const amount = Number.parseInt(match[1].replace(/,/g, ""), 10);
  return amount > 0 ? amount : null;
}

function parseHeadway(value?: string): [number, number] | null {
  if (!value) return null;
  const match = /^(\d+)(?:\s*-\s*(\d+))?$/.exec(value.trim());
  if (!match?.[1]) return null;
  const min = Number.parseInt(match[1], 10);
  const max = Number.parseInt(match[2] ?? match[1], 10);
  if (min <= 0 || max < min) return null;
  return [min, max];
}

function parseHours(value?: string): { startMinutes: number; endMinutes: number } | null {
  if (!value) return null;
  const match = /^([01]\d|2[0-3]):([0-5]\d)\s*-\s*([01]\d|2[0-3]):([0-5]\d)$/.exec(
    value.trim(),
  );
  if (!match) return null;
  const start = Number.parseInt(match[1]!, 10) * 60 + Number.parseInt(match[2]!, 10);
  const end = Number.parseInt(match[3]!, 10) * 60 + Number.parseInt(match[4]!, 10);
  if (!(start >= 0 && start < end && end <= 1440)) return null;
  return { startMinutes: start, endMinutes: end };
}

function hasCompletePath(pathText: string): boolean {
  const trimmed = pathText.trim();
  if (!trimmed) return false;
  return trimmed.split(/\s+/).length >= 2;
}

function buildMultiRowInsertStatements(
  insertPrefix: string,
  rowPlaceholder: string,
  rows: readonly (readonly SqlParam[])[],
  rowsPerStatement: number,
): SqlStatement[] {
  const statements: SqlStatement[] = [];
  for (let i = 0; i < rows.length; i += rowsPerStatement) {
    const chunk = rows.slice(i, i + rowsPerStatement);
    const placeholders = chunk.map(() => rowPlaceholder).join(", ");
    const args: SqlParam[] = [];
    for (const row of chunk) {
      args.push(...row);
    }
    statements.push({
      sql: `${insertPrefix} VALUES ${placeholders}`,
      args,
    });
  }
  return statements;
}

async function executeNonInteractiveBatches(
  db: SqlDatabase,
  statements: readonly SqlStatement[],
  maxStatementsPerBatch: number,
): Promise<void> {
  for (let i = 0; i < statements.length; i += maxStatementsPerBatch) {
    await db.batch(statements.slice(i, i + maxStatementsPerBatch));
  }
}

export function normalizeRawBaseline(rawDir: string): NormalizedBaseline {
  const stations = readJsonUtf8Sig<RawStationRow[]>(path.join(rawDir, "stations.xyz"));
  const schedulesList = readJsonUtf8Sig<RawRouteScheduleRow[]>(
    path.join(rawDir, "routes.xyz"),
  );
  const routeInfos = readJsonUtf8Sig<RawRouteInfoRow[]>(
    path.join(rawDir, "routeinfo.xyz"),
  );

  const allStops = new Map<number, NormalizedStop>();
  const visits = new Map<string, Map<number, { stopId: number; pathPoints: string }>>();

  for (const row of stations) {
    const stopId = row.StationId;
    const stop: NormalizedStop = {
      id: stopId,
      name: row.StationName,
      address: row.Address ?? "",
      lat: row.Lat,
      lng: row.Lng,
      searchKey: searchKey(`${row.StationName} ${row.Address ?? ""}`),
    };
    const existing = allStops.get(stopId);
    if (!existing) {
      allStops.set(stopId, stop);
    } else if (existing.lat !== stop.lat || existing.lng !== stop.lng) {
      throw new Error(`Inconsistent coordinates for stop ${stopId}`);
    }

    const dirKey = `${row.RouteId}:${row.StationDirection}`;
    let orderMap = visits.get(dirKey);
    if (!orderMap) {
      orderMap = new Map();
      visits.set(dirKey, orderMap);
    }
    const order = row.StationOrder;
    if (orderMap.has(order)) {
      throw new Error(`Duplicate StationOrder ${order} for ${dirKey}`);
    }
    orderMap.set(order, {
      stopId,
      pathPoints: (row.pathPoints ?? "").trim(),
    });
  }

  const candidateDirections = new Map<number, Map<0 | 1, NormalizedDirection>>();
  const sortedEntries = [...visits.entries()].sort(([keyA], [keyB]) => {
    const [rA, dA] = keyA.split(":").map(Number);
    const [rB, dB] = keyB.split(":").map(Number);
    if (rA! !== rB!) return rA! - rB!;
    return dA! - dB!;
  });

  for (const [dirKey, orderMap] of sortedEntries) {
    const [routeIdRaw, dirRaw] = dirKey.split(":").map(Number);
    const routeId = routeIdRaw!;
    const direction = dirRaw!;
    if (direction !== 0 && direction !== 1) {
      continue;
    }

    const orders = [...orderMap.keys()].sort((a, b) => a - b);
    if (orders.length < 2) {
      continue;
    }

    let contiguous = true;
    for (let i = 0; i < orders.length; i += 1) {
      if (orders[i] !== orders[0]! + i) {
        contiguous = false;
        break;
      }
    }
    if (!contiguous) {
      continue;
    }

    let allPathsValid = true;
    for (let i = 1; i < orders.length; i += 1) {
      if (!hasCompletePath(orderMap.get(orders[i]!)!.pathPoints)) {
        allPathsValid = false;
        break;
      }
    }
    if (!allPathsValid) {
      continue;
    }

    const stopIds = orders.map((order) => orderMap.get(order)!.stopId);
    if (stopIds.some((sid) => !String(allStops.get(sid)?.name ?? "").trim())) {
      continue;
    }

    const segments = orders.map((order, idx) => ({
      pathPoints: idx > 0 ? orderMap.get(order)!.pathPoints : "",
    }));

    const firstStop = allStops.get(stopIds[0]!)!;
    const lastStop = allStops.get(stopIds[stopIds.length - 1]!)!;

    let routeDirMap = candidateDirections.get(routeId);
    if (!routeDirMap) {
      routeDirMap = new Map();
      candidateDirections.set(routeId, routeDirMap);
    }
    routeDirMap.set(direction, {
      id: `R${routeId}:${direction}`,
      routeId,
      direction,
      name: `${firstStop.name} → ${lastStop.name}`,
      stationOrders: orders,
      stopIds,
      segments,
    });
  }

  const scheduleByRoute = new Map<number, RawRouteScheduleRow>();
  for (const sched of schedulesList) {
    scheduleByRoute.set(sched.RouteId, sched);
  }

  const sortedRouteInfos = [...routeInfos].sort((a, b) => a.RouteId - b.RouteId);
  const routes: NormalizedRoute[] = [];
  const directions: NormalizedDirection[] = [];
  const usedStopIds = new Set<number>();

  for (const row of sortedRouteInfos) {
    const routeId = row.RouteId;
    const routeType = String(row.Type ?? "").trim();
    if (!REGULAR_TYPE_PREFIXES.some((prefix) => routeType.startsWith(prefix))) {
      continue;
    }
    const fareVnd = parseFareVnd(row.NormalTicket);
    const headway = parseHeadway(row.Headway);
    const hours = parseHours(row.OperationTime);
    const timeOfTrip = String(row.TimeOfTrip ?? "").trim();
    const operator = String(row.Orgs ?? "").trim();
    const dirsForRoute = candidateDirections.get(routeId);
    const dir0 = dirsForRoute?.get(0);
    const dir1 = dirsForRoute?.get(1);

    if (
      fareVnd === null ||
      headway === null ||
      hours === null ||
      !TRIP_TIME_REGEX.test(timeOfTrip) ||
      !operator ||
      !dir0 ||
      !dir1
    ) {
      continue;
    }

    const schedule = scheduleByRoute.get(routeId);
    if (!schedule) {
      continue;
    }

    directions.push(dir0, dir1);
    for (const sid of dir0.stopIds) usedStopIds.add(sid);
    for (const sid of dir1.stopIds) usedStopIds.add(sid);

    routes.push({
      id: routeId,
      routeNo: row.RouteNo,
      name: row.RouteName,
      type: routeType,
      operator,
      fareVnd,
      headwayMin: headway[0],
      headwayMax: headway[1],
      startMinutes: hours.startMinutes,
      endMinutes: hours.endMinutes,
      timeOfTrip,
      totalTrip: row.TotalTrip ?? "",
      timetableIn: schedule.TimeTableIn,
      timetableOut: schedule.TimeTableOut,
      directionIds: [dir0.id, dir1.id],
    });
  }

  directions.sort((a, b) =>
    a.routeId !== b.routeId ? a.routeId - b.routeId : a.direction - b.direction,
  );
  const keptStops = [...usedStopIds]
    .sort((a, b) => a - b)
    .map((sid) => allStops.get(sid)!);

  const stopVisits = directions.reduce((sum, dir) => sum + dir.stopIds.length, 0);

  return {
    stops: keptStops,
    directions,
    routes,
    counts: {
      routes: routes.length,
      directions: directions.length,
      stops: keptStops.length,
      stopVisits,
    },
  };
}

export interface SeedResult {
  seededData: boolean;
  publishedInitialRelease: boolean;
  activeVersion: string | null;
  counts: DatasetCountsDto;
}

export async function seedBaseline(
  db: SqlDatabase,
  releaseStorage: ReleaseStorage,
  rawDir: string,
): Promise<SeedResult> {
  const existingRouteRow = await db.queryOne<{ cnt: number }>(
    "SELECT COUNT(*) AS cnt FROM routes",
  );
  const existingRouteCount = Number(existingRouteRow?.cnt ?? 0);

  let seededData = false;
  if (existingRouteCount === 0) {
    const normalized = normalizeRawBaseline(rawDir);
    const now = new Date().toISOString();

    // Use multi-row INSERT OR IGNORE statements in concise non-interactive
    // db.batch(..., "write") calls (~5 network round-trips total) so remote
    // Turso/libSQL instances seed in <1s without risking interactive tx timeouts.
    const stopStmts = buildMultiRowInsertStatements(
      "INSERT OR IGNORE INTO stops (id, name, address, lat, lng, search_key, updated_at)",
      "(?, ?, ?, ?, ?, ?, ?)",
      normalized.stops.map((stop) => [
        stop.id,
        stop.name,
        stop.address,
        stop.lat,
        stop.lng,
        stop.searchKey,
        now,
      ]),
      STOP_ROWS_PER_INSERT,
    );
    await executeNonInteractiveBatches(db, stopStmts, MAX_STATEMENTS_PER_BATCH);

    const routeStmts = buildMultiRowInsertStatements(
      `INSERT OR IGNORE INTO routes (
        id, route_no, name, type, operator, fare_vnd,
        headway_min, headway_max, start_minutes, end_minutes,
        time_of_trip, total_trip, timetable_in, timetable_out, status, updated_at
      )`,
      "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?)",
      normalized.routes.map((route) => [
        route.id,
        route.routeNo,
        route.name,
        route.type,
        route.operator,
        route.fareVnd,
        route.headwayMin,
        route.headwayMax,
        route.startMinutes,
        route.endMinutes,
        route.timeOfTrip,
        route.totalTrip,
        route.timetableIn,
        route.timetableOut,
        now,
      ]),
      ROUTE_ROWS_PER_INSERT,
    );

    const directionStmts = buildMultiRowInsertStatements(
      "INSERT OR IGNORE INTO directions (id, route_id, direction, name)",
      "(?, ?, ?, ?)",
      normalized.directions.map((dir) => [
        dir.id,
        dir.routeId,
        dir.direction,
        dir.name,
      ]),
      DIRECTION_ROWS_PER_INSERT,
    );

    await executeNonInteractiveBatches(
      db,
      [...routeStmts, ...directionStmts],
      MAX_STATEMENTS_PER_BATCH,
    );

    const visitRows: SqlParam[][] = [];
    for (const dir of normalized.directions) {
      for (let i = 0; i < dir.stopIds.length; i += 1) {
        const pathPoints = dir.segments[i]!.pathPoints;
        let lengthMeters = 0;
        if (i > 0 && pathPoints) {
          const parsed = parsePathPoints(pathPoints);
          if (parsed.valid && parsed.points.length >= 2) {
            lengthMeters = computePolylineLengthMeters(parsed.points);
          }
        }
        visitRows.push([
          dir.id,
          dir.stationOrders[i]!,
          dir.stopIds[i]!,
          pathPoints,
          lengthMeters,
        ]);
      }
    }
    const visitStmts = buildMultiRowInsertStatements(
      "INSERT OR IGNORE INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)",
      "(?, ?, ?, ?, ?)",
      visitRows,
      VISIT_ROWS_PER_INSERT,
    );
    await executeNonInteractiveBatches(db, visitStmts, MAX_VISIT_STATEMENTS_PER_BATCH);

    seededData = true;
  }

  const releaseService = new ReleaseService(db, releaseStorage);
  const existingReleaseRow = await db.queryOne<{ cnt: number }>(
    "SELECT COUNT(*) AS cnt FROM dataset_releases",
  );
  const existingReleaseCount = Number(existingReleaseRow?.cnt ?? 0);

  let publishedInitialRelease = false;
  if (existingReleaseCount === 0) {
    await releaseService.publishRelease({
      bump: "patch",
      notes: INITIAL_RELEASE_NOTES,
      versionOverride: INITIAL_VERSION,
    });
    publishedInitialRelease = true;
  } else {
    // Self-heal external snapshot publisher (e.g. gh-pages) if a prior boot or
    // publish hit a transient network failure after committing the DB release.
    await releaseService.syncActiveReleaseToPublisher();
  }

  const [routesRow, directionsRow, stopsRow, visitsRow, activeVersion] =
    await Promise.all([
      db.queryOne<{ cnt: number }>("SELECT COUNT(*) AS cnt FROM routes"),
      db.queryOne<{ cnt: number }>("SELECT COUNT(*) AS cnt FROM directions"),
      db.queryOne<{ cnt: number }>("SELECT COUNT(*) AS cnt FROM stops"),
      db.queryOne<{ cnt: number }>("SELECT COUNT(*) AS cnt FROM stop_visits"),
      releaseService.getActiveVersion(),
    ]);

  const counts: DatasetCountsDto = {
    routes: Number(routesRow?.cnt ?? 0),
    directions: Number(directionsRow?.cnt ?? 0),
    stops: Number(stopsRow?.cnt ?? 0),
    stopVisits: Number(visitsRow?.cnt ?? 0),
  };

  return {
    seededData,
    publishedInitialRelease,
    activeVersion,
    counts,
  };
}
