import crypto from "node:crypto";
import JSZip from "jszip";
import { describe, expect, it } from "vitest";
import { createTestContext, seedMinimalRoute } from "./helpers.js";

function sha256(buf: Buffer): string {
  return crypto.createHash("sha256").update(buf).digest("hex");
}

describe("Release publish, zip snapshot integrity & monotonic SemVer rollback", () => {
  it("publishes 1.0.0 -> 1.0.1 excluding orphan stops, serves package with ETag, and rolls back to 1.0.2", async () => {
    const ctx = await createTestContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);

      const rel100Res = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Initial release" },
      });
      expect(rel100Res.statusCode).toBe(201);
      const rel100 = rel100Res.json();
      expect(rel100.version).toBe("1.0.0");
      expect(rel100.isActive).toBe(true);
      expect(rel100.rollbackFromVersion).toBeNull();

      const zip100Res = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/1.0.0/package.zip",
      });
      expect(zip100Res.statusCode).toBe(200);
      const zip100 = await JSZip.loadAsync(zip100Res.rawPayload);
      const stops100Buf = await zip100.file("stops.json")!.async("nodebuffer");
      const dirs100Buf = await zip100.file("directions.json")!.async("nodebuffer");
      const routes100Buf = await zip100.file("routes.json")!.async("nodebuffer");

      const orphanStopRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/stops",
        headers: ctx.authHeader,
        payload: {
          name: "Trạm mồ côi",
          address: "Chưa gắn tuyến",
          lat: 10.78,
          lng: 106.7,
        },
      });
      expect(orphanStopRes.statusCode).toBe(201);
      const orphanStop = orphanStopRes.json();

      await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/routes/${seeded.routeId}`,
        headers: ctx.authHeader,
        payload: { fareVnd: 6500 },
      });

      const rel101Res = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Cập nhật giá vé tuyến 01" },
      });
      expect(rel101Res.statusCode).toBe(201);
      const rel101 = rel101Res.json();
      expect(rel101.version).toBe("1.0.1");
      expect(rel101.counts).toEqual({
        routes: 1,
        directions: 2,
        stops: 2,
        stopVisits: 4,
      });

      const pkg101Res = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/1.0.1/package.zip",
      });
      expect(pkg101Res.statusCode).toBe(200);
      expect(pkg101Res.headers.etag).toBe(`"${rel101.sha256}"`);
      expect(pkg101Res.headers["cache-control"]).toContain("immutable");
      expect(sha256(pkg101Res.rawPayload)).toBe(rel101.sha256);
      expect(pkg101Res.rawPayload.length).toBe(rel101.sizeBytes);

      const notModified = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/1.0.1/package.zip",
        headers: { "if-none-match": `"${rel101.sha256}"` },
      });
      expect(notModified.statusCode).toBe(304);

      const zip101 = await JSZip.loadAsync(pkg101Res.rawPayload);
      expect(Object.keys(zip101.files).sort()).toEqual([
        "directions.json",
        "manifest.json",
        "routes.json",
        "stops.json",
      ]);

      const stops101 = JSON.parse(await zip101.file("stops.json")!.async("string"));
      expect(stops101.map((s: { id: number }) => s.id)).not.toContain(orphanStop.id);
      const routes101 = JSON.parse(await zip101.file("routes.json")!.async("string"));
      expect(routes101[0].fareVnd).toBe(6500);

      const rollbackRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/1.0.0/rollback",
        headers: ctx.authHeader,
        payload: { notes: "Khôi phục giá vé cũ" },
      });
      expect(rollbackRes.statusCode).toBe(201);
      const rel102 = rollbackRes.json();
      expect(rel102.version).toBe("1.0.2");
      expect(rel102.isActive).toBe(true);
      expect(rel102.rollbackFromVersion).toBe("1.0.0");
      expect(rel102.notes).toBe("Khôi phục giá vé cũ");

      const latestRes = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/latest",
      });
      expect(latestRes.statusCode).toBe(200);
      expect(latestRes.json().version).toBe("1.0.2");
      expect(latestRes.json().rollbackFromVersion).toBe("1.0.0");

      const pkg102Res = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/1.0.2/package.zip",
      });
      expect(pkg102Res.statusCode).toBe(200);
      expect(sha256(pkg102Res.rawPayload)).toBe(rel102.sha256);
      expect(pkg102Res.rawPayload.length).toBe(rel102.sizeBytes);

      const zip102 = await JSZip.loadAsync(pkg102Res.rawPayload);
      const stops102Buf = await zip102.file("stops.json")!.async("nodebuffer");
      const dirs102Buf = await zip102.file("directions.json")!.async("nodebuffer");
      const routes102Buf = await zip102.file("routes.json")!.async("nodebuffer");
      const manifest102 = JSON.parse(
        await zip102.file("manifest.json")!.async("string"),
      );

      expect(stops102Buf.equals(stops100Buf)).toBe(true);
      expect(dirs102Buf.equals(dirs100Buf)).toBe(true);
      expect(routes102Buf.equals(routes100Buf)).toBe(true);

      expect(manifest102.version).toBe("1.0.2");
      expect(manifest102.releasedAt).toMatch(/[+-]\d{2}:\d{2}$/);
      expect(manifest102.files["stops.json"]).toEqual({
        sizeBytes: stops100Buf.length,
        sha256: sha256(stops100Buf),
      });
      expect(manifest102.files["directions.json"]).toEqual({
        sizeBytes: dirs100Buf.length,
        sha256: sha256(dirs100Buf),
      });
      expect(manifest102.files["routes.json"]).toEqual({
        sizeBytes: routes100Buf.length,
        sha256: sha256(routes100Buf),
      });
      expect(manifest102.sizeBytes).toBe(
        stops100Buf.length + dirs100Buf.length + routes100Buf.length,
      );

      const listRes = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/releases",
        headers: ctx.authHeader,
      });
      expect(listRes.statusCode).toBe(200);
      const history = listRes.json().items;
      expect(history.map((r: { version: string }) => r.version)).toEqual([
        "1.0.2",
        "1.0.1",
        "1.0.0",
      ]);
      expect(history.map((r: { isActive: boolean }) => r.isActive)).toEqual([
        true,
        false,
        false,
      ]);

      const minorRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "minor" },
      });
      expect(minorRes.statusCode).toBe(201);
      expect(minorRes.json().version).toBe("1.1.0");

      const majorRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "major" },
      });
      expect(majorRes.statusCode).toBe(201);
      expect(majorRes.json().version).toBe("2.0.0");

      const missingRollback = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/9.9.9/rollback",
        headers: ctx.authHeader,
      });
      expect(missingRollback.statusCode).toBe(404);
    } finally {
      await ctx.close();
    }
  });

  it("serializes concurrent publishRelease calls into distinct sequential versions with valid SHA-256 and enforces single-active DB index", async () => {
    const ctx = await createTestContext();
    try {
      await seedMinimalRoute(ctx.db);

      const initRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Initial 1.0.0" },
      });
      expect(initRes.statusCode).toBe(201);
      expect(initRes.json().version).toBe("1.0.0");

      const [resA, resB] = await Promise.all([
        ctx.app.inject({
          method: "POST",
          url: "/api/admin/releases/publish",
          headers: ctx.authHeader,
          payload: { bump: "patch", notes: "Concurrent A" },
        }),
        ctx.app.inject({
          method: "POST",
          url: "/api/admin/releases/publish",
          headers: ctx.authHeader,
          payload: { bump: "patch", notes: "Concurrent B" },
        }),
      ]);

      expect(resA.statusCode).toBe(201);
      expect(resB.statusCode).toBe(201);

      const relA = resA.json();
      const relB = resB.json();
      const versions = [relA.version, relB.version].sort();
      expect(versions).toEqual(["1.0.1", "1.0.2"]);

      for (const rel of [relA, relB]) {
        const pkgRes = await ctx.app.inject({
          method: "GET",
          url: `/api/releases/${rel.version}/package.zip`,
        });
        expect(pkgRes.statusCode).toBe(200);
        expect(sha256(pkgRes.rawPayload)).toBe(rel.sha256);
        expect(pkgRes.rawPayload.length).toBe(rel.sizeBytes);
      }

      const listRes = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/releases",
        headers: ctx.authHeader,
      });
      const activeReleases = listRes
        .json()
        .items.filter((r: { isActive: boolean }) => r.isActive);
      expect(activeReleases).toHaveLength(1);
      expect(activeReleases[0].version).toBe("1.0.2");

      await expect(
        ctx.db.execute(
          `INSERT INTO dataset_releases (
            version, released_at, size_bytes, sha256, storage_key,
            notes, rollback_from_version, counts_json, is_active, created_at
          ) VALUES ('9.9.9', '2026-12-31T00:00:00+07:00', 10, 'abc', 'baseline-9.9.9.zip', '', NULL, '{}', 1, '2026-12-31T00:00:00.000Z')`,
        ),
      ).rejects.toThrow();
    } finally {
      await ctx.close();
    }
  });

  it("recovers cleanly when an orphaned zip exists in storage without a matching DB release row", async () => {
    const ctx = await createTestContext();
    try {
      await seedMinimalRoute(ctx.db);

      const stalePayload = Buffer.from("stale-orphan-zip-bytes");
      await ctx.storage.save("baseline-1.0.0.zip", stalePayload);
      expect(await ctx.storage.read("baseline-1.0.0.zip")).not.toBeNull();

      const pubRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Recover over stale orphan asset" },
      });
      expect(pubRes.statusCode).toBe(201);
      const published = pubRes.json();
      expect(published.version).toBe("1.0.0");

      const storedAfter = await ctx.storage.read("baseline-1.0.0.zip");
      expect(storedAfter).not.toBeNull();
      expect(storedAfter!.equals(stalePayload)).toBe(false);
      expect(sha256(storedAfter!)).toBe(published.sha256);
    } finally {
      await ctx.close();
    }
  });

  it("rejects rollbackRelease before unzipping when the stored archive fails SHA-256 verification", async () => {
    const ctx = await createTestContext();
    try {
      await seedMinimalRoute(ctx.db);

      const pub100 = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Initial 1.0.0" },
      });
      expect(pub100.statusCode).toBe(201);

      const pub101 = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Second 1.0.1" },
      });
      expect(pub101.statusCode).toBe(201);

      const tamperedZip = new JSZip();
      tamperedZip.file("stops.json", "[]");
      tamperedZip.file("directions.json", "[]");
      tamperedZip.file("routes.json", "[]");
      const tamperedBuf = await tamperedZip.generateAsync({ type: "nodebuffer" });
      await ctx.storage.save("baseline-1.0.0.zip", tamperedBuf);

      const rollbackRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/1.0.0/rollback",
        headers: ctx.authHeader,
        payload: { notes: "Attempt rollback on tampered archive" },
      });
      expect(rollbackRes.statusCode).toBe(500);
      expect(rollbackRes.json()).toMatchObject({
        error: "RELEASE_PACKAGE_CORRUPTED",
      });

      const latestRes = await ctx.app.inject({
        method: "GET",
        url: "/api/releases/latest",
      });
      expect(latestRes.statusCode).toBe(200);
      expect(latestRes.json().version).toBe("1.0.1");
    } finally {
      await ctx.close();
    }
  });
});
