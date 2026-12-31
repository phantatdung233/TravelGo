export const DEFAULT_LOGIN_MAX_ATTEMPTS = 10;
export const DEFAULT_LOGIN_WINDOW_MS = 15 * 60 * 1000;
export const DEFAULT_LOGIN_MAX_ENTRIES = 10_000;

export interface LoginRateLimiterOptions {
  maxAttempts?: number;
  windowMs?: number;
  maxEntries?: number;
  nowMs?: () => number;
}

export interface LoginRateLimitCheckResult {
  allowed: boolean;
  retryAfterSeconds: number;
}

export class LoginRateLimiter {
  private readonly maxAttempts: number;
  private readonly windowMs: number;
  private readonly maxEntries: number;
  private readonly nowMs: () => number;
  private readonly attemptsByKey = new Map<string, number[]>();
  private writeCount = 0;

  constructor(options: LoginRateLimiterOptions = {}) {
    this.maxAttempts = Math.max(1, options.maxAttempts ?? DEFAULT_LOGIN_MAX_ATTEMPTS);
    this.windowMs = Math.max(1, options.windowMs ?? DEFAULT_LOGIN_WINDOW_MS);
    this.maxEntries = Math.max(1, options.maxEntries ?? DEFAULT_LOGIN_MAX_ENTRIES);
    this.nowMs = options.nowMs ?? (() => Date.now());
  }

  get size(): number {
    return this.attemptsByKey.size;
  }

  check(key: string): LoginRateLimitCheckResult {
    const now = this.nowMs();
    const cutoff = now - this.windowMs;
    const existing = this.attemptsByKey.get(key);
    if (!existing) {
      return { allowed: true, retryAfterSeconds: 0 };
    }

    const active = existing.filter((ts) => ts > cutoff);
    if (active.length === 0) {
      this.attemptsByKey.delete(key);
      return { allowed: true, retryAfterSeconds: 0 };
    }
    if (active.length !== existing.length) {
      this.attemptsByKey.set(key, active);
    }

    if (active.length >= this.maxAttempts) {
      const blockingTimestamp = active[active.length - this.maxAttempts]!;
      const retryAfterMs = Math.max(1, blockingTimestamp + this.windowMs - now);
      return {
        allowed: false,
        retryAfterSeconds: Math.max(1, Math.ceil(retryAfterMs / 1000)),
      };
    }

    return { allowed: true, retryAfterSeconds: 0 };
  }

  recordFailure(key: string): void {
    const now = this.nowMs();
    const cutoff = now - this.windowMs;

    this.writeCount += 1;
    if (
      this.writeCount % 256 === 0 ||
      (!this.attemptsByKey.has(key) && this.attemptsByKey.size >= this.maxEntries)
    ) {
      this.pruneExpired(cutoff);
    }

    const existing = this.attemptsByKey.get(key);
    const active = existing ? existing.filter((ts) => ts > cutoff) : [];
    active.push(now);

    if (this.attemptsByKey.has(key)) {
      // Refresh insertion order so active keys are not evicted first.
      this.attemptsByKey.delete(key);
    } else {
      while (this.attemptsByKey.size >= this.maxEntries) {
        const oldestKey = this.attemptsByKey.keys().next().value;
        if (oldestKey === undefined) {
          break;
        }
        this.attemptsByKey.delete(oldestKey);
      }
    }

    this.attemptsByKey.set(key, active);
  }

  reset(key: string): void {
    this.attemptsByKey.delete(key);
  }

  private pruneExpired(cutoff: number): void {
    for (const [entryKey, timestamps] of this.attemptsByKey) {
      const active = timestamps.filter((ts) => ts > cutoff);
      if (active.length === 0) {
        this.attemptsByKey.delete(entryKey);
      } else if (active.length !== timestamps.length) {
        this.attemptsByKey.set(entryKey, active);
      }
    }
  }
}
