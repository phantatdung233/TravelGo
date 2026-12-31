import type { FastifyInstance, preHandlerHookHandler } from "fastify";
import { z } from "zod";
import type { TransitService } from "../services/transitService.js";

const replaceVisitsBodySchema = z.object({
  visits: z.array(
    z.object({
      stopId: z.number().int().positive("stopId phải là số nguyên dương"),
      pathPoints: z.string().default(""),
    }),
  ),
});

export interface AdminDirectionsRoutesDeps {
  transitService: TransitService;
  requireAdminAuth: preHandlerHookHandler;
}

export async function registerAdminDirectionsRoutes(
  app: FastifyInstance,
  deps: AdminDirectionsRoutesDeps,
): Promise<void> {
  app.get<{ Params: { id: string } }>(
    "/api/admin/directions/:id",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      return deps.transitService.getDirectionDetail(request.params.id);
    },
  );

  app.put<{ Params: { id: string } }>(
    "/api/admin/directions/:id/visits",
    { preHandler: deps.requireAdminAuth },
    async (request) => {
      const body = replaceVisitsBodySchema.parse(request.body ?? {});
      return deps.transitService.replaceDirectionVisits(
        request.params.id,
        body.visits,
      );
    },
  );
}
