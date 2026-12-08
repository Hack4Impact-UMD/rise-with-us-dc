/*
 * functions/src/transit/route.ts
 *
 * POST /transit/route
 *
 * Body:    { "origin": <location>, "destination": <location> }
 *          where a location is an address string or { "lat": number, "lng": number }
 * Success: 200 { route: NormalizedRoute, meta: { ... } }   (see types.ts)
 * Failure: { error: string, code: string, details?: {...} } with the status in errors.ts
 *
 * Order of work (each step can stop the request before the next, paid, one):
 *   method check -> rate limit -> input validation -> API key present ->
 *   service-area check on coordinates -> Google (with alternatives) ->
 *   service-area check on Google's endpoints -> WMATA-only verification and selection ->
 *   normalization.
 *
 * POST is used so the person's locations stay out of URLs and request logs. Locations
 * are never logged anywhere in this module.
*/

import { TransitRouteError, toErrorBody } from "./errors";
import { fetchTransitRoutes } from "./googleMaps";
import { RateLimiter } from "./rateLimit";
import {
  getRouteEndpoints,
  normalizeRoute,
  selectBestWmataRoute,
} from "./routeUtils";
import type { TransitRouteResponse } from "./types";
import {
  isInWmataServiceArea,
  validateRouteRequest,
  type LocationInput,
  type RouteRequest,
} from "./validation";

// The slice of the Express request/response this handler uses. Express (and
// Firebase's onRequest) satisfy these; tests can pass tiny fakes.
export interface HttpRequestLike {
  method: string;
  body?: unknown;
  ip?: string;
}

export interface HttpResponseLike {
  status(code: number): HttpResponseLike;
  json(body: unknown): unknown;
  set(name: string, value: string): unknown;
}

export interface TransitRouteDeps {
  // Called inside the handler so a failure to read the secret becomes a JSON 500.
  getApiKey: () => string;
  // Test hooks: never needed in production.
  fetchImpl?: typeof fetch;
  timeoutMs?: number;
  // undefined = shared default limiter, null = no limiting (tests).
  rateLimiter?: RateLimiter | null;
}

// 20 requests per minute per client IP, per function instance (best effort; see rateLimit.ts).
const defaultRateLimiter = new RateLimiter({ limit: 20, windowMs: 60_000 });

function labelOf(location: LocationInput): string | null {
  return location.kind === "address" ? location.address : null;
}

function assertCoordinatesSupported(location: LocationInput, field: string): void {
  if (
    location.kind === "coordinates" &&
    !isInWmataServiceArea(location.lat, location.lng)
  ) {
    throw new TransitRouteError(
      "UNSUPPORTED_LOCATION",
      `${field} is outside the WMATA service area`,
      { details: { [field]: `${field} is outside the WMATA service area` } }
    );
  }
}

/*
 * Runs the whole lookup for an already-validated request. Throws TransitRouteError.
 * Exported so it can be tested without HTTP objects.
*/
export async function findWmataRoute(
  request: RouteRequest,
  deps: TransitRouteDeps
): Promise<TransitRouteResponse> {
  const { origin, destination } = request;

  // Coordinates can be checked for free; addresses are checked after Google geocodes them.
  assertCoordinatesSupported(origin, "origin");
  assertCoordinatesSupported(destination, "destination");

  const routes = await fetchTransitRoutes({
    apiKey: deps.getApiKey(),
    origin,
    destination,
    timeoutMs: deps.timeoutMs,
    fetchImpl: deps.fetchImpl,
  });

  if (routes.length === 0) {
    throw new TransitRouteError(
      "NO_ROUTE_FOUND",
      "No route was found between the origin and destination"
    );
  }

  // Every alternative shares the same two endpoints, so the first route is enough.
  const endpoints = getRouteEndpoints(routes[0]);
  if (endpoints.start && !isInWmataServiceArea(endpoints.start.lat, endpoints.start.lng)) {
    throw new TransitRouteError(
      "UNSUPPORTED_LOCATION",
      "origin is outside the WMATA service area",
      { details: { origin: "origin is outside the WMATA service area" } }
    );
  }
  if (endpoints.end && !isInWmataServiceArea(endpoints.end.lat, endpoints.end.lng)) {
    throw new TransitRouteError(
      "UNSUPPORTED_LOCATION",
      "destination is outside the WMATA service area",
      { details: { destination: "destination is outside the WMATA service area" } }
    );
  }

  const selection = selectBestWmataRoute(routes);
  if (selection.best === null) {
    // Counts only; no locations or Google content.
    console.warn("No WMATA-only route among Google's results", {
      evaluated: selection.evaluated,
      rejections: selection.rejections,
    });
    throw new TransitRouteError(
      "NO_WMATA_ROUTE",
      "No route using only WMATA service is available for this trip"
    );
  }

  return {
    route: normalizeRoute(selection.best.route, {
      originLabel: labelOf(origin),
      destinationLabel: labelOf(destination),
    }),
    meta: {
      alternativesEvaluated: selection.evaluated,
      wmataOnlyAlternatives: selection.wmataOnly,
    },
  };
}

function enforceRateLimit(req: HttpRequestLike, deps: TransitRouteDeps): void {
  const limiter =
    deps.rateLimiter === undefined ? defaultRateLimiter : deps.rateLimiter;
  if (limiter === null) {
    return;
  }
  const result = limiter.check(req.ip ?? "unknown");
  if (!result.allowed) {
    throw new TransitRouteError(
      "RATE_LIMITED",
      "Too many requests. Please try again shortly.",
      { retryAfterSeconds: result.retryAfterSeconds }
    );
  }
}

/*
 * The HTTP handler index.ts routes /transit/route to. Always answers with JSON and
 * never throws.
*/
export async function handleTransitRoute(
  req: HttpRequestLike,
  res: HttpResponseLike,
  deps: TransitRouteDeps
): Promise<void> {
  // Responses are per-person; keep them out of shared caches.
  res.set("Cache-Control", "no-store");

  try {
    if (req.method !== "POST") {
      res.set("Allow", "POST");
      throw new TransitRouteError(
        "METHOD_NOT_ALLOWED",
        "Use POST with a JSON body"
      );
    }

    enforceRateLimit(req, deps);
    const request = validateRouteRequest(req.body);

    if (!deps.getApiKey()) {
      // Our misconfiguration, not the caller's: log it, don't describe it.
      console.error("GOOGLE_ROUTES_API_KEY is not configured");
      throw new TransitRouteError(
        "INTERNAL_ERROR",
        "Route planning is not available right now"
      );
    }

    res.status(200).json(await findWmataRoute(request, deps));
  } catch (error) {
    let routeError: TransitRouteError;
    if (error instanceof TransitRouteError) {
      routeError = error;
    } else {
      console.error("Unexpected error in transit route handler:", error);
      routeError = new TransitRouteError(
        "INTERNAL_ERROR",
        "Something went wrong while planning the route"
      );
    }
    if (routeError.retryAfterSeconds !== undefined) {
      res.set("Retry-After", String(routeError.retryAfterSeconds));
    }
    res.status(routeError.status).json(toErrorBody(routeError));
  }
}
