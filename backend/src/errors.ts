import type { StopRouteRefDto, ValidationReportDto } from "./domain/types.js";

export class AppError extends Error {
  readonly statusCode: number;
  readonly code: string;
  readonly payload?: Record<string, unknown>;

  constructor(
    statusCode: number,
    code: string,
    message: string,
    payload?: Record<string, unknown>,
  ) {
    super(message);
    this.name = new.target.name;
    this.statusCode = statusCode;
    this.code = code;
    this.payload = payload;
  }
}

export class BadRequestError extends AppError {
  constructor(message: string, code = "BAD_REQUEST") {
    super(400, code, message);
  }
}

export class UnauthorizedError extends AppError {
  constructor(message = "Yêu cầu đăng nhập quản trị viên", code = "UNAUTHORIZED") {
    super(401, code, message);
  }
}

export class TooManyRequestsError extends AppError {
  readonly retryAfterSeconds: number;

  constructor(
    retryAfterSeconds: number,
    message = "Quá nhiều lần đăng nhập thất bại. Vui lòng thử lại sau.",
    code = "TOO_MANY_REQUESTS",
  ) {
    super(429, code, message);
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

export class NotFoundError extends AppError {
  constructor(message: string, code = "NOT_FOUND") {
    super(404, code, message);
  }
}

export class StopInUseError extends AppError {
  readonly referencingRoutes: StopRouteRefDto[];

  constructor(stopId: number, referencingRoutes: StopRouteRefDto[]) {
    const routeList = [...new Set(referencingRoutes.map((ref) => ref.routeNo))].join(", ");
    super(
      409,
      "STOP_IN_USE",
      `Không thể xóa trạm #${stopId} vì đang được sử dụng bởi các tuyến: ${routeList}`,
      { referencingRoutes },
    );
    this.referencingRoutes = referencingRoutes;
  }
}

export class ValidationError extends AppError {
  readonly report: ValidationReportDto;

  constructor(report: ValidationReportDto, message = "Dữ liệu tuyến xuất bản chưa hợp lệ") {
    super(422, "VALIDATION_FAILED", message, { report });
    this.report = report;
  }
}
