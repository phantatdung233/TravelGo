import type { FastifyInstance } from "fastify";
import type { ReleaseService } from "../services/releaseService.js";

export interface PublicRoutesDeps {
  releaseService: ReleaseService;
}

export async function registerPublicRoutes(
  app: FastifyInstance,
  deps: PublicRoutesDeps,
): Promise<void> {
  app.get("/health", async () => {
    return {
      status: "ok",
      activeVersion: await deps.releaseService.getActiveVersion(),
    };
  });

  app.get("/api/releases/latest", async (_request, reply) => {
    const latest = await deps.releaseService.getLatestRelease();
    if (!latest) {
      return reply.status(404).send({
        error: "NO_ACTIVE_RELEASE",
        message: "Chưa có bản phát hành bộ dữ liệu nền nào đang hoạt động.",
      });
    }
    return latest;
  });

  app.get<{ Params: { version: string } }>(
    "/api/releases/:version/package.zip",
    async (request, reply) => {
      const pkg = await deps.releaseService.getReleasePackage(request.params.version);
      if (!pkg) {
        return reply.status(404).send({
          error: "RELEASE_NOT_FOUND",
          message: `Không tìm thấy gói dữ liệu cho phiên bản ${request.params.version}.`,
        });
      }

      const etag = `"${pkg.sha256}"`;
      const ifNoneMatch = request.headers["if-none-match"];
      if (ifNoneMatch === etag || ifNoneMatch === `W/${etag}`) {
        return reply
          .header("ETag", etag)
          .header("Cache-Control", "public, max-age=31536000, immutable")
          .status(304)
          .send();
      }

      return reply
        .header("Content-Type", "application/zip")
        .header(
          "Content-Disposition",
          `attachment; filename="baseline-${pkg.version}.zip"`,
        )
        .header("Content-Length", pkg.sizeBytes)
        .header("ETag", etag)
        .header("Cache-Control", "public, max-age=31536000, immutable")
        .send(pkg.buffer);
    },
  );
}
