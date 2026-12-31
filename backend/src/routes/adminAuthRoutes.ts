import type { FastifyInstance, preHandlerHookHandler } from "fastify";
import { z } from "zod";
import {
  clearAdminSessionCookie,
  setAdminSessionCookie,
  verifyAdminPassword,
} from "../auth/adminAuth.js";
import type { LoginRateLimiter } from "../auth/loginRateLimiter.js";
import type { AppConfig } from "../config.js";

const loginBodySchema = z.object({
  password: z.string().min(1, "Vui lòng nhập mật khẩu quản trị"),
});

export interface AdminAuthRoutesDeps {
  config: AppConfig;
  requireAdminAuth: preHandlerHookHandler;
  loginRateLimiter: LoginRateLimiter;
}

export async function registerAdminAuthRoutes(
  app: FastifyInstance,
  deps: AdminAuthRoutesDeps,
): Promise<void> {
  app.post("/api/admin/auth/login", async (request, reply) => {
    const clientKey = request.ip;
    const rateStatus = deps.loginRateLimiter.check(clientKey);
    if (!rateStatus.allowed) {
      return reply
        .header("Retry-After", String(rateStatus.retryAfterSeconds))
        .status(429)
        .send({
          error: "TOO_MANY_REQUESTS",
          message: "Quá nhiều lần đăng nhập thất bại. Vui lòng thử lại sau.",
        });
    }

    const parsed = loginBodySchema.safeParse(request.body ?? {});
    if (!parsed.success) {
      deps.loginRateLimiter.recordFailure(clientKey);
      return reply.status(401).send({
        error: "INVALID_CREDENTIALS",
        message: "Mật khẩu quản trị không đúng",
      });
    }

    if (!verifyAdminPassword(parsed.data.password, deps.config.adminPassword)) {
      deps.loginRateLimiter.recordFailure(clientKey);
      return reply.status(401).send({
        error: "INVALID_CREDENTIALS",
        message: "Mật khẩu quản trị không đúng",
      });
    }

    deps.loginRateLimiter.reset(clientKey);
    setAdminSessionCookie(reply, deps.config);
    return reply.status(200).send({ authenticated: true });
  });

  app.post(
    "/api/admin/auth/logout",
    { preHandler: deps.requireAdminAuth },
    async (_request, reply) => {
      clearAdminSessionCookie(reply, deps.config);
      return reply.status(200).send({ authenticated: false });
    },
  );

  app.get(
    "/api/admin/auth/me",
    { preHandler: deps.requireAdminAuth },
    async () => {
      return { authenticated: true };
    },
  );
}
