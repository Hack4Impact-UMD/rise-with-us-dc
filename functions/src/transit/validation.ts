/*
 * functions/src/transit/validation.ts
 *
 * Validates the request body BEFORE any Google call is made (Google calls cost money).
 *
 * A location is either:
 *   - an address / place string:      "Union Station, Washington, DC"
 *   - coordinates as an object:       { "lat": 38.8977, "lng": -77.0365 }
 *   - coordinates as a "lat,lng" string, which is treated as the object form.
*/

import { TransitRouteError } from "./errors";

export const MAX_ADDRESS_LENGTH = 200;

/*
 * A generous box around the WMATA service area. It is the same box the apps use
 * (WmataServiceArea in core/data) so both sides agree. It is only a cheap filter to
 * avoid paid requests; Google stays the authority on what is routable.
*/
export const WMATA_SERVICE_AREA = {
  south: 38.7,
  north: 39.2,
  west: -77.55,
  east: -76.75,
} as const;

export function isInWmataServiceArea(lat: number, lng: number): boolean {
  return (
    lat >= WMATA_SERVICE_AREA.south &&
    lat <= WMATA_SERVICE_AREA.north &&
    lng >= WMATA_SERVICE_AREA.west &&
    lng <= WMATA_SERVICE_AREA.east
  );
}

export type LocationInput =
  | { kind: "address"; address: string }
  | { kind: "coordinates"; lat: number; lng: number };

export interface RouteRequest {
  origin: LocationInput;
  destination: LocationInput;
}

type ParseResult =
  | { ok: true; value: LocationInput }
  | { ok: false; error: string };

const CONTROL_CHARS = /[\u0000-\u001f\u007f]/;
const COORDINATE_STRING =
  /^\s*(-?\d{1,3}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)\s*$/;

function fail(error: string): ParseResult {
  return { ok: false, error };
}

function parseCoordinates(lat: number, lng: number, field: string): ParseResult {
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
    return fail(`${field} coordinates must be finite numbers`);
  }
  if (lat < -90 || lat > 90) {
    return fail(`${field} latitude must be between -90 and 90`);
  }
  if (lng < -180 || lng > 180) {
    return fail(`${field} longitude must be between -180 and 180`);
  }
  return { ok: true, value: { kind: "coordinates", lat, lng } };
}

function parseLocation(value: unknown, field: string): ParseResult {
  if (value === undefined || value === null) {
    return fail(`${field} is required`);
  }

  if (typeof value === "string") {
    const trimmed = value.trim();
    if (trimmed.length === 0) {
      return fail(`${field} must not be empty`);
    }
    if (trimmed.length > MAX_ADDRESS_LENGTH) {
      return fail(`${field} must be at most ${MAX_ADDRESS_LENGTH} characters`);
    }
    if (CONTROL_CHARS.test(trimmed)) {
      return fail(`${field} contains invalid characters`);
    }
    const match = COORDINATE_STRING.exec(trimmed);
    if (match) {
      return parseCoordinates(Number(match[1]), Number(match[2]), field);
    }
    // "???" or "---" is not a place.
    if (!/[\p{L}\p{N}]/u.test(trimmed)) {
      return fail(`${field} is not a valid location`);
    }
    return {
      ok: true,
      value: { kind: "address", address: trimmed.replace(/\s+/g, " ") },
    };
  }

  if (typeof value === "object" && !Array.isArray(value)) {
    const { lat, lng } = value as Record<string, unknown>;
    // Strings like "38.9" are rejected on purpose: send numbers.
    if (typeof lat !== "number" || typeof lng !== "number") {
      return fail(`${field} must have numeric lat and lng`);
    }
    return parseCoordinates(lat, lng, field);
  }

  return fail(`${field} must be an address string or a { lat, lng } object`);
}

function normalizeAddress(address: string): string {
  return address
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .trim();
}

// Coordinates within ~1 m of each other count as the same place.
function roundCoordinate(value: number): number {
  return Math.round(value * 1e5) / 1e5;
}

function isSameLocation(a: LocationInput, b: LocationInput): boolean {
  if (a.kind === "address" && b.kind === "address") {
    return normalizeAddress(a.address) === normalizeAddress(b.address);
  }
  if (a.kind === "coordinates" && b.kind === "coordinates") {
    return (
      roundCoordinate(a.lat) === roundCoordinate(b.lat) &&
      roundCoordinate(a.lng) === roundCoordinate(b.lng)
    );
  }
  // An address and a coordinate pair can't be compared without geocoding.
  return false;
}

/*
 * Returns the cleaned origin and destination, or throws an INVALID_INPUT
 * TransitRouteError that lists every problem found (both fields are checked).
*/
export function validateRouteRequest(body: unknown): RouteRequest {
  if (typeof body !== "object" || body === null || Array.isArray(body)) {
    throw new TransitRouteError(
      "INVALID_INPUT",
      "Request body must be a JSON object with origin and destination"
    );
  }

  const { origin, destination } = body as Record<string, unknown>;
  const parsedOrigin = parseLocation(origin, "origin");
  const parsedDestination = parseLocation(destination, "destination");

  const details: Record<string, string> = {};
  if (!parsedOrigin.ok) {
    details.origin = parsedOrigin.error;
  }
  if (!parsedDestination.ok) {
    details.destination = parsedDestination.error;
  }
  if (!parsedOrigin.ok || !parsedDestination.ok) {
    throw new TransitRouteError(
      "INVALID_INPUT",
      "Invalid origin or destination",
      { details }
    );
  }

  if (isSameLocation(parsedOrigin.value, parsedDestination.value)) {
    throw new TransitRouteError(
      "INVALID_INPUT",
      "Origin and destination must be different",
      { details: { destination: "destination must differ from origin" } }
    );
  }

  return { origin: parsedOrigin.value, destination: parsedDestination.value };
}
