import { describe, expect, it } from "vitest";
import { buildApp } from "../src/app.js";
import { loadConfig } from "../src/config.js";
import {
  openDatabase,
  type SqlDatabase,
  type SqlExecutor,
  type SqlParam,
  type SqlStatement,
} from "../src/db/database.js";
import { queryAllInChunks } from "../src/services/transit/sqlChunks.js";
import { InMemoryReleaseStorage } from "../src/storage/releaseStorage.js";
import {
  seedMinimalRoute,
  TEST_ADMIN_PASSWORD,
  TEST_SESSION_SECRET,
} from "./helpers.js";

interface RecordedSql {
  kind: "queryAll" | "queryOne" | "execute" | "batch" | "transaction";
  sql: string;
}

function wrapExecutor(
  executor: SqlExecutor,
  log: RecordedSql[],
): SqlExecutor {
  return {
    queryAll<T = Record<string, unknown>>(
      sql: string,
      args?: readonly SqlParam[],
    ): Promise<T[]> {
      log.push({ kind: "queryAll", sql });
      return executor.queryAll<T>(sql, args);
    },
    queryOne<T = Record<string, unknown>>(
      sql: string,
      args?: readonly SqlParam[],
    ): Promise<T | undefined> {
      log.push({ kind: "queryOne", sql });
      return executor.queryOne<T>(sql, args);
    },
    execute(sql: string, args?: readonly SqlParam[]) {
      log.push({ kind: "execute", sql });
      return executor.execute(sql, args);
    },
    batch(statements: readonly SqlStatement[]) {
      log.push({
        kind: "batch",
        sql: statements.map((s) => s.sql).join("; "),
      });
      return executor.batch(statements);
    },
    withTransaction<T>(fn: (tx: SqlExecutor) => Promise<T>): Promise<T> {
      log.push({ kind: "transaction", sql: "BEGIN" });
      return executor.withTransaction((innerTx) => fn(wrapExecutor(innerTx, log)));
    },
  };
}

function createRecordingDatabase(inner: SqlDatabase): {
  db: SqlDatabase;
  log: RecordedSql[];
  clear: () => void;
} {
  const log: RecordedSql[] = [];
  const wrapped = wrapExecutor(inner, log);
  const db: SqlDatabase = {
    queryAll: wrapped.queryAll.bind(wrapped),
    queryOne: wrapped.queryOne.bind(wrapped),
    execute: wrapped.execute.bind(wrapped),
    batch: wrapped.batch.bind(wrapped),
    withTransaction: wrapped.withTransaction.bind(wrapped),
    executeMultiple(sql: string) {
      return inner.executeMultiple(sql);
    },
    close() {
      return inner.close();
    },
  };
  return {
    db,
    log,
    clear: () => {
      log.length = 0;
    },
  };
}

async function createRecordedAppContext() {
  const config = loadConfig({
    databasePath: ":memory:",
    adminPassword: TEST_ADMIN_PASSWORD,
    sessionSecret: TEST_SESSION_SECRET,
    corsOrigin: "http://localhost:5173",
  });
  const rawDb = await openDatabase(":memory:");
  const recorded = createRecordingDatabase(rawDb);
  const storage = new InMemoryReleaseStorage();
  const app = await buildApp({
    config,
    db: recorded.db,
    releaseStorage: storage,
  });

  return {
    app,
    db: recorded.db,
    log: recorded.log,
    clearLog: recorded.clear,
    authHeader: { authorization: `Bearer ${TEST_ADMIN_PASSWORD}` },
    close: async () => {
      await app.close();
      await rawDb.close();
    },
  };
}

describe("Turso query efficiency contracts", () => {
  it("updateStop skips direction terminal refresh when name is unchanged and updates all affected directions in O(1) queries when name changes", async () => {
    const ctx = await createRecordedAppContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);

      const stopC = (
        await ctx.app.inject({
          method: "POST",
          url: "/api/admin/stops",
          headers: ctx.authHeader,
          payload: {
            name: "Đầm Sen",
            address: "Quận 11",
            lat: 10.768,
            lng: 106.636,
          },
        })
      ).json();

      const route2 = (
        await ctx.app.inject({
          method: "POST",
          url: "/api/admin/routes",
          headers: ctx.authHeader,
          payload: {
            routeNo: "02",
            name: "Tuyến vòng & trung gian",
            status: "DRAFT",
          },
        })
      ).json();
      const r2Dir0 = `R${route2.id}:0`;
      const r2Dir1 = `R${route2.id}:1`;

      await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/directions/${r2Dir0}/visits`,
        headers: ctx.authHeader,
        payload: {
          visits: [
            { stopId: seeded.stopBId, pathPoints: "" },
            { stopId: seeded.stopAId, pathPoints: "106.6525,10.7512 106.6983,10.7721" },
            { stopId: stopC.id, pathPoints: "106.6983,10.7721 106.636,10.768" },
          ],
        },
      });

      await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/directions/${r2Dir1}/visits`,
        headers: ctx.authHeader,
        payload: {
          visits: [
            { stopId: seeded.stopAId, pathPoints: "" },
            { stopId: stopC.id, pathPoints: "106.6983,10.7721 106.636,10.768" },
            { stopId: seeded.stopAId, pathPoints: "106.636,10.768 106.6983,10.7721" },
          ],
        },
      });

      const route3 = (
        await ctx.app.inject({
          method: "POST",
          url: "/api/admin/routes",
          headers: ctx.authHeader,
          payload: {
            routeNo: "03",
            name: "Tuyến 1 trạm",
            status: "DRAFT",
          },
        })
      ).json();
      const r3Dir0 = `R${route3.id}:0`;

      await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/directions/${r3Dir0}/visits`,
        headers: ctx.authHeader,
        payload: {
          visits: [{ stopId: seeded.stopAId, pathPoints: "" }],
        },
      });

      ctx.clearLog();
      const moveOnlyRes = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/stops/${seeded.stopAId}`,
        headers: ctx.authHeader,
        payload: {
          lat: 10.7725,
          lng: 106.6988,
          address: "Quận 1, TP.HCM",
        },
      });
      expect(moveOnlyRes.statusCode).toBe(200);
      const movedStop = moveOnlyRes.json();
      expect(movedStop.name).toBe("Bến Thành");
      expect(movedStop.lat).toBe(10.7725);
      expect(movedStop.address).toBe("Quận 1, TP.HCM");
      expect(movedStop.routeCount).toBe(5);

      const moveStopSelects = ctx.log.filter((entry) =>
        /SELECT\s+.*FROM\s+stops\b/i.test(entry.sql),
      );
      expect(moveStopSelects).toHaveLength(1);

      const moveDirUpdates = ctx.log.filter((entry) =>
        /UPDATE\s+directions\b/i.test(entry.sql),
      );
      expect(moveDirUpdates).toHaveLength(0);

      const moveTerminalRefreshSelects = ctx.log.filter(
        (entry) =>
          /FROM\s+stop_visits\b/i.test(entry.sql) &&
          !/INNER\s+JOIN\s+routes\b/i.test(entry.sql),
      );
      expect(moveTerminalRefreshSelects).toHaveLength(0);

      ctx.clearLog();
      const renameRes = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/stops/${seeded.stopAId}`,
        headers: ctx.authHeader,
        payload: {
          name: "Ga Metro Bến Thành",
        },
      });
      expect(renameRes.statusCode).toBe(200);
      expect(renameRes.json().name).toBe("Ga Metro Bến Thành");
      expect(renameRes.json().routeCount).toBe(5);

      const renameStopSelects = ctx.log.filter((entry) =>
        /SELECT\s+.*FROM\s+stops\b/i.test(entry.sql),
      );
      expect(renameStopSelects).toHaveLength(1);

      const renameTerminalSelects = ctx.log.filter(
        (entry) =>
          /FROM\s+stop_visits\b/i.test(entry.sql) &&
          !/INNER\s+JOIN\s+routes\b/i.test(entry.sql),
      );
      expect(renameTerminalSelects).toHaveLength(1);

      const renameDirUpdateOps = ctx.log.filter((entry) =>
        /UPDATE\s+directions\b/i.test(entry.sql),
      );
      expect(renameDirUpdateOps).toHaveLength(1);

      const dirNames = await Promise.all(
        [seeded.dir0Id, seeded.dir1Id, r2Dir0, r2Dir1, r3Dir0].map(async (id) => {
          const res = await ctx.app.inject({
            method: "GET",
            url: `/api/admin/directions/${id}`,
            headers: ctx.authHeader,
          });
          expect(res.statusCode).toBe(200);
          return res.json().name as string;
        }),
      );

      expect(dirNames).toEqual([
        "Ga Metro Bến Thành → Chợ Lớn",
        "Chợ Lớn → Ga Metro Bến Thành",
        "Chợ Lớn → Đầm Sen",
        "Ga Metro Bến Thành → Ga Metro Bến Thành",
        "Ga Metro Bến Thành",
      ]);
    } finally {
      await ctx.close();
    }
  });

  it("keeps GET /api/admin/routes/:id intact and executes PUT /api/admin/routes/:id without double-fetch", async () => {
    const ctx = await createRecordedAppContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);

      const getRes = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/routes/${seeded.routeId}`,
        headers: ctx.authHeader,
      });
      expect(getRes.statusCode).toBe(200);
      const original = getRes.json();
      expect(original.id).toBe(seeded.routeId);
      expect(original.routeNo).toBe("01");
      expect(original.fareVnd).toBe(5000);
      expect(original.directions).toHaveLength(2);
      expect(original.directions.map((d: { stopCount: number }) => d.stopCount)).toEqual([
        2, 2,
      ]);

      ctx.clearLog();
      const putRes = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/routes/${seeded.routeId}`,
        headers: ctx.authHeader,
        payload: { fareVnd: 7500, name: "Bến Thành - Bến xe Chợ Lớn" },
      });
      expect(putRes.statusCode).toBe(200);
      const updated = putRes.json();
      expect(updated.fareVnd).toBe(7500);
      expect(updated.name).toBe("Bến Thành - Bến xe Chợ Lớn");
      expect(updated.routeNo).toBe("01");
      expect(updated.operator).toBe("Công ty Xe khách Sài Gòn");
      expect(updated.status).toBe("PUBLISHED");
      expect(updated.directions).toHaveLength(2);

      const routeSelects = ctx.log.filter((entry) =>
        /SELECT\b[\s\S]*\bFROM\s+routes\b/i.test(entry.sql),
      );
      expect(routeSelects).toHaveLength(1);

      const directionSelects = ctx.log.filter((entry) =>
        /SELECT\b[\s\S]*\bFROM\s+directions\b/i.test(entry.sql),
      );
      expect(directionSelects).toHaveLength(1);

      const missingRes = await ctx.app.inject({
        method: "PUT",
        url: "/api/admin/routes/99999",
        headers: ctx.authHeader,
        payload: { fareVnd: 7500 },
      });
      expect(missingRes.statusCode).toBe(404);
      expect(missingRes.json()).toMatchObject({ error: "ROUTE_NOT_FOUND" });
    } finally {
      await ctx.close();
    }
  });

  it("publishRelease reads published routes, directions, stop_visits, and stops in a single pass", async () => {
    const ctx = await createRecordedAppContext();
    try {
      await seedMinimalRoute(ctx.db);

      ctx.clearLog();
      const pubRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Single-pass publish" },
      });
      expect(pubRes.statusCode).toBe(201);
      const published = pubRes.json();
      expect(published.version).toBe("1.0.0");
      expect(published.counts).toEqual({
        routes: 1,
        directions: 2,
        stops: 2,
        stopVisits: 4,
      });

      const fromRoutes = ctx.log.filter((e) =>
        /SELECT\b[\s\S]*\bFROM\s+routes\b/i.test(e.sql),
      );
      const fromDirections = ctx.log.filter((e) =>
        /SELECT\b[\s\S]*\bFROM\s+directions\b/i.test(e.sql),
      );
      const fromVisits = ctx.log.filter((e) =>
        /SELECT\b[\s\S]*\bFROM\s+stop_visits\b/i.test(e.sql),
      );
      const fromStops = ctx.log.filter((e) =>
        /SELECT\b[\s\S]*\bFROM\s+stops\b/i.test(e.sql),
      );

      expect(fromRoutes).toHaveLength(1);
      expect(fromDirections).toHaveLength(1);
      expect(fromVisits).toHaveLength(1);
      expect(fromStops).toHaveLength(1);
    } finally {
      await ctx.close();
    }
  });

  it("deleteRoute uses a single atomic batch without opening an extra transaction", async () => {
    const ctx = await createRecordedAppContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);
      ctx.clearLog();

      const delRes = await ctx.app.inject({
        method: "DELETE",
        url: `/api/admin/routes/${seeded.routeId}`,
        headers: ctx.authHeader,
      });
      expect(delRes.statusCode).toBe(200);
      expect(ctx.log.filter((e) => e.kind === "transaction")).toHaveLength(0);
      expect(ctx.log.filter((e) => e.kind === "batch")).toHaveLength(1);
    } finally {
      await ctx.close();
    }
  });

  it("validatePublishedDataset runs inside a transaction by default and queryAllInChunks splits large ID lists", async () => {
    const ctx = await createRecordedAppContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);
      ctx.clearLog();

      const valRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/validate",
        headers: ctx.authHeader,
      });
      expect(valRes.statusCode).toBe(200);
      expect(valRes.json().valid).toBe(true);
      expect(ctx.log.filter((e) => e.kind === "transaction")).toHaveLength(1);

      ctx.clearLog();
      const rows = await queryAllInChunks<{ id: number }, number>(
        ctx.db,
        [seeded.stopAId, seeded.stopBId, seeded.stopAId],
        (placeholders) => `SELECT id FROM stops WHERE id IN (${placeholders})`,
        1,
      );
      expect(rows.map((r) => r.id).sort((a, b) => a - b)).toEqual(
        [seeded.stopAId, seeded.stopBId].sort((a, b) => a - b),
      );
      expect(ctx.log.filter((e) => e.kind === "queryAll")).toHaveLength(2);
    } finally {
      await ctx.close();
    }
  });
});
