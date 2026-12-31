import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { afterEach, describe, expect, it } from "vitest";
import { openDatabase, resolveDatabaseTarget } from "../src/db/database.js";
import { TransitService } from "../src/services/transitService.js";

describe("Async libSQL / Turso SqlDatabase seam", () => {
  const tempDirs: string[] = [];

  afterEach(async () => {
    for (const dir of tempDirs.splice(0)) {
      await fs.rm(dir, { recursive: true, force: true });
    }
  });

  it("resolves :memory:, local file paths, file: URIs, and remote Turso libsql:// URLs", () => {
    expect(resolveDatabaseTarget(":memory:")).toEqual({
      url: ":memory:",
      isRemote: false,
      isInMemory: true,
      localFilePath: null,
    });

    const localTarget = resolveDatabaseTarget({
      databasePath: "/tmp/travelgo test/db.sqlite",
    });
    expect(localTarget.isRemote).toBe(false);
    expect(localTarget.isInMemory).toBe(false);
    expect(localTarget.localFilePath).toBe("/tmp/travelgo test/db.sqlite");
    expect(localTarget.url).toBe("file:///tmp/travelgo%20test/db.sqlite");

    const tursoTarget = resolveDatabaseTarget({
      databasePath: "/tmp/ignored.db",
      tursoDatabaseUrl: "libsql://travelgo-prod.turso.io",
      tursoAuthToken: "jwt-token",
    });
    expect(tursoTarget).toEqual({
      url: "libsql://travelgo-prod.turso.io",
      authToken: "jwt-token",
      isRemote: true,
      isInMemory: false,
      localFilePath: null,
    });
  });

  it("enforces PRAGMA foreign_keys (CASCADE and RESTRICT) and rolls back failed transactions atomically", async () => {
    const db = await openDatabase(":memory:");
    try {
      const fk = await db.queryOne<{ foreign_keys: number }>("PRAGMA foreign_keys");
      expect(fk?.foreign_keys).toBe(1);

      const now = new Date().toISOString();

      // Transaction commits route + directions + stop + visit atomically.
      const { routeId, stopId, dirId } = await db.withTransaction(async (tx) => {
        const stopRes = await tx.execute(
          `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
           VALUES (?, ?, ?, ?, ?, ?)`,
          ["Bến Thành", "Q1", 10.7721, 106.6983, "ben thanh q1", now],
        );
        const routeRes = await tx.execute(
          `INSERT INTO routes (
            route_no, name, type, operator, fare_vnd,
            headway_min, headway_max, start_minutes, end_minutes,
            time_of_trip, total_trip, timetable_in, timetable_out, status, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?)`,
          ["01", "Test", "Phổ thông", "Op", 5000, 10, 15, 300, 1200, "30", "10", "", "", now],
        );
        const rId = Number(routeRes.lastInsertRowid);
        const sId = Number(stopRes.lastInsertRowid);
        const dId = `R${rId}:0`;

        await tx.batch([
          {
            sql: "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, 0, ?)",
            args: [dId, rId, "Dir 0"],
          },
          {
            sql: `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
                  VALUES (?, 1, ?, '', 0)`,
            args: [dId, sId],
          },
        ]);

        return { routeId: rId, stopId: sId, dirId: dId };
      });

      // ON DELETE RESTRICT prevents deleting referenced stop directly in SQLite.
      await expect(
        db.execute("DELETE FROM stops WHERE id = ?", [stopId]),
      ).rejects.toThrow();

      // Failed transaction rolls back cleanly.
      await expect(
        db.withTransaction(async (tx) => {
          await tx.execute(
            `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
             VALUES (?, ?, ?, ?, ?, ?)`,
            ["Temp Stop", "", 10.77, 106.69, "temp stop", now],
          );
          throw new Error("Force rollback");
        }),
      ).rejects.toThrow("Force rollback");

      const stopsAfterRollback = await db.queryAll<{ name: string }>(
        "SELECT name FROM stops",
      );
      expect(stopsAfterRollback.map((s) => s.name)).toEqual(["Bến Thành"]);

      // Nested savepoint rolls back inner write while keeping outer transaction alive.
      await db.withTransaction(async (outerTx) => {
        await outerTx.execute(
          `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
           VALUES (?, ?, ?, ?, ?, ?)`,
          ["Outer Kept", "", 10.77, 106.69, "outer kept", now],
        );
        await expect(
          outerTx.withTransaction(async (innerTx) => {
            await innerTx.execute(
              `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
               VALUES (?, ?, ?, ?, ?, ?)`,
              ["Inner Rolled Back", "", 10.77, 106.69, "inner rolled back", now],
            );
            throw new Error("Inner boom");
          }),
        ).rejects.toThrow("Inner boom");
      });

      const stopsAfterNested = await db.queryAll<{ name: string }>(
        "SELECT name FROM stops ORDER BY id ASC",
      );
      expect(stopsAfterNested.map((s) => s.name)).toEqual(["Bến Thành", "Outer Kept"]);

      // ON DELETE CASCADE deletes directions & stop_visits when route is deleted.
      await db.execute("DELETE FROM routes WHERE id = ?", [routeId]);
      const dirLeft = await db.queryOne("SELECT id FROM directions WHERE id = ?", [dirId]);
      expect(dirLeft).toBeUndefined();

      // Now stop is unreferenced and can be deleted.
      const delStop = await db.execute("DELETE FROM stops WHERE id = ?", [stopId]);
      expect(delStop.changes).toBe(1);
    } finally {
      await db.close();
    }
  });

  it("persists local SQLite file across reopen and handles concurrent :memory: transactions cleanly", async () => {
    const tmpDir = await fs.mkdtemp(path.join(os.tmpdir(), "travelgo-db-test-"));
    tempDirs.push(tmpDir);
    const dbFile = path.join(tmpDir, "nested", "travelgo.db");

    const fileDb1 = await openDatabase(dbFile);
    try {
      await fileDb1.execute(
        `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
         VALUES (?, ?, ?, ?, ?, ?)`,
        ["Persisted Stop", "Q1", 10.77, 106.69, "persisted stop q1", new Date().toISOString()],
      );
    } finally {
      await fileDb1.close();
    }

    const fileDb2 = await openDatabase(dbFile);
    try {
      const row = await fileDb2.queryOne<{ name: string }>(
        "SELECT name FROM stops WHERE name = ?",
        ["Persisted Stop"],
      );
      expect(row?.name).toBe("Persisted Stop");

      // Concurrent transactions & reads on file-backed SQLite serialize safely without collisions.
      const now = new Date().toISOString();
      await Promise.all([
        fileDb2.withTransaction(async (tx) => {
          await new Promise((r) => setTimeout(r, 15));
          await tx.execute(
            `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
             VALUES (?, '', 10.77, 106.69, 'file-tx1', ?)`,
            ["FileTx1", now],
          );
        }),
        fileDb2.withTransaction(async (tx) => {
          await tx.execute(
            `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
             VALUES (?, '', 10.77, 106.69, 'file-tx2', ?)`,
            ["FileTx2", now],
          );
        }),
        fileDb2.queryAll("SELECT * FROM stops"),
      ]);
      const persistedNames = await fileDb2.queryAll<{ name: string }>(
        "SELECT name FROM stops ORDER BY name ASC",
      );
      expect(persistedNames.map((s) => s.name)).toEqual([
        "FileTx1",
        "FileTx2",
        "Persisted Stop",
      ]);
    } finally {
      await fileDb2.close();
    }

    // Concurrent transactions & reads on :memory: serialize safely without TRANSACTION_ACTIVE errors.
    const memDb = await openDatabase(":memory:");
    try {
      const now = new Date().toISOString();
      await Promise.all([
        memDb.withTransaction(async (tx) => {
          await new Promise((r) => setTimeout(r, 15));
          await tx.execute(
            `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
             VALUES (?, '', 10.77, 106.69, 'tx1', ?)`,
            ["Tx1", now],
          );
        }),
        memDb.withTransaction(async (tx) => {
          await tx.execute(
            `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
             VALUES (?, '', 10.77, 106.69, 'tx2', ?)`,
            ["Tx2", now],
          );
        }),
        memDb.queryAll("SELECT * FROM stops"),
      ]);
      const all = await memDb.queryAll<{ name: string }>(
        "SELECT name FROM stops ORDER BY name ASC",
      );
      expect(all.map((s) => s.name)).toEqual(["Tx1", "Tx2"]);
    } finally {
      await memDb.close();
    }
  });

  it("deleteRoute removes stop_visits and directions explicitly even if PRAGMA foreign_keys = OFF", async () => {
    const db = await openDatabase(":memory:");
    try {
      const transit = new TransitService(db);
      const stopA = await transit.createStop({
        name: "Trạm A",
        address: "Q1",
        lat: 10.77,
        lng: 106.69,
      });
      const stopB = await transit.createStop({
        name: "Trạm B",
        address: "Q3",
        lat: 10.78,
        lng: 106.7,
      });
      const route = await transit.createRoute({
        routeNo: "99",
        name: "Test Route",
        type: "Phổ thông",
        operator: "Op",
        fareVnd: 5000,
        headwayMin: 10,
        headwayMax: 15,
        startMinutes: 300,
        endMinutes: 1200,
        timeOfTrip: "30",
        totalTrip: "50",
        timetableIn: "",
        timetableOut: "",
        status: "DRAFT",
      });
      await transit.replaceDirectionVisits(`R${route.id}:0`, [
        { stopId: stopA.id, pathPoints: "" },
        { stopId: stopB.id, pathPoints: "106.69,10.77 106.7,10.78" },
      ]);

      // Simulate stateless remote Hrana stream where foreign_keys defaults OFF.
      await db.execute("PRAGMA foreign_keys = OFF;");
      await transit.deleteRoute(route.id);

      const remainingDirs = await db.queryAll(
        "SELECT id FROM directions WHERE route_id = ?",
        [route.id],
      );
      const remainingVisits = await db.queryAll(
        "SELECT id FROM stop_visits WHERE direction_id LIKE ?",
        [`R${route.id}:%`],
      );
      expect(remainingDirs).toHaveLength(0);
      expect(remainingVisits).toHaveLength(0);
    } finally {
      await db.close();
    }
  });
});
