export type RouteStatus = "DRAFT" | "PUBLISHED" | "ARCHIVED";

export type SemVerBump = "patch" | "minor" | "major";

export interface LatLng {
  lat: number;
  lng: number;
}

export interface DatasetCountsDto {
  routes: number;
  directions: number;
  stops: number;
  stopVisits: number;
}

export interface DatasetFileMetaDto {
  sizeBytes: number;
  sha256: string;
}

export interface DatasetManifestDto {
  version: string;
  releasedAt: string;
  sizeBytes: number;
  files: {
    "stops.json": DatasetFileMetaDto;
    "directions.json": DatasetFileMetaDto;
    "routes.json": DatasetFileMetaDto;
  };
  counts: DatasetCountsDto;
}

export interface SnapshotStopDto {
  id: number;
  name: string;
  address: string;
  lat: number;
  lng: number;
  searchKey: string;
}

export interface SnapshotDirectionDto {
  id: string;
  routeId: number;
  direction: 0 | 1;
  name: string;
  stationOrders: number[];
  stopIds: number[];
  segments: Array<{ pathPoints: string }>;
}

export interface SnapshotRouteDto {
  id: number;
  routeNo: string;
  name: string;
  type: string;
  operator: string;
  fareVnd: number;
  headwayMinutes: [number, number];
  operatingHours: {
    startMinutes: number;
    endMinutes: number;
  };
  timeOfTrip: string;
  totalTrip: string;
  timetableIn: string;
  timetableOut: string;
  directionIds: [string, string];
}

export interface PublicReleaseDto {
  version: string;
  releasedAt: string;
  sizeBytes: number;
  sha256: string;
  url: string;
  notes: string;
  rollbackFromVersion: string | null;
  counts: DatasetCountsDto;
}

export interface AdminReleaseDto extends PublicReleaseDto {
  isActive: boolean;
}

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
  directions: AdminDirectionSummaryDto[];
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
  routeCount: number;
  routeRefs: StopRouteRefDto[];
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
  counts: DatasetCountsDto;
}

export interface RoutingSnapResponseDto {
  pathPoints: string;
  points: LatLng[];
  lengthMeters: number;
  snapped: boolean;
  warning: string | null;
}
