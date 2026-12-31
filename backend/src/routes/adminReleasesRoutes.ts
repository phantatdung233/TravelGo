import type { FastifyInstance, preHandlerHookHandler } from "fastify";
import { z } from "zod";
import type { ReleaseService } from "../services/releaseService.js";
import type { ValidationService } from "../services/validationService.js";

const publishBodySchema = z.object({
  bump: z.enum(["patch", "minor", "major"]).default("patch"),
  notes: z.string().optional(),
});

const rollbackBodySchema = z.object({
  notes: z.string().optional(),
});

export interface AdminReleasesRoutesDeps {
  validationService: ValidationService;
  releaseService: ReleaseService;
  requireAdminAuth: preHandlerHookHandler;
}

export async function registerAdminReleasesRoutes(
  app: FastifyInstance,
  deps: AdminReleasesRoutesDeps,
): Promise<void> {
  app.post(
    "/api/admin/releases/validate",
    { preHandler: deps.requireAdminAuth },
    async () => {
      return deps.validationService.validatePublishedDataset();
    },
  );

  app.post(
    "/api/admin/releases/publish",
    { preHandler: deps.requireAdminAuth },
    async (request, reply) => {
      const body = publishBodySchema.parse(request.body ?? {});
      const release = await deps.releaseService.publishRelease(body);
      return reply.status(201).send(release);
    },
  );

  app.get(
    "/api/admin/releases",
    { preHandler: deps.requireAdminAuth },
    async () => {
      return { items: await deps.releaseService.listReleases() };
    },
  );

  app.post<{ Params: { version: string } }>(
    "/api/admin/releases/:version/rollback",
    { preHandler: deps.requireAdminAuth },
    async (request, reply) => {
      const body = rollbackBodySchema.parse(request.body ?? {});
      const release = await deps.releaseService.rollbackRelease(
        request.params.version,
        body.notes,
      );
      return reply.status(201).send(release);
    },
  );
}
