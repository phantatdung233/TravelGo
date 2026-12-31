import { describe, expect, it } from "vitest";
import { buildApp } from "../src/app.js";
import {
  DEFAULT_LOGIN_MAX_ATTEMPTS,
  DEFAULT_LOGIN_WINDOW_MS,
  LoginRateLimiter,
} from "../src/auth/loginRateLimiter.js";
import { openDatabase } from "../src/db/database.js";
import { InMemoryReleaseStorage } from "../src/storage/releaseStorage.js";
import { TEST_ADMIN_PASSWORD, TEST_SESSION_SECRET } from "./helpers.js";

describe("LoginRateLimiter unit seam", () => {
  it("tracks sliding window failures, computes Retry-After, resets on success, and bounds memory", () => {
    let now = 1_000_000;
    const limiter = new LoginRateLimiter({
      maxAttempts: 3,
      windowMs: 60_000,
      maxEntries: 3,
      nowMs: () => now,
    });

    expect(limiter.check("10.0.0.1")).toEqual({
      allowed: true,
      retryAfterSeconds: 0,
    });

    // Failures at t=0s, t=10s, t=20s
    limiter.recordFailure("10.0.0.1");
    now += 10_000;
    limiter.recordFailure("10.0.0.1");
    now += 10_000;
    limiter.recordFailure("10.0.0.1");

    // Blocked until the earliest failure (t=0s) expires at t=60s -> 40s left.
    expect(limiter.check("10.0.0.1")).toEqual({
      allowed: false,
      retryAfterSeconds: 40,
    });

    // Advance 39.1s -> 0.9s left -> rounds up to 1s.
    now += 39_100;
    expect(limiter.check("10.0.0.1")).toEqual({
      allowed: false,
      retryAfterSeconds: 1,
    });

    // Advance 0.9s -> earliest failure expired -> 2 failures left -> allowed.
    now += 900;
    expect(limiter.check("10.0.0.1")).toEqual({
      allowed: true,
      retryAfterSeconds: 0,
    });

    // Reset clears key without disturbing other keys.
    limiter.recordFailure("10.0.0.2");
    limiter.reset("10.0.0.1");
    expect(limiter.check("10.0.0.1").allowed).toBe(true);

    // Bounded maxEntries (3): inserting 5 distinct keys never exceeds maxEntries.
    limiter.recordFailure("10.0.0.3");
    limiter.recordFailure("10.0.0.4");
    limiter.recordFailure("10.0.0.5");
    expect(limiter.size).toBeLessThanOrEqual(3);
  });
});

describe("Login endpoint rate limiting & trustProxy HTTP seam", () => {
  it("blocks after 10 failed attempts with 429 + Retry-After, isolates IPs, unblocks after 15m, and resets on success", async () => {
    let now = 10_000_000;
    const limiter = new LoginRateLimiter({ nowMs: () => now });
    const db = await openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: TEST_ADMIN_PASSWORD,
        sessionSecret: TEST_SESSION_SECRET,
        corsOrigin: "http://localhost:5173",
        trustProxy: false,
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
      loginRateLimiter: limiter,
    });

    try {
      // 10 consecutive failed login attempts return 401.
      for (let attempt = 1; attempt <= DEFAULT_LOGIN_MAX_ATTEMPTS; attempt += 1) {
        const res = await app.inject({
          method: "POST",
          url: "/api/admin/auth/login",
          remoteAddress: "198.51.100.10",
          payload: { password: `wrong-${attempt}` },
        });
        expect(res.statusCode, `attempt ${attempt}`).toBe(401);
        expect(res.json()).toMatchObject({ error: "INVALID_CREDENTIALS" });
      }

      // 11th attempt from same IP is blocked with 429 + Retry-After, even with correct password.
      const blocked = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "198.51.100.10",
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(blocked.statusCode).toBe(429);
      expect(blocked.json()).toMatchObject({ error: "TOO_MANY_REQUESTS" });
      const retryAfter = Number(blocked.headers["retry-after"]);
      expect(Number.isInteger(retryAfter)).toBe(true);
      expect(retryAfter).toBeGreaterThan(0);
      expect(retryAfter).toBeLessThanOrEqual(DEFAULT_LOGIN_WINDOW_MS / 1000);

      // Spoofing X-Forwarded-For when trustProxy=false must NOT bypass the block.
      const spoofed = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "198.51.100.10",
        headers: { "x-forwarded-for": "203.0.113.99" },
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(spoofed.statusCode).toBe(429);

      // A different IP is unaffected and can log in immediately.
      const otherIp = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "198.51.100.20",
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(otherIp.statusCode).toBe(200);
      expect(otherIp.json()).toEqual({ authenticated: true });

      // Advancing past the 15-minute window unblocks the original IP.
      now += DEFAULT_LOGIN_WINDOW_MS;
      const unblocked = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "198.51.100.10",
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(unblocked.statusCode).toBe(200);
      expect(unblocked.json()).toEqual({ authenticated: true });

      // Verify successful login resets counter:
      // 9 failed attempts -> 1 successful login -> 10 more failed attempts all return 401 -> 11th returns 429.
      for (let i = 0; i < DEFAULT_LOGIN_MAX_ATTEMPTS - 1; i += 1) {
        const failRes = await app.inject({
          method: "POST",
          url: "/api/admin/auth/login",
          remoteAddress: "198.51.100.30",
          payload: { password: "wrong" },
        });
        expect(failRes.statusCode).toBe(401);
      }

      const resetRes = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "198.51.100.30",
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(resetRes.statusCode).toBe(200);

      for (let i = 0; i < DEFAULT_LOGIN_MAX_ATTEMPTS; i += 1) {
        const failAfterReset = await app.inject({
          method: "POST",
          url: "/api/admin/auth/login",
          remoteAddress: "198.51.100.30",
          payload: { password: "wrong-again" },
        });
        expect(failAfterReset.statusCode).toBe(401);
      }

      const eleventhAfterReset = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "198.51.100.30",
        payload: { password: "wrong-11" },
      });
      expect(eleventhAfterReset.statusCode).toBe(429);
    } finally {
      await app.close();
      await db.close();
    }
  });

  it("respects X-Forwarded-For per client IP when trustProxy is enabled", async () => {
    let now = 20_000_000;
    const limiter = new LoginRateLimiter({
      maxAttempts: 2,
      windowMs: 60_000,
      nowMs: () => now,
    });
    const db = await openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: TEST_ADMIN_PASSWORD,
        sessionSecret: TEST_SESSION_SECRET,
        corsOrigin: "http://localhost:5173",
        trustProxy: true,
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
      loginRateLimiter: limiter,
    });

    try {
      // Proxy socket is always 127.0.0.1, but X-Forwarded-For distinguishes real clients.
      for (let i = 0; i < 2; i += 1) {
        const res = await app.inject({
          method: "POST",
          url: "/api/admin/auth/login",
          remoteAddress: "127.0.0.1",
          headers: { "x-forwarded-for": "203.0.113.11" },
          payload: { password: "wrong" },
        });
        expect(res.statusCode).toBe(401);
      }

      const blockedClientA = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "127.0.0.1",
        headers: { "x-forwarded-for": "203.0.113.11" },
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(blockedClientA.statusCode).toBe(429);
      expect(Number(blockedClientA.headers["retry-after"])).toBeGreaterThan(0);

      // Different forwarded IP behind the same reverse proxy succeeds.
      const allowedClientB = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "127.0.0.1",
        headers: { "x-forwarded-for": "203.0.113.22" },
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(allowedClientB.statusCode).toBe(200);
      expect(allowedClientB.json()).toEqual({ authenticated: true });
    } finally {
      await app.close();
      await db.close();
    }
  });

  it("keys off proxy-appended rightmost IP with trustProxy: 1 so spoofed X-Forwarded-For rotation cannot bypass rate limiting", async () => {
    let now = 30_000_000;
    const limiter = new LoginRateLimiter({
      maxAttempts: 3,
      windowMs: 60_000,
      nowMs: () => now,
    });
    const db = await openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: TEST_ADMIN_PASSWORD,
        sessionSecret: TEST_SESSION_SECRET,
        corsOrigin: "http://localhost:5173",
        trustProxy: 1,
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
      loginRateLimiter: limiter,
    });

    try {
      // Attacker rotates spoofed leftmost X-Forwarded-For values while real client IP
      // appended by the single Render TLS proxy remains 203.0.113.9.
      for (const spoofedLeft of ["1.2.3.4", "5.6.7.8", "9.10.11.12"]) {
        const res = await app.inject({
          method: "POST",
          url: "/api/admin/auth/login",
          remoteAddress: "10.0.0.1",
          headers: { "x-forwarded-for": `${spoofedLeft}, 203.0.113.9` },
          payload: { password: "wrong" },
        });
        expect(res.statusCode).toBe(401);
      }

      // 4th attempt with yet another spoofed leftmost IP is still blocked on 203.0.113.9!
      const blocked = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "10.0.0.1",
        headers: { "x-forwarded-for": "198.51.100.77, 203.0.113.9" },
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(blocked.statusCode).toBe(429);
      expect(blocked.json()).toMatchObject({ error: "TOO_MANY_REQUESTS" });
      expect(Number(blocked.headers["retry-after"])).toBeGreaterThan(0);

      // A genuine different client IP behind the same proxy succeeds.
      const otherClient = await app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        remoteAddress: "10.0.0.1",
        headers: { "x-forwarded-for": "1.2.3.4, 203.0.113.55" },
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(otherClient.statusCode).toBe(200);
      expect(otherClient.json()).toEqual({ authenticated: true });
    } finally {
      await app.close();
      await db.close();
    }
  });

  it("rate-limits Authorization: Bearer brute-force attempts on /api/admin/auth/me with 429 + Retry-After after 10 failures", async () => {
    let now = 40_000_000;
    const limiter = new LoginRateLimiter({ nowMs: () => now });
    const db = await openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: TEST_ADMIN_PASSWORD,
        sessionSecret: TEST_SESSION_SECRET,
        corsOrigin: "http://localhost:5173",
        trustProxy: false,
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
      loginRateLimiter: limiter,
    });

    try {
      for (let attempt = 1; attempt <= DEFAULT_LOGIN_MAX_ATTEMPTS; attempt += 1) {
        const res = await app.inject({
          method: "GET",
          url: "/api/admin/auth/me",
          remoteAddress: "198.51.100.88",
          headers: { authorization: `Bearer wrong-${attempt}` },
        });
        expect(res.statusCode, `bearer attempt ${attempt}`).toBe(401);
        expect(res.json()).toMatchObject({ error: "UNAUTHORIZED" });
      }

      // 11th attempt is blocked with 429 + Retry-After even with the valid Bearer token.
      const blocked = await app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
        remoteAddress: "198.51.100.88",
        headers: { authorization: `Bearer ${TEST_ADMIN_PASSWORD}` },
      });
      expect(blocked.statusCode).toBe(429);
      expect(blocked.json()).toMatchObject({ error: "TOO_MANY_REQUESTS" });
      const retryAfter = Number(blocked.headers["retry-after"]);
      expect(Number.isInteger(retryAfter)).toBe(true);
      expect(retryAfter).toBeGreaterThan(0);

      // Different IP with valid Bearer succeeds and resets its own bucket cleanly.
      for (let i = 0; i < 3; i += 1) {
        const bad = await app.inject({
          method: "GET",
          url: "/api/admin/auth/me",
          remoteAddress: "198.51.100.89",
          headers: { authorization: "Bearer nope" },
        });
        expect(bad.statusCode).toBe(401);
      }
      const validBearer = await app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
        remoteAddress: "198.51.100.89",
        headers: { authorization: `Bearer ${TEST_ADMIN_PASSWORD}` },
      });
      expect(validBearer.statusCode).toBe(200);
      expect(validBearer.json()).toEqual({ authenticated: true });

      // After reset, IP 198.51.100.89 gets a full fresh 10-attempt window before 429.
      for (let i = 0; i < DEFAULT_LOGIN_MAX_ATTEMPTS; i += 1) {
        const failRes = await app.inject({
          method: "GET",
          url: "/api/admin/auth/me",
          remoteAddress: "198.51.100.89",
          headers: { authorization: "Bearer still-wrong" },
        });
        expect(failRes.statusCode).toBe(401);
      }
      const blockedAfterReset = await app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
        remoteAddress: "198.51.100.89",
        headers: { authorization: "Bearer still-wrong" },
      });
      expect(blockedAfterReset.statusCode).toBe(429);
    } finally {
      await app.close();
      await db.close();
    }
  });
});
