import type { SqlDatabase } from "../db/database.js";
import type {
  AdminDirectionDetailDto,
  AdminRouteDto,
  AdminStopDto,
} from "../domain/types.js";
import {
  getDirectionDetail,
  replaceDirectionVisits,
  type VisitWriteItem,
} from "./transit/directionOps.js";
import {
  createRoute,
  deleteRoute,
  getRoute,
  listRoutes,
  updateRoute,
  type RouteFilterParams,
  type RouteWriteInput,
} from "./transit/routeOps.js";
import {
  createStop,
  deleteStop,
  getStop,
  listStops,
  updateStop,
  type StopWriteInput,
} from "./transit/stopOps.js";

export class TransitService {
  constructor(private readonly db: SqlDatabase) {}

  listRoutes(
    filter?: RouteFilterParams,
  ): Promise<{ items: AdminRouteDto[]; total: number }> {
    return listRoutes(this.db, filter);
  }

  getRoute(id: number): Promise<AdminRouteDto> {
    return getRoute(this.db, id);
  }

  createRoute(input: RouteWriteInput): Promise<AdminRouteDto> {
    return createRoute(this.db, input);
  }

  updateRoute(
    id: number,
    input: Partial<RouteWriteInput>,
  ): Promise<AdminRouteDto> {
    return updateRoute(this.db, id, input);
  }

  deleteRoute(id: number): Promise<void> {
    return deleteRoute(this.db, id);
  }

  listStops(params?: {
    q?: string;
    limit?: number;
    offset?: number;
  }): Promise<{ items: AdminStopDto[]; total: number }> {
    return listStops(this.db, params);
  }

  getStop(id: number): Promise<AdminStopDto> {
    return getStop(this.db, id);
  }

  createStop(input: StopWriteInput): Promise<AdminStopDto> {
    return createStop(this.db, input);
  }

  updateStop(
    id: number,
    input: Partial<StopWriteInput>,
  ): Promise<AdminStopDto> {
    return updateStop(this.db, id, input);
  }

  deleteStop(id: number): Promise<void> {
    return deleteStop(this.db, id);
  }

  getDirectionDetail(directionId: string): Promise<AdminDirectionDetailDto> {
    return getDirectionDetail(this.db, directionId);
  }

  replaceDirectionVisits(
    directionId: string,
    visits: readonly VisitWriteItem[],
  ): Promise<AdminDirectionDetailDto> {
    return replaceDirectionVisits(this.db, directionId, visits);
  }
}
