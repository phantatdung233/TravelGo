import type { SqlDatabase, SqlExecutor } from "../../db/database.js";
import {
  isSubsidizedRoute,
  isVinBusRoute,
  searchKey,
} from "../../domain/text.js";
import type {
  AdminDirectionSummaryDto,
  AdminRouteDto,
  RouteStatus,
} from "../../domain/types.js";
import { NotFoundError } from "../../errors.js";
import { queryAllInChunks } from "./sqlChunks.js";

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

function mapRouteRow(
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

async function loadDirectionSummaries(
  executor: SqlExecutor,
  routeIds: readonly number[],
): Promise<Map<number, AdminDirectionSummaryDto[]>> {
  const map = new Map<number, AdminDirectionSummaryDto[]>();
  const rows = await queryAllInChunks<DirectionSummaryRow, number>(
    executor,
    routeIds,
    (placeholders) =>
      `SELECT d.id, d.route_id, d.direction, d.name, COUNT(v.id) AS stop_count
       FROM directions d
       LEFT JOIN stop_visits v ON v.direction_id = d.id
       WHERE d.route_id IN (${placeholders})
       GROUP BY d.id
       ORDER BY d.route_id ASC, d.direction ASC`,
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

export async function listRoutes(
  db: SqlDatabase,
  filter: RouteFilterParams = {},
): Promise<{ items: AdminRouteDto[]; total: number }> {
  const rows = await db.queryAll<RouteRow>(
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

  const directionsByRoute = await loadDirectionSummaries(
    db,
    filtered.map((r) => r.id),
  );
  const items = filtered.map((row) =>
    mapRouteRow(row, directionsByRoute.get(row.id) ?? []),
  );

  return { items, total: items.length };
}

export async function getRoute(
  db: SqlDatabase,
  id: number,
): Promise<AdminRouteDto> {
  const row = await db.queryOne<RouteRow>(
    "SELECT * FROM routes WHERE id = ?",
    [id],
  );
  if (!row) {
    throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
  }
  const dirs = (await loadDirectionSummaries(db, [id])).get(id) ?? [];
  return mapRouteRow(row, dirs);
}

export async function createRoute(
  db: SqlDatabase,
  input: RouteWriteInput,
): Promise<AdminRouteDto> {
  const routeNo = input.routeNo.trim();
  const name = input.name.trim();
  const type = input.type.trim();
  const operator = input.operator.trim();
  const timeOfTrip = input.timeOfTrip.trim();
  const totalTrip = input.totalTrip.trim();
  const now = new Date().toISOString();

  const routeId = await db.withTransaction(async (tx) => {
    const result = await tx.execute(
      `INSERT INTO routes (
        route_no, name, type, operator, fare_vnd,
        headway_min, headway_max, start_minutes, end_minutes,
        time_of_trip, total_trip, timetable_in, timetable_out, status, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      [
        routeNo,
        name,
        type,
        operator,
        input.fareVnd,
        input.headwayMin,
        input.headwayMax,
        input.startMinutes,
        input.endMinutes,
        timeOfTrip,
        totalTrip,
        input.timetableIn,
        input.timetableOut,
        input.status,
        now,
      ],
    );

    const createdId = Number(result.lastInsertRowid);
    await tx.batch([
      {
        sql: "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, ?, ?)",
        args: [`R${createdId}:0`, createdId, 0, ""],
      },
      {
        sql: "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, ?, ?)",
        args: [`R${createdId}:1`, createdId, 1, ""],
      },
    ]);
    return createdId;
  });

  return {
    id: routeId,
    routeNo,
    name,
    type,
    operator,
    fareVnd: input.fareVnd,
    headwayMin: input.headwayMin,
    headwayMax: input.headwayMax,
    startMinutes: input.startMinutes,
    endMinutes: input.endMinutes,
    timeOfTrip,
    totalTrip,
    timetableIn: input.timetableIn,
    timetableOut: input.timetableOut,
    status: input.status,
    updatedAt: now,
    directions: [
      { id: `R${routeId}:0`, direction: 0, name: "", stopCount: 0 },
      { id: `R${routeId}:1`, direction: 1, name: "", stopCount: 0 },
    ],
  };
}

export async function updateRoute(
  db: SqlDatabase,
  id: number,
  input: Partial<RouteWriteInput>,
): Promise<AdminRouteDto> {
  const { updatedRow, dirs } = await db.withTransaction(async (tx) => {
    const existing = await tx.queryOne<RouteRow>(
      "SELECT * FROM routes WHERE id = ?",
      [id],
    );
    if (!existing) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }

    const nextRow: RouteRow = {
      id,
      route_no: (input.routeNo ?? existing.route_no).trim(),
      name: (input.name ?? existing.name).trim(),
      type: (input.type ?? existing.type).trim(),
      operator: (input.operator ?? existing.operator).trim(),
      fare_vnd: input.fareVnd ?? existing.fare_vnd,
      headway_min: input.headwayMin ?? existing.headway_min,
      headway_max: input.headwayMax ?? existing.headway_max,
      start_minutes: input.startMinutes ?? existing.start_minutes,
      end_minutes: input.endMinutes ?? existing.end_minutes,
      time_of_trip: (input.timeOfTrip ?? existing.time_of_trip).trim(),
      total_trip: (input.totalTrip ?? existing.total_trip).trim(),
      timetable_in: input.timetableIn ?? existing.timetable_in,
      timetable_out: input.timetableOut ?? existing.timetable_out,
      status: input.status ?? existing.status,
      updated_at: new Date().toISOString(),
    };

    const result = await tx.execute(
      `UPDATE routes SET
        route_no = ?, name = ?, type = ?, operator = ?, fare_vnd = ?,
        headway_min = ?, headway_max = ?, start_minutes = ?, end_minutes = ?,
        time_of_trip = ?, total_trip = ?, timetable_in = ?, timetable_out = ?,
        status = ?, updated_at = ?
       WHERE id = ?`,
      [
        nextRow.route_no,
        nextRow.name,
        nextRow.type,
        nextRow.operator,
        nextRow.fare_vnd,
        nextRow.headway_min,
        nextRow.headway_max,
        nextRow.start_minutes,
        nextRow.end_minutes,
        nextRow.time_of_trip,
        nextRow.total_trip,
        nextRow.timetable_in,
        nextRow.timetable_out,
        nextRow.status,
        nextRow.updated_at,
        id,
      ],
    );
    if (result.changes === 0) {
      throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
    }

    const summaries = (await loadDirectionSummaries(tx, [id])).get(id) ?? [];
    return { updatedRow: nextRow, dirs: summaries };
  });

  return mapRouteRow(updatedRow, dirs);
}

export async function deleteRoute(db: SqlDatabase, id: number): Promise<void> {
  const results = await db.batch([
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
  const deletedChanges = results[2]?.changes ?? 0;
  if (deletedChanges === 0) {
    throw new NotFoundError(`Không tìm thấy tuyến #${id}`, "ROUTE_NOT_FOUND");
  }
}
