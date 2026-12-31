import path from "node:path";
import { describe, expect, it } from "vitest";
import { buildApp, bootstrapServer, resolveCorsOrigin } from "../src/app.js";
import {
  BACKEND_ROOT,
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
          ADMIN_PASSWORD: `  ${DEFAULT_ADMIN_PASSWORD}  `,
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

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "strong-prod-password",
          SESSION_SECRET: `  ${DEFAULT_SESSION_SECRET}  `,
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

    const db = await openDatabase(":memory:");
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
      await db.close();
    }
  });

  it("parses Turso, GitHub Storage, Pages, and AUTO_SEED_ON_START config with strict validation", () => {
    const defaults = loadConfig({}, {});
    expect(defaults.tursoDatabaseUrl).toBeUndefined();
    expect(defaults.tursoAuthToken).toBeUndefined();
    expect(defaults.githubStorageRepo).toBeUndefined();
    expect(defaults.githubStorageToken).toBeUndefined();
    expect(defaults.githubPagesBranch).toBe("gh-pages");
    expect(defaults.githubPagesCname).toBeUndefined();
    expect(defaults.autoSeedOnStart).toBe(false);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "strong-prod-password",
          SESSION_SECRET: "strong-prod-secret",
          TURSO_DATABASE_URL: "libsql://travelgo-prod.turso.io",
        },
      ),
    ).toThrow(/TURSO_AUTH_TOKEN/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "strong-prod-password",
          SESSION_SECRET: "strong-prod-secret",
          TURSO_DATABASE_URL: "https://travelgo-prod.turso.io",
        },
      ),
    ).toThrow(/TURSO_AUTH_TOKEN/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "strong-prod-password",
          SESSION_SECRET: "strong-prod-secret",
          TURSO_DATABASE_URL: "wss://travelgo-prod.turso.io",
        },
      ),
    ).toThrow(/TURSO_AUTH_TOKEN/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "strong-prod-password",
          SESSION_SECRET: "strong-prod-secret",
          TURSO_DATABASE_URL: "http://travelgo-prod.turso.io",
          TURSO_AUTH_TOKEN: "turso-jwt-token",
        },
      ),
    ).toThrow(/TURSO_DATABASE_URL/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "strong-prod-password",
          SESSION_SECRET: "strong-prod-secret",
          TURSO_DATABASE_URL: "ws://travelgo-prod.turso.io",
          TURSO_AUTH_TOKEN: "turso-jwt-token",
        },
      ),
    ).toThrow(/TURSO_DATABASE_URL/);

    const tursoProd = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "strong-prod-password",
        SESSION_SECRET: "strong-prod-secret",
        TURSO_DATABASE_URL: "libsql://travelgo-prod.turso.io",
        TURSO_AUTH_TOKEN: "turso-jwt-token",
        AUTO_SEED_ON_START: "true",
      },
    );
    expect(tursoProd.tursoDatabaseUrl).toBe("libsql://travelgo-prod.turso.io");
    expect(tursoProd.tursoAuthToken).toBe("turso-jwt-token");
    expect(tursoProd.autoSeedOnStart).toBe(true);

    expect(() =>
      loadConfig({}, { GITHUB_STORAGE_REPO: "phantatdung233/TravelGo" }),
    ).toThrow(/GITHUB_STORAGE_TOKEN/);

    expect(() =>
      loadConfig({}, { GITHUB_STORAGE_TOKEN: "ghp_test_token" }),
    ).toThrow(/GITHUB_STORAGE_REPO/);

    expect(() =>
      loadConfig(
        {},
        {
          GITHUB_STORAGE_REPO: "invalid-repo-without-slash",
          GITHUB_STORAGE_TOKEN: "ghp_test_token",
        },
      ),
    ).toThrow(/GITHUB_STORAGE_REPO/);

    const ghConfig = loadConfig(
      {},
      {
        GITHUB_STORAGE_REPO: "phantatdung233/TravelGo",
        GITHUB_STORAGE_TOKEN: "ghp_test_token",
        GITHUB_PAGES_BRANCH: "pages-data",
        GITHUB_PAGES_CNAME: "data.travelgo.example",
      },
    );
    expect(ghConfig.githubStorageRepo).toBe("phantatdung233/TravelGo");
    expect(ghConfig.githubStorageToken).toBe("ghp_test_token");
    expect(ghConfig.githubPagesBranch).toBe("pages-data");
    expect(ghConfig.githubPagesCname).toBe("data.travelgo.example");
  });

  it("enforces minimum 16-character ADMIN_PASSWORD and SESSION_SECRET in production", () => {
    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "123456789012345",
          SESSION_SECRET: "1234567890123456",
        },
      ),
    ).toThrow(/ADMIN_PASSWORD.*16/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "   short-pass   ",
          SESSION_SECRET: "1234567890123456",
        },
      ),
    ).toThrow(/ADMIN_PASSWORD.*16/);

    expect(() =>
      loadConfig(
        {},
        {
          NODE_ENV: "production",
          ADMIN_PASSWORD: "1234567890123456",
          SESSION_SECRET: "abcdefghijklmno",
        },
      ),
    ).toThrow(/SESSION_SECRET.*16/);

    const validProd = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "1234567890123456",
        SESSION_SECRET: "abcdefghijklmnop",
      },
    );
    expect(validProd.adminPassword).toBe("1234567890123456");
    expect(validProd.sessionSecret).toBe("abcdefghijklmnop");

    const devShort = loadConfig(
      {},
      {
        NODE_ENV: "development",
        ADMIN_PASSWORD: "dev-pass",
        SESSION_SECRET: "dev-secret",
      },
    );
    expect(devShort.adminPassword).toBe("dev-pass");
    expect(devShort.sessionSecret).toBe("dev-secret");
  });

  it("parses ADMIN_WEB_DIST_DIR and TRUST_PROXY with production-safe defaults", () => {
    const devDefaults = loadConfig({}, {});
    expect(devDefaults.adminWebDistDir).toBeUndefined();
    expect(devDefaults.trustProxy).toBe(false);

    const relativeDist = loadConfig(
      {},
      {
        ADMIN_WEB_DIST_DIR: "../admin-web/dist",
        TRUST_PROXY: "true",
      },
    );
    expect(relativeDist.adminWebDistDir).toBe(
      path.resolve(BACKEND_ROOT, "../admin-web/dist"),
    );
    expect(relativeDist.trustProxy).toBe(true);

    const absoluteDist = loadConfig(
      {},
      {
        ADMIN_WEB_DIST_DIR: "/app/public",
      },
    );
    expect(absoluteDist.adminWebDistDir).toBe("/app/public");

    const prodDefaults = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "strong-prod-password",
        SESSION_SECRET: "strong-prod-secret",
      },
    );
    expect(prodDefaults.trustProxy).toBe(1);

    const prodExplicitHops = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "strong-prod-password",
        SESSION_SECRET: "strong-prod-secret",
        TRUST_PROXY: "2",
      },
    );
    expect(prodExplicitHops.trustProxy).toBe(2);

    const prodExplicitCidr = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "strong-prod-password",
        SESSION_SECRET: "strong-prod-secret",
        TRUST_PROXY: "127.0.0.1",
      },
    );
    expect(prodExplicitCidr.trustProxy).toBe("127.0.0.1");

    const prodExplicitTrustFalse = loadConfig(
      {},
      {
        NODE_ENV: "production",
        ADMIN_PASSWORD: "strong-prod-password",
        SESSION_SECRET: "strong-prod-secret",
        TRUST_PROXY: "false",
      },
    );
    expect(prodExplicitTrustFalse.trustProxy).toBe(false);
  });

  it("reuses an already-loaded AppConfig in bootstrapServer without re-running loadConfig and returns config", async () => {
    const devConfig = loadConfig(
      {
        databasePath: ":memory:",
        corsOrigin: "http://localhost:5173",
      },
      {
        NODE_ENV: "development",
        ADMIN_PASSWORD: "dev-short",
        SESSION_SECRET: "dev-short",
      },
    );

    const previousNodeEnv = process.env.NODE_ENV;
    process.env.NODE_ENV = "production";
    try {
      const result = await bootstrapServer({
        config: devConfig,
        releaseStorage: new InMemoryReleaseStorage(),
      });
      try {
        expect(result.config).toBe(devConfig);
        const health = await result.app.inject({ method: "GET", url: "/health" });
        expect(health.statusCode).toBe(200);
      } finally {
        await result.app.close();
      }
    } finally {
      if (previousNodeEnv === undefined) {
        delete process.env.NODE_ENV;
      } else {
        process.env.NODE_ENV = previousNodeEnv;
      }
    }
  });
});
