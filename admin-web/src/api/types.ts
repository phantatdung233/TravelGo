export type RouteStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';

export type RouteCategoryFilter = '' | 'subsidized' | 'vinbus';

export interface AdminDirectionSummaryDto {
  id: string;
  direction: 0 | 1;
  name: string;
  stopCount: number;
}

export interface AdminRouteDto {
  id: number;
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
  updatedAt: string;
  directions?: AdminDirectionSummaryDto[];
}

export interface RouteInputDto {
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

export interface RouteListQuery {
  q?: string;
  status?: RouteStatus | '';
  category?: RouteCategoryFilter;
}

export interface RouteListResponseDto {
  items: AdminRouteDto[];
  total: number;
}

export interface StopRouteRefDto {
  routeId: number;
  routeNo: string;
  direction: 0 | 1;
}

export interface AdminStopDto {
  id: number;
  name: string;
  address: string;
  lat: number;
  lng: number;
  searchKey: string;
  updatedAt: string;
  routeRefs?: StopRouteRefDto[];
  routeCount?: number;
}

export interface StopInputDto {
  name: string;
  address: string;
  lat: number;
  lng: number;
}

export interface StopListQuery {
  q?: string;
  limit?: number;
  offset?: number;
}

export interface StopListResponseDto {
  items: AdminStopDto[];
  total: number;
}

export interface AdminVisitDto {
  stationOrder: number;
  stopId: number;
  stopName: string;
  stopAddress: string;
  lat: number;
  lng: number;
  pathPoints: string;
  lengthMeters: number;
}

export interface AdminDirectionDetailDto {
  id: string;
  routeId: number;
  direction: 0 | 1;
  name: string;
  visits: AdminVisitDto[];
}

export interface DirectionVisitInputDto {
  stopId: number;
  pathPoints: string;
}

export interface UpdateDirectionVisitsInputDto {
  visits: DirectionVisitInputDto[];
}

export interface LatLng {
  lat: number;
  lng: number;
}

export interface SnapRouteRequestDto {
  points: LatLng[];
}

export interface SnapRouteResponseDto {
  pathPoints: string;
  points: LatLng[];
  lengthMeters: number;
  snapped: boolean;
  warning: string | null;
}

export interface ReleaseCountsDto {
  routes: number;
  directions: number;
  stops: number;
  stopVisits: number;
}

export interface ValidationIssueDto {
  code: string;
  message: string;
  routeId?: number;
  routeNo?: string;
  directionId?: string;
  stopId?: number;
  stationOrder?: number;
}

export interface ValidationReportDto {
  valid: boolean;
  errors: ValidationIssueDto[];
  warnings: ValidationIssueDto[];
  counts: ReleaseCountsDto;
}

export type SemVerBump = 'patch' | 'minor' | 'major';

export interface PublishReleaseInputDto {
  bump: SemVerBump;
  notes?: string;
}

export interface RollbackReleaseInputDto {
  notes?: string;
}

export interface AdminReleaseDto {
  version: string;
  releasedAt: string;
  sizeBytes: number;
  sha256: string;
  url: string;
  notes: string | null;
  rollbackFromVersion: string | null;
  counts: ReleaseCountsDto;
  isActive: boolean;
}

export interface ReleaseListResponseDto {
  items: AdminReleaseDto[];
}

export interface HealthResponseDto {
  status: string;
  activeVersion: string | null;
}

export interface AuthResponseDto {
  authenticated: boolean;
}

export interface DeleteResponseDto {
  deleted: boolean;
}
