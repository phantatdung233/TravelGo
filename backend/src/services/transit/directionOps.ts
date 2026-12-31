import type { SqlDatabase, SqlStatement } from "../../db/database.js";
import {
  computePathPointsLengthMeters,
  formatTerminalName,
} from "../../domain/text.js";
import type { AdminDirectionDetailDto, AdminVisitDto } from "../../domain/types.js";
import { BadRequestError, NotFoundError } from "../../errors.js";
import { queryAllInChunks } from "./sqlChunks.js";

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

export interface VisitWriteItem {
  stopId: number;
  pathPoints: string;
}

export async function getDirectionDetail(
  db: SqlDatabase,
  directionId: string,
): Promise<AdminDirectionDetailDto> {
  const dir = await db.queryOne<DirectionRow>(
    "SELECT id, route_id, direction, name FROM directions WHERE id = ?",
    [directionId],
  );
  if (!dir) {
    throw new NotFoundError(
      `Không tìm thấy chiều tuyến ${directionId}`,
      "DIRECTION_NOT_FOUND",
    );
  }

  const visitRows = await db.queryAll<VisitJoinRow>(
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

export async function replaceDirectionVisits(
  db: SqlDatabase,
  directionId: string,
  visits: readonly VisitWriteItem[],
): Promise<AdminDirectionDetailDto> {
  const dir = await db.queryOne<DirectionRow>(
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
    const foundStops = await queryAllInChunks<{ id: number; name: string }, number>(
      db,
      uniqueStopIds,
      (placeholders) => `SELECT id, name FROM stops WHERE id IN (${placeholders})`,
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
  await db.withTransaction(async (tx) => {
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
      const lengthMeters =
        i === 0 ? 0 : computePathPointsLengthMeters(normalizedPath);
      statements.push({
        sql: `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
              VALUES (?, ?, ?, ?, ?)`,
        args: [directionId, stationOrder, item.stopId, normalizedPath, lengthMeters],
      });
    }

    const updatedName =
      visits.length >= 2
        ? formatTerminalName(
            stopNameById.get(visits[0]!.stopId) ?? "",
            stopNameById.get(visits[visits.length - 1]!.stopId) ?? "",
          )
        : visits.length === 1
          ? formatTerminalName(stopNameById.get(visits[0]!.stopId) ?? "")
          : formatTerminalName();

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

  return getDirectionDetail(db, directionId);
}
