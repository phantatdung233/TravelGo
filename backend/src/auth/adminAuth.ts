import crypto from "node:crypto";
import type { FastifyReply, FastifyRequest } from "fastify";
import type { AppConfig } from "../config.js";
import { TooManyRequestsError, UnauthorizedError } from "../errors.js";
import type { LoginRateLimiter } from "./loginRateLimiter.js";

export const ADMIN_SESSION_COOKIE = "tg_admin_session";
const SESSION_TTL_MS = 7 * 24 * 60 * 60 * 1000;

interface SessionPayload {
  role: "admin";
  iat: number;
  exp: number;
}

export function constantTimeEqual(a: string, b: string): boolean {
  const hashA = crypto.createHash("sha256").update(a, "utf8").digest();
  const hashB = crypto.createHash("sha256").update(b, "utf8").digest();
  return crypto.timingSafeEqual(hashA, hashB);
}

export function verifyAdminPassword(candidate: string, expected: string): boolean {
  if (!expected) {
    return false;
  }
  return constantTimeEqual(candidate, expected);
}

function signPayload(encodedPayload: string, secret: string): string {
  return crypto
    .createHmac("sha256", secret)
    .update(encodedPayload, "utf8")
    .digest("hex");
}

export function createSessionToken(secret: string, nowMs: number = Date.now()): string {
  const payload: SessionPayload = {
    role: "admin",
    iat: nowMs,
    exp: nowMs + SESSION_TTL_MS,
  };
  const encoded = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  const signature = signPayload(encoded, secret);
  return `${encoded}.${signature}`;
}

export function verifySessionToken(
  token: string,
  secret: string,
  nowMs: number = Date.now(),
): boolean {
  const dotIndex = token.indexOf(".");
  if (dotIndex <= 0 || dotIndex === token.length - 1) {
    return false;
  }
  const encoded = token.slice(0, dotIndex);
  const signature = token.slice(dotIndex + 1);
  const expectedSig = signPayload(encoded, secret);
  if (!constantTimeEqual(signature, expectedSig)) {
    return false;
  }
  try {
    const parsed = JSON.parse(
      Buffer.from(encoded, "base64url").toString("utf8"),
    ) as Partial<SessionPayload>;
    return (
      parsed.role === "admin" &&
      typeof parsed.exp === "number" &&
      parsed.exp > nowMs
    );
  } catch {
    return false;
  }
}

const BEARER_HEADER_REGEX = /^Bearer(?:\s+(.*))?$/i;

function parseBearerAuthHeader(request: FastifyRequest): {
  present: boolean;
  token: string;
} {
  const authHeader = request.headers.authorization;
  if (typeof authHeader !== "string") {
    return { present: false, token: "" };
  }
  const match = BEARER_HEADER_REGEX.exec(authHeader.trim());
  if (!match) {
    return { present: false, token: "" };
  }
  return { present: true, token: (match[1] ?? "").trim() };
}

export function isAdminAuthenticated(
  request: FastifyRequest,
  config: Pick<AppConfig, "adminPassword" | "sessionSecret">,
): boolean {
  const bearer = parseBearerAuthHeader(request);
  if (bearer.present) {
    return bearer.token.length > 0 && verifyAdminPassword(bearer.token, config.adminPassword);
  }

  const cookieToken = request.cookies?.[ADMIN_SESSION_COOKIE];
  if (
    typeof cookieToken === "string" &&
    verifySessionToken(cookieToken, config.sessionSecret)
  ) {
    return true;
  }

  return false;
}

export function setAdminSessionCookie(
  reply: FastifyReply,
  config: Pick<AppConfig, "sessionSecret" | "cookieSecure">,
): void {
  const token = createSessionToken(config.sessionSecret);
  reply.setCookie(ADMIN_SESSION_COOKIE, token, {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    secure: config.cookieSecure,
    maxAge: Math.floor(SESSION_TTL_MS / 1000),
  });
}

export function clearAdminSessionCookie(
  reply: FastifyReply,
  config: Pick<AppConfig, "cookieSecure">,
): void {
  reply.clearCookie(ADMIN_SESSION_COOKIE, {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    secure: config.cookieSecure,
  });
}

export function createRequireAdminAuth(
  config: Pick<AppConfig, "adminPassword" | "sessionSecret">,
  loginRateLimiter?: LoginRateLimiter,
) {
  return async function requireAdminAuth(request: FastifyRequest): Promise<void> {
    const bearer = parseBearerAuthHeader(request);
    if (bearer.present) {
      const clientKey = request.ip;
      if (loginRateLimiter) {
        const rateStatus = loginRateLimiter.check(clientKey);
        if (!rateStatus.allowed) {
          throw new TooManyRequestsError(rateStatus.retryAfterSeconds);
        }
      }
      if (
        bearer.token.length > 0 &&
        verifyAdminPassword(bearer.token, config.adminPassword)
      ) {
        loginRateLimiter?.reset(clientKey);
        return;
      }
      loginRateLimiter?.recordFailure(clientKey);
      throw new UnauthorizedError();
    }

    if (!isAdminAuthenticated(request, config)) {
      throw new UnauthorizedError();
    }
  };
}
