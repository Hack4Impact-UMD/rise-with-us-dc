/*
 * functions/src/transit/rateLimit.ts
 *
 * Best-effort, in-memory fixed-window rate limiter.
 *
 * LIMITATION: state lives in one function instance. Cloud Functions can run many
 * instances and recycles them, so this only blunts bursts from a single client; it
 * is NOT a hard cap. Real abuse protection needs the configuration described in the
 * hand-off notes (App Check, maxInstances, Google API quota caps). The repo has no
 * shared store (Firestore/Redis) to build a distributed limiter on.
*/

export interface RateLimiterOptions {
  // Requests allowed per key per window.
  limit: number;
  windowMs: number;
  // Upper bound on tracked keys so memory can't grow without limit.
  maxKeys?: number;
  // Injectable clock for tests.
  now?: () => number;
}

export interface RateLimitResult {
  allowed: boolean;
  retryAfterSeconds: number;
}

type Bucket = { count: number; resetAt: number };

export class RateLimiter {
  private readonly buckets = new Map<string, Bucket>();
  private readonly limit: number;
  private readonly windowMs: number;
  private readonly maxKeys: number;
  private readonly now: () => number;

  constructor(options: RateLimiterOptions) {
    this.limit = options.limit;
    this.windowMs = options.windowMs;
    this.maxKeys = options.maxKeys ?? 5000;
    this.now = options.now ?? Date.now;
  }

  check(key: string): RateLimitResult {
    const now = this.now();
    let bucket = this.buckets.get(key);

    if (!bucket || now >= bucket.resetAt) {
      this.prune(now);
      bucket = { count: 0, resetAt: now + this.windowMs };
      this.buckets.set(key, bucket);
    }

    if (bucket.count >= this.limit) {
      return {
        allowed: false,
        retryAfterSeconds: Math.max(1, Math.ceil((bucket.resetAt - now) / 1000)),
      };
    }

    bucket.count += 1;
    return { allowed: true, retryAfterSeconds: 0 };
  }

  // Drops expired buckets, then the oldest ones if we are still at the cap.
  private prune(now: number): void {
    if (this.buckets.size < this.maxKeys) {
      return;
    }
    for (const [key, bucket] of this.buckets) {
      if (now >= bucket.resetAt) {
        this.buckets.delete(key);
      }
    }
    for (const key of this.buckets.keys()) {
      if (this.buckets.size < this.maxKeys) {
        break;
      }
      this.buckets.delete(key);
    }
  }
}
