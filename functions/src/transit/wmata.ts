/*
 * functions/src/transit/wmata.ts
 *
 * Fetches rail station information from the WMATA API and maps the response
 * into the Station shape the apps expect (mirrors the Kotlin Station model in
 * core/data). The caller passes the WMATA API key (index.ts reads it from
 * Secret Manager), which keeps this module free of Firebase params.
 *
 * The station list is cached in memory (per function instance) because it
 * almost never changes and is read on every /transit/stations request.
*/

const WMATA_BASE_URL = "https://api.wmata.com";

// Stations change very rarely, so a long TTL is fine.
export const STATIONS_CACHE_TTL_MS = 24 * 60 * 60 * 1000; // 24 hours
// If a refresh fails but we still hold stale data, wait this long before
// trying WMATA again so an outage doesn't add a timeout to every request.
export const STALE_RETRY_MS = 60 * 1000; // 1 minute
const FETCH_TIMEOUT_MS = 5000;

// Rail line codes, same as the Kotlin RailLine enum.
const RAIL_LINES = ["RD", "BL", "OR", "SV", "GR", "YL"] as const;
export type RailLine = (typeof RAIL_LINES)[number];

// Same JSON shape as the Kotlin Station model.
export type Station = {
  code: string;
  name: string;
  lat: number;
  lng: number;
  // Every line WMATA lists for this code (LineCode1..LineCode4).
  lines: RailLine[];
  // Other platform code at a transfer station (StationTogether1), e.g. A01 <-> C01.
  transferCode?: string;
};

// Types for the API response
type WmataStation = {
  Code: string;
  Name: string;
  Lat: number;
  Lon: number;
  LineCode1?: string | null;
  LineCode2?: string | null;
  LineCode3?: string | null;
  LineCode4?: string | null;
  StationTogether1?: string | null;
};

type WmataStationsResponse = {
  Stations: WmataStation[];
};

/*
 * Thrown when WMATA itself fails (bad status, timeout, malformed payload).
 * Lets the HTTP layer tell "upstream is down" (502) apart from our own bugs.
*/
export class WmataApiError extends Error {
  readonly status?: number;

  constructor(message: string, status?: number) {
    super(message);
    this.name = "WmataApiError";
    this.status = status;
  }
}

let cache: { stations: Station[]; expiresAt: number } | null = null;
// Shared by concurrent callers so a cold/expired cache triggers ONE request.
let inFlight: Promise<Station[]> | null = null;

/*
 * Clears the in-memory cache. Mainly useful for tests.
*/
export function clearStationCache(): void {
  cache = null;
  inFlight = null;
}

/*
 * Will return a list of rail stations, served from the in-memory cache when
 * possible. On a cache miss it calls the WMATA API.
 *
 * - Concurrent callers during a refresh share a single request.
 * - If a refresh fails and stale data exists, the stale data is returned.
 * - Throws if [apiKey] is empty or if the request failed
 *   (and there is nothing cached to fall back on).
*/
export async function getRailStations(apiKey: string): Promise<Station[]> {
  if (cache && Date.now() < cache.expiresAt) {
    return cache.stations;
  }

  if (inFlight) {
    return inFlight;
  }

  const request = fetchRailStations(apiKey)
    .then((stations) => {
      cache = { stations, expiresAt: Date.now() + STATIONS_CACHE_TTL_MS };
      return stations;
    })
    .catch((error) => {
      if (cache) {
        console.warn("WMATA refresh failed, serving stale stations:", error);
        cache = {
          stations: cache.stations,
          expiresAt: Date.now() + STALE_RETRY_MS,
        };
        return cache.stations;
      }
      throw error;
    })
    .finally(() => {
      // Only clear if a clearStationCache() call hasn't replaced us.
      if (inFlight === request) {
        inFlight = null;
      }
    });

  inFlight = request;
  return request;
}

/*
 * Collects LineCode1..LineCode4, skipping empty slots and codes the apps don't know.
*/
function toLines(station: WmataStation): RailLine[] {
  const codes = [
    station.LineCode1,
    station.LineCode2,
    station.LineCode3,
    station.LineCode4,
  ];
  return codes.filter((code): code is RailLine =>
    RAIL_LINES.some((line) => line === code)
  );
}

/*
 * Calls the WMATA API (no caching).
*/
async function fetchRailStations(apiKey: string): Promise<Station[]> {
  if (!apiKey) {
    throw new Error("WMATA_API_KEY is not configured");
  }

  let response: Response;
  try {
    response = await fetch(`${WMATA_BASE_URL}/Rail.svc/json/jStations`, {
      headers: {
        api_key: apiKey,
      },
      signal: AbortSignal.timeout(FETCH_TIMEOUT_MS),
    });
  } catch (error) {
    throw new WmataApiError(`WMATA API request failed: ${String(error)}`);
  }

  if (!response.ok) {
    throw new WmataApiError(
      `WMATA API request failed: ${response.status} ${response.statusText}`,
      response.status
    );
  }

  let data: Partial<WmataStationsResponse>;
  try {
    data = (await response.json()) as Partial<WmataStationsResponse>;
  } catch (error) {
    throw new WmataApiError(`WMATA returned an unreadable station list: ${String(error)}`);
  }

  if (!data || !Array.isArray(data.Stations)) {
    throw new WmataApiError("WMATA API returned an unexpected response shape");
  }

  return data.Stations
    // A station with bad coordinates would silently break nearest-station math.
    .filter(
      (station) =>
        Number.isFinite(station.Lat) && Number.isFinite(station.Lon)
    )
    .map((station) => ({
      code: station.Code,
      name: station.Name,
      lat: station.Lat,
      lng: station.Lon,
      lines: toLines(station),
      // WMATA sends "" when there is no second platform code.
      transferCode: station.StationTogether1 || undefined,
    }));
}
