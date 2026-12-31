import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const MODULE_DIR = path.dirname(fileURLToPath(import.meta.url));
export const BACKEND_ROOT = path.resolve(MODULE_DIR, "..");
export const DEFAULT_ADMIN_PASSWORD = "change-me-admin-password";
export const DEFAULT_SESSION_SECRET = "change-me-session-secret";
export const DEFAULT_GITHUB_PAGES_BRANCH = "gh-pages";
export const MIN_PRODUCTION_SECRET_LENGTH = 16;

const GITHUB_REPO_REGEX = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;
const REMOTE_TURSO_URL_REGEX = /^(?:libsql|https|wss):\/\//i;

export interface AppConfig {
  port: number;
  host: string;
  databasePath: string;
  tursoDatabaseUrl?: string;
  tursoAuthToken?: string;
  releasesDir: string;
  githubStorageRepo?: string;
  githubStorageToken?: string;
  githubPagesBranch: string;
  githubPagesCname?: string;
  autoSeedOnStart: boolean;
  adminWebDistDir?: string;
  trustProxy: boolean;
  adminPassword: string;
  sessionSecret: string;
  routingSnapUrl: string;
  corsOrigin: string;
  cookieSecure: boolean;
  seedRawDir: string;
}

function optionalNonEmpty(value: string | undefined): string | undefined {
  if (value === undefined) {
    return undefined;
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : undefined;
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

  const isProduction = (env.NODE_ENV ?? "").trim().toLowerCase() === "production";

  const rawAdminPassword =
    overrides.adminPassword !== undefined ? overrides.adminPassword : env.ADMIN_PASSWORD;
  if (rawAdminPassword !== undefined && rawAdminPassword.trim() === "") {
    throw new Error("ADMIN_PASSWORD không được để trống.");
  }

  const rawSessionSecret =
    overrides.sessionSecret !== undefined ? overrides.sessionSecret : env.SESSION_SECRET;
  if (rawSessionSecret !== undefined && rawSessionSecret.trim() === "") {
    throw new Error("SESSION_SECRET không được để trống.");
  }

  if (isProduction) {
    if (!rawAdminPassword || rawAdminPassword === DEFAULT_ADMIN_PASSWORD) {
      throw new Error(
        "Môi trường production yêu cầu cấu hình ADMIN_PASSWORD hợp lệ (không được thiếu, rỗng hoặc dùng giá trị mặc định).",
      );
    }
    if (rawAdminPassword.trim().length < MIN_PRODUCTION_SECRET_LENGTH) {
      throw new Error(
        `Môi trường production yêu cầu ADMIN_PASSWORD dài tối thiểu ${MIN_PRODUCTION_SECRET_LENGTH} ký tự.`,
      );
    }
    if (!rawSessionSecret || rawSessionSecret === DEFAULT_SESSION_SECRET) {
      throw new Error(
        "Môi trường production yêu cầu cấu hình SESSION_SECRET hợp lệ (không được thiếu, rỗng hoặc dùng giá trị mặc định).",
      );
    }
    if (rawSessionSecret.trim().length < MIN_PRODUCTION_SECRET_LENGTH) {
      throw new Error(
        `Môi trường production yêu cầu SESSION_SECRET dài tối thiểu ${MIN_PRODUCTION_SECRET_LENGTH} ký tự.`,
      );
    }
  }

  const adminPassword = rawAdminPassword ?? DEFAULT_ADMIN_PASSWORD;
  const sessionSecret = rawSessionSecret ?? DEFAULT_SESSION_SECRET;

  let cookieSecure: boolean;
  if (overrides.cookieSecure !== undefined) {
    cookieSecure = overrides.cookieSecure;
  } else if (env.COOKIE_SECURE !== undefined && env.COOKIE_SECURE.trim() !== "") {
    cookieSecure = env.COOKIE_SECURE.trim().toLowerCase() === "true";
  } else {
    cookieSecure = isProduction;
  }

  const tursoDatabaseUrl = optionalNonEmpty(
    overrides.tursoDatabaseUrl !== undefined
      ? overrides.tursoDatabaseUrl
      : env.TURSO_DATABASE_URL,
  );
  const tursoAuthToken = optionalNonEmpty(
    overrides.tursoAuthToken !== undefined
      ? overrides.tursoAuthToken
      : env.TURSO_AUTH_TOKEN,
  );
  if (
    isProduction &&
    tursoDatabaseUrl &&
    REMOTE_TURSO_URL_REGEX.test(tursoDatabaseUrl) &&
    !tursoAuthToken
  ) {
    throw new Error(
      "Môi trường production yêu cầu TURSO_AUTH_TOKEN khi cấu hình TURSO_DATABASE_URL từ xa.",
    );
  }

  const githubStorageRepo = optionalNonEmpty(
    overrides.githubStorageRepo !== undefined
      ? overrides.githubStorageRepo
      : env.GITHUB_STORAGE_REPO,
  );
  const githubStorageToken = optionalNonEmpty(
    overrides.githubStorageToken !== undefined
      ? overrides.githubStorageToken
      : env.GITHUB_STORAGE_TOKEN,
  );
  if (githubStorageRepo && !githubStorageToken) {
    throw new Error(
      "Đã cấu hình GITHUB_STORAGE_REPO nhưng thiếu GITHUB_STORAGE_TOKEN.",
    );
  }
  if (!githubStorageRepo && githubStorageToken) {
    throw new Error(
      "Đã cấu hình GITHUB_STORAGE_TOKEN nhưng thiếu GITHUB_STORAGE_REPO.",
    );
  }
  if (githubStorageRepo && !GITHUB_REPO_REGEX.test(githubStorageRepo)) {
    throw new Error(
      `GITHUB_STORAGE_REPO không đúng định dạng "owner/repo": "${githubStorageRepo}".`,
    );
  }

  const githubPagesBranch =
    optionalNonEmpty(
      overrides.githubPagesBranch !== undefined
        ? overrides.githubPagesBranch
        : env.GITHUB_PAGES_BRANCH,
    ) ?? DEFAULT_GITHUB_PAGES_BRANCH;

  const githubPagesCname = optionalNonEmpty(
    overrides.githubPagesCname !== undefined
      ? overrides.githubPagesCname
      : env.GITHUB_PAGES_CNAME,
  );

  const autoSeedOnStart =
    overrides.autoSeedOnStart !== undefined
      ? overrides.autoSeedOnStart
      : (env.AUTO_SEED_ON_START ?? "").trim().toLowerCase() === "true";

  const rawAdminWebDistDir = optionalNonEmpty(
    overrides.adminWebDistDir !== undefined
      ? overrides.adminWebDistDir
      : env.ADMIN_WEB_DIST_DIR,
  );
  const adminWebDistDir = rawAdminWebDistDir
    ? path.isAbsolute(rawAdminWebDistDir)
      ? rawAdminWebDistDir
      : path.resolve(BACKEND_ROOT, rawAdminWebDistDir)
    : undefined;

  let trustProxy: boolean;
  if (overrides.trustProxy !== undefined) {
    trustProxy = overrides.trustProxy;
  } else if (env.TRUST_PROXY !== undefined && env.TRUST_PROXY.trim() !== "") {
    trustProxy = env.TRUST_PROXY.trim().toLowerCase() === "true";
  } else {
    trustProxy = isProduction;
  }

  return {
    port: overrides.port ?? port,
    host: overrides.host ?? env.HOST ?? "0.0.0.0",
    databasePath,
    tursoDatabaseUrl,
    tursoAuthToken,
    releasesDir,
    githubStorageRepo,
    githubStorageToken,
    githubPagesBranch,
    githubPagesCname,
    autoSeedOnStart,
    adminWebDistDir,
    trustProxy,
    adminPassword,
    sessionSecret,
    routingSnapUrl:
      overrides.routingSnapUrl ??
      env.ROUTING_SNAP_URL ??
      "https://valhalla1.openstreetmap.de/route",
    corsOrigin:
      overrides.corsOrigin ?? env.CORS_ORIGIN ?? "http://localhost:5173",
    cookieSecure,
    seedRawDir,
  };
}
