import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const MODULE_DIR = path.dirname(fileURLToPath(import.meta.url));
export const BACKEND_ROOT = path.resolve(MODULE_DIR, "..");

export interface AppConfig {
  port: number;
  host: string;
  databasePath: string;
  releasesDir: string;
  adminPassword: string;
  sessionSecret: string;
  routingSnapUrl: string;
  corsOrigin: string;
  cookieSecure: boolean;
  seedRawDir: string;
}

function loadDotEnvIfPresent(envPath: string): void {
  if (!fs.existsSync(envPath)) {
    return;
  }
  const content = fs.readFileSync(envPath, "utf8");
  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith("#")) {
      continue;
    }
    const separator = line.indexOf("=");
    if (separator <= 0) {
      continue;
    }
    const key = line.slice(0, separator).trim();
    if (!key || process.env[key] !== undefined) {
      continue;
    }
    let value = line.slice(separator + 1).trim();
    if (
      (value.startsWith("\"") && value.endsWith("\"")) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    process.env[key] = value;
  }
}

function resolvePathMaybe(raw: string, baseDir: string): string {
  if (raw === ":memory:") {
    return raw;
  }
  return path.isAbsolute(raw) ? raw : path.resolve(baseDir, raw);
}

export function loadConfig(
  overrides: Partial<AppConfig> = {},
  env: NodeJS.ProcessEnv = process.env,
): AppConfig {
  if (env === process.env) {
    loadDotEnvIfPresent(path.join(BACKEND_ROOT, ".env"));
  }

  const parsedPort = Number(env.PORT ?? "3001");
  const port = Number.isInteger(parsedPort) && parsedPort > 0 ? parsedPort : 3001;

  const databasePath =
    overrides.databasePath ??
    resolvePathMaybe(env.DATABASE_PATH ?? "./data/travelgo.db", BACKEND_ROOT);

  const releasesDir =
    overrides.releasesDir ??
    resolvePathMaybe(env.RELEASES_DIR ?? "./storage/releases", BACKEND_ROOT);

  const seedRawDir =
    overrides.seedRawDir ??
    resolvePathMaybe(env.SEED_RAW_DIR ?? "./seed/raw", BACKEND_ROOT);

  return {
    port: overrides.port ?? port,
    host: overrides.host ?? env.HOST ?? "0.0.0.0",
    databasePath,
    releasesDir,
    adminPassword:
      overrides.adminPassword ??
      env.ADMIN_PASSWORD ??
      "change-me-admin-password",
    sessionSecret:
      overrides.sessionSecret ??
      env.SESSION_SECRET ??
      "change-me-session-secret",
    routingSnapUrl:
      overrides.routingSnapUrl ??
      env.ROUTING_SNAP_URL ??
      "https://valhalla1.openstreetmap.de/route",
    corsOrigin:
      overrides.corsOrigin ?? env.CORS_ORIGIN ?? "http://localhost:5173",
    cookieSecure:
      overrides.cookieSecure ??
      (env.COOKIE_SECURE?.toLowerCase() === "true"),
    seedRawDir,
  };
}
