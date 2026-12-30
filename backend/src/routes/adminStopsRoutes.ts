import type { FastifyInstance, preHandlerHookHandler } from "fastify";
import { z } from "zod";
import { BadRequestError } from "../errors.js";
import type { TransitService } from "../services/transitService.js";

const stopWriteSchema = z.object({
  name: z.string().trim().min(1, "Tên trạm không được để trống"),
  address: z.string().default(""),
  lat: z.number().finite().min(-90).max(90),
  lng: z.number().finite().min(-180).max(180),
});

const stopUpdateSchema = stopWriteSchema.partial();

const listStopsQuerySchema = z.object({
  q: z.string().optional(),
  limit: z.coerce.number().int().min(1).max(5000).optional(),
  offset: z.coerce.number().int().min(0).optional(),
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

export interface AdminStopsRoutesDeps {
  transitService: TransitService;
  requireAdminAuth: preHandlerHookHandler;
}

export async function registerAdminStopsRoutes(
  app: FastifyInstance,
  deps: AdminStopsRoutesDeps,
): Promise<void> {
  app.get(
    "/api/admin/stops",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const query = listStopsQuerySchema.parse(request.query ?? {});
      return deps.transitService.listStops(query);
    },
  );

  app.get<{ Params: { id: string } }>(
    "/api/admin/stops/:id",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const id = parsePositiveInt(request.params.id, "ID trạm");
      return deps.transitService.getStop(id);
    },
  );

  app.post(
    "/api/admin/stops",
    { preHandler: deps.requireAdminAuth },
    async (request, reply) => {
      const body = stopWriteSchema.parse(request.body ?? {});
      const created = deps.transitService.createStop(body);
      return reply.status(201).send(created);
    },
  );

  app.put<{ Params: { id: string } }>(
    "/api/admin/stops/:id",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const id = parsePositiveInt(request.params.id, "ID trạm");
      const patch = stopUpdateSchema.parse(request.body ?? {});
      const existing = deps.transitService.getStop(id);
      return deps.transitService.updateStop(id, {
        name: patch.name ?? existing.name,
        address: patch.address ?? existing.address,
        lat: patch.lat ?? existing.lat,
        lng: patch.lng ?? existing.lng,
      });
    },
  );

  app.delete<{ Params: { id: string } }>(
    "/api/admin/stops/:id",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const id = parsePositiveInt(request.params.id, "ID trạm");
      deps.transitService.deleteStop(id);
      return { deleted: true };
    },
  );
}
