import fs from "node:fs";
import path from "node:path";
import cookie from "@fastify/cookie";
import cors from "@fastify/cors";
import fastifyStatic from "@fastify/static";
import Fastify, { type FastifyInstance } from "fastify";
import { ZodError } from "zod";
import { createRequireAdminAuth } from "./auth/adminAuth.js";
import { LoginRateLimiter } from "./auth/loginRateLimiter.js";
import {
  resolveConfig,
  type AppConfig,
  type TrustProxyConfig,
} from "./config.js";
import { openDatabase, type SqlDatabase } from "./db/database.js";
import { AppError, TooManyRequestsError } from "./errors.js";
import { registerAdminAuthRoutes } from "./routes/adminAuthRoutes.js";
import { registerAdminDirectionsRoutes } from "./routes/adminDirectionsRoutes.js";
import { registerAdminReleasesRoutes } from "./routes/adminReleasesRoutes.js";
import { registerAdminRoutesRoutes } from "./routes/adminRoutesRoutes.js";
import { registerAdminRoutingRoutes } from "./routes/adminRoutingRoutes.js";
import { registerAdminStopsRoutes } from "./routes/adminStopsRoutes.js";
import { registerPublicRoutes } from "./routes/publicRoutes.js";
import { seedBaseline, type SeedResult } from "./seed/seedBaseline.js";
import { ReleaseService } from "./services/releaseService.js";
import {
  RoutingSnapService,
  ValhallaRoadRoutingClient,
  type RoadRoutingClient,
} from "./services/routingSnapService.js";
import { TransitService } from "./services/transitService.js";
import { ValidationService } from "./services/validationService.js";
import { createReleaseStorage } from "./storage/createReleaseStorage.js";
import type { ReleaseStorage } from "./storage/releaseStorage.js";

interface BuildAppOptions {
  config?: Partial<AppConfig>;
  db?: SqlDatabase;
  releaseStorage?: ReleaseStorage;
  roadRoutingClient?: RoadRoutingClient;
  loginRateLimiter?: LoginRateLimiter;
  logger?: boolean;
}

interface BootstrapServerResult {
  app: FastifyInstance;
  config: AppConfig;
  seedResult: SeedResult | null;
}

export function resolveCorsOrigin(corsOrigin: string): boolean | string | string[] {
  const trimmed = corsOrigin.trim();
  if (!trimmed) {
    return false;
  }
  const origins = trimmed
    .split(",")
    .map((item) => item.trim())
    .filter(Boolean);
  if (origins.length === 0) {
    return false;
  }
  if (origins.includes("*")) {
    throw new Error(
      "CORS_ORIGIN không được chứa '*' khi bật credentials; hãy khai báo danh sách origin tường minh.",
    );
  }
  return origins.length === 1 ? origins[0]! : origins;
}

function isSpaFallbackRequest(method: string, rawUrl: string): boolean {
  if (method !== "GET" && method !== "HEAD") {
    return false;
  }
  const queryIndex = rawUrl.indexOf("?");
  const pathname = queryIndex === -1 ? rawUrl : rawUrl.slice(0, queryIndex);
  if (
    pathname === "/api" ||
    pathname.startsWith("/api/") ||
    pathname === "/health" ||
    pathname.startsWith("/health/") ||
    pathname.startsWith("/assets/")
  ) {
    return false;
  }
  const segments = pathname.split("/").filter(Boolean);
  if (segments.some((segment) => segment.startsWith("."))) {
    return false;
  }
  const lastSegment = path.posix.basename(pathname);
  return path.posix.extname(lastSegment) === "";
}

function resolveFastifyTrustProxy(
  trustProxy: TrustProxyConfig,
): boolean | string | ((address: string, hop: number) => boolean) {
  if (typeof trustProxy === "number") {
    if (trustProxy <= 0) {
      return false;
    }
    return (_address: string, hop: number) => hop < trustProxy;
  }
  return trustProxy;
}

async function createFastifyApp(params: {
  config: AppConfig;
  db: SqlDatabase;
  ownsDb: boolean;
  releaseStorage: ReleaseStorage;
  roadRoutingClient?: RoadRoutingClient;
  loginRateLimiter?: LoginRateLimiter;
  logger?: boolean;
}): Promise<FastifyInstance> {
  const { config, db, ownsDb, releaseStorage } = params;
  const roadRoutingClient =
    params.roadRoutingClient ??
    new ValhallaRoadRoutingClient(config.routingSnapUrl);

  const validationService = new ValidationService(db);
  const releaseService = new ReleaseService(db, releaseStorage, validationService);
  const transitService = new TransitService(db);
  const routingSnapService = new RoutingSnapService(roadRoutingClient);
  const loginRateLimiter = params.loginRateLimiter ?? new LoginRateLimiter();
  const requireAdminAuth = createRequireAdminAuth(config, loginRateLimiter);

  const app = Fastify({
    logger: params.logger ?? false,
    trustProxy: resolveFastifyTrustProxy(config.trustProxy),
  });

  app.addContentTypeParser(
    "application/json",
    { parseAs: "string" },
    (_request, body, done) => {
      const text = typeof body === "string" ? body.trim() : "";
      if (!text) {
        done(null, {});
        return;
      }
      try {
        done(null, JSON.parse(text));
      } catch (error) {
        done(error as Error, undefined);
      }
    },
  );

  await app.register(cookie);
  await app.register(cors, {
    origin: resolveCorsOrigin(config.corsOrigin),
    credentials: true,
    methods: ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
  });

  app.addHook("onSend", async (_request, reply, payload) => {
    reply.header("X-Content-Type-Options", "nosniff");
    reply.header("X-Frame-Options", "DENY");
    reply.header("Referrer-Policy", "strict-origin-when-cross-origin");
    if (config.cookieSecure) {
      reply.header(
        "Strict-Transport-Security",
        "max-age=31536000; includeSubDomains",
      );
    }
    return payload;
  });

  app.setErrorHandler((error, _request, reply) => {
    if (error instanceof AppError) {
      if (error instanceof TooManyRequestsError) {
        reply.header("Retry-After", String(error.retryAfterSeconds));
      }
      return reply.status(error.statusCode).send({
        error: error.code,
        message: error.message,
        ...(error.payload ?? {}),
      });
    }

    if (error instanceof ZodError) {
      const firstIssue = error.issues[0];
      return reply.status(400).send({
        error: "INVALID_REQUEST",
        message: firstIssue?.message ?? "Dữ liệu yêu cầu không hợp lệ",
        issues: error.issues,
      });
    }

    const statusCode =
      typeof (error as { statusCode?: unknown }).statusCode === "number"
        ? (error as { statusCode: number }).statusCode
        : 500;
    if (statusCode >= 400 && statusCode < 500) {
      return reply.status(statusCode).send({
        error: "BAD_REQUEST",
        message: error instanceof Error ? error.message : "Yêu cầu không hợp lệ",
      });
    }

    app.log.error(error);
    return reply.status(500).send({
      error: "INTERNAL_SERVER_ERROR",
      message: "Lỗi máy chủ nội bộ",
    });
  });

  await registerPublicRoutes(app, { releaseService });
  await registerAdminAuthRoutes(app, { config, requireAdminAuth, loginRateLimiter });
  await registerAdminRoutesRoutes(app, { transitService, requireAdminAuth });
  await registerAdminStopsRoutes(app, { transitService, requireAdminAuth });
  await registerAdminDirectionsRoutes(app, { transitService, requireAdminAuth });
  await registerAdminRoutingRoutes(app, { routingSnapService, requireAdminAuth });
  await registerAdminReleasesRoutes(app, {
    validationService,
    releaseService,
    requireAdminAuth,
  });

  const staticDistDir =
    config.adminWebDistDir &&
    fs.existsSync(path.join(config.adminWebDistDir, "index.html"))
      ? path.resolve(config.adminWebDistDir)
      : undefined;

  if (staticDistDir) {
    const assetsDirPrefix = path.join(staticDistDir, "assets") + path.sep;
    await app.register(fastifyStatic, {
      root: staticDistDir,
      prefix: "/",
      wildcard: false,
      setHeaders: (reply, filePath) => {
        const resolvedPath = path.resolve(filePath);
        if (path.basename(resolvedPath) === "index.html") {
          reply.header("Cache-Control", "no-cache");
        } else if (resolvedPath.startsWith(assetsDirPrefix)) {
          reply.header("Cache-Control", "public, max-age=31536000, immutable");
        }
      },
    });
  }

  app.setNotFoundHandler((request, reply) => {
    if (staticDistDir && isSpaFallbackRequest(request.method, request.url)) {
      return reply.code(200).sendFile("index.html");
    }
    return reply.status(404).send({
      error: "NOT_FOUND",
      message: `Không tìm thấy đường dẫn ${request.method} ${request.url}`,
    });
  });

  if (ownsDb) {
    app.addHook("onClose", async () => {
      await db.close();
    });
  }

  return app;
}

export async function buildApp(options: BuildAppOptions = {}): Promise<FastifyInstance> {
  const config = resolveConfig(options.config);
  const ownsDb = !options.db;
  const db = options.db ?? (await openDatabase(config));
  const releaseStorage = options.releaseStorage ?? createReleaseStorage(config);

  try {
    return await createFastifyApp({
      config,
      db,
      ownsDb,
      releaseStorage,
      roadRoutingClient: options.roadRoutingClient,
      loginRateLimiter: options.loginRateLimiter,
      logger: options.logger,
    });
  } catch (error) {
    if (ownsDb) {
      await db.close();
    }
    throw error;
  }
}

export async function bootstrapServer(
  options: BuildAppOptions = {},
): Promise<BootstrapServerResult> {
  const config = resolveConfig(options.config);
  const ownsDb = !options.db;
  const db = options.db ?? (await openDatabase(config));
  const releaseStorage = options.releaseStorage ?? createReleaseStorage(config);

  try {
    let seedResult: SeedResult | null = null;
    if (config.autoSeedOnStart) {
      seedResult = await seedBaseline(db, releaseStorage, config.seedRawDir);
    }

    const app = await createFastifyApp({
      config,
      db,
      ownsDb,
      releaseStorage,
      roadRoutingClient: options.roadRoutingClient,
      loginRateLimiter: options.loginRateLimiter,
      logger: options.logger,
    });

    return { app, config, seedResult };
  } catch (error) {
    if (ownsDb) {
      await db.close();
    }
    throw error;
  }
}
