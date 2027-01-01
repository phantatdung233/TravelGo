import type { SqlExecutor } from "../db/database.js";
import { formatTerminalName } from "../domain/text.js";
import type {
  DatasetCountsDto,
  SnapshotDirectionDto,
  SnapshotRouteDto,
  SnapshotStopDto,
} from "../domain/types.js";

export interface PublishedRouteRow {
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

export interface PublishedDirectionRow {
  id: string;
  route_id: number;
  direction: 0 | 1;
  name: string;
}

export interface PublishedVisitRow {
  direction_id: string;
  station_order: number;
  stop_id: number;
  path_points: string;
}

export interface PublishedStopRow {
  id: number;
  name: string;
  address: string;
  lat: number;
  lng: number;
  search_key: string;
}

export interface PublishedDataset {
  routes: PublishedRouteRow[];
  directions: PublishedDirectionRow[];
  visits: PublishedVisitRow[];
  stops: PublishedStopRow[];
}

export async function loadPublishedDataset(
  executor: SqlExecutor,
): Promise<PublishedDataset> {
  const routes = await executor.queryAll<PublishedRouteRow>(
    `SELECT id, route_no, name, type, operator, fare_vnd, headway_min, headway_max,
            start_minutes, end_minutes, time_of_trip, total_trip, timetable_in, timetable_out
     FROM routes
     WHERE status = 'PUBLISHED'
     ORDER BY id ASC`,
  );

  if (routes.length === 0) {
    return { routes: [], directions: [], visits: [], stops: [] };
  }

  const directions = await executor.queryAll<PublishedDirectionRow>(
    `SELECT d.id, d.route_id, d.direction, d.name
     FROM directions d
     INNER JOIN routes r ON r.id = d.route_id
     WHERE r.status = 'PUBLISHED'
     ORDER BY d.route_id ASC, d.direction ASC`,
  );

  const visits = await executor.queryAll<PublishedVisitRow>(
    `SELECT v.direction_id, v.station_order, v.stop_id, v.path_points
     FROM stop_visits v
     INNER JOIN directions d ON d.id = v.direction_id
     INNER JOIN routes r ON r.id = d.route_id
     WHERE r.status = 'PUBLISHED'
     ORDER BY v.direction_id ASC, v.station_order ASC`,
  );

  const stops = await executor.queryAll<PublishedStopRow>(
    `SELECT DISTINCT s.id, s.name, s.address, s.lat, s.lng, s.search_key
     FROM stops s
     INNER JOIN stop_visits v ON v.stop_id = s.id
     INNER JOIN directions d ON d.id = v.direction_id
     INNER JOIN routes r ON r.id = d.route_id
     WHERE r.status = 'PUBLISHED'
     ORDER BY s.id ASC`,
  );

  return { routes, directions, visits, stops };
}

export function buildPublishedSnapshot(dataset: PublishedDataset): {
  stops: SnapshotStopDto[];
  directions: SnapshotDirectionDto[];
  routes: SnapshotRouteDto[];
  counts: DatasetCountsDto;
} {
  const stopMap = new Map<number, PublishedStopRow>();
  const stops: SnapshotStopDto[] = dataset.stops.map((row) => {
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

  const visitsByDirection = new Map<string, PublishedVisitRow[]>();
  for (const visit of dataset.visits) {
    const list = visitsByDirection.get(visit.direction_id) ?? [];
    list.push(visit);
    visitsByDirection.set(visit.direction_id, list);
  }

  const dirIdsByRoute = new Map<number, string[]>();
  let totalStopVisits = 0;

  const directions: SnapshotDirectionDto[] = dataset.directions.map((dir) => {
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
      firstStop && lastStop
        ? formatTerminalName(firstStop.name, lastStop.name)
        : dir.name;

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

  const routes: SnapshotRouteDto[] = dataset.routes.map((row) => {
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
