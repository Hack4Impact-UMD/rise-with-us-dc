/*
 * functions/src/transit/wmataProxy.ts
 *
 * Calls WMATA for the apps, so the WMATA key stays on the server. Bodies are passed
 * through unchanged (TransitArrivals in core/data parses them), and cached per URL
 * for every device at once: predictions for 20 s, which also keeps all of RISE under
 * WMATA's rate limit, and line paths for a day.
 *
 * Cached per function instance, like the station list in wmata.ts.
 */

import { WmataApiError } from "./wmata";

const WMATA_BASE_URL = "https://api.wmata.com";
const FETCH_TIMEOUT_MS = 5000;

export type CachePolicy = {
  // Served without asking WMATA while younger than this.
  freshMs: number;
  // If WMATA fails, a copy younger than this is served instead.
  staleMs: number;
};

export const PREDICTIONS: CachePolicy = { freshMs: 20_000, staleMs: 2 * 60_000 };
export const LINES: CachePolicy = { freshMs: 24 * 60 * 60_000, staleMs: 7 * 24 * 60 * 60_000 };

export type WmataBody = { body: string; fetchedAt: number };

// Distinct URLs kept at once; bus stop ids are open-ended, so without a cap the cache could grow without bound.
export const MAX_ENTRIES = 1000;

type Entry = WmataBody & { policy: CachePolicy; retryAt: number };

type Fetcher = (url: string, init: RequestInit) => Promise<Response>;

export class WmataProxy {
  private readonly cache = new Map<string, Entry>();
  private readonly inFlight = new Map<string, Promise<WmataBody>>();

  constructor(
    private readonly apiKey: () => string,
    private readonly fetcher: Fetcher = fetch,
    private readonly now: () => number = Date.now
  ) {}

  // GetPrediction takes comma-separated codes, so both codes of a transfer station come in one call.
  railPredictions(stationCodes: string[]): Promise<WmataBody> {
    // Sorted, so both platforms of a transfer station share one cache entry whichever side asks.
    const codes = [...new Set(stationCodes)].sort().join(",");
    return this.get(`/StationPrediction.svc/json/GetPrediction/${codes}`, {}, PREDICTIONS);
  }

  busPredictions(stopId: string): Promise<WmataBody> {
    return this.get("/NextBusService.svc/json/jPredictions", { StopID: stopId }, PREDICTIONS);
  }

  lines(): Promise<WmataBody> {
    return this.get("/Rail.svc/json/jLines", {}, LINES);
  }

  path(from: string, to: string): Promise<WmataBody> {
    return this.get("/Rail.svc/json/jPath", { FromStationCode: from, ToStationCode: to }, LINES);
  }

  private async get(path: string, params: Record<string, string>, policy: CachePolicy): Promise<WmataBody> {
    const query = new URLSearchParams(params).toString();
    const url = `${WMATA_BASE_URL}${path}${query ? `?${query}` : ""}`;
    const now = this.now();
    const cached = this.cache.get(url);
    // Fresh, or WMATA failed a moment ago: don't make every request wait out another timeout.
    const age = cached ? now - cached.fetchedAt : Infinity;
    if (cached && (age < policy.freshMs || (now < cached.retryAt && age < policy.staleMs))) return cached;

    // Devices asking at the same moment share one WMATA call.
    const pending = this.inFlight.get(url);
    if (pending) return pending;

    const request = this.request(url)
      .then((fresh) => {
        this.store(url, { ...fresh, policy, retryAt: 0 });
        return fresh;
      })
      .catch((error) => {
        if (cached && this.now() - cached.fetchedAt < policy.staleMs) {
          console.warn("WMATA failed, serving a cached copy:", error);
          cached.retryAt = this.now() + policy.freshMs;
          return cached;
        }
        throw error;
      })
      .finally(() => this.inFlight.delete(url));
    this.inFlight.set(url, request);
    return request;
  }

  private store(url: string, entry: Entry) {
    const now = this.now();
    // Each entry goes once it is too old to serve, even stale.
    for (const [key, it] of this.cache) {
      if (now - it.fetchedAt >= it.policy.staleMs) this.cache.delete(key);
    }
    this.cache.delete(url);
    // Maps keep insertion order, so the first key is the oldest write.
    while (this.cache.size >= MAX_ENTRIES) this.cache.delete(this.cache.keys().next().value!);
    this.cache.set(url, entry);
  }

  private async request(url: string): Promise<WmataBody> {
    const apiKey = this.apiKey();
    if (!apiKey) throw new Error("WMATA_API_KEY is not configured");
    let body: string;
    try {
      const response = await this.fetcher(url, {
        headers: { api_key: apiKey },
        signal: AbortSignal.timeout(FETCH_TIMEOUT_MS),
      });
      if (!response.ok) {
        throw new WmataApiError(`WMATA request failed: ${response.status}`, response.status);
      }
      // Inside the try: the timeout also covers reading the body.
      body = await response.text();
    } catch (error) {
      if (error instanceof WmataApiError) throw error;
      throw new WmataApiError(`WMATA request failed: ${String(error)}`);
    }
    try {
      JSON.parse(body); // Never cache or pass on a body the app can't read.
    } catch {
      throw new WmataApiError("WMATA returned a body that isn't JSON");
    }
    return { body, fetchedAt: this.now() };
  }

}
