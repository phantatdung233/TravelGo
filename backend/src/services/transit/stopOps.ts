import type {
  SqlDatabase,
  SqlExecutor,
  SqlParam,
  SqlStatement,
} from "../../db/database.js";
import { formatTerminalName, searchKey } from "../../domain/text.js";
import type { AdminStopDto, StopRouteRefDto } from "../../domain/types.js";
import { NotFoundError, StopInUseError } from "../../errors.js";
import { queryAllInChunks } from "./sqlChunks.js";

function escapeLikePattern(value: string): string {
  return value.replace(/[\\%_]/g, "\\$&");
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

interface AffectedDirectionEndpointRow {
  direction_id: string;
  current_name: string;
  first_name: string;
  last_name: string;
  is_single: number;
}

export interface StopWriteInput {
  name: string;
  address: string;
  lat: number;
  lng: number;
}

function mapStopRow(row: StopRow, refs: StopRouteRefDto[]): AdminStopDto {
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

async function loadStopRouteRefs(
  executor: SqlExecutor,
  stopIds: readonly number[],
): Promise<Map<number, StopRouteRefDto[]>> {
  const map = new Map<number, StopRouteRefDto[]>();
  const rows = await queryAllInChunks<StopRefRow, number>(
    executor,
    stopIds,
    (placeholders) =>
      `SELECT DISTINCT v.stop_id, r.id AS route_id, r.route_no, d.direction
       FROM stop_visits v
       INNER JOIN directions d ON d.id = v.direction_id
       INNER JOIN routes r ON r.id = d.route_id
       WHERE v.stop_id IN (${placeholders})
       ORDER BY r.id ASC, d.direction ASC`,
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

async function refreshAffectedDirectionTerminalNames(
  executor: SqlExecutor,
  stopId: number,
): Promise<void> {
  const rows = await executor.queryAll<AffectedDirectionEndpointRow>(
    `WITH affected AS (
       SELECT DISTINCT direction_id
       FROM stop_visits
       WHERE stop_id = ?
     ),
     bounds AS (
       SELECT v.direction_id,
              MIN(v.station_order) AS min_order,
              MAX(v.station_order) AS max_order
       FROM stop_visits v
       INNER JOIN affected a ON a.direction_id = v.direction_id
       GROUP BY v.direction_id
     )
     SELECT b.direction_id,
            d.name AS current_name,
            s_first.name AS first_name,
            s_last.name AS last_name,
            CASE WHEN b.min_order = b.max_order THEN 1 ELSE 0 END AS is_single
     FROM bounds b
     INNER JOIN directions d ON d.id = b.direction_id
     INNER JOIN stop_visits vf
       ON vf.direction_id = b.direction_id AND vf.station_order = b.min_order
     INNER JOIN stops s_first ON s_first.id = vf.stop_id
     INNER JOIN stop_visits vl
       ON vl.direction_id = b.direction_id AND vl.station_order = b.max_order
     INNER JOIN stops s_last ON s_last.id = vl.stop_id`,
    [stopId],
  );

  const updates: SqlStatement[] = [];
  for (const row of rows) {
    const updatedName =
      Number(row.is_single) === 1
        ? formatTerminalName(row.first_name)
        : formatTerminalName(row.first_name, row.last_name);
    if (updatedName !== row.current_name) {
      updates.push({
        sql: "UPDATE directions SET name = ? WHERE id = ?",
        args: [updatedName, row.direction_id],
      });
    }
  }

  if (updates.length > 0) {
    await executor.batch(updates);
  }
}

export async function listStops(
  db: SqlDatabase,
  params: {
    q?: string;
    limit?: number;
    offset?: number;
  } = {},
): Promise<{ items: AdminStopDto[]; total: number }> {
  const limit = Math.min(Math.max(params.limit ?? 200, 1), 5000);
  const offset = Math.max(params.offset ?? 0, 0);
  const normalizedQuery = params.q ? searchKey(params.q) : "";

  let whereSql = "";
  const whereArgs: SqlParam[] = [];
  let orderBySql = "id ASC";
  const orderArgs: SqlParam[] = [];

  if (normalizedQuery) {
    const likePattern = `%${escapeLikePattern(normalizedQuery)}%`;
    const numericId = /^\d+$/.test(normalizedQuery)
      ? Number(normalizedQuery)
      : Number.NaN;
    if (Number.isSafeInteger(numericId)) {
      whereSql = "WHERE search_key LIKE ? ESCAPE '\\' OR id = ?";
      whereArgs.push(likePattern, numericId);
      orderBySql = "CASE WHEN id = ? THEN 0 ELSE 1 END, id ASC";
      orderArgs.push(numericId);
    } else {
      whereSql = "WHERE search_key LIKE ? ESCAPE '\\'";
      whereArgs.push(likePattern);
    }
  }

  const [countRow, rows] = await Promise.all([
    db.queryOne<{ cnt: number }>(
      `SELECT COUNT(*) AS cnt FROM stops ${whereSql}`,
      whereArgs,
    ),
    db.queryAll<StopRow>(
      `SELECT * FROM stops ${whereSql} ORDER BY ${orderBySql} LIMIT ? OFFSET ?`,
      [...whereArgs, ...orderArgs, limit, offset],
    ),
  ]);

  const total = Number(countRow?.cnt ?? 0);
  const refsByStop = await loadStopRouteRefs(
    db,
    rows.map((s) => s.id),
  );
  const items = rows.map((row) =>
    mapStopRow(row, refsByStop.get(row.id) ?? []),
  );

  return { items, total };
}

export async function getStop(
  db: SqlDatabase,
  id: number,
): Promise<AdminStopDto> {
  const row = await db.queryOne<StopRow>(
    "SELECT * FROM stops WHERE id = ?",
    [id],
  );
  if (!row) {
    throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
  }
  const refs = (await loadStopRouteRefs(db, [id])).get(id) ?? [];
  return mapStopRow(row, refs);
}

export async function createStop(
  db: SqlDatabase,
  input: StopWriteInput,
): Promise<AdminStopDto> {
  const name = input.name.trim();
  const address = input.address.trim();
  const computedSearchKey = searchKey(`${name} ${address}`);
  const now = new Date().toISOString();

  const result = await db.execute(
    `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
     VALUES (?, ?, ?, ?, ?, ?)`,
    [name, address, input.lat, input.lng, computedSearchKey, now],
  );

  return mapStopRow(
    {
      id: Number(result.lastInsertRowid),
      name,
      address,
      lat: input.lat,
      lng: input.lng,
      search_key: computedSearchKey,
      updated_at: now,
    },
    [],
  );
}

export async function updateStop(
  db: SqlDatabase,
  id: number,
  input: Partial<StopWriteInput>,
): Promise<AdminStopDto> {
  const { updatedRow, refs } = await db.withTransaction(async (tx) => {
    const existing = await tx.queryOne<StopRow>(
      "SELECT * FROM stops WHERE id = ?",
      [id],
    );
    if (!existing) {
      throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
    }

    const name = (input.name ?? existing.name).trim();
    const address = (input.address ?? existing.address).trim();
    const lat = input.lat ?? existing.lat;
    const lng = input.lng ?? existing.lng;
    const computedSearchKey = searchKey(`${name} ${address}`);
    const now = new Date().toISOString();
    const nameChanged = name !== existing.name;

    const result = await tx.execute(
      `UPDATE stops SET name = ?, address = ?, lat = ?, lng = ?, search_key = ?, updated_at = ?
       WHERE id = ?`,
      [name, address, lat, lng, computedSearchKey, now, id],
    );
    if (result.changes === 0) {
      throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
    }

    if (nameChanged) {
      await refreshAffectedDirectionTerminalNames(tx, id);
    }

    const routeRefs = (await loadStopRouteRefs(tx, [id])).get(id) ?? [];
    return {
      updatedRow: {
        id,
        name,
        address,
        lat,
        lng,
        search_key: computedSearchKey,
        updated_at: now,
      },
      refs: routeRefs,
    };
  });

  return mapStopRow(updatedRow, refs);
}

export async function deleteStop(db: SqlDatabase, id: number): Promise<void> {
  await db.withTransaction(async (tx) => {
    const existing = await tx.queryOne<{ id: number }>(
      "SELECT id FROM stops WHERE id = ?",
      [id],
    );
    if (!existing) {
      throw new NotFoundError(`Không tìm thấy trạm #${id}`, "STOP_NOT_FOUND");
    }

    const refs = (await loadStopRouteRefs(tx, [id])).get(id) ?? [];
    if (refs.length > 0) {
      throw new StopInUseError(id, refs);
    }

    await tx.execute("DELETE FROM stops WHERE id = ?", [id]);
  });
}
