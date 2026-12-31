import type { SqlDatabase, SqlExecutor, SqlStatement } from "../db/database.js";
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
  constructor(private readonly db: SqlDatabase) {}

  async listRoutes(
    filter: RouteFilterParams = {},
  ): Promise<{ items: AdminRouteDto[]; total: number }> {
    const rows = await this.db.queryAll<RouteRow>(
      "SELECT * FROM routes ORDER BY id ASC",
    );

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

    const directionsByRoute = await this.loadDirectionSummaries(
      filtered.map((r) => r.id),
    );
    const items = filtered.map((row) =>
      this.mapRouteRow(row, directionsByRoute.get(row.id) ?? []),
    );

    return { items, total: items.length };
  }

  async getRoute(id: number): Promise<AdminRouteDto> {
    const row = await this.db.queryOne<RouteRow>(
      "SELECT * FROM routes WHERE id = ?",
      [id],
    );
    if (!row) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }
    const dirs = (await this.loadDirectionSummaries([id])).get(id) ?? [];
    return this.mapRouteRow(row, dirs);
  }

  async createRoute(input: RouteWriteInput): Promise<AdminRouteDto> {
    const now = new Date().toISOString();
    const newId = await this.db.withTransaction(async (tx) => {
      const result = await tx.execute(
        `INSERT INTO routes (
          route_no, name, type, operator, fare_vnd,
          headway_min, headway_max, start_minutes, end_minutes,
          time_of_trip, total_trip, timetable_in, timetable_out, status, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
        [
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
        ],
      );

      const routeId = Number(result.lastInsertRowid);
      await tx.batch([
        {
          sql: "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, ?, ?)",
          args: [`R${routeId}:0`, routeId, 0, ""],
        },
        {
          sql: "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, ?, ?)",
          args: [`R${routeId}:1`, routeId, 1, ""],
        },
      ]);
      return routeId;
    });

    return this.getRoute(newId);
  }

  async updateRoute(id: number, input: RouteWriteInput): Promise<AdminRouteDto> {
    const existing = await this.db.queryOne<{ id: number }>(
      "SELECT id FROM routes WHERE id = ?",
      [id],
    );
    if (!existing) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }

    const now = new Date().toISOString();
    await this.db.execute(
      `UPDATE routes SET
        route_no = ?, name = ?, type = ?, operator = ?, fare_vnd = ?,
        headway_min = ?, headway_max = ?, start_minutes = ?, end_minutes = ?,
        time_of_trip = ?, total_trip = ?, timetable_in = ?, timetable_out = ?,
        status = ?, updated_at = ?
       WHERE id = ?`,
      [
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
      ],
    );

    return this.getRoute(id);
  }

  async deleteRoute(id: number): Promise<void> {
    const deletedChanges = await this.db.withTransaction(async (tx) => {
      const results = await tx.batch([
        {
          sql: "DELETE FROM stop_visits WHERE direction_id IN (SELECT id FROM directions WHERE route_id = ?)",
          args: [id],
        },
        {
          sql: "DELETE FROM directions WHERE route_id = ?",
          args: [id],
        },
        {
          sql: "DELETE FROM routes WHERE id = ?",
          args: [id],
        },
      ]);
      return results[2]?.changes ?? 0;
    });
    if (deletedChanges === 0) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }
  }

  async listStops(params: {
    q?: string;
    limit?: number;
    offset?: number;
  } = {}): Promise<{ items: AdminStopDto[]; total: number }> {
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
        const countRow = await this.db.queryOne<{ cnt: number }>(
          "SELECT COUNT(*) AS cnt FROM stops WHERE search_key LIKE ? OR id = ?",
          [likePattern, numericId],
        );
        total = Number(countRow?.cnt ?? 0);
        rows = await this.db.queryAll<StopRow>(
          `SELECT * FROM stops
           WHERE search_key LIKE ? OR id = ?
           ORDER BY CASE WHEN id = ? THEN 0 ELSE 1 END, id ASC
           LIMIT ? OFFSET ?`,
          [likePattern, numericId, numericId, limit, offset],
        );
      } else {
        const countRow = await this.db.queryOne<{ cnt: number }>(
          "SELECT COUNT(*) AS cnt FROM stops WHERE search_key LIKE ?",
          [likePattern],
        );
        total = Number(countRow?.cnt ?? 0);
        rows = await this.db.queryAll<StopRow>(
          `SELECT * FROM stops
           WHERE search_key LIKE ?
           ORDER BY id ASC
           LIMIT ? OFFSET ?`,
          [likePattern, limit, offset],
        );
      }
    } else {
      const countRow = await this.db.queryOne<{ cnt: number }>(
        "SELECT COUNT(*) AS cnt FROM stops",
      );
      total = Number(countRow?.cnt ?? 0);
      rows = await this.db.queryAll<StopRow>(
        "SELECT * FROM stops ORDER BY id ASC LIMIT ? OFFSET ?",
        [limit, offset],
      );
    }

    const refsByStop = await this.loadStopRouteRefs(rows.map((s) => s.id));
    const items = rows.map((row) =>
      this.mapStopRow(row, refsByStop.get(row.id) ?? []),
    );

    return { items, total };
  }

  async getStop(id: number): Promise<AdminStopDto> {
    const row = await this.db.queryOne<StopRow>(
      "SELECT * FROM stops WHERE id = ?",
      [id],
    );
    if (!row) {
      throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
    }
    const refs = (await this.loadStopRouteRefs([id])).get(id) ?? [];
    return this.mapStopRow(row, refs);
  }

  async createStop(input: StopWriteInput): Promise<AdminStopDto> {
    const name = input.name.trim();
    const address = input.address.trim();
    const computedSearchKey = searchKey(`${name} ${address}`);
    const now = new Date().toISOString();

    const result = await this.db.execute(
      `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
       VALUES (?, ?, ?, ?, ?, ?)`,
      [name, address, input.lat, input.lng, computedSearchKey, now],
    );

    return this.getStop(Number(result.lastInsertRowid));
  }

  async updateStop(id: number, input: StopWriteInput): Promise<AdminStopDto> {
    const existing = await this.db.queryOne<{ id: number }>(
      "SELECT id FROM stops WHERE id = ?",
      [id],
    );
    if (!existing) {
      throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
    }

    const name = input.name.trim();
    const address = input.address.trim();
    const computedSearchKey = searchKey(`${name} ${address}`);
    const now = new Date().toISOString();

    await this.db.withTransaction(async (tx) => {
      await tx.execute(
        `UPDATE stops SET name = ?, address = ?, lat = ?, lng = ?, search_key = ?, updated_at = ?
         WHERE id = ?`,
        [name, address, input.lat, input.lng, computedSearchKey, now, id],
      );

      const affectedDirections = await tx.queryAll<{ direction_id: string }>(
        "SELECT DISTINCT direction_id FROM stop_visits WHERE stop_id = ?",
        [id],
      );

      for (const row of affectedDirections) {
        await this.refreshDirectionTerminalName(row.direction_id, tx);
      }
    });

    return this.getStop(id);
  }

  async deleteStop(id: number): Promise<void> {
    await this.db.withTransaction(async (tx) => {
      const existing = await tx.queryOne<{ id: number }>(
        "SELECT id FROM stops WHERE id = ?",
        [id],
      );
      if (!existing) {
        throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
      }

      const refs = (await this.loadStopRouteRefs([id], tx)).get(id) ?? [];
      if (refs.length > 0) {
        throw new StopInUseError(id, refs);
      }

      await tx.execute("DELETE FROM stops WHERE id = ?", [id]);
    });
  }

  async getDirectionDetail(directionId: string): Promise<AdminDirectionDetailDto> {
    const dir = await this.db.queryOne<DirectionRow>(
      "SELECT id, route_id, direction, name FROM directions WHERE id = ?",
      [directionId],
    );
    if (!dir) {
      throw new NotFoundError(
        `Không tìm thấy chiều tuyến ${directionId}`,
        "DIRECTION_NOT_FOUND",
      );
    }

    const visitRows = await this.db.queryAll<VisitJoinRow>(
      `SELECT v.station_order, v.stop_id, s.name AS stop_name, s.address AS stop_address,
              s.lat, s.lng, v.path_points, v.length_meters
       FROM stop_visits v
       INNER JOIN stops s ON s.id = v.stop_id
       WHERE v.direction_id = ?
       ORDER BY v.station_order ASC`,
      [directionId],
    );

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

  async replaceDirectionVisits(
    directionId: string,
    visits: readonly VisitWriteItem[],
  ): Promise<AdminDirectionDetailDto> {
    const dir = await this.db.queryOne<DirectionRow>(
      "SELECT id, route_id, direction, name FROM directions WHERE id = ?",
      [directionId],
    );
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
      const foundStops = await this.db.queryAll<{ id: number; name: string }>(
        `SELECT id, name FROM stops WHERE id IN (${placeholders})`,
        uniqueStopIds,
      );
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
    await this.db.withTransaction(async (tx) => {
      const existingBaseRow = await tx.queryOne<{ min_order: number | null }>(
        "SELECT MIN(station_order) AS min_order FROM stop_visits WHERE direction_id = ?",
        [directionId],
      );
      const baseStationOrder = existingBaseRow?.min_order ?? 0;

      const statements: SqlStatement[] = [
        {
          sql: "DELETE FROM stop_visits WHERE direction_id = ?",
          args: [directionId],
        },
      ];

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
        statements.push({
          sql: `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
                VALUES (?, ?, ?, ?, ?)`,
          args: [directionId, stationOrder, item.stopId, normalizedPath, lengthMeters],
        });
      }

      let updatedName = "";
      if (visits.length >= 2) {
        const firstName = stopNameById.get(visits[0]!.stopId) ?? "";
        const lastName = stopNameById.get(visits[visits.length - 1]!.stopId) ?? "";
        updatedName = `${firstName} → ${lastName}`;
      } else if (visits.length === 1) {
        updatedName = stopNameById.get(visits[0]!.stopId) ?? "";
      }

      statements.push(
        {
          sql: "UPDATE directions SET name = ? WHERE id = ?",
          args: [updatedName, directionId],
        },
        {
          sql: "UPDATE routes SET updated_at = ? WHERE id = ?",
          args: [now, dir.route_id],
        },
      );

      await tx.batch(statements);
    });

    return this.getDirectionDetail(directionId);
  }

  private async refreshDirectionTerminalName(
    directionId: string,
    executor: SqlExecutor = this.db,
  ): Promise<void> {
    const visits = await executor.queryAll<{ name: string }>(
      `SELECT s.name
       FROM stop_visits v
       INNER JOIN stops s ON s.id = v.stop_id
       WHERE v.direction_id = ?
       ORDER BY v.station_order ASC`,
      [directionId],
    );

    let updatedName = "";
    if (visits.length >= 2) {
      updatedName = `${visits[0]!.name} → ${visits[visits.length - 1]!.name}`;
    } else if (visits.length === 1) {
      updatedName = visits[0]!.name;
    }
    await executor.execute("UPDATE directions SET name = ? WHERE id = ?", [
      updatedName,
      directionId,
    ]);
  }

  private async loadDirectionSummaries(
    routeIds: readonly number[],
    executor: SqlExecutor = this.db,
  ): Promise<Map<number, AdminDirectionSummaryDto[]>> {
    const map = new Map<number, AdminDirectionSummaryDto[]>();
    if (routeIds.length === 0) {
      return map;
    }
    const placeholders = routeIds.map(() => "?").join(", ");
    const rows = await executor.queryAll<DirectionSummaryRow>(
      `SELECT d.id, d.route_id, d.direction, d.name, COUNT(v.id) AS stop_count
       FROM directions d
       LEFT JOIN stop_visits v ON v.direction_id = d.id
       WHERE d.route_id IN (${placeholders})
       GROUP BY d.id
       ORDER BY d.route_id ASC, d.direction ASC`,
      routeIds,
    );

    for (const row of rows) {
      const list = map.get(row.route_id) ?? [];
      list.push({
        id: row.id,
        direction: row.direction,
        name: row.name,
        stopCount: Number(row.stop_count),
      });
      map.set(row.route_id, list);
    }
    return map;
  }

  private async loadStopRouteRefs(
    stopIds: readonly number[],
    executor: SqlExecutor = this.db,
  ): Promise<Map<number, StopRouteRefDto[]>> {
    const map = new Map<number, StopRouteRefDto[]>();
    if (stopIds.length === 0) {
      return map;
    }
    const placeholders = stopIds.map(() => "?").join(", ");
    const rows = await executor.queryAll<StopRefRow>(
      `SELECT DISTINCT v.stop_id, r.id AS route_id, r.route_no, d.direction
       FROM stop_visits v
       INNER JOIN directions d ON d.id = v.direction_id
       INNER JOIN routes r ON r.id = d.route_id
       WHERE v.stop_id IN (${placeholders})
       ORDER BY r.id ASC, d.direction ASC`,
      stopIds,
    );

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
