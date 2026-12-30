import fs from "node:fs";
import path from "node:path";
import { DatabaseSync } from "node:sqlite";

const txDepth = new WeakMap<DatabaseSync, number>();

export function openDatabase(databasePath: string): DatabaseSync {
  if (databasePath !== ":memory:") {
    fs.mkdirSync(path.dirname(databasePath), { recursive: true });
  }
  const db = new DatabaseSync(databasePath);
  db.exec("PRAGMA journal_mode = WAL;");
  db.exec("PRAGMA foreign_keys = ON;");
  db.exec("PRAGMA busy_timeout = 5000;");
  initSchema(db);
  return db;
}

export function initSchema(db: DatabaseSync): void {
  db.exec(`
    CREATE TABLE IF NOT EXISTS routes (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      route_no TEXT NOT NULL,
      name TEXT NOT NULL,
      type TEXT NOT NULL,
      operator TEXT NOT NULL,
      fare_vnd INTEGER NOT NULL,
      headway_min INTEGER NOT NULL,
      headway_max INTEGER NOT NULL,
      start_minutes INTEGER NOT NULL,
      end_minutes INTEGER NOT NULL,
      time_of_trip TEXT NOT NULL,
      total_trip TEXT NOT NULL,
      timetable_in TEXT NOT NULL DEFAULT '',
      timetable_out TEXT NOT NULL DEFAULT '',
      status TEXT NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
      updated_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS directions (
      id TEXT PRIMARY KEY,
      route_id INTEGER NOT NULL REFERENCES routes(id) ON DELETE CASCADE,
      direction INTEGER NOT NULL CHECK (direction IN (0, 1)),
      name TEXT NOT NULL,
      UNIQUE(route_id, direction)
    );

    CREATE TABLE IF NOT EXISTS stops (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL,
      address TEXT NOT NULL DEFAULT '',
      lat REAL NOT NULL,
      lng REAL NOT NULL,
      search_key TEXT NOT NULL,
      updated_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS stop_visits (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      direction_id TEXT NOT NULL REFERENCES directions(id) ON DELETE CASCADE,
      station_order INTEGER NOT NULL,
      stop_id INTEGER NOT NULL REFERENCES stops(id) ON DELETE RESTRICT,
      path_points TEXT NOT NULL DEFAULT '',
      length_meters REAL NOT NULL DEFAULT 0,
      UNIQUE(direction_id, station_order)
    );

    CREATE TABLE IF NOT EXISTS dataset_releases (
      version TEXT PRIMARY KEY,
      released_at TEXT NOT NULL,
      size_bytes INTEGER NOT NULL,
      sha256 TEXT NOT NULL,
      storage_key TEXT NOT NULL,
      notes TEXT NOT NULL DEFAULT '',
      rollback_from_version TEXT,
      counts_json TEXT NOT NULL,
      is_active INTEGER NOT NULL DEFAULT 0 CHECK (is_active IN (0, 1)),
      created_at TEXT NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_routes_status ON routes(status);
    CREATE INDEX IF NOT EXISTS idx_routes_route_no ON routes(route_no);
    CREATE INDEX IF NOT EXISTS idx_directions_route_id ON directions(route_id);
    CREATE INDEX IF NOT EXISTS idx_stops_search_key ON stops(search_key);
    CREATE INDEX IF NOT EXISTS idx_stop_visits_direction ON stop_visits(direction_id, station_order);
    CREATE INDEX IF NOT EXISTS idx_stop_visits_stop_id ON stop_visits(stop_id);
    CREATE INDEX IF NOT EXISTS idx_releases_active ON dataset_releases(is_active);
    CREATE UNIQUE INDEX IF NOT EXISTS idx_dataset_releases_single_active ON dataset_releases(is_active) WHERE is_active = 1;
  `);
}

export function withTransaction<T>(db: DatabaseSync, fn: () => T): T {
  const depth = txDepth.get(db) ?? 0;
  const savepointName = `sp_${depth}`;
  if (depth === 0) {
    db.exec("BEGIN IMMEDIATE");
  } else {
    db.exec(`SAVEPOINT ${savepointName}`);
  }
  txDepth.set(db, depth + 1);
  try {
    const result = fn();
    if (depth === 0) {
      db.exec("COMMIT");
    } else {
      db.exec(`RELEASE SAVEPOINT ${savepointName}`);
    }
    return result;
  } catch (error) {
    if (depth === 0) {
      db.exec("ROLLBACK");
    } else {
      db.exec(`ROLLBACK TO SAVEPOINT ${savepointName}`);
      db.exec(`RELEASE SAVEPOINT ${savepointName}`);
    }
    throw error;
  } finally {
    if (depth === 0) {
      txDepth.delete(db);
    } else {
      txDepth.set(db, depth);
    }
  }
}
