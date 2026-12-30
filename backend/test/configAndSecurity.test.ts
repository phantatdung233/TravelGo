import { describe, expect, it } from "vitest";
import { buildApp, resolveCorsOrigin } from "../src/app.js";
import {
  DEFAULT_ADMIN_PASSWORD,
  DEFAULT_SESSION_SECRET,
  loadConfig,
} from "../src/config.js";
import { openDatabase } from "../src/db/database.js";
import { InMemoryReleaseStorage } from "../src/storage/releaseStorage.js";

describe("Config fail-closed secrets & CORS hardening", () => {
  it("always rejects empty ADMIN_PASSWORD or SESSION_SECRET", () => {
    expect(() => loadConfig({}, { ADMIN_PASSWORD: "" })).toThrow(/ADMIN_PASSWORD/);
    expect(() => loadConfig({}, { ADMIN_PASSWORD: "   " })).toThrow(/ADMIN_PASSWORD/);
    expect(() => loadConfig({}, { SESSION_SECRET: "" })).toThrow(/SESSION_SECRET/);
    expect(() => loadConfig({}, { SESSION_SECRET: "   " })).toThrow(/SESSION_SECRET/);
  });

  it("rejects missing or placeholder secrets in production and defaults cookieSecure to true", () => {
    expect(() =>
      loadConfig({}, { NODE_ENV: "production" }),
    ).toThrow(/ADMIN_PASSWORD/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: DEFAULT_ADMIN_PASSWORD,
          SESSION_SECRET: "strong-prod-secret",
        },
      ),
    ).toThrow(/ADMIN_PASSWORD/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "strong-prod-password",
          SESSION_SECRET: DEFAULT_SESSION_SECRET,
        },
      ),
    ).toThrow(/SESSION_SECRET/);

    const prodDefaultCookie = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "strong-prod-password",
        SESSION_SECRET: "strong-prod-secret",
      },
    );
    expect(prodDefaultCookie.cookieSecure).toBe(true);

    const prodExplicitFalse = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "strong-prod-password",
        SESSION_SECRET: "strong-prod-secret",
        COOKIE_SECURE: "false",
      },
    );
    expect(prodExplicitFalse.cookieSecure).toBe(false);
  });

  it("fails closed on empty CORS_ORIGIN and rejects wildcard '*' with credentials", async () => {
    expect(resolveCorsOrigin("")).toBe(false);
    expect(resolveCorsOrigin("   ,  ")).toBe(false);
    expect(() => resolveCorsOrigin("*")).toThrow(/CORS_ORIGIN/);
    expect(() => resolveCorsOrigin("http://localhost:5173, *")).toThrow(/CORS_ORIGIN/);
    expect(resolveCorsOrigin("http://localhost:5173")).toBe("http://localhost:5173");
    expect(
      resolveCorsOrigin("http://localhost:5173, https://admin.travelgo.app"),
    ).toEqual(["http://localhost:5173", "https://admin.travelgo.app"]);

    const db = openDatabase(":memory:");
    const app = await buildApp({
      config: {
        databasePath: ":memory:",
        adminPassword: "strong-password",
        sessionSecret: "strong-secret",
        corsOrigin: "",
      },
      db,
      releaseStorage: new InMemoryReleaseStorage(),
    });
    try {
      const res = await app.inject({
        method: "GET",
        url: "/health",
        headers: { origin: "https://evil.example" },
      });
      expect(res.statusCode).toBe(200);
      expect(res.headers["access-control-allow-origin"]).toBeUndefined();
    } finally {
      await app.close();
      db.close();
    }
  });
});
