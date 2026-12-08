/*
 * functions/src/transit/routeUtils.ts
 *
 * Pure functions (no network, no Firebase) that decide which Google route to return:
 *   1. verifyWmataOnly      - is every transit step WMATA? (fail closed)
 *   2. selectBestWmataRoute - fastest route among the WMATA-only ones
 *   3. normalizeRoute       - Google's shape -> the JSON this endpoint returns
 *
 * Google's response is untrusted: every field is checked before it is used.
*/

import type {
  GoogleRoute,
  GoogleStep,
  NormalizedRoute,
  RouteLocation,
  RoutePoint,
  RouteStep,
  TransitStep,
  WalkingStep,
} from "./types";

// ---------------------------------------------------------------------------
// Small helpers
// ---------------------------------------------------------------------------

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function stringOrNull(value: unknown): string | null {
  return typeof value === "string" && value.trim() !== "" ? value : null;
}

function numberOrNull(value: unknown): number | null {
  return typeof value === "number" && Number.isFinite(value) ? value : null;
}

function toPoint(location: unknown): RoutePoint | null {
  if (!isRecord(location) || !isRecord(location.latLng)) {
    return null;
  }
  const { latitude, longitude } = location.latLng;
  if (
    typeof latitude !== "number" ||
    typeof longitude !== "number" ||
    !Number.isFinite(latitude) ||
    !Number.isFinite(longitude)
  ) {
    return null;
  }
  return { lat: latitude, lng: longitude };
}

/*
 * Parses a Google duration such as "1563s" or "12.5s" into seconds.
 * Returns null for anything else (including undefined).
*/
export function parseDurationSeconds(value: unknown): number | null {
  if (typeof value !== "string") {
    return null;
  }
  const match = /^(\d+(?:\.\d+)?)s$/.exec(value);
  return match ? Number(match[1]) : null;
}

// Routes omits zero values, so a step with no duration/distance is a zero.
function stepDurationSeconds(step: GoogleStep): number {
  return parseDurationSeconds(step.staticDuration) ?? 0;
}

function stepDistanceMeters(step: GoogleStep): number {
  return numberOrNull(step.distanceMeters) ?? 0;
}

/*
 * All steps of a route in travel order. Transit requests have no intermediate
 * waypoints so there is normally one leg, but all legs are flattened to be safe.
*/
export function getSteps(route: GoogleRoute): GoogleStep[] {
  const steps: GoogleStep[] = [];
  if (!Array.isArray(route.legs)) {
    return steps;
  }
  for (const leg of route.legs) {
    if (isRecord(leg) && Array.isArray(leg.steps)) {
      for (const step of leg.steps) {
        if (isRecord(step)) {
          steps.push(step as GoogleStep);
        }
      }
    }
  }
  return steps;
}

/*
 * Where Google says the route starts and ends (used for the service-area check
 * when the person typed an address rather than coordinates).
*/
export function getRouteEndpoints(route: GoogleRoute): {
  start: RoutePoint | null;
  end: RoutePoint | null;
} {
  const legs = Array.isArray(route.legs) ? route.legs : [];
  const steps = getSteps(route);
  const firstLeg = legs[0];
  const lastLeg = legs[legs.length - 1];
  return {
    start: toPoint(firstLeg?.startLocation) ?? toPoint(steps[0]?.startLocation),
    end:
      toPoint(lastLeg?.endLocation) ??
      toPoint(steps[steps.length - 1]?.endLocation),
  };
}

type StepKind = "walking" | "transit" | "invalid";

function stepKind(step: GoogleStep): StepKind {
  const mode = step.travelMode;
  if (mode === "TRANSIT") {
    return "transit";
  }
  if (isRecord(step.transitDetails)) {
    // Transit details on a step that isn't marked TRANSIT: only accept it when the
    // mode is simply missing; a conflicting mode makes the step untrustworthy.
    return mode === undefined || mode === "TRAVEL_MODE_UNSPECIFIED"
      ? "transit"
      : "invalid";
  }
  return mode === "WALK" ? "walking" : "invalid";
}

// ---------------------------------------------------------------------------
// WMATA verification
// ---------------------------------------------------------------------------

/*
 * Agency names (after lowercasing and stripping punctuation) that Google uses for
 * WMATA. Deliberately exact: a near-miss like "Metro" is also used by other cities,
 * so it is treated as not WMATA. If Google reports WMATA under another name in
 * practice, add it here.
*/
const WMATA_AGENCY_NAMES = new Set([
  "wmata",
  "washington metropolitan area transit authority",
]);

export type AgencyClass = "wmata" | "other" | "unknown";

function normalizeName(name: string): string {
  return name
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .trim();
}

function hostOf(uri: string): string | null {
  try {
    return new URL(uri).hostname.toLowerCase();
  } catch {
    return null;
  }
}

function isWmataHost(host: string): boolean {
  return host === "wmata.com" || host.endsWith(".wmata.com");
}

/*
 * Classifies one Google agency using both its name and its website:
 *   - both say WMATA                       -> "wmata"
 *   - both say something else              -> "other"
 *   - only one signal exists               -> decided by that signal
 *   - they disagree, or neither exists     -> "unknown" (the route is rejected)
*/
export function classifyAgency(agency: unknown): AgencyClass {
  if (!isRecord(agency)) {
    return "unknown";
  }

  const rawName = stringOrNull(agency.name);
  const rawUri = stringOrNull(agency.uri);
  const name = rawName === null ? null : normalizeName(rawName);
  const host = rawUri === null ? null : hostOf(rawUri.trim());
  const hasName = name !== null && name !== "";

  if (!hasName && host === null) {
    return "unknown";
  }

  const nameIsWmata = hasName && WMATA_AGENCY_NAMES.has(name);
  const hostIsWmata = host !== null && isWmataHost(host);

  if (hasName && host !== null) {
    if (nameIsWmata && hostIsWmata) {
      return "wmata";
    }
    return !nameIsWmata && !hostIsWmata ? "other" : "unknown";
  }
  if (hasName) {
    return nameIsWmata ? "wmata" : "other";
  }
  return hostIsWmata ? "wmata" : "other";
}

export type RejectionReason =
  | "NON_WMATA_AGENCY"
  | "AMBIGUOUS_AGENCY"
  | "NO_TRANSIT_STEPS"
  | "MALFORMED_ROUTE";

export type Verification =
  | { ok: true }
  | { ok: false; reason: RejectionReason };

/*
 * A route passes only if it has at least one transit step and EVERY transit step has
 * agency information that clearly says WMATA. Walking steps are always fine.
 * Anything missing, empty, conflicting, or unrecognized fails closed.
 * (A walking-only route is not a transit route, so it fails too.)
*/
export function verifyWmataOnly(route: GoogleRoute): Verification {
  const steps = getSteps(route);
  if (steps.length === 0) {
    return { ok: false, reason: "MALFORMED_ROUTE" };
  }

  let transitSteps = 0;
  let ambiguous = false;

  for (const step of steps) {
    const kind = stepKind(step);
    if (kind === "invalid") {
      return { ok: false, reason: "MALFORMED_ROUTE" };
    }
    if (kind === "walking") {
      continue;
    }

    transitSteps += 1;
    const agencies = step.transitDetails?.transitLine?.agencies;
    if (!Array.isArray(agencies) || agencies.length === 0) {
      ambiguous = true;
      continue;
    }
    for (const agency of agencies) {
      const agencyClass = classifyAgency(agency);
      if (agencyClass === "other") {
        return { ok: false, reason: "NON_WMATA_AGENCY" };
      }
      if (agencyClass === "unknown") {
        ambiguous = true;
      }
    }
  }

  if (ambiguous) {
    return { ok: false, reason: "AMBIGUOUS_AGENCY" };
  }
  if (transitSteps === 0) {
    return { ok: false, reason: "NO_TRANSIT_STEPS" };
  }
  return { ok: true };
}

// ---------------------------------------------------------------------------
// Selection
// ---------------------------------------------------------------------------

/*
 * Total trip time in seconds: Google's route duration, or (if it is missing) the sum
 * of the step durations. Null when neither is available, so it can't be ranked.
*/
export function routeDurationSeconds(route: GoogleRoute): number | null {
  const direct = parseDurationSeconds(route.duration);
  if (direct !== null) {
    return direct;
  }
  const steps = getSteps(route);
  if (steps.length === 0) {
    return null;
  }
  return steps.reduce((sum, step) => sum + stepDurationSeconds(step), 0);
}

function routeDistanceMeters(route: GoogleRoute): number {
  return (
    numberOrNull(route.distanceMeters) ??
    getSteps(route).reduce((sum, step) => sum + stepDistanceMeters(step), 0)
  );
}

export interface Candidate {
  route: GoogleRoute;
  // Position in Google's list (0 = Google's own first choice).
  index: number;
  durationSeconds: number;
  transfers: number;
  walkingSeconds: number;
}

function describeCandidate(route: GoogleRoute, index: number): Candidate | null {
  const durationSeconds = routeDurationSeconds(route);
  if (durationSeconds === null) {
    return null;
  }
  let transitSteps = 0;
  let walkingSeconds = 0;
  for (const step of getSteps(route)) {
    if (stepKind(step) === "transit") {
      transitSteps += 1;
    } else {
      walkingSeconds += stepDurationSeconds(step);
    }
  }
  return {
    route,
    index,
    durationSeconds,
    transfers: Math.max(0, transitSteps - 1),
    walkingSeconds,
  };
}

// Shortest total time wins. Ties: fewer transfers, then less walking, then Google's order.
function compareCandidates(a: Candidate, b: Candidate): number {
  return (
    a.durationSeconds - b.durationSeconds ||
    a.transfers - b.transfers ||
    a.walkingSeconds - b.walkingSeconds ||
    a.index - b.index
  );
}

export interface RouteSelection {
  best: Candidate | null;
  evaluated: number;
  wmataOnly: number;
  rejections: Record<RejectionReason, number>;
}

/*
 * Evaluates EVERY route Google returned (not just the first), drops the ones that are
 * not verifiably WMATA-only, and picks the one with the shortest duration.
*/
export function selectBestWmataRoute(routes: GoogleRoute[]): RouteSelection {
  const rejections: Record<RejectionReason, number> = {
    NON_WMATA_AGENCY: 0,
    AMBIGUOUS_AGENCY: 0,
    NO_TRANSIT_STEPS: 0,
    MALFORMED_ROUTE: 0,
  };
  const valid: Candidate[] = [];

  routes.forEach((route, index) => {
    const verification = verifyWmataOnly(route);
    if (!verification.ok) {
      rejections[verification.reason] += 1;
      return;
    }
    const candidate = describeCandidate(route, index);
    if (candidate === null) {
      // WMATA-only but no usable duration: can't be compared, so skip it.
      rejections.MALFORMED_ROUTE += 1;
      return;
    }
    valid.push(candidate);
  });

  valid.sort(compareCandidates);
  return {
    best: valid.length > 0 ? valid[0] : null,
    evaluated: routes.length,
    wmataOnly: valid.length,
    rejections,
  };
}

// ---------------------------------------------------------------------------
// Normalization
// ---------------------------------------------------------------------------

export interface NormalizeContext {
  // What the person typed for each end (null when they sent coordinates).
  originLabel: string | null;
  destinationLabel: string | null;
}

function normalizeStop(stop: unknown): RouteLocation {
  if (!isRecord(stop)) {
    return { name: null, location: null };
  }
  return { name: stringOrNull(stop.name), location: toPoint(stop.location) };
}

function normalizeTransitStep(step: GoogleStep, index: number): TransitStep {
  const details = step.transitDetails;
  const stops = details?.stopDetails;
  const line = details?.transitLine;

  const departure = normalizeStop(stops?.departureStop);
  const arrival = normalizeStop(stops?.arrivalStop);

  return {
    type: "transit",
    index,
    durationSeconds: Math.round(stepDurationSeconds(step)),
    distanceMeters: Math.round(stepDistanceMeters(step)),
    start: {
      name: departure.name,
      location: departure.location ?? toPoint(step.startLocation),
    },
    end: {
      name: arrival.name,
      location: arrival.location ?? toPoint(step.endLocation),
    },
    agency: "WMATA",
    line: {
      name: stringOrNull(line?.name),
      shortName: stringOrNull(line?.nameShort),
      color: stringOrNull(line?.color),
      textColor: stringOrNull(line?.textColor),
      vehicleType: stringOrNull(line?.vehicle?.type),
    },
    headsign: stringOrNull(details?.headsign),
    departureTime: stringOrNull(stops?.departureTime),
    arrivalTime: stringOrNull(stops?.arrivalTime),
    stopCount: numberOrNull(details?.stopCount),
  };
}

function normalizeWalkingStep(step: GoogleStep, index: number): WalkingStep {
  return {
    type: "walking",
    index,
    durationSeconds: Math.round(stepDurationSeconds(step)),
    distanceMeters: Math.round(stepDistanceMeters(step)),
    // Names and transfer flag are filled in by normalizeRoute once neighbors are known.
    start: { name: null, location: toPoint(step.startLocation) },
    end: { name: null, location: toPoint(step.endLocation) },
    instruction: stringOrNull(step.navigationInstruction?.instructions),
    isTransfer: false,
  };
}

/*
 * Converts a route that already passed verifyWmataOnly into the response shape.
 * Google's raw objects (agency phone numbers, icon URIs, polylines, ...) are not copied.
 *
 * Walking steps have no names in Google's response, so they take the name of the
 * neighboring stop (or the typed address at the ends of the trip), and a walk between
 * two transit steps is flagged as a transfer.
*/
export function normalizeRoute(
  route: GoogleRoute,
  context: NormalizeContext
): NormalizedRoute {
  const steps: RouteStep[] = getSteps(route).map((step, index) =>
    stepKind(step) === "transit"
      ? normalizeTransitStep(step, index)
      : normalizeWalkingStep(step, index)
  );

  steps.forEach((step, i) => {
    if (step.type !== "walking") {
      return;
    }
    const previous: RouteStep | undefined = steps[i - 1];
    const next: RouteStep | undefined = steps[i + 1];

    step.start.name = previous ? previous.end.name : context.originLabel;
    step.end.name = next ? next.start.name : context.destinationLabel;
    step.start.location = step.start.location ?? previous?.end.location ?? null;
    step.end.location = step.end.location ?? next?.start.location ?? null;
    step.isTransfer = previous?.type === "transit" && next?.type === "transit";
  });

  let transitCount = 0;
  let walkingDurationSeconds = 0;
  let walkingDistanceMeters = 0;
  for (const step of steps) {
    if (step.type === "transit") {
      transitCount += 1;
    } else {
      walkingDurationSeconds += step.durationSeconds;
      walkingDistanceMeters += step.distanceMeters;
    }
  }

  const first = steps[0];
  const last = steps[steps.length - 1];

  return {
    durationSeconds: Math.round(
      routeDurationSeconds(route) ??
        steps.reduce((sum, step) => sum + step.durationSeconds, 0)
    ),
    distanceMeters: Math.round(routeDistanceMeters(route)),
    transferCount: Math.max(0, transitCount - 1),
    walkingDurationSeconds,
    walkingDistanceMeters,
    start: first.start,
    end: last.end,
    steps,
  };
}
