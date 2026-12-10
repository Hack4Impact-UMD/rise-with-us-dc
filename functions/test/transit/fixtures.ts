/*
 * Builders for fake Google Routes API responses, plus a fake fetch and fake
 * request/response objects. No test in this folder talks to the network:
 * every call goes through `fetchImpl`, and installNetworkGuard() makes any
 * accidental call to the real global fetch fail loudly.
*/

import { after, before } from "node:test";

import type {
  GoogleAgency,
  GoogleRoute,
  GoogleStep,
} from "../../src/transit/types";
import type {
  HttpRequestLike,
  HttpResponseLike,
} from "../../src/transit/route";

export type Coord = [number, number];

// Points inside the WMATA service area.
export const METRO_CENTER: Coord = [38.8983, -77.0281];
export const FARRAGUT_NORTH: Coord = [38.9033, -77.0398];
export const DUPONT: Coord = [38.9096, -77.0434];
export const SHADY_GROVE: Coord = [39.1204, -77.1646];
export const COLLEGE_PARK: Coord = [38.9783, -76.9284];

export const WMATA_AGENCY: GoogleAgency = {
  name: "Washington Metropolitan Area Transit Authority",
  uri: "https://www.wmata.com/",
  phoneNumber: "+1 202-637-7000",
};

export const OTHER_AGENCY: GoogleAgency = {
  name: "Ride On",
  uri: "https://www.montgomerycountymd.gov/dot-transit/",
};

function latLng([latitude, longitude]: Coord) {
  return { latLng: { latitude, longitude } };
}

export function walkStep(
  options: {
    seconds?: number;
    meters?: number;
    from?: Coord;
    to?: Coord;
    instruction?: string;
    travelMode?: string;
  } = {}
): GoogleStep {
  return {
    travelMode: options.travelMode ?? "WALK",
    staticDuration: `${options.seconds ?? 120}s`,
    distanceMeters: options.meters ?? 150,
    startLocation: latLng(options.from ?? METRO_CENTER),
    endLocation: latLng(options.to ?? METRO_CENTER),
    navigationInstruction: { instructions: options.instruction ?? "Walk to the station" },
  };
}

export function transitStep(
  options: {
    // null removes the agencies array entirely.
    agencies?: GoogleAgency[] | null;
    line?: string;
    shortName?: string;
    vehicleType?: string;
    from?: string;
    to?: string;
    fromCoord?: Coord;
    toCoord?: Coord;
    departureTime?: string;
    arrivalTime?: string;
    seconds?: number;
    meters?: number;
    stopCount?: number;
    headsign?: string;
    omitDetails?: boolean;
  } = {}
): GoogleStep {
  const step: GoogleStep = {
    travelMode: "TRANSIT",
    staticDuration: `${options.seconds ?? 600}s`,
    distanceMeters: options.meters ?? 5000,
    startLocation: latLng(options.fromCoord ?? METRO_CENTER),
    endLocation: latLng(options.toCoord ?? DUPONT),
  };
  if (options.omitDetails) {
    return step;
  }
  const transitLine: NonNullable<
    NonNullable<GoogleStep["transitDetails"]>["transitLine"]
  > = {
    name: options.line ?? "Red Line",
    nameShort: options.shortName ?? "RD",
    color: "#bf0d3e",
    textColor: "#ffffff",
    vehicle: {
      type: options.vehicleType ?? "SUBWAY",
      name: { text: "Metro" },
    },
  };
  if (options.agencies !== null) {
    transitLine.agencies = options.agencies ?? [WMATA_AGENCY];
  }
  step.transitDetails = {
    stopDetails: {
      departureStop: {
        name: options.from ?? "Metro Center",
        location: latLng(options.fromCoord ?? METRO_CENTER),
      },
      arrivalStop: {
        name: options.to ?? "Dupont Circle",
        location: latLng(options.toCoord ?? DUPONT),
      },
      departureTime: options.departureTime ?? "2026-12-07T15:00:00Z",
      arrivalTime: options.arrivalTime ?? "2026-12-07T15:10:00Z",
    },
    headsign: options.headsign ?? "Shady Grove",
    transitLine,
    stopCount: options.stopCount ?? 3,
  };
  return step;
}

export function route(
  steps: GoogleStep[],
  options: {
    // null omits the route-level duration.
    durationSeconds?: number | null;
    distanceMeters?: number;
    start?: Coord;
    end?: Coord;
  } = {}
): GoogleRoute {
  const result: GoogleRoute = {
    distanceMeters: options.distanceMeters ?? 5300,
    legs: [
      {
        startLocation: latLng(options.start ?? METRO_CENTER),
        endLocation: latLng(options.end ?? DUPONT),
        steps,
      },
    ],
  };
  if (options.durationSeconds !== null) {
    result.duration = `${options.durationSeconds ?? 900}s`;
  }
  return result;
}

/* walk -> WMATA ride -> walk: the simplest valid route. */
export function wmataRoute(durationSeconds = 900): GoogleRoute {
  return route(
    [
      walkStep({ seconds: 120, meters: 150, from: METRO_CENTER, to: METRO_CENTER }),
      transitStep({ seconds: durationSeconds - 240 }),
      walkStep({ seconds: 120, meters: 150, from: DUPONT, to: DUPONT }),
    ],
    { durationSeconds }
  );
}

export function otherAgencyRoute(durationSeconds = 600): GoogleRoute {
  return route(
    [
      walkStep(),
      transitStep({ agencies: [OTHER_AGENCY], line: "Route 1", vehicleType: "BUS" }),
      walkStep(),
    ],
    { durationSeconds }
  );
}

/* WMATA first, then another agency: a mixed-agency route. */
export function mixedRoute(durationSeconds = 700): GoogleRoute {
  return route(
    [
      transitStep({}),
      walkStep(),
      transitStep({ agencies: [OTHER_AGENCY], line: "Route 1", vehicleType: "BUS" }),
    ],
    { durationSeconds }
  );
}

// ---- fake fetch ----

export interface FetchCall {
  url: string;
  init: RequestInit;
}

export function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

/* A fetch that answers every call with [respond] and records the calls. */
export function fakeFetch(
  respond: (call: FetchCall) => Response | Promise<Response>
): { fetchImpl: typeof fetch; calls: FetchCall[] } {
  const calls: FetchCall[] = [];
  const fetchImpl = (async (input: unknown, init?: RequestInit) => {
    const call = { url: String(input), init: init ?? {} };
    calls.push(call);
    return respond(call);
  }) as unknown as typeof fetch;
  return { fetchImpl, calls };
}

export function fakeFetchWithRoutes(routes: GoogleRoute[]) {
  return fakeFetch(() => jsonResponse({ routes }));
}

/* Replaces the global fetch with one that throws, for the duration of a test file. */
export function installNetworkGuard(): void {
  const original = globalThis.fetch;
  before(() => {
    globalThis.fetch = (() => {
      throw new Error("Tests must not call the real fetch (no real Google calls)");
    }) as unknown as typeof fetch;
  });
  after(() => {
    globalThis.fetch = original;
  });
}

// ---- fake HTTP objects ----

export class FakeResponse implements HttpResponseLike {
  statusCode = 200;
  headers: Record<string, string> = {};
  body: unknown = undefined;

  status(code: number): FakeResponse {
    this.statusCode = code;
    return this;
  }

  json(body: unknown): FakeResponse {
    this.body = body;
    return this;
  }

  set(name: string, value: string): FakeResponse {
    this.headers[name] = value;
    return this;
  }
}

export function fakeRequest(
  body: unknown,
  options: { method?: string; ip?: string } = {}
): HttpRequestLike {
  return { method: options.method ?? "POST", body, ip: options.ip ?? "203.0.113.7" };
}
