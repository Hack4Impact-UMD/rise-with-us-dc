/*
 * functions/src/transit/errors.ts
 *
 * One error type for the whole route endpoint. Every failure leaves the handler as
 *   { "error": "<message>", "code": "<CODE>", "details"?: { ... } }
 * (`error` stays a plain string like the other endpoints in index.ts).
 * Messages are written for the app, never copied from Google.
*/

export type TransitErrorCode =
  | "INVALID_INPUT"
  | "METHOD_NOT_ALLOWED"
  | "UNSUPPORTED_LOCATION"
  | "NO_ROUTE_FOUND"
  | "NO_WMATA_ROUTE"
  | "RATE_LIMITED"
  | "GOOGLE_QUOTA_EXCEEDED"
  | "GOOGLE_TIMEOUT"
  | "GOOGLE_API_ERROR"
  | "INTERNAL_ERROR";

export const ERROR_STATUS: Record<TransitErrorCode, number> = {
  INVALID_INPUT: 400,
  METHOD_NOT_ALLOWED: 405,
  UNSUPPORTED_LOCATION: 422,
  NO_ROUTE_FOUND: 404,
  NO_WMATA_ROUTE: 422,
  RATE_LIMITED: 429,
  GOOGLE_QUOTA_EXCEEDED: 503,
  GOOGLE_TIMEOUT: 504,
  GOOGLE_API_ERROR: 502,
  INTERNAL_ERROR: 500,
};

export interface TransitErrorOptions {
  // Per-field messages, e.g. { origin: "origin is required" }.
  details?: Record<string, string>;
  // Sent as the Retry-After header.
  retryAfterSeconds?: number;
}

export class TransitRouteError extends Error {
  readonly code: TransitErrorCode;
  readonly status: number;
  readonly details?: Record<string, string>;
  readonly retryAfterSeconds?: number;

  constructor(
    code: TransitErrorCode,
    message: string,
    options: TransitErrorOptions = {}
  ) {
    super(message);
    this.name = "TransitRouteError";
    this.code = code;
    this.status = ERROR_STATUS[code];
    this.details = options.details;
    this.retryAfterSeconds = options.retryAfterSeconds;
  }
}

export interface TransitErrorBody {
  error: string;
  code: TransitErrorCode;
  details?: Record<string, string>;
}

export function toErrorBody(error: TransitRouteError): TransitErrorBody {
  const body: TransitErrorBody = { error: error.message, code: error.code };
  if (error.details) {
    body.details = error.details;
  }
  return body;
}
