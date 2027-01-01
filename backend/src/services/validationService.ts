import type { SqlDatabase, SqlExecutor } from "../db/database.js";
import {
  haversineMeters,
  isInHcmcBounds,
  parsePathPoints,
  TRIP_TIME_REGEX,
} from "../domain/text.js";
import type { ValidationIssueDto, ValidationReportDto } from "../domain/types.js";
import {
  loadPublishedDataset,
  type PublishedDataset,
  type PublishedDirectionRow,
  type PublishedRouteRow,
  type PublishedStopRow,
  type PublishedVisitRow,
} from "./publishedDataset.js";

interface VisitIssueContext {
  routeId: number;
  routeNo: string;
  directionId: string;
  stopId: number;
  stationOrder: number;
}

interface ValidationAccumulator {
  usedStopIds: Set<number>;
  validatedStopIds: Set<number>;
  errors: ValidationIssueDto[];
  warnings: ValidationIssueDto[];
}

function validateRouteMetadata(
  route: PublishedRouteRow,
  errors: ValidationIssueDto[],
): void {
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
}

function validateStopBounds(
  stop: PublishedStopRow,
  context: VisitIssueContext,
  errors: ValidationIssueDto[],
): void {
  if (!stop.name.trim()) {
    errors.push({
      code: "BLANK_STOP_NAME",
      message: `Trạm #${stop.id} bị trống tên trạm.`,
      ...context,
    });
  }
  if (!isInHcmcBounds(stop.lat, stop.lng)) {
    errors.push({
      code: "STOP_OUT_OF_BOUNDS",
      message: `Trạm #${stop.id} (${stop.lat}, ${stop.lng}) nằm ngoài vùng phủ TP.HCM.`,
      ...context,
    });
  }
}

function validateVisitPath(
  visit: PublishedVisitRow,
  index: number,
  prevStop: PublishedStopRow | undefined,
  context: VisitIssueContext,
  errors: ValidationIssueDto[],
  warnings: ValidationIssueDto[],
): void {
  const rawPath = visit.path_points.trim();
  if (index === 0) {
    if (rawPath !== "") {
      errors.push({
        code: "NON_EMPTY_FIRST_PATH",
        message: `Lượt trạm đầu tiên của chiều ${context.directionId} phải có pathPoints rỗng.`,
        ...context,
      });
    }
    return;
  }

  if (!rawPath) {
    errors.push({
      code: "MISSING_PATH_POINTS",
      message: `Thiếu pathPoints tại chiều ${context.directionId}, thứ tự trạm ${context.stationOrder}.`,
      ...context,
    });
    return;
  }

  const parsed = parsePathPoints(rawPath);
  if (!parsed.valid) {
    errors.push({
      code: "INVALID_PATH_POINTS",
      message: `Đoạn hình dạng không hợp lệ tại ${context.directionId} (thứ tự ${context.stationOrder}): ${parsed.error}`,
      ...context,
    });
    return;
  }

  if (parsed.points.length < 2) {
    errors.push({
      code: "INSUFFICIENT_PATH_POINTS",
      message: `Đoạn hình dạng tại ${context.directionId} (thứ tự ${context.stationOrder}) cần tối thiểu 2 điểm tọa độ.`,
      ...context,
    });
    return;
  }

  const outOfBounds = parsed.points.find((pt) => !isInHcmcBounds(pt.lat, pt.lng));
  if (outOfBounds) {
    errors.push({
      code: "PATH_POINT_OUT_OF_BOUNDS",
      message: `Đoạn hình dạng tại ${context.directionId} (thứ tự ${context.stationOrder}) chứa điểm ngoài vùng TP.HCM (${outOfBounds.lat}, ${outOfBounds.lng}).`,
      ...context,
    });
    return;
  }

  if (!prevStop) {
    return;
  }

  const firstPoint = parsed.points[0]!;
  const offset = haversineMeters(
    prevStop.lat,
    prevStop.lng,
    firstPoint.lat,
    firstPoint.lng,
  );
  if (offset > 150) {
    warnings.push({
      code: "PATH_START_OFFSET",
      message: `${context.directionId} lượt trạm ${context.stationOrder}: đầu đoạn lệch ${Math.round(offset)} m so với trạm trước.`,
      ...context,
    });
  }
}

function validateDirectionIntegrity(
  route: PublishedRouteRow,
  dir: PublishedDirectionRow,
  dirVisits: readonly PublishedVisitRow[],
  stopById: ReadonlyMap<number, PublishedStopRow>,
  accumulator: ValidationAccumulator,
): void {
  const routeId = route.id;
  const routeNo = route.route_no;
  const expectedId = `R${routeId}:${dir.direction}`;
  if (dir.id !== expectedId) {
    accumulator.errors.push({
      code: "INVALID_DIRECTION_ID",
      message: `Chiều tuyến ${dir.id} phải có định danh ${expectedId}.`,
      routeId,
      routeNo,
      directionId: dir.id,
    });
  }

  if (dirVisits.length < 2) {
    accumulator.errors.push({
      code: "INSUFFICIENT_STOPS",
      message: `Chiều ${dir.id} (tuyến ${routeNo}) cần tối thiểu 2 lượt trạm (hiện có ${dirVisits.length}).`,
      routeId,
      routeNo,
      directionId: dir.id,
    });
  }

  for (let i = 0; i < dirVisits.length; i += 1) {
    const visit = dirVisits[i]!;

    if (i > 0) {
      const prev = dirVisits[i - 1]!;
      if (visit.station_order !== prev.station_order + 1) {
        accumulator.errors.push({
          code: "NON_CONTIGUOUS_STATION_ORDER",
          message: `Chiều ${dir.id} bị gián đoạn thứ tự trạm giữa ${prev.station_order} và ${visit.station_order}.`,
          routeId,
          routeNo,
          directionId: dir.id,
          stationOrder: visit.station_order,
        });
      }
    }

    const context: VisitIssueContext = {
      routeId,
      routeNo,
      directionId: dir.id,
      stopId: visit.stop_id,
      stationOrder: visit.station_order,
    };

    const stop = stopById.get(visit.stop_id);
    if (!stop) {
      accumulator.errors.push({
        code: "MISSING_STOP",
        message: `Chiều ${dir.id} (lượt trạm ${visit.station_order}) tham chiếu trạm không tồn tại (#${visit.stop_id}).`,
        ...context,
      });
      continue;
    }

    accumulator.usedStopIds.add(visit.stop_id);

    if (!accumulator.validatedStopIds.has(visit.stop_id)) {
      accumulator.validatedStopIds.add(visit.stop_id);
      validateStopBounds(stop, context, accumulator.errors);
    }

    const prevStop = i > 0 ? stopById.get(dirVisits[i - 1]!.stop_id) : undefined;
    validateVisitPath(
      visit,
      i,
      prevStop,
      context,
      accumulator.errors,
      accumulator.warnings,
    );
  }
}

export class ValidationService {
  constructor(private readonly db: SqlDatabase) {}

  validateDataset(dataset: PublishedDataset): ValidationReportDto {
    const errors: ValidationIssueDto[] = [];
    const warnings: ValidationIssueDto[] = [];

    if (dataset.routes.length === 0) {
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

    const directionsByRoute = new Map<number, PublishedDirectionRow[]>();
    for (const dir of dataset.directions) {
      const list = directionsByRoute.get(dir.route_id) ?? [];
      list.push(dir);
      directionsByRoute.set(dir.route_id, list);
    }

    const visitsByDirection = new Map<string, PublishedVisitRow[]>();
    for (const visit of dataset.visits) {
      const list = visitsByDirection.get(visit.direction_id) ?? [];
      list.push(visit);
      visitsByDirection.set(visit.direction_id, list);
    }

    const stopById = new Map<number, PublishedStopRow>();
    for (const stop of dataset.stops) {
      stopById.set(stop.id, stop);
    }

    const accumulator: ValidationAccumulator = {
      usedStopIds: new Set<number>(),
      validatedStopIds: new Set<number>(),
      errors,
      warnings,
    };
    let totalStopVisits = 0;

    for (const route of dataset.routes) {
      validateRouteMetadata(route, accumulator.errors);

      const routeDirs = directionsByRoute.get(route.id) ?? [];
      const dirCodes = new Set(routeDirs.map((d) => d.direction));
      if (routeDirs.length !== 2 || !dirCodes.has(0) || !dirCodes.has(1)) {
        accumulator.errors.push({
          code: "MISSING_DIRECTIONS",
          message: `Tuyến ${route.route_no} (#${route.id}) phải có đủ 2 chiều (0 và 1).`,
          routeId: route.id,
          routeNo: route.route_no,
        });
      }

      for (const dir of routeDirs) {
        const dirVisits = visitsByDirection.get(dir.id) ?? [];
        totalStopVisits += dirVisits.length;
        validateDirectionIntegrity(route, dir, dirVisits, stopById, accumulator);
      }
    }

    return {
      valid: accumulator.errors.length === 0,
      errors: accumulator.errors,
      warnings: accumulator.warnings,
      counts: {
        routes: dataset.routes.length,
        directions: dataset.directions.length,
        stops: accumulator.usedStopIds.size,
        stopVisits: totalStopVisits,
      },
    };
  }

  async validatePublishedDataset(
    executor?: SqlExecutor,
  ): Promise<ValidationReportDto> {
    const dataset = executor
      ? await loadPublishedDataset(executor)
      : await this.db.withTransaction((tx) => loadPublishedDataset(tx));
    return this.validateDataset(dataset);
  }
}
