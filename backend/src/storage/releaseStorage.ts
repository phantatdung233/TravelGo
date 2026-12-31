import fs from "node:fs/promises";
import path from "node:path";
import type { PublicReleaseDto } from "../domain/types.js";

/**
 * Optional publisher hook for distributing the active release metadata snapshot
 * (e.g., publishing `api/releases/latest` + `CNAME` to GitHub Pages).
 */
export interface SnapshotPublisher {
  publishLatest(latest: PublicReleaseDto): Promise<void>;
}

/**
 * Storage abstraction for immutable release `.zip` packages.
 * Swap `LocalDiskReleaseStorage` with `GitHubReleaseStorage` (or S3/R2) in `buildApp`
 * when moving release artifacts to external object storage.
 */
export interface ReleaseStorage {
  save(key: string, buffer: Buffer): Promise<void>;
  read(key: string): Promise<Buffer | null>;
  exists(key: string): Promise<boolean>;
  getPublicUrl?(key: string): string | null;
  publishLatest?(latest: PublicReleaseDto): Promise<void>;
}

export function assertSafeStorageKey(key: string): string {
  const trimmed = key.trim();
  if (
    !trimmed ||
    trimmed.includes("\0") ||
    trimmed.startsWith("/") ||
    trimmed.startsWith("\\")
  ) {
    throw new Error(`Invalid release storage key: "${key}"`);
  }
  const normalized = path.posix.normalize(trimmed.replace(/\\/g, "/"));
  if (
    normalized === "." ||
    normalized === ".." ||
    normalized.startsWith("../") ||
    normalized.includes("/../")
  ) {
    throw new Error(`Unsafe release storage key: "${key}"`);
  }
  return normalized;
}

export class LocalDiskReleaseStorage implements ReleaseStorage {
  private readonly rootDir: string;

  constructor(baseDir: string) {
    this.rootDir = path.resolve(baseDir);
  }

  private resolveKeyPath(key: string): string {
    const safeKey = assertSafeStorageKey(key);
    const resolved = path.resolve(this.rootDir, safeKey);
    if (resolved !== this.rootDir && !resolved.startsWith(this.rootDir + path.sep)) {
      throw new Error(`Storage key escapes root directory: "${key}"`);
    }
    return resolved;
  }

  async save(key: string, buffer: Buffer): Promise<void> {
    const targetPath = this.resolveKeyPath(key);
    const parentDir = path.dirname(targetPath);
    await fs.mkdir(parentDir, { recursive: true });

    const tmpPath = `${targetPath}.tmp-${process.pid}-${Date.now()}-${Math.random().toString(16).slice(2)}`;
    try {
      await fs.writeFile(tmpPath, buffer);
      await fs.rename(tmpPath, targetPath);
    } catch (error) {
      await fs.rm(tmpPath, { force: true }).catch(() => undefined);
      throw error;
    }
  }

  async read(key: string): Promise<Buffer | null> {
    const targetPath = this.resolveKeyPath(key);
    try {
      return await fs.readFile(targetPath);
    } catch (error) {
      if ((error as NodeJS.ErrnoException)?.code === "ENOENT") {
        return null;
      }
      throw error;
    }
  }

  async exists(key: string): Promise<boolean> {
    const targetPath = this.resolveKeyPath(key);
    try {
      await fs.access(targetPath);
      return true;
    } catch (error) {
      if ((error as NodeJS.ErrnoException)?.code === "ENOENT") {
        return false;
      }
      throw error;
    }
  }
}

export class InMemoryReleaseStorage implements ReleaseStorage {
  private readonly store = new Map<string, Buffer>();

  async save(key: string, buffer: Buffer): Promise<void> {
    const safeKey = assertSafeStorageKey(key);
    this.store.set(safeKey, Buffer.from(buffer));
  }

  async read(key: string): Promise<Buffer | null> {
    const safeKey = assertSafeStorageKey(key);
    const stored = this.store.get(safeKey);
    return stored ? Buffer.from(stored) : null;
  }

  async exists(key: string): Promise<boolean> {
    const safeKey = assertSafeStorageKey(key);
    return this.store.has(safeKey);
  }
}
