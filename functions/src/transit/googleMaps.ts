/*
 * functions/src/transit/googleMaps.ts
 *
 * The only module that talks to Google. It calls the Routes API (computeRoutes,
 * TRANSIT mode) with the server-side key, asks for alternative routes, and turns every
 * failure into a TransitRouteError. Google's raw body and error text never leave this
 * file: callers get typed routes or a TransitRouteError with our own message.
 *
 * The caller passes the API key (index.ts reads it from Secret Manager), which keeps
 * this module free of Firebase params, like wmata.ts.
*/

import { TransitRouteError } from "./errors";
import type { GoogleRoute } from "./types";
import type { LocationInput } from "./validation";

export const GOOGLE_ROUTES_URL =
  "https://routes.googleapis.com/directions/v2:computeRoutes";

// The Routes API normally answers well under a second; transit can be slower.
export const GOOGLE_TIMEOUT_MS = 8000;

// Only what normalization needs. Polylines are skipped (large, unused).
export const FIELD_MASK = [
  "routes.duration",
  "routes.distanceMeters",
  "routes.legs.startLocation",
  "routes.legs.endLocation",
  "routes.legs.steps.travelMode",
  "routes.legs.steps.staticDuration",
  "routes.legs.steps.distanceMeters",
  "routes.legs.steps.startLocation",
  "routes.legs.steps.endLocation",
  "routes.legs.steps.navigationInstruction",
  "routes.legs.steps.transitDetails",
].join(",");

// Suggested to Google so it favors Metrorail (SUBWAY) and bus. Google may still
// return other agencies, so every route is verified afterwards.
const ALLOWED_TRANSIT_MODES = ["SUBWAY", "BUS"];

// Sent as Retry-After when Google reports a quota problem.
const QUOTA_RETRY_AFTER_SECONDS = 60;

export interface FetchTransitRoutesOptions {
  apiKey: string;
  origin: LocationInput;
  destination: LocationInput;
  timeoutMs?: number;
  // Injectable for tests so no real Google call is ever made.
  fetchImpl?: typeof fetch;
}

function toWaypoint(location: LocationInput): Record<string, unknown> {
  if (location.kind === "address") {
    return { address: location.address };
  }
  return {
    location: { latLng: { latitude: location.lat, longitude: location.lng } },
  };
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function isAbortError(error: unknown): boolean {
  if (typeof error !== "object" || error === null || !("name" in error)) {
    return false;
  }
  const name = (error as { name: unknown }).name;
  return name === "TimeoutError" || name === "AbortError";
}

// Google's error status string (e.g. "RESOURCE_EXHAUSTED"), if the body has one.
function googleStatusOf(body: unknown): string | undefined {
  if (isRecord(body) && isRecord(body.error)) {
    const status = body.error.status;
    return typeof status === "string" ? status : undefined;
  }
  return undefined;
}

function mapHttpError(httpStatus: number, body: unknown): TransitRouteError {
  const googleStatus = googleStatusOf(body);

  if (httpStatus === 429 || googleStatus === "RESOURCE_EXHAUSTED") {
    console.error("Google Routes API quota exceeded", { httpStatus, googleStatus });
    return new TransitRouteError(
      "GOOGLE_QUOTA_EXCEEDED",
      "Route planning is busy right now. Please try again in a minute.",
      { retryAfterSeconds: QUOTA_RETRY_AFTER_SECONDS }
    );
  }

  // Google could not resolve a place or find any way between the two.
  if (httpStatus === 404 || googleStatus === "NOT_FOUND") {
    return new TransitRouteError(
      "NO_ROUTE_FOUND",
      "No route was found between the origin and destination"
    );
  }

  // Includes bad/unauthorized keys (403) and Google 5xx. Only codes are logged:
  // never the request (it holds the person's locations) or Google's message.
  console.error("Google Routes API error", { httpStatus, googleStatus });
  return new TransitRouteError(
    "GOOGLE_API_ERROR",
    "The route planning service returned an error"
  );
}

/*
 * Asks Google for transit routes (the best one plus up to 3 alternatives) and returns
 * them untouched, in Google's order. Returns [] when Google found no route.
 * Throws a TransitRouteError for timeouts, quota limits, and API errors.
*/
export async function fetchTransitRoutes(
  options: FetchTransitRoutesOptions
): Promise<GoogleRoute[]> {
  const {
    apiKey,
    origin,
    destination,
    timeoutMs = GOOGLE_TIMEOUT_MS,
    fetchImpl = fetch,
  } = options;

  let status: number;
  let ok: boolean;
  let text: string;
  try {
    // The key goes in a header, never in the URL, so it can't end up in logs.
    const response = await fetchImpl(GOOGLE_ROUTES_URL, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Goog-Api-Key": apiKey,
        "X-Goog-FieldMask": FIELD_MASK,
      },
      body: JSON.stringify({
        origin: toWaypoint(origin),
        destination: toWaypoint(destination),
        travelMode: "TRANSIT",
        computeAlternativeRoutes: true,
        transitPreferences: { allowedTravelModes: ALLOWED_TRANSIT_MODES },
        languageCode: "en-US",
        regionCode: "US",
      }),
      // Covers the response body too, not just the headers.
      signal: AbortSignal.timeout(timeoutMs),
    });
    status = response.status;
    ok = response.ok;
    text = await response.text();
  } catch (error) {
    if (isAbortError(error)) {
      console.error("Google Routes API request timed out");
      throw new TransitRouteError(
        "GOOGLE_TIMEOUT",
        "The route planning service took too long to respond"
      );
    }
    console.error("Google Routes API request failed:", String(error));
    throw new TransitRouteError(
      "GOOGLE_API_ERROR",
      "The route planning service could not be reached"
    );
  }

  let body: unknown;
  try {
    body = JSON.parse(text);
  } catch {
    body = undefined;
  }

  if (!ok) {
    throw mapHttpError(status, body);
  }

  if (!isRecord(body)) {
    console.error("Google Routes API returned a non-JSON or unexpected body");
    throw new TransitRouteError(
      "GOOGLE_API_ERROR",
      "The route planning service returned an unexpected response"
    );
  }

  // `{}` is how Routes says there is no route.
  if (body.routes === undefined) {
    return [];
  }
  if (!Array.isArray(body.routes)) {
    console.error("Google Routes API returned an unexpected routes shape");
    throw new TransitRouteError(
      "GOOGLE_API_ERROR",
      "The route planning service returned an unexpected response"
    );
  }

  return body.routes.filter(isRecord) as unknown as GoogleRoute[];
}
