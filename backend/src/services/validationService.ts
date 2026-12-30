import type { DatabaseSync } from "node:sqlite";
import {
  haversineMeters,
  isInHcmcBounds,
  parsePathPoints,
  TRIP_TIME_REGEX,
} from "../domain/text.js";
import type { ValidationIssueDto, ValidationReportDto } from "../domain/types.js";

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
}

interface DirectionRow {
  id: string;
  route_id: number;
  direction: number;
  name: string;
}

interface VisitWithStopRow {
  direction_id: string;
  station_order: number;
  stop_id: number;
  path_points: string;
  stop_name: string;
  stop_lat: number;
  stop_lng: number;
}

export class ValidationService {
  constructor(private readonly db: DatabaseSync) {}

  validatePublishedDataset(): ValidationReportDto {
    const errors: ValidationIssueDto[] = [];
    const warnings: ValidationIssueDto[] = [];

    const routes = this.db
      .prepare(
        `SELECT id, route_no, name, type, operator, fare_vnd, headway_min, headway_max,
                start_minutes, end_minutes, time_of_trip
         FROM routes
         WHERE status = 'PUBLISHED'
         ORDER BY id ASC`,
      )
      .all() as unknown as RouteRow[];

    if (routes.length === 0) {
      errors.push({
        code: "NO_PUBLISHED_ROUTES",
        message: "Cần ít nhất 1 tuyến ở trạng thái PUBLISHED để phát hành bộ dữ liệu.",
      });
      return {
        valid: false,
        errors,
        warnings,
        counts: { routes: 0, directions: 0, stops: 0, stopVisits: 0 },
      };
    }

    const directions = this.db
      .prepare(
        `SELECT d.id, d.route_id, d.direction, d.name
         FROM directions d
         INNER JOIN routes r ON r.id = d.route_id
         WHERE r.status = 'PUBLISHED'
         ORDER BY d.route_id ASC, d.direction ASC`,
      )
      .all() as unknown as DirectionRow[];

    const visits = this.db
      .prepare(
        `SELECT v.direction_id, v.station_order, v.stop_id, v.path_points,
                s.name AS stop_name, s.lat AS stop_lat, s.lng AS stop_lng
         FROM stop_visits v
         INNER JOIN directions d ON d.id = v.direction_id
         INNER JOIN routes r ON r.id = d.route_id
         INNER JOIN stops s ON s.id = v.stop_id
         WHERE r.status = 'PUBLISHED'
         ORDER BY v.direction_id ASC, v.station_order ASC`,
      )
      .all() as unknown as VisitWithStopRow[];

    const directionsByRoute = new Map<number, DirectionRow[]>();
    for (const dir of directions) {
      const list = directionsByRoute.get(dir.route_id) ?? [];
      list.push(dir);
      directionsByRoute.set(dir.route_id, list);
    }

    const visitsByDirection = new Map<string, VisitWithStopRow[]>();
    for (const visit of visits) {
      const list = visitsByDirection.get(visit.direction_id) ?? [];
      list.push(visit);
      visitsByDirection.set(visit.direction_id, list);
    }

    const usedStopIds = new Set<number>();
    const validatedStopIds = new Set<number>();
    let totalStopVisits = 0;

    for (const route of routes) {
      const routeId = route.id;
      const routeNo = route.route_no;

      if (!route.route_no.trim()) {
        errors.push({
          code: "EMPTY_ROUTE_NO",
          message: `Tuyến #${routeId} bị trống mã tuyến (routeNo).`,
          routeId,
          routeNo,
        });
      }
      if (!route.name.trim()) {
        errors.push({
          code: "EMPTY_ROUTE_NAME",
          message: `Tuyến ${routeNo} (#${routeId}) bị trống tên tuyến.`,
          routeId,
          routeNo,
        });
      }
      if (!route.type.trim()) {
        errors.push({
          code: "EMPTY_ROUTE_TYPE",
          message: `Tuyến ${routeNo} (#${routeId}) bị trống loại tuyến.`,
          routeId,
          routeNo,
        });
      }
      if (!route.operator.trim()) {
        errors.push({
          code: "EMPTY_OPERATOR",
          message: `Tuyến ${routeNo} (#${routeId}) bị trống đơn vị vận hành.`,
          routeId,
          routeNo,
        });
      }
      if (!Number.isInteger(route.fare_vnd) || route.fare_vnd <= 0) {
        errors.push({
          code: "INVALID_FARE",
          message: `Tuyến ${routeNo} có giá vé không hợp lệ (${route.fare_vnd} VNĐ; cần số nguyên dương).`,
          routeId,
          routeNo,
        });
      }
      if (
        !Number.isInteger(route.headway_min) ||
        !Number.isInteger(route.headway_max) ||
        route.headway_min <= 0 ||
        route.headway_max < route.headway_min
      ) {
        errors.push({
          code: "INVALID_HEADWAY",
          message: `Tuyến ${routeNo} có giãn cách không hợp lệ (${route.headway_min}-${route.headway_max} phút).`,
          routeId,
          routeNo,
        });
      }
      if (
        !Number.isInteger(route.start_minutes) ||
        !Number.isInteger(route.end_minutes) ||
        route.start_minutes < 0 ||
        route.start_minutes >= route.end_minutes ||
        route.end_minutes > 1440
      ) {
        errors.push({
          code: "INVALID_OPERATING_HOURS",
          message: `Tuyến ${routeNo} có khung giờ hoạt động không hợp lệ (${route.start_minutes}..${route.end_minutes}).`,
          routeId,
          routeNo,
        });
      }
      if (!TRIP_TIME_REGEX.test(route.time_of_trip.trim())) {
        errors.push({
          code: "INVALID_TIME_OF_TRIP",
          message: `Tuyến ${routeNo} có thời lượng chuyến (timeOfTrip) không hợp lệ: "${route.time_of_trip}".`,
          routeId,
          routeNo,
        });
      }

      const routeDirs = directionsByRoute.get(routeId) ?? [];
      const dirCodes = new Set(routeDirs.map((d) => d.direction));
      if (routeDirs.length !== 2 || !dirCodes.has(0) || !dirCodes.has(1)) {
        errors.push({
          code: "MISSING_DIRECTIONS",
          message: `Tuyến ${routeNo} (#${routeId}) phải có đủ 2 chiều (0 và 1).`,
          routeId,
          routeNo,
        });
      }

      for (const dir of routeDirs) {
        const expectedId = `R${routeId}:${dir.direction}`;
        if (dir.id !== expectedId) {
          errors.push({
            code: "INVALID_DIRECTION_ID",
            message: `Chiều tuyến ${dir.id} phải có định danh ${expectedId}.`,
            routeId,
            routeNo,
            directionId: dir.id,
          });
        }

        const dirVisits = visitsByDirection.get(dir.id) ?? [];
        totalStopVisits += dirVisits.length;

        if (dirVisits.length < 2) {
          errors.push({
            code: "INSUFFICIENT_STOPS",
            message: `Chiều ${dir.id} (tuyến ${routeNo}) cần tối thiểu 2 lượt trạm (hiện có ${dirVisits.length}).`,
            routeId,
            routeNo,
            directionId: dir.id,
          });
        }

        for (let i = 0; i < dirVisits.length; i += 1) {
          const visit = dirVisits[i]!;
          usedStopIds.add(visit.stop_id);

          if (i > 0) {
            const prev = dirVisits[i - 1]!;
            if (visit.station_order !== prev.station_order + 1) {
              errors.push({
                code: "NON_CONTIGUOUS_STATION_ORDER",
                message: `Chiều ${dir.id} bị gián đoạn thứ tự trạm giữa ${prev.station_order} và ${visit.station_order}.`,
                routeId,
                routeNo,
                directionId: dir.id,
                stationOrder: visit.station_order,
              });
            }
          }

          if (!validatedStopIds.has(visit.stop_id)) {
            validatedStopIds.add(visit.stop_id);
            if (!visit.stop_name.trim()) {
              errors.push({
                code: "BLANK_STOP_NAME",
                message: `Trạm #${visit.stop_id} bị trống tên trạm.`,
                routeId,
                routeNo,
                directionId: dir.id,
                stopId: visit.stop_id,
                stationOrder: visit.station_order,
              });
            }
            if (!isInHcmcBounds(visit.stop_lat, visit.stop_lng)) {
              errors.push({
                code: "STOP_OUT_OF_BOUNDS",
                message: `Trạm #${visit.stop_id} (${visit.stop_lat}, ${visit.stop_lng}) nằm ngoài vùng phủ TP.HCM.`,
                routeId,
                routeNo,
                directionId: dir.id,
                stopId: visit.stop_id,
                stationOrder: visit.station_order,
              });
            }
          }

          const rawPath = visit.path_points.trim();
          if (i === 0) {
            if (rawPath !== "") {
              errors.push({
                code: "NON_EMPTY_FIRST_PATH",
                message: `Lượt trạm đầu tiên của chiều ${dir.id} phải có pathPoints rỗng.`,
                routeId,
                routeNo,
                directionId: dir.id,
                stopId: visit.stop_id,
                stationOrder: visit.station_order,
              });
            }
          } else {
            if (!rawPath) {
              errors.push({
                code: "MISSING_PATH_POINTS",
                message: `Thiếu pathPoints tại chiều ${dir.id}, thứ tự trạm ${visit.station_order}.`,
                routeId,
                routeNo,
                directionId: dir.id,
                stopId: visit.stop_id,
                stationOrder: visit.station_order,
              });
            } else {
              const parsed = parsePathPoints(rawPath);
              if (!parsed.valid) {
                errors.push({
                  code: "INVALID_PATH_POINTS",
                  message: `Đoạn hình dạng không hợp lệ tại ${dir.id} (thứ tự ${visit.station_order}): ${parsed.error}`,
                  routeId,
                  routeNo,
                  directionId: dir.id,
                  stopId: visit.stop_id,
                  stationOrder: visit.station_order,
                });
              } else if (parsed.points.length < 2) {
                errors.push({
                  code: "INSUFFICIENT_PATH_POINTS",
                  message: `Đoạn hình dạng tại ${dir.id} (thứ tự ${visit.station_order}) cần tối thiểu 2 điểm tọa độ.`,
                  routeId,
                  routeNo,
                  directionId: dir.id,
                  stopId: visit.stop_id,
                  stationOrder: visit.station_order,
                });
              } else {
                const outOfBounds = parsed.points.find(
                  (pt) => !isInHcmcBounds(pt.lat, pt.lng),
                );
                if (outOfBounds) {
                  errors.push({
                    code: "PATH_POINT_OUT_OF_BOUNDS",
                    message: `Đoạn hình dạng tại ${dir.id} (thứ tự ${visit.station_order}) chứa điểm ngoài vùng TP.HCM (${outOfBounds.lat}, ${outOfBounds.lng}).`,
                    routeId,
                    routeNo,
                    directionId: dir.id,
                    stopId: visit.stop_id,
                    stationOrder: visit.station_order,
                  });
                } else {
                  const prevVisit = dirVisits[i - 1]!;
                  const firstPoint = parsed.points[0]!;
                  const offset = haversineMeters(
                    prevVisit.stop_lat,
                    prevVisit.stop_lng,
                    firstPoint.lat,
                    firstPoint.lng,
                  );
                  if (offset > 150) {
                    warnings.push({
                      code: "PATH_START_OFFSET",
                      message: `${dir.id} lượt trạm ${visit.station_order}: đầu đoạn lệch ${Math.round(offset)} m so với trạm trước.`,
                      routeId,
                      routeNo,
                      directionId: dir.id,
                      stopId: visit.stop_id,
                      stationOrder: visit.station_order,
                    });
                  }
                }
              }
            }
          }
        }
      }
    }

    return {
      valid: errors.length === 0,
      errors,
      warnings,
      counts: {
        routes: routes.length,
        directions: directions.length,
        stops: usedStopIds.size,
        stopVisits: totalStopVisits,
      },
    };
  }
}
