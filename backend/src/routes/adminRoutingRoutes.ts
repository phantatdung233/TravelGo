import type { FastifyInstance, preHandlerHookHandler } from "fastify";
import { z } from "zod";
import type { RoutingSnapService } from "../services/routingSnapService.js";

const snapBodySchema = z.object({
  points: z
    .array(
      z.object({
        lat: z.number().finite().min(-90).max(90),
        lng: z.number().finite().min(-180).max(180),
      }),
    )
    .min(2, "Cần tối thiểu 2 điểm tọa độ để bám đường bộ")
    .max(25, "Tối đa 25 điểm tọa độ mỗi lần bám đường bộ"),
});

export interface AdminRoutingRoutesDeps {
  routingSnapService: RoutingSnapService;
  requireAdminAuth: preHandlerHookHandler;
}

export async function registerAdminRoutingRoutes(
  app: FastifyInstance,
  deps: AdminRoutingRoutesDeps,
): Promise<void> {
  app.post(
    "/api/admin/routing/snap",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const body = snapBodySchema.parse(request.body ?? {});
      return deps.routingSnapService.snap(body.points);
    },
  );
}
