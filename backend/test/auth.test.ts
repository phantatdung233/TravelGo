import { describe, expect, it } from "vitest";
import { ADMIN_SESSION_COOKIE } from "../src/auth/adminAuth.js";
import { createTestContext, TEST_ADMIN_PASSWORD } from "./helpers.js";

describe("Admin authentication seam", () => {
  it("rejects unauthenticated requests across /api/admin/* with HTTP 401", async () => {
    const ctx = await createTestContext();
    try {
      const endpoints = [
        { method: "GET" as const, url: "/api/admin/auth/me" },
        { method: "POST" as const, url: "/api/admin/auth/logout" },
        { method: "GET" as const, url: "/api/admin/routes" },
        { method: "GET" as const, url: "/api/admin/stops" },
        { method: "GET" as const, url: "/api/admin/releases" },
        { method: "POST" as const, url: "/api/admin/releases/validate" },
        {
          method: "POST" as const,
          url: "/api/admin/routing/snap",
          payload: {
            points: [
              { lat: 10.77, lng: 106.69 },
              { lat: 10.78, lng: 106.7 },
            ],
          },
        },
      ];

      for (const req of endpoints) {
        const res = await ctx.app.inject(req);
        expect(res.statusCode, `${req.method} ${req.url}`).toBe(401);
        expect(res.json()).toMatchObject({ error: "UNAUTHORIZED" });
      }
    } finally {
      await ctx.close();
    }
  });

  it("rejects wrong password with 401 and sets HttpOnly session cookie on valid login -> logout", async () => {
    const ctx = await createTestContext();
    try {
      const badLogin = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        payload: { password: "wrong-password" },
      });
      expect(badLogin.statusCode).toBe(401);
      expect(badLogin.json()).toMatchObject({ error: "INVALID_CREDENTIALS" });
      expect(badLogin.headers["set-cookie"]).toBeUndefined();

      const goodLogin = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/auth/login",
        payload: { password: TEST_ADMIN_PASSWORD },
      });
      expect(goodLogin.statusCode).toBe(200);
      expect(goodLogin.json()).toEqual({ authenticated: true });

      const setCookie = goodLogin.headers["set-cookie"];
      const cookieHeader = Array.isArray(setCookie) ? setCookie[0]! : String(setCookie);
      expect(cookieHeader).toContain(`${ADMIN_SESSION_COOKIE}=`);
      expect(cookieHeader).toContain("HttpOnly");
      expect(cookieHeader).toContain("SameSite=Lax");
      expect(cookieHeader).toContain("Path=/");

      const cookiePair = cookieHeader.split(";")[0]!;

      const meOk = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
        headers: { cookie: cookiePair },
      });
      expect(meOk.statusCode).toBe(200);
      expect(meOk.json()).toEqual({ authenticated: true });

      const routesOk = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/routes",
        headers: { cookie: cookiePair },
      });
      expect(routesOk.statusCode).toBe(200);

      // Tampered cookie must fail with 401.
      const tampered = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
        headers: { cookie: `${cookiePair}tampered` },
      });
      expect(tampered.statusCode).toBe(401);

      // Logout clears cookie.
      const logoutRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/auth/logout",
        headers: { cookie: cookiePair },
      });
      expect(logoutRes.statusCode).toBe(200);
      expect(logoutRes.json()).toEqual({ authenticated: false });

      const clearCookieHeader = String(logoutRes.headers["set-cookie"]);
      expect(clearCookieHeader).toContain(`${ADMIN_SESSION_COOKIE}=;`);

      const meAfterLogout = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
      });
      expect(meAfterLogout.statusCode).toBe(401);
    } finally {
      await ctx.close();
    }
  });

  it("accepts Authorization: Bearer <ADMIN_PASSWORD> and rejects invalid Bearer tokens", async () => {
    const ctx = await createTestContext();
    try {
      const ok = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
        headers: { authorization: `Bearer ${TEST_ADMIN_PASSWORD}` },
      });
      expect(ok.statusCode).toBe(200);
      expect(ok.json()).toEqual({ authenticated: true });

      const bad = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
        headers: { authorization: "Bearer wrong-token" },
      });
      expect(bad.statusCode).toBe(401);
    } finally {
      await ctx.close();
    }
  });
});
