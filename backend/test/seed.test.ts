import crypto from "node:crypto";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import JSZip from "jszip";
import { afterEach, describe, expect, it } from "vitest";
import { buildApp } from "../src/app.js";
import { loadConfig } from "../src/config.js";
import { openDatabase } from "../src/db/database.js";
import { seedBaseline } from "../src/seed/seedBaseline.js";
import { LocalDiskReleaseStorage } from "../src/storage/releaseStorage.js";
import { createTestContext } from "./helpers.js";

const EXPECTED_COUNTS = {
  routes: 118,
  directions: 236,
  stops: 4279,
  stopVisits: 9888,
};

describe("Baseline seed & public release endpoints", () => {
  const tempDirs: string[] = [];

  afterEach(async () => {
    for (const dir of tempDirs.splice(0)) {
      await fs.rm(dir, { recursive: true, force: true });
    }
  });

  it("returns 404 NO_ACTIVE_RELEASE when database has no release yet", async () => {
    const ctx = await createTestContext({ seed: false });
    try {
      const health = await ctx.app.inject({ method: "GET", url: "/health" });
      expect(health.statusCode).toBe(200);
      expect(health.json()).toEqual({ status: "ok", activeVersion: null });

      const latest = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/latest",
      });
      expect(latest.statusCode).toBe(404);
      expect(latest.json()).toMatchObject({ error: "NO_ACTIVE_RELEASE" });
    } finally {
      await ctx.close();
    }
  });

  it("seeds exact 118-route baseline idempotently to SQLite + LocalDiskReleaseStorage and publishes 1.0.0", async () => {
    const tmpDir = await fs.mkdtemp(path.join(os.tmpdir(), "travelgo-seed-test-"));
    tempDirs.push(tmpDir);

    const dbPath = path.join(tmpDir, "travelgo.db");
    const releasesDir = path.join(tmpDir, "releases");
    const config = loadConfig({ databasePath: dbPath, releasesDir });

    const db = await openDatabase(dbPath);
    const storage = new LocalDiskReleaseStorage(releasesDir);

    try {
      const firstRun = await seedBaseline(db, storage, config.seedRawDir);
      expect(firstRun).toEqual({
        seededData: true,
        publishedInitialRelease: true,
        activeVersion: "1.0.0",
        counts: EXPECTED_COUNTS,
      });

      // Running seed a second time is strictly idempotent.
      const secondRun = await seedBaseline(db, storage, config.seedRawDir);
      expect(secondRun).toEqual({
        seededData: false,
        publishedInitialRelease: false,
        activeVersion: "1.0.0",
        counts: EXPECTED_COUNTS,
      });

      const app = await buildApp({ config, db, releaseStorage: storage });
      try {
        const healthRes = await app.inject({ method: "GET", url: "/health" });
        expect(healthRes.statusCode).toBe(200);
        expect(healthRes.json()).toEqual({ status: "ok", activeVersion: "1.0.0" });

        const latestRes = await app.inject({
          method: "GET",
          url: "/api/releases/latest",
        });
        expect(latestRes.statusCode).toBe(200);
        const latest = latestRes.json();
        expect(latest.version).toBe("1.0.0");
        expect(latest.url).toBe("/api/releases/1.0.0/package.zip");
        expect(latest.rollbackFromVersion).toBeNull();
        expect(latest.counts).toEqual(EXPECTED_COUNTS);
        expect(latest.sha256).toMatch(/^[0-9a-f]{64}$/);
        expect(latest.sizeBytes).toBeGreaterThan(500_000);

        const pkgRes = await app.inject({
          method: "GET",
          url: latest.url,
        });
        expect(pkgRes.statusCode).toBe(200);
        expect(pkgRes.headers["content-type"]).toBe("application/zip");
        expect(pkgRes.headers.etag).toBe(`"${latest.sha256}"`);

        const zipBuffer = pkgRes.rawPayload;
        expect(zipBuffer.length).toBe(latest.sizeBytes);
        expect(crypto.createHash("sha256").update(zipBuffer).digest("hex")).toBe(
          latest.sha256,
        );

        const zip = await JSZip.loadAsync(zipBuffer);
        expect(Object.keys(zip.files).sort()).toEqual([
          "directions.json",
          "manifest.json",
          "routes.json",
          "stops.json",
        ]);

        const manifest = JSON.parse(await zip.file("manifest.json")!.async("string"));
        expect(manifest.version).toBe("1.0.0");
        expect(manifest.counts).toEqual(EXPECTED_COUNTS);
        expect(manifest.sizeBytes).toBe(
          manifest.files["stops.json"].sizeBytes +
            manifest.files["directions.json"].sizeBytes +
            manifest.files["routes.json"].sizeBytes,
        );
      } finally {
        await app.close();
      }
    } finally {
      await db.close();
    }
  });
});
