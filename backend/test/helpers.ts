import type { FastifyInstance } from "fastify";
import { buildApp } from "../src/app.js";
import { loadConfig, type AppConfig } from "../src/config.js";
import { openDatabase, type SqlDatabase } from "../src/db/database.js";
import { seedBaseline } from "../src/seed/seedBaseline.js";
import type { RoadRoutingClient } from "../src/services/routingSnapService.js";
import {
  InMemoryReleaseStorage,
  type ReleaseStorage,
} from "../src/storage/releaseStorage.js";

export const TEST_ADMIN_PASSWORD = "test-super-secret-password";
export const TEST_SESSION_SECRET = "test-session-signing-secret";

export interface TestContext {
  app: FastifyInstance;
  db: SqlDatabase;
  storage: ReleaseStorage;
  config: AppConfig;
  authHeader: { authorization: string };
  close: () => Promise<void>;
}

export async function createTestContext(options: {
  seed?: boolean;
  storage?: ReleaseStorage;
  roadRoutingClient?: RoadRoutingClient;
} = {}): Promise<TestContext> {
  const config = loadConfig({
    databasePath: ":memory:",
    adminPassword: TEST_ADMIN_PASSWORD,
    sessionSecret: TEST_SESSION_SECRET,
    corsOrigin: "http://localhost:5173",
  });
  const db = await openDatabase(":memory:");
  const storage = options.storage ?? new InMemoryReleaseStorage();

  if (options.seed) {
    await seedBaseline(db, storage, config.seedRawDir);
  }

  const app = await buildApp({
    config,
    db,
    releaseStorage: storage,
    roadRoutingClient: options.roadRoutingClient,
  });

  return {
    app,
    db,
    storage,
    config,
    authHeader: { authorization: `Bearer ${TEST_ADMIN_PASSWORD}` },
    close: async () => {
      await app.close();
      await db.close();
    },
  };
}

/**
 * Seeds a minimal valid 1-route dataset (2 directions, 2 stops, 4 visits)
 * for fast CRUD/validation tests without parsing all 4.8 MB of raw files each time.
 */
export async function seedMinimalRoute(db: SqlDatabase): Promise<{
  routeId: number;
  stopAId: number;
  stopBId: number;
  dir0Id: string;
  dir1Id: string;
}> {
  const now = new Date().toISOString();
  return db.withTransaction(async (tx) => {
    const stopA = await tx.execute(
      `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
       VALUES (?, ?, ?, ?, ?, ?)`,
      ["Bến Thành", "Quận 1", 10.7721, 106.6983, "ben thanh quan 1", now],
    );
    const stopB = await tx.execute(
      `INSERT INTO stops (name, address, lat, lng, search_key, updated_at)
       VALUES (?, ?, ?, ?, ?, ?)`,
      ["Chợ Lớn", "Quận 5", 10.7512, 106.6525, "cho lon quan 5", now],
    );

    const stopAId = Number(stopA.lastInsertRowid);
    const stopBId = Number(stopB.lastInsertRowid);

    const route = await tx.execute(
      `INSERT INTO routes (
        route_no, name, type, operator, fare_vnd,
        headway_min, headway_max, start_minutes, end_minutes,
        time_of_trip, total_trip, timetable_in, timetable_out, status, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?)`,
      [
        "01",
        "Bến Thành - Chợ Lớn",
        "Phổ thông - Có trợ giá",
        "Công ty Xe khách Sài Gòn",
        5000,
        10,
        15,
        300,
        1230,
        "35",
        "120",
        "18000,18600",
        "18000,18600",
        now,
      ],
    );

    const routeId = Number(route.lastInsertRowid);
    const dir0Id = `R${routeId}:0`;
    const dir1Id = `R${routeId}:1`;

    await tx.batch([
      {
        sql: "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, 0, ?)",
        args: [dir0Id, routeId, "Bến Thành → Chợ Lớn"],
      },
      {
        sql: "INSERT INTO directions (id, route_id, direction, name) VALUES (?, ?, 1, ?)",
        args: [dir1Id, routeId, "Chợ Lớn → Bến Thành"],
      },
      {
        sql: `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
              VALUES (?, ?, ?, ?, ?)`,
        args: [dir0Id, 1, stopAId, "", 0],
      },
      {
        sql: `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
              VALUES (?, ?, ?, ?, ?)`,
        args: [
          dir0Id,
          2,
          stopBId,
          "106.6983,10.7721 106.675,10.761 106.6525,10.7512",
          5500,
        ],
      },
      {
        sql: `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
              VALUES (?, ?, ?, ?, ?)`,
        args: [dir1Id, 1, stopBId, "", 0],
      },
      {
        sql: `INSERT INTO stop_visits (direction_id, station_order, stop_id, path_points, length_meters)
              VALUES (?, ?, ?, ?, ?)`,
        args: [
          dir1Id,
          2,
          stopAId,
          "106.6525,10.7512 106.675,10.761 106.6983,10.7721",
          5500,
        ],
      },
    ]);

    return { routeId, stopAId, stopBId, dir0Id, dir1Id };
  });
}
