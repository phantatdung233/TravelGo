import type { DatabaseSync } from "node:sqlite";
import { withTransaction } from "../db/database.js";
import {
  computePolylineLengthMeters,
  isSubsidizedRoute,
  isVinBusRoute,
  parsePathPoints,
  searchKey,
} from "../domain/text.js";
import type {
  AdminDirectionDetailDto,
  AdminDirectionSummaryDto,
  AdminRouteDto,
  AdminStopDto,
  AdminVisitDto,
  RouteStatus,
  StopRouteRefDto,
} from "../domain/types.js";
import { BadRequestError, NotFoundError, StopInUseError } from "../errors.js";

interface RouteRow {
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
  status: RouteStatus;
  updated_at: string;
}

interface DirectionSummaryRow {
  id: string;
  route_id: number;
  direction: 0 | 1;
  name: string;
  stop_count: number;
}

interface StopRow {
  id: number;
  name: string;
  address: string;
  lat: number;
  lng: number;
  search_key: string;
  updated_at: string;
}

interface StopRefRow {
  stop_id: number;
  route_id: number;
  route_no: string;
  direction: 0 | 1;
}

interface DirectionRow {
  id: string;
  route_id: number;
  direction: 0 | 1;
  name: string;
}

interface VisitJoinRow {
  station_order: number;
  stop_id: number;
  stop_name: string;
  stop_address: string;
  lat: number;
  lng: number;
  path_points: string;
  length_meters: number;
}

export interface RouteFilterParams {
  q?: string;
  status?: RouteStatus | "";
  category?: "" | "subsidized" | "vinbus";
}

export interface RouteWriteInput {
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
  status: RouteStatus;
}

export interface StopWriteInput {
  name: string;
  address: string;
  lat: number;
  lng: number;
}

export interface VisitWriteItem {
  stopId: number;
  pathPoints: string;
}

export class TransitService {
  constructor(private readonly db: DatabaseSync) {}

  listRoutes(filter: RouteFilterParams = {}): { items: AdminRouteDto[]; total: number } {
    const rows = this.db
      .prepare("SELECT * FROM routes ORDER BY id ASC")
      .all() as unknown as RouteRow[];

    const normalizedQuery = filter.q ? searchKey(filter.q) : "";
    const filtered = rows.filter((row) => {
      if (filter.status && row.status !== filter.status) {
        return false;
      }
      if (filter.category === "subsidized" && !isSubsidizedRoute(row.type)) {
        return false;
      }
      if (filter.category === "vinbus" && !isVinBusRoute(row.operator)) {
        return false;
      }
      if (normalizedQuery) {
        const haystack = searchKey(
          `${row.route_no} ${row.name} ${row.operator} ${row.type}`,
        );
        if (!haystack.includes(normalizedQuery)) {
          return false;
        }
      }
      return true;
    });

    const directionsByRoute = this.loadDirectionSummaries(filtered.map((r) => r.id));
    const items = filtered.map((row) =>
      this.mapRouteRow(row, directionsByRoute.get(row.id) ?? []),
    );

    return { items, total: items.length };
  }

  getRoute(id: number): AdminRouteDto {
    const row = this.db
      .prepare("SELECT * FROM routes WHERE id = ?")
      .get(id) as unknown as RouteRow | undefined;
    if (!row) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }
    const dirs = this.loadDirectionSummaries([id]).get(id) ?? [];
    return this.mapRouteRow(row, dirs);
  }

  createRoute(input: RouteWriteInput): AdminRouteDto {
    const now = new Date().toISOString();
    const newId = withTransaction(this.db, () => {
      const result = this.db
        .prepare(
          `INSERT INTO routes (
            route_no, name, type, operator, fare_vnd,
            headway_min, headway_max, start_minutes, end_minutes,
            time_of_trip, total_trip, timetable_in, timetable_out, status, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
        )
        .run(
          input.routeNo.trim(),
          input.name.trim(),
          input.type.trim(),
          input.operator.trim(),
          input.fareVnd,
          input.headwayMin,
          input.headwayMax,
          input.startMinutes,
          input.endMinutes,
          input.timeOfTrip.trim(),
          input.totalTrip.trim(),
          input.timetableIn,
          input.timetableOut,
          input.status,
          now,
        );

      const routeId = Number(result.lastInsertRowid);
      const insertDir = this.db.prepare(
        "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, ?, ?)",
      );
      insertDir.run(`R${routeId}:0`, routeId, 0, "");
      insertDir.run(`R${routeId}:1`, routeId, 1, "");
      return routeId;
    });

    return this.getRoute(newId);
  }

  updateRoute(id: number, input: RouteWriteInput): AdminRouteDto {
    const existing = this.db
      .prepare("SELECT id FROM routes WHERE id = ?")
      .get(id);
    if (!existing) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }

    const now = new Date().toISOString();
    this.db
      .prepare(
        `UPDATE routes SET
          route_no = ?, name = ?, type = ?, operator = ?, fare_vnd = ?,
          headway_min = ?, headway_max = ?, start_minutes = ?, end_minutes = ?,
          time_of_trip = ?, total_trip = ?, timetable_in = ?, timetable_out = ?,
          status = ?, updated_at = ?
         WHERE id = ?`,
      )
      .run(
        input.routeNo.trim(),
        input.name.trim(),
        input.type.trim(),
        input.operator.trim(),
        input.fareVnd,
        input.headwayMin,
        input.headwayMax,
        input.startMinutes,
        input.endMinutes,
        input.timeOfTrip.trim(),
        input.totalTrip.trim(),
        input.timetableIn,
        input.timetableOut,
        input.status,
        now,
        id,
      );

    return this.getRoute(id);
  }

  deleteRoute(id: number): void {
    const result = this.db.prepare("DELETE FROM routes WHERE id = ?").run(id);
    if (result.changes === 0) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }
  }

  listStops(params: {
    q?: string;
    limit?: number;
    offset?: number;
  } = {}): { items: AdminStopDto[]; total: number } {
    const limit = Math.min(Math.max(params.limit ?? 200, 1), 5000);
    const offset = Math.max(params.offset ?? 0, 0);
    const normalizedQuery = params.q ? searchKey(params.q) : "";

    let total: number;
    let rows: StopRow[];

    if (normalizedQuery) {
      const likePattern = `%${normalizedQuery}%`;
      const isNumeric = /^\d+$/.test(normalizedQuery);
      if (isNumeric) {
        const numericId = Number(normalizedQuery);
        total = (
          this.db
            .prepare("SELECT COUNT(*) AS cnt FROM stops WHERE search_key LIKE ? OR id = ?")
            .get(likePattern, numericId) as { cnt: number }
        ).cnt;
        rows = this.db
          .prepare(
            `SELECT * FROM stops
             WHERE search_key LIKE ? OR id = ?
             ORDER BY CASE WHEN id = ? THEN 0 ELSE 1 END, id ASC
             LIMIT ? OFFSET ?`,
          )
          .all(likePattern, numericId, numericId, limit, offset) as unknown as StopRow[];
      } else {
        total = (
          this.db
            .prepare("SELECT COUNT(*) AS cnt FROM stops WHERE search_key LIKE ?")
            .get(likePattern) as { cnt: number }
        ).cnt;
        rows = this.db
          .prepare(
            `SELECT * FROM stops
             WHERE search_key LIKE ?
             ORDER BY id ASC
             LIMIT ? OFFSET ?`,
          )
          .all(likePattern, limit, offset) as unknown as StopRow[];
      }
    } else {
      total = (this.db.prepare("SELECT COUNT(*) AS cnt FROM stops").get() as { cnt: number }).cnt;
      rows = this.db
        .prepare("SELECT * FROM stops ORDER BY id ASC LIMIT ? OFFSET ?")
        .all(limit, offset) as unknown as StopRow[];
    }

    const refsByStop = this.loadStopRouteRefs(rows.map((s) => s.id));
    const items = rows.map((row) =>
      this.mapStopRow(row, refsByStop.get(row.id) ?? []),
    );

    return { items, total };
  }

  getStop(id: number): AdminStopDto {
    const row = this.db
      .prepare("SELECT * FROM stops WHERE id = ?")
      .get(id) as unknown as StopRow | undefined;
    if (!row) {
      throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
    }
    const refs = this.loadStopRouteRefs([id]).get(id) ?? [];
    return this.mapStopRow(row, refs);
  }

  createStop(input: StopWriteInput): AdminStopDto {
    const name = input.name.trim();
    const address = input.address.trim();
    const computedSearchKey = searchKey(`${name} ${address}`);
    const now = new Date().toISOString();

    const result = this.db
      .prepare(
        `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
         VALUES (?, ?, ?, ?, ?, ?)`,
      )
      .run(name, address, input.lat, input.lng, computedSearchKey, now);

    return this.getStop(Number(result.lastInsertRowid));
  }

  updateStop(id: number, input: StopWriteInput): AdminStopDto {
    const existing = this.db
      .prepare("SELECT id FROM stops WHERE id = ?")
      .get(id);
    if (!existing) {
      throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
    }

    const name = input.name.trim();
    const address = input.address.trim();
    const computedSearchKey = searchKey(`${name} ${address}`);
    const now = new Date().toISOString();

    withTransaction(this.db, () => {
      this.db
        .prepare(
          `UPDATE stops SET name = ?, address = ?, lat = ?, lng = ?, search_key = ?, updated_at = ?
           WHERE id = ?`,
        )
        .run(name, address, input.lat, input.lng, computedSearchKey, now, id);

      const affectedDirections = this.db
        .prepare("SELECT DISTINCT direction_id FROM stop_visits WHERE stop_id = ?")
        .all(id) as Array<{ direction_id: string }>;

      for (const row of affectedDirections) {
        this.refreshDirectionTerminalName(row.direction_id);
      }
    });

    return this.getStop(id);
  }

  deleteStop(id: number): void {
    withTransaction(this.db, () => {
      const existing = this.db
        .prepare("SELECT id FROM stops WHERE id = ?")
        .get(id);
      if (!existing) {
        throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
      }

      const refs = this.loadStopRouteRefs([id]).get(id) ?? [];
      if (refs.length > 0) {
        throw new StopInUseError(id, refs);
      }

      this.db.prepare("DELETE FROM stops WHERE id = ?").run(id);
    });
  }

  getDirectionDetail(directionId: string): AdminDirectionDetailDto {
    const dir = this.db
      .prepare("SELECT id, route_id, direction, name FROM directions WHERE id = ?")
      .get(directionId) as unknown as DirectionRow | undefined;
    if (!dir) {
      throw new NotFoundError(
        `Không tìm thấy chiều tuyến ${directionId}`,
        "DIRECTION_NOT_FOUND",
      );
    }

    const visitRows = this.db
      .prepare(
        `SELECT v.station_order, v.stop_id, s.name AS stop_name, s.address AS stop_address,
                s.lat, s.lng, v.path_points, v.length_meters
         FROM stop_visits v
         INNER JOIN stops s ON s.id = v.stop_id
         WHERE v.direction_id = ?
         ORDER BY v.station_order ASC`,
      )
      .all(directionId) as unknown as VisitJoinRow[];

    const visits: AdminVisitDto[] = visitRows.map((row) => ({
      stationOrder: row.station_order,
      stopId: row.stop_id,
      stopName: row.stop_name,
      stopAddress: row.stop_address,
      lat: row.lat,
      lng: row.lng,
      pathPoints: row.path_points,
      lengthMeters: Math.round(row.length_meters),
    }));

    return {
      id: dir.id,
      routeId: dir.route_id,
      direction: dir.direction,
      name: dir.name,
      visits,
    };
  }

  replaceDirectionVisits(
    directionId: string,
    visits: readonly VisitWriteItem[],
  ): AdminDirectionDetailDto {
    const dir = this.db
      .prepare("SELECT id, route_id, direction, name FROM directions WHERE id = ?")
      .get(directionId) as unknown as DirectionRow | undefined;
    if (!dir) {
      throw new NotFoundError(
        `Không tìm thấy chiều tuyến ${directionId}`,
        "DIRECTION_NOT_FOUND",
      );
    }

    const uniqueStopIds = [...new Set(visits.map((v) => v.stopId))];
    const stopNameById = new Map<number, string>();
    if (uniqueStopIds.length > 0) {
      const placeholders = uniqueStopIds.map(() => "?").join(", ");
      const foundStops = this.db
        .prepare(`SELECT id, name FROM stops WHERE id IN (${placeholders})`)
        .all(...uniqueStopIds) as Array<{ id: number; name: string }>;
      for (const s of foundStops) {
        stopNameById.set(s.id, s.name);
      }
      const missing = uniqueStopIds.filter((sid) => !stopNameById.has(sid));
      if (missing.length > 0) {
        throw new BadRequestError(
          `Không tồn tại trạm với ID: ${missing.join(", ")}`,
          "UNKNOWN_STOP_ID",
        );
      }
    }

    const now = new Date().toISOString();
    withTransaction(this.db, () => {
      const existingBaseRow = this.db
        .prepare(
          "SELECT MIN(station_order) AS min_order FROM stop_visits WHERE direction_id = ?",
        )
        .get(directionId) as { min_order: number | null } | undefined;
      const baseStationOrder = existingBaseRow?.min_order ?? 0;

      this.db.prepare("DELETE FROM stop_visits WHERE direction_id = ?").run(directionId);

      const insertStmt = this.db.prepare(
        `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
         VALUES (?, ?, ?, ?, ?)`,
      );

      for (let i = 0; i < visits.length; i += 1) {
        const item = visits[i]!;
        const stationOrder = baseStationOrder + i;
        const normalizedPath = i === 0 ? "" : item.pathPoints.trim();
        let lengthMeters = 0;
        if (i > 0 && normalizedPath) {
          const parsed = parsePathPoints(normalizedPath);
          if (parsed.valid && parsed.points.length >= 2) {
            lengthMeters = computePolylineLengthMeters(parsed.points);
          }
        }
        insertStmt.run(directionId, stationOrder, item.stopId, normalizedPath, lengthMeters);
      }

      let updatedName = "";
      if (visits.length >= 2) {
        const firstName = stopNameById.get(visits[0]!.stopId) ?? "";
        const lastName = stopNameById.get(visits[visits.length - 1]!.stopId) ?? "";
        updatedName = `${firstName} → ${lastName}`;
      } else if (visits.length === 1) {
        updatedName = stopNameById.get(visits[0]!.stopId) ?? "";
      }

      this.db
        .prepare("UPDATE directions SET name = ? WHERE id = ?")
        .run(updatedName, directionId);

      this.db
        .prepare("UPDATE routes SET updated_at = ? WHERE id = ?")
        .run(now, dir.route_id);
    });

    return this.getDirectionDetail(directionId);
  }

  private refreshDirectionTerminalName(directionId: string): void {
    const visits = this.db
      .prepare(
        `SELECT s.name
         FROM stop_visits v
         INNER JOIN stops s ON s.id = v.stop_id
         WHERE v.direction_id = ?
         ORDER BY v.station_order ASC`,
      )
      .all(directionId) as Array<{ name: string }>;

    let updatedName = "";
    if (visits.length >= 2) {
      updatedName = `${visits[0]!.name} → ${visits[visits.length - 1]!.name}`;
    } else if (visits.length === 1) {
      updatedName = visits[0]!.name;
    }
    this.db
      .prepare("UPDATE directions SET name = ? WHERE id = ?")
      .run(updatedName, directionId);
  }

  private loadDirectionSummaries(
    routeIds: readonly number[],
  ): Map<number, AdminDirectionSummaryDto[]> {
    const map = new Map<number, AdminDirectionSummaryDto[]>();
    if (routeIds.length === 0) {
      return map;
    }
    const placeholders = routeIds.map(() => "?").join(", ");
    const rows = this.db
      .prepare(
        `SELECT d.id, d.route_id, d.direction, d.name, COUNT(v.id) AS stop_count
         FROM directions d
         LEFT JOIN stop_visits v ON v.direction_id = d.id
         WHERE d.route_id IN (${placeholders})
         GROUP BY d.id
         ORDER BY d.route_id ASC, d.direction ASC`,
      )
      .all(...routeIds) as unknown as DirectionSummaryRow[];

    for (const row of rows) {
      const list = map.get(row.route_id) ?? [];
      list.push({
        id: row.id,
        direction: row.direction,
        name: row.name,
        stopCount: row.stop_count,
      });
      map.set(row.route_id, list);
    }
    return map;
  }

  private loadStopRouteRefs(stopIds: readonly number[]): Map<number, StopRouteRefDto[]> {
    const map = new Map<number, StopRouteRefDto[]>();
    if (stopIds.length === 0) {
      return map;
    }
    const placeholders = stopIds.map(() => "?").join(", ");
    const rows = this.db
      .prepare(
        `SELECT DISTINCT v.stop_id, r.id AS route_id, r.route_no, d.direction
         FROM stop_visits v
         INNER JOIN directions d ON d.id = v.direction_id
         INNER JOIN routes r ON r.id = d.route_id
         WHERE v.stop_id IN (${placeholders})
         ORDER BY r.id ASC, d.direction ASC`,
      )
      .all(...stopIds) as unknown as StopRefRow[];

    for (const row of rows) {
      const list = map.get(row.stop_id) ?? [];
      list.push({
        routeId: row.route_id,
        routeNo: row.route_no,
        direction: row.direction,
      });
      map.set(row.stop_id, list);
    }
    return map;
  }

  private mapRouteRow(
    row: RouteRow,
    directions: AdminDirectionSummaryDto[],
  ): AdminRouteDto {
    return {
      id: row.id,
      routeNo: row.route_no,
      name: row.name,
      type: row.type,
      operator: row.operator,
      fareVnd: row.fare_vnd,
      headwayMin: row.headway_min,
      headwayMax: row.headway_max,
      startMinutes: row.start_minutes,
      endMinutes: row.end_minutes,
      timeOfTrip: row.time_of_trip,
      totalTrip: row.total_trip,
      timetableIn: row.timetable_in,
      timetableOut: row.timetable_out,
      status: row.status,
      updatedAt: row.updated_at,
      directions,
    };
  }

  private mapStopRow(row: StopRow, refs: StopRouteRefDto[]): AdminStopDto {
    return {
      id: row.id,
      name: row.name,
      address: row.address,
      lat: row.lat,
      lng: row.lng,
      searchKey: row.search_key,
      updatedAt: row.updated_at,
      routeCount: refs.length,
      routeRefs: refs,
    };
  }
}
