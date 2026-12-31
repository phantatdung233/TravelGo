import type {
  AdminDirectionDetailDto,
  AdminReleaseDto,
  AdminRouteDto,
  AdminStopDto,
  AuthResponseDto,
  DeleteResponseDto,
  HealthResponseDto,
  PublishReleaseInputDto,
  ReleaseListResponseDto,
  RollbackReleaseInputDto,
  RouteInputDto,
  RouteListQuery,
  RouteListResponseDto,
  SnapRouteRequestDto,
  SnapRouteResponseDto,
  StopInputDto,
  StopListQuery,
  StopListResponseDto,
  StopRouteRefDto,
  UpdateDirectionVisitsInputDto,
  ValidationReportDto,
} from './types';

export interface ApiErrorOptions {
  status: number;
  code: string;
  message: string;
  referencingRoutes?: StopRouteRefDto[];
  report?: ValidationReportDto;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly referencingRoutes?: StopRouteRefDto[];
  readonly report?: ValidationReportDto;

  constructor(options: ApiErrorOptions) {
    super(options.message);
    this.name = 'ApiError';
    this.status = options.status;
    this.code = options.code;
    this.referencingRoutes = options.referencingRoutes;
    this.report = options.report;
  }
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError;
}

export interface AdminApiClient {
  setUnauthorizedHandler(handler: (() => void) | null): void;
  getHealth(): Promise<HealthResponseDto>;
  login(password: string): Promise<AuthResponseDto>;
  logout(): Promise<AuthResponseDto>;
  checkAuth(): Promise<AuthResponseDto>;
  listRoutes(query?: RouteListQuery): Promise<RouteListResponseDto>;
  getRoute(id: number): Promise<AdminRouteDto>;
  createRoute(input: RouteInputDto): Promise<AdminRouteDto>;
  updateRoute(id: number, input: Partial<RouteInputDto>): Promise<AdminRouteDto>;
  deleteRoute(id: number): Promise<DeleteResponseDto>;
  listStops(query?: StopListQuery): Promise<StopListResponseDto>;
  getStop(id: number): Promise<AdminStopDto>;
  createStop(input: StopInputDto): Promise<AdminStopDto>;
  updateStop(id: number, input: StopInputDto): Promise<AdminStopDto>;
  deleteStop(id: number): Promise<DeleteResponseDto>;
  getDirection(id: string): Promise<AdminDirectionDetailDto>;
  updateDirectionVisits(
    id: string,
    input: UpdateDirectionVisitsInputDto,
  ): Promise<AdminDirectionDetailDto>;
  snapRoute(input: SnapRouteRequestDto): Promise<SnapRouteResponseDto>;
  validateRelease(): Promise<ValidationReportDto>;
  publishRelease(input: PublishReleaseInputDto): Promise<AdminReleaseDto>;
  listReleases(): Promise<ReleaseListResponseDto>;
  rollbackRelease(
    version: string,
    input?: RollbackReleaseInputDto,
  ): Promise<AdminReleaseDto>;
}

interface RawErrorPayload {
  error?: string;
  message?: string;
  referencingRoutes?: StopRouteRefDto[];
  report?: ValidationReportDto;
}

function encodeDirectionId(id: string): string {
  return encodeURIComponent(id).replace(/%3A/gi, ':');
}

export class HttpAdminApiClient implements AdminApiClient {
  private readonly baseUrl: string;
  private onUnauthorized: (() => void) | null = null;

  constructor(baseUrl = '') {
    this.baseUrl = baseUrl.replace(/\/+$/, '');
  }

  setUnauthorizedHandler(handler: (() => void) | null): void {
    this.onUnauthorized = handler;
  }

  private async request<T>(
    path: string,
    init?: RequestInit & { skipUnauthorizedCallback?: boolean },
  ): Promise<T> {
    const { skipUnauthorizedCallback, headers, body, ...rest } = init ?? {};
    const requestHeaders = new Headers(headers);
    if (body !== undefined && !requestHeaders.has('Content-Type')) {
      requestHeaders.set('Content-Type', 'application/json');
    }

    let response: Response;
    try {
      response = await fetch(`${this.baseUrl}${path}`, {
        ...rest,
        body,
        headers: requestHeaders,
        credentials: 'include',
      });
    } catch {
      throw new ApiError({
        status: 0,
        code: 'NETWORK_ERROR',
        message: 'Không thể kết nối tới máy chủ TravelGo CMS. Vui lòng kiểm tra backend.',
      });
    }

    const contentType = response.headers.get('content-type') ?? '';
    let payload: unknown = null;
    if (contentType.includes('application/json')) {
      try {
        payload = await response.json();
      } catch {
        payload = null;
      }
    } else {
      const text = await response.text();
      if (text) {
        try {
          payload = JSON.parse(text);
        } catch {
          payload = { message: text };
        }
      }
    }

    if (!response.ok) {
      const raw = (payload ?? {}) as RawErrorPayload;
      const code = raw.error ?? (response.status === 401 ? 'UNAUTHORIZED' : 'HTTP_ERROR');
      const fallbackMessage =
        response.status === 401
          ? 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.'
          : response.status === 409 && code === 'STOP_IN_USE'
            ? 'Không thể xoá trạm vì đang được sử dụng bởi một hoặc nhiều tuyến.'
            : response.status === 422 && code === 'VALIDATION_FAILED'
              ? 'Dữ liệu chưa đạt kiểm định nên không thể phát hành.'
              : `Yêu cầu thất bại (HTTP ${response.status}).`;

      if (response.status === 401 && !skipUnauthorizedCallback) {
        this.onUnauthorized?.();
      }

      throw new ApiError({
        status: response.status,
        code,
        message: raw.message ?? fallbackMessage,
        referencingRoutes: raw.referencingRoutes,
        report: raw.report,
      });
    }

    return payload as T;
  }

  getHealth(): Promise<HealthResponseDto> {
    return this.request<HealthResponseDto>('/health', {
      method: 'GET',
      skipUnauthorizedCallback: true,
    });
  }

  login(password: string): Promise<AuthResponseDto> {
    return this.request<AuthResponseDto>('/api/admin/auth/login', {
      method: 'POST',
      body: JSON.stringify({ password }),
      skipUnauthorizedCallback: true,
    });
  }

  logout(): Promise<AuthResponseDto> {
    return this.request<AuthResponseDto>('/api/admin/auth/logout', {
      method: 'POST',
      skipUnauthorizedCallback: true,
    });
  }

  checkAuth(): Promise<AuthResponseDto> {
    return this.request<AuthResponseDto>('/api/admin/auth/me', {
      method: 'GET',
      skipUnauthorizedCallback: true,
    });
  }

  listRoutes(query?: RouteListQuery): Promise<RouteListResponseDto> {
    const params = new URLSearchParams();
    if (query?.q) params.set('q', query.q);
    if (query?.status) params.set('status', query.status);
    if (query?.category) params.set('category', query.category);
    const qs = params.toString();
    return this.request<RouteListResponseDto>(`/api/admin/routes${qs ? `?${qs}` : ''}`, {
      method: 'GET',
    });
  }

  getRoute(id: number): Promise<AdminRouteDto> {
    return this.request<AdminRouteDto>(`/api/admin/routes/${id}`, {
      method: 'GET',
    });
  }

  createRoute(input: RouteInputDto): Promise<AdminRouteDto> {
    return this.request<AdminRouteDto>('/api/admin/routes', {
      method: 'POST',
      body: JSON.stringify(input),
    });
  }

  updateRoute(id: number, input: Partial<RouteInputDto>): Promise<AdminRouteDto> {
    return this.request<AdminRouteDto>(`/api/admin/routes/${id}`, {
      method: 'PUT',
      body: JSON.stringify(input),
    });
  }

  deleteRoute(id: number): Promise<DeleteResponseDto> {
    return this.request<DeleteResponseDto>(`/api/admin/routes/${id}`, {
      method: 'DELETE',
    });
  }

  listStops(query?: StopListQuery): Promise<StopListResponseDto> {
    const params = new URLSearchParams();
    if (query?.q) params.set('q', query.q);
    if (query?.limit !== undefined) params.set('limit', String(query.limit));
    if (query?.offset !== undefined) params.set('offset', String(query.offset));
    const qs = params.toString();
    return this.request<StopListResponseDto>(`/api/admin/stops${qs ? `?${qs}` : ''}`, {
      method: 'GET',
    });
  }

  getStop(id: number): Promise<AdminStopDto> {
    return this.request<AdminStopDto>(`/api/admin/stops/${id}`, {
      method: 'GET',
    });
  }

  createStop(input: StopInputDto): Promise<AdminStopDto> {
    return this.request<AdminStopDto>('/api/admin/stops', {
      method: 'POST',
      body: JSON.stringify(input),
    });
  }

  updateStop(id: number, input: StopInputDto): Promise<AdminStopDto> {
    return this.request<AdminStopDto>(`/api/admin/stops/${id}`, {
      method: 'PUT',
      body: JSON.stringify(input),
    });
  }

  deleteStop(id: number): Promise<DeleteResponseDto> {
    return this.request<DeleteResponseDto>(`/api/admin/stops/${id}`, {
      method: 'DELETE',
    });
  }

  getDirection(id: string): Promise<AdminDirectionDetailDto> {
    return this.request<AdminDirectionDetailDto>(
      `/api/admin/directions/${encodeDirectionId(id)}`,
      {
        method: 'GET',
      },
    );
  }

  updateDirectionVisits(
    id: string,
    input: UpdateDirectionVisitsInputDto,
  ): Promise<AdminDirectionDetailDto> {
    return this.request<AdminDirectionDetailDto>(
      `/api/admin/directions/${encodeDirectionId(id)}/visits`,
      {
        method: 'PUT',
        body: JSON.stringify(input),
      },
    );
  }

  snapRoute(input: SnapRouteRequestDto): Promise<SnapRouteResponseDto> {
    return this.request<SnapRouteResponseDto>('/api/admin/routing/snap', {
      method: 'POST',
      body: JSON.stringify(input),
    });
  }

  validateRelease(): Promise<ValidationReportDto> {
    return this.request<ValidationReportDto>('/api/admin/releases/validate', {
      method: 'POST',
    });
  }

  publishRelease(input: PublishReleaseInputDto): Promise<AdminReleaseDto> {
    return this.request<AdminReleaseDto>('/api/admin/releases/publish', {
      method: 'POST',
      body: JSON.stringify(input),
    });
  }

  listReleases(): Promise<ReleaseListResponseDto> {
    return this.request<ReleaseListResponseDto>('/api/admin/releases', {
      method: 'GET',
    });
  }

  rollbackRelease(
    version: string,
    input?: RollbackReleaseInputDto,
  ): Promise<AdminReleaseDto> {
    return this.request<AdminReleaseDto>(
      `/api/admin/releases/${encodeURIComponent(version)}/rollback`,
      {
        method: 'POST',
        body: JSON.stringify(input ?? {}),
      },
    );
  }
}

export const defaultApiClient = new HttpAdminApiClient();
