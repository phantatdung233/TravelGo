import fs from "node:fs";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import {
  createClient,
  type Client,
  type InStatement,
  type InValue,
  type ResultSet,
  type Row,
  type Transaction,
} from "@libsql/client";

export type SqlParam = InValue;

export interface SqlStatement {
  sql: string;
  args?: readonly SqlParam[];
}

export interface SqlRunResult {
  changes: number;
  lastInsertRowid: number | null;
}

export interface SqlExecutor {
  queryAll<T = Record<string, unknown>>(
    sql: string,
    args?: readonly SqlParam[],
  ): Promise<T[]>;
  queryOne<T = Record<string, unknown>>(
    sql: string,
    args?: readonly SqlParam[],
  ): Promise<T | undefined>;
  execute(sql: string, args?: readonly SqlParam[]): Promise<SqlRunResult>;
  batch(statements: readonly SqlStatement[]): Promise<SqlRunResult[]>;
  withTransaction<T>(fn: (tx: SqlExecutor) => Promise<T>): Promise<T>;
}

export interface SqlDatabase extends SqlExecutor {
  readonly isRemote: boolean;
  executeMultiple(sql: string): Promise<void>;
  close(): Promise<void>;
}

export interface OpenDatabaseOptions {
  databasePath?: string;
  tursoDatabaseUrl?: string;
  tursoAuthToken?: string;
}

export interface ResolvedDatabaseTarget {
  url: string;
  authToken?: string;
  isRemote: boolean;
  isInMemory: boolean;
  localFilePath: string | null;
}

const REMOTE_URL_SCHEME_REGEX = /^(?:libsql|https|http|ws|wss):\/\//i;

function toPlainRow<T>(row: Row): T {
  return { ...row } as unknown as T;
}

function toRunResult(rs: ResultSet): SqlRunResult {
  return {
    changes: rs.rowsAffected,
    lastInsertRowid:
      rs.lastInsertRowid !== undefined ? Number(rs.lastInsertRowid) : null,
  };
}

function toInStatement(sql: string, args?: readonly SqlParam[]): InStatement {
  if (!args || args.length === 0) {
    return sql;
  }
  return { sql, args: [...args] };
}

export function resolveDatabaseTarget(
  target: string | OpenDatabaseOptions,
): ResolvedDatabaseTarget {
  const options: OpenDatabaseOptions =
    typeof target === "string" ? { databasePath: target } : target;

  const rawTurso = options.tursoDatabaseUrl?.trim();
  const rawSource = rawTurso && rawTurso.length > 0
    ? rawTurso
    : (options.databasePath?.trim() || ":memory:");
  const authToken = options.tursoAuthToken?.trim() || undefined;

  if (rawSource === ":memory:" || rawSource === "file::memory:") {
    return {
      url: ":memory:",
      isRemote: false,
      isInMemory: true,
      localFilePath: null,
    };
  }

  if (REMOTE_URL_SCHEME_REGEX.test(rawSource)) {
    return {
      url: rawSource,
      ...(authToken ? { authToken } : {}),
      isRemote: true,
      isInMemory: false,
      localFilePath: null,
    };
  }

  if (rawSource.startsWith("file:")) {
    let localFilePath: string | null = null;
    if (rawSource.startsWith("file://")) {
      localFilePath = fileURLToPath(rawSource);
    } else {
      const bare = rawSource.slice("file:".length);
      if (bare && !bare.startsWith(":memory:")) {
        localFilePath = path.resolve(bare);
      }
    }
    return {
      url: rawSource,
      ...(authToken ? { authToken } : {}),
      isRemote: false,
      isInMemory: false,
      localFilePath,
    };
  }

  const absPath = path.resolve(rawSource);
  return {
    url: pathToFileURL(absPath).href,
    isRemote: false,
    isInMemory: false,
    localFilePath: absPath,
  };
}

class LibsqlTransactionExecutor implements SqlExecutor {
  constructor(
    private readonly tx: Transaction,
    private readonly depth: number,
  ) {}

  async queryAll<T = Record<string, unknown>>(
    sql: string,
    args?: readonly SqlParam[],
  ): Promise<T[]> {
    const rs = await this.tx.execute(toInStatement(sql, args));
    return rs.rows.map((row) => toPlainRow<T>(row));
  }

  async queryOne<T = Record<string, unknown>>(
    sql: string,
    args?: readonly SqlParam[],
  ): Promise<T | undefined> {
    const rs = await this.tx.execute(toInStatement(sql, args));
    const first = rs.rows[0];
    return first ? toPlainRow<T>(first) : undefined;
  }

  async execute(sql: string, args?: readonly SqlParam[]): Promise<SqlRunResult> {
    const rs = await this.tx.execute(toInStatement(sql, args));
    return toRunResult(rs);
  }

  async batch(statements: readonly SqlStatement[]): Promise<SqlRunResult[]> {
    if (statements.length === 0) {
      return [];
    }
    const results = await this.tx.batch(
      statements.map((stmt) => toInStatement(stmt.sql, stmt.args)),
    );
    return results.map(toRunResult);
  }

  async withTransaction<T>(fn: (tx: SqlExecutor) => Promise<T>): Promise<T> {
    const savepointName = `sp_${this.depth}`;
    await this.tx.execute(`SAVEPOINT ${savepointName}`);
    const nested = new LibsqlTransactionExecutor(this.tx, this.depth + 1);
    try {
      const result = await fn(nested);
      await this.tx.execute(`RELEASE SAVEPOINT ${savepointName}`);
      return result;
    } catch (error) {
      try {
        await this.tx.execute(`ROLLBACK TO SAVEPOINT ${savepointName}`);
        await this.tx.execute(`RELEASE SAVEPOINT ${savepointName}`);
      } catch {
        // Ignore secondary savepoint cleanup errors if transaction already aborted.
      }
      throw error;
    }
  }
}

class LibsqlDatabase implements SqlDatabase {
  readonly isRemote: boolean;
  private readonly isInMemory: boolean;
  private exclusiveQueue: Promise<void> = Promise.resolve();

  constructor(
    private readonly client: Client,
    options: { isRemote: boolean; isInMemory: boolean },
  ) {
    this.isRemote = options.isRemote;
    this.isInMemory = options.isInMemory;
  }

  private async runQueuedIfInMemory<T>(fn: () => Promise<T>): Promise<T> {
    if (!this.isInMemory) {
      return fn();
    }
    const previous = this.exclusiveQueue;
    let release!: () => void;
    this.exclusiveQueue = new Promise<void>((resolve) => {
      release = resolve;
    });
    await previous;
    try {
      return await fn();
    } finally {
      release();
    }
  }

  async queryAll<T = Record<string, unknown>>(
    sql: string,
    args?: readonly SqlParam[],
  ): Promise<T[]> {
    return this.runQueuedIfInMemory(async () => {
      const rs = await this.client.execute(toInStatement(sql, args));
      return rs.rows.map((row) => toPlainRow<T>(row));
    });
  }

  async queryOne<T = Record<string, unknown>>(
    sql: string,
    args?: readonly SqlParam[],
  ): Promise<T | undefined> {
    return this.runQueuedIfInMemory(async () => {
      const rs = await this.client.execute(toInStatement(sql, args));
      const first = rs.rows[0];
      return first ? toPlainRow<T>(first) : undefined;
    });
  }

  async execute(sql: string, args?: readonly SqlParam[]): Promise<SqlRunResult> {
    return this.runQueuedIfInMemory(async () => {
      const rs = await this.client.execute(toInStatement(sql, args));
      return toRunResult(rs);
    });
  }

  async batch(statements: readonly SqlStatement[]): Promise<SqlRunResult[]> {
    if (statements.length === 0) {
      return [];
    }
    return this.runQueuedIfInMemory(async () => {
      const results = await this.client.batch(
        statements.map((stmt) => toInStatement(stmt.sql, stmt.args)),
        "write",
      );
      return results.map(toRunResult);
    });
  }

  async executeMultiple(sql: string): Promise<void> {
    return this.runQueuedIfInMemory(async () => {
      await this.client.executeMultiple(sql);
    });
  }

  async withTransaction<T>(fn: (tx: SqlExecutor) => Promise<T>): Promise<T> {
    return this.runQueuedIfInMemory(async () => {
      const tx = await this.client.transaction("write");
      const executor = new LibsqlTransactionExecutor(tx, 0);
      try {
        const result = await fn(executor);
        await tx.commit();
        return result;
      } catch (error) {
        try {
          if (!tx.closed) {
            await tx.rollback();
          }
        } catch {
          // Ignore secondary rollback errors when the transaction already aborted.
        }
        throw error;
      } finally {
        if (!tx.closed) {
          tx.close();
        }
      }
    });
  }

  async close(): Promise<void> {
    this.client.close();
  }
}

export async function openDatabase(
  target: string | OpenDatabaseOptions,
): Promise<SqlDatabase> {
  const resolved = resolveDatabaseTarget(target);
  if (resolved.localFilePath) {
    fs.mkdirSync(path.dirname(resolved.localFilePath), { recursive: true });
  }

  const client = createClient({
    url: resolved.url,
    authToken: resolved.authToken,
    ...(resolved.isRemote ? {} : { timeout: 5000 }),
  });

  const db = new LibsqlDatabase(client, {
    isRemote: resolved.isRemote,
    isInMemory: resolved.isInMemory,
  });

  try {
    if (!resolved.isRemote && !resolved.isInMemory) {
      await db.execute("PRAGMA journal_mode = WAL;");
      await db.execute("PRAGMA busy_timeout = 5000;");
    }
    await db.execute("PRAGMA foreign_keys = ON;");
    await initSchema(db);
  } catch (error) {
    await db.close();
    throw error;
  }

  return db;
}

export async function initSchema(db: SqlDatabase): Promise<void> {
  await db.executeMultiple(`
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

export async function withTransaction<T>(
  db: SqlExecutor,
  fn: (tx: SqlExecutor) => Promise<T>,
): Promise<T> {
  return db.withTransaction(fn);
}
