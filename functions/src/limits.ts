/*
 * functions/src/limits.ts
 *
 * Counters with a ceiling: the per-device rate limits and the daily Snap & Cook
 * budget. Firestore holds them so every function instance sees the same count.
 * Each document has an expiresAt; a Firestore TTL policy on that field deletes
 * old ones (see functions/README.md).
 */

import { createHash } from "node:crypto";
import type { Firestore } from "firebase-admin/firestore";

export interface Counters {
  // Adds one to the counter [id] unless it is already at [limit]. True if it was added.
  take(id: string, limit: number, expiresAt: Date): Promise<boolean>;
}

export class FirestoreCounters implements Counters {
  constructor(private readonly db: Firestore, private readonly collection = "limits") {}

  take(id: string, limit: number, expiresAt: Date): Promise<boolean> {
    const ref = this.db.collection(this.collection).doc(id);
    return this.db.runTransaction(async (tx) => {
      const count = ((await tx.get(ref)).get("count") as number | undefined) ?? 0;
      if (count >= limit) return false;
      tx.set(ref, { count: count + 1, expiresAt });
      return true;
    });
  }
}

// For tests and the emulator without Firestore.
export class MemoryCounters implements Counters {
  readonly counts = new Map<string, number>();

  async take(id: string, limit: number): Promise<boolean> {
    const count = this.counts.get(id) ?? 0;
    if (count >= limit) return false;
    this.counts.set(id, count + 1);
    return true;
  }
}

export type RateLimit = { name: string; limit: number; windowMs: number };

// Per App Check token. A token lasts about an hour, so this is roughly per device.
export const RATE_LIMITS = {
  // A trip asks for arrivals about every 20 s; leave room for Home and a second screen.
  transit: { name: "transit", limit: 60, windowMs: 60_000 },
  stations: { name: "stations", limit: 10, windowMs: 60_000 },
  // Each photo is up to two Gemini calls; the app also caps itself at 50 a day.
  snap: { name: "snap", limit: 5, windowMs: 10 * 60_000 },
} satisfies Record<string, RateLimit>;

// Gemini calls a day across every device, whatever the per-device limits allow.
export const SNAP_DAILY_LIMIT = 300;

export function takeRate(counters: Counters, rate: RateLimit, token: string, now: number): Promise<boolean> {
  const window = Math.floor(now / rate.windowMs);
  // Hashed so the token itself is never stored.
  const who = createHash("sha256").update(token).digest("hex").slice(0, 32);
  return counters.take(`rate_${rate.name}_${who}_${window}`, rate.limit, new Date((window + 2) * rate.windowMs));
}

// The daily budget resets at midnight in DC, like the app's own GenerationBudget.
export function takeSnapBudget(counters: Counters, now: number, limit = SNAP_DAILY_LIMIT): Promise<boolean> {
  const day = new Intl.DateTimeFormat("en-CA", { timeZone: "America/New_York" }).format(now);
  return counters.take(`snap_${day}`, limit, new Date(now + 3 * 24 * 60 * 60_000));
}
