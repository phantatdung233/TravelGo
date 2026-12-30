import type { FastifyInstance, preHandlerHookHandler } from "fastify";
import { z } from "zod";
import type { RouteStatus } from "../domain/types.js";
import { BadRequestError } from "../errors.js";
import type { TransitService } from "../services/transitService.js";

const routeStatusSchema = z.enum(["DRAFT", "PUBLISHED", "ARCHIVED"]);

const createRouteSchema = z.object({
  routeNo: z.string().trim().min(1, "Mã tuyến không được để trống"),
  name: z.string().trim().min(1, "Tên tuyến không được để trống"),
  type: z.string().default("Phổ thông - Có trợ giá"),
  operator: z.string().default(""),
  fareVnd: z.number().int().min(0).default(6000),
  headwayMin: z.number().int().min(0).default(10),
  headwayMax: z.number().int().min(0).default(15),
  startMinutes: z.number().int().min(0).max(1440).default(300),
  endMinutes: z.number().int().min(0).max(1440).default(1200),
  timeOfTrip: z.string().default("45"),
  totalTrip: z.string().default(""),
  timetableIn: z.string().default(""),
  timetableOut: z.string().default(""),
  status: routeStatusSchema.default("DRAFT"),
});

const updateRouteSchema = createRouteSchema.partial();

const listRoutesQuerySchema = z.object({
  q: z.string().optional(),
  status: z.string().optional(),
  category: z.string().optional(),
});

function parsePositiveInt(raw: string, label: string): number {
  if (!/^\d+$/.test(raw)) {
    throw new BadRequestError(`${label} không hợp lệ: "${raw}"`, "INVALID_ID");
  }
  const value = Number.parseInt(raw, 10);
  if (!Number.isSafeInteger(value) || value <= 0) {
    throw new BadRequestError(`${label} không hợp lệ: "${raw}"`, "INVALID_ID");
  }
  return value;
}

export interface AdminRoutesRoutesDeps {
  transitService: TransitService;
  requireAdminAuth: preHandlerHookHandler;
}

export async function registerAdminRoutesRoutes(
  app: FastifyInstance,
  deps: AdminRoutesRoutesDeps,
): Promise<void> {
  app.get(
    "/api/admin/routes",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const query = listRoutesQuerySchema.parse(request.query ?? {});
      const rawStatus = (query.status ?? "").trim().toUpperCase();
      let status: RouteStatus | "" = "";
      if (rawStatus && rawStatus !== "ALL") {
        status = routeStatusSchema.parse(rawStatus);
      }

      const rawCategory = (query.category ?? "").trim().toLowerCase();
      let category: "" | "subsidized" | "vinbus" | "non_subsidized" = "";
      if (
        rawCategory === "subsidized" ||
        rawCategory === "vinbus" ||
        rawCategory === "non_subsidized"
      ) {
        category = rawCategory;
      } else if (rawCategory && rawCategory !== "all") {
        throw new BadRequestError(`Danh mục lọc không hợp lệ: "${query.category}"`);
      }

      return deps.transitService.listRoutes({
        q: query.q,
        status,
        category,
      });
    },
  );

  app.get<{ Params: { id: string } }>(
    "/api/admin/routes/:id",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const id = parsePositiveInt(request.params.id, "ID tuyến");
      return deps.transitService.getRoute(id);
    },
  );

  app.post(
    "/api/admin/routes",
    { preHandler: deps.requireAdminAuth },
    async (request, reply) => {
      const body = createRouteSchema.parse(request.body ?? {});
      const created = deps.transitService.createRoute(body);
      return reply.status(201).send(created);
    },
  );

  app.put<{ Params: { id: string } }>(
    "/api/admin/routes/:id",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const id = parsePositiveInt(request.params.id, "ID tuyến");
      const patch = updateRouteSchema.parse(request.body ?? {});
      const existing = deps.transitService.getRoute(id);
      return deps.transitService.updateRoute(id, {
        routeNo: patch.routeNo ?? existing.routeNo,
        name: patch.name ?? existing.name,
        type: patch.type ?? existing.type,
        operator: patch.operator ?? existing.operator,
        fareVnd: patch.fareVnd ?? existing.fareVnd,
        headwayMin: patch.headwayMin ?? existing.headwayMin,
        headwayMax: patch.headwayMax ?? existing.headwayMax,
        startMinutes: patch.startMinutes ?? existing.startMinutes,
        endMinutes: patch.endMinutes ?? existing.endMinutes,
        timeOfTrip: patch.timeOfTrip ?? existing.timeOfTrip,
        totalTrip: patch.totalTrip ?? existing.totalTrip,
        timetableIn: patch.timetableIn ?? existing.timetableIn,
        timetableOut: patch.timetableOut ?? existing.timetableOut,
        status: patch.status ?? existing.status,
      });
    },
  );

  app.delete<{ Params: { id: string } }>(
    "/api/admin/routes/:id",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const id = parsePositiveInt(request.params.id, "ID tuyến");
      deps.transitService.deleteRoute(id);
      return { deleted: true };
    },
  );
}
