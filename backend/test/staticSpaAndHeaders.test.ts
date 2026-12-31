import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { describe, expect, it } from "vitest";
import { buildApp } from "../src/app.js";
import { openDatabase } from "../src/db/database.js";
import { InMemoryReleaseStorage } from "../src/storage/releaseStorage.js";
import { TEST_ADMIN_PASSWORD, TEST_SESSION_SECRET } from "./helpers.js";

const INDEX_HTML =
  '<!doctype html><html><head><title>TravelGo Admin</title></head><body><div id="root">TravelGo Admin</div></body></html>';

function createFixtureWebDist(): { dir: string; cleanup: () => void } {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "travelgo-admin-web-dist-"));
  fs.mkdirSync(path.join(dir, "assets"), { recursive: true });
  fs.writeFileSync(path.join(dir, "index.html"), INDEX_HTML, "utf8");
  fs.writeFileSync(
    path.join(dir, "assets", "index-abc123.js"),
    'console.log("travelgo-admin-bundle");',
    "utf8",
  );
  fs.writeFileSync(
    path.join(dir, "assets", "style-def456.css"),
    "body { margin: 0; }",
    "utf8",
  );
  fs.writeFileSync(
    path.join(dir, "favicon.svg"),
    '<svg xmlns="http://www.w3.org/2000/svg"></svg>',
    "utf8",
  );
  return {
    dir,
    cleanup: () => fs.rmSync(dir, { recursive: true, force: true }),
  };
}

function expectSecurityHeaders(
  headers: Record<string, unknown>,
  options: { expectHsts?: boolean } = {},
): void {
  expect(headers["x-content-type-options"]).toBe("nosniff");
  expect(headers["x-frame-options"]).toBe("DENY");
  expect(headers["referrer-policy"]).toBe("strict-origin-when-cross-origin");
  if (options.expectHsts) {
    expect(headers["strict-transport-security"]).toBe(
      "max-age=31536000; includeSubDomains",
    );
  } else {
    expect(headers["strict-transport-security"]).toBeUndefined();
  }
}

describe("Same-origin static SPA serving & security headers seam", () => {
  it("serves index.html, hashed assets, SPA route fallbacks, clean JSON 404s, and security headers", async () => {
    const fixture = createFixtureWebDist();
    const db = await openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: TEST_ADMIN_PASSWORD,
        sessionSecret: TEST_SESSION_SECRET,
        corsOrigin: "http://localhost:5173",
        adminWebDistDir: fixture.dir,
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
    });

    try {
      // Root serves index.html with no-cache and security headers.
      const rootRes = await app.inject({ method: "GET", url: "/" });
      expect(rootRes.statusCode).toBe(200);
      expect(String(rootRes.headers["content-type"])).toContain("text/html");
      expect(rootRes.headers["cache-control"]).toBe("no-cache");
      expect(rootRes.body).toContain("TravelGo Admin");
      expectSecurityHeaders(rootRes.headers);

      // Hashed assets under /assets/* get long immutable cache headers.
      const jsRes = await app.inject({
        method: "GET",
        url: "/assets/index-abc123.js",
      });
      expect(jsRes.statusCode).toBe(200);
      expect(String(jsRes.headers["content-type"])).toContain("javascript");
      expect(jsRes.headers["cache-control"]).toBe(
        "public, max-age=31536000, immutable",
      );
      expect(jsRes.body).toContain("travelgo-admin-bundle");
      expectSecurityHeaders(jsRes.headers);

      const cssRes = await app.inject({
        method: "GET",
        url: "/assets/style-def456.css",
      });
      expect(cssRes.statusCode).toBe(200);
      expect(String(cssRes.headers["content-type"])).toContain("text/css");
      expect(cssRes.headers["cache-control"]).toBe(
        "public, max-age=31536000, immutable",
      );
      expectSecurityHeaders(cssRes.headers);

      const svgRes = await app.inject({ method: "GET", url: "/favicon.svg" });
      expect(svgRes.statusCode).toBe(200);
      expect(String(svgRes.headers["content-type"])).toContain("image/svg+xml");
      expectSecurityHeaders(svgRes.headers);

      // SPA client-side routes fall back to index.html (200, text/html, no-cache).
      for (const spaPath of [
        "/routes",
        "/stops",
        "/directions/R1:0",
        "/releases",
        "/login",
        "/routes?q=ben.thanh",
      ]) {
        const res = await app.inject({ method: "GET", url: spaPath });
        expect(res.statusCode, `GET ${spaPath}`).toBe(200);
        expect(String(res.headers["content-type"]), `GET ${spaPath}`).toContain(
          "text/html",
        );
        expect(res.headers["cache-control"], `GET ${spaPath}`).toBe("no-cache");
        expect(res.body, `GET ${spaPath}`).toContain("TravelGo Admin");
        expectSecurityHeaders(res.headers);
      }

      // HEAD on SPA route also succeeds without body.
      const headSpa = await app.inject({ method: "HEAD", url: "/routes" });
      expect(headSpa.statusCode).toBe(200);
      expect(String(headSpa.headers["content-type"])).toContain("text/html");
      expect(headSpa.headers["cache-control"]).toBe("no-cache");
      expect(headSpa.body).toBe("");
      expectSecurityHeaders(headSpa.headers);

      // Existing API & health endpoints continue working with security headers.
      const healthRes = await app.inject({ method: "GET", url: "/health" });
      expect(healthRes.statusCode).toBe(200);
      expect(healthRes.json()).toEqual({ status: "ok", activeVersion: null });
      expectSecurityHeaders(healthRes.headers);

      const unauthApi = await app.inject({
        method: "GET",
        url: "/api/admin/auth/me",
      });
      expect(unauthApi.statusCode).toBe(401);
      expectSecurityHeaders(unauthApi.headers);

      // Unknown /api/* endpoints return JSON 404, NEVER index.html.
      for (const apiReq of [
        { method: "GET" as const, url: "/api/does-not-exist" },
        { method: "GET" as const, url: "/api" },
        { method: "POST" as const, url: "/api/unknown" },
      ]) {
        const res = await app.inject(apiReq);
        expect(res.statusCode, `${apiReq.method} ${apiReq.url}`).toBe(404);
        expect(String(res.headers["content-type"])).toContain("application/json");
        expect(res.json()).toMatchObject({
          error: "NOT_FOUND",
          message: expect.any(String),
        });
        expectSecurityHeaders(res.headers);
      }

      // Missing static files (with extensions) and dotfile probes return JSON 404, NEVER index.html.
      for (const missingAsset of [
        "/assets/missing.js",
        "/missing.css",
        "/favicon.ico",
        "/.env",
      ]) {
        const res = await app.inject({ method: "GET", url: missingAsset });
        expect(res.statusCode, `GET ${missingAsset}`).toBe(404);
        expect(String(res.headers["content-type"])).toContain("application/json");
        expect(res.json()).toMatchObject({
          error: "NOT_FOUND",
          message: expect.any(String),
        });
        expectSecurityHeaders(res.headers);
      }

      // Non-GET/HEAD requests to SPA-like paths return JSON 404, NEVER index.html.
      const postSpa = await app.inject({ method: "POST", url: "/routes" });
      expect(postSpa.statusCode).toBe(404);
      expect(String(postSpa.headers["content-type"])).toContain("application/json");
      expect(postSpa.json()).toMatchObject({ error: "NOT_FOUND" });
      expectSecurityHeaders(postSpa.headers);

      const postHealth = await app.inject({ method: "POST", url: "/health" });
      expect(postHealth.statusCode).toBe(404);
      expect(String(postHealth.headers["content-type"])).toContain(
        "application/json",
      );
      expect(postHealth.json()).toMatchObject({ error: "NOT_FOUND" });
    } finally {
      await app.close();
      await db.close();
      fixture.cleanup();
    }
  });

  it("boots cleanly with security headers and JSON 404s when ADMIN_WEB_DIST_DIR is absent or missing", async () => {
    const missingDir = path.join(
      os.tmpdir(),
      `travelgo-missing-dist-${Date.now()}`,
    );
    const db = await openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: TEST_ADMIN_PASSWORD,
        sessionSecret: TEST_SESSION_SECRET,
        corsOrigin: "http://localhost:5173",
        adminWebDistDir: missingDir,
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
    });

    try {
      const health = await app.inject({ method: "GET", url: "/health" });
      expect(health.statusCode).toBe(200);
      expectSecurityHeaders(health.headers);

      const spaPath = await app.inject({ method: "GET", url: "/routes" });
      expect(spaPath.statusCode).toBe(404);
      expect(String(spaPath.headers["content-type"])).toContain("application/json");
      expect(spaPath.json()).toMatchObject({ error: "NOT_FOUND" });
      expectSecurityHeaders(spaPath.headers);
    } finally {
      await app.close();
      await db.close();
    }
  });

  it("emits Strict-Transport-Security when cookieSecure is true", async () => {
    const db = await openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: TEST_ADMIN_PASSWORD,
        sessionSecret: TEST_SESSION_SECRET,
        corsOrigin: "https://admin.travelgo.app",
        cookieSecure: true,
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
    });

    try {
      const health = await app.inject({ method: "GET", url: "/health" });
      expect(health.statusCode).toBe(200);
      expectSecurityHeaders(health.headers, { expectHsts: true });
    } finally {
      await app.close();
      await db.close();
    }
  });
});
