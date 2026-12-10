import assert from "node:assert/strict";
import { describe, it } from "node:test";

import { TransitRouteError } from "../../src/transit/errors";
import {
  fetchTransitRoutes,
  FIELD_MASK,
  GOOGLE_ROUTES_URL,
} from "../../src/transit/googleMaps";
import type { LocationInput } from "../../src/transit/validation";
import {
  fakeFetch,
  fakeFetchWithRoutes,
  installNetworkGuard,
  jsonResponse,
  wmataRoute,
} from "./fixtures";

installNetworkGuard();

const origin: LocationInput = { kind: "address", address: "Metro Center, Washington, DC" };
const destination: LocationInput = { kind: "coordinates", lat: 39.1204, lng: -77.1646 };
const SECRET = "test-secret-key-123";

function run(fetchImpl: typeof fetch, timeoutMs?: number) {
  return fetchTransitRoutes({ apiKey: SECRET, origin, destination, fetchImpl, timeoutMs });
}

function failsWith(code: string, status: number): (error: unknown) => boolean {
  return (error) =>
    error instanceof TransitRouteError && error.code === code && error.status === status;
}

describe("fetchTransitRoutes: request", () => {
  it("calls the Routes API once with TRANSIT mode and alternatives", async () => {
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
    await run(fetchImpl);

    assert.equal(calls.length, 1);
    assert.equal(calls[0].url, GOOGLE_ROUTES_URL);
    assert.equal(calls[0].init.method, "POST");

    const body = JSON.parse(String(calls[0].init.body));
    assert.equal(body.travelMode, "TRANSIT");
    assert.equal(body.computeAlternativeRoutes, true);
    assert.deepEqual(body.origin, { address: "Metro Center, Washington, DC" });
    assert.deepEqual(body.destination, {
      location: { latLng: { latitude: 39.1204, longitude: -77.1646 } },
    });
  });

  it("sends the key in a header, never in the URL or body", async () => {
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
    await run(fetchImpl);

    const headers = calls[0].init.headers as Record<string, string>;
    assert.equal(headers["X-Goog-Api-Key"], SECRET);
    assert.equal(headers["X-Goog-FieldMask"], FIELD_MASK);
    assert.ok(!calls[0].url.includes(SECRET));
    assert.ok(!String(calls[0].init.body).includes(SECRET));
  });

  it("sets a request timeout signal", async () => {
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
    await run(fetchImpl);
    assert.ok(calls[0].init.signal instanceof AbortSignal);
  });
});

describe("fetchTransitRoutes: responses", () => {
  it("returns all routes in Google's order", async () => {
    const routes = [wmataRoute(900), wmataRoute(800)];
    const { fetchImpl } = fakeFetchWithRoutes(routes);
    const result = await run(fetchImpl);
    assert.equal(result.length, 2);
    assert.equal(result[0].duration, "900s");
    assert.equal(result[1].duration, "800s");
  });

  it("returns [] for an empty reply ({}), which is how Google says no route", async () => {
    assert.deepEqual(await run(fakeFetch(() => jsonResponse({})).fetchImpl), []);
    assert.deepEqual(await run(fakeFetch(() => jsonResponse({ routes: [] })).fetchImpl), []);
  });

  it("maps a 404 to NO_ROUTE_FOUND", async () => {
    const { fetchImpl } = fakeFetch(() =>
      jsonResponse({ error: { code: 404, status: "NOT_FOUND", message: "x" } }, 404)
    );
    await assert.rejects(run(fetchImpl), failsWith("NO_ROUTE_FOUND", 404));
  });
});

describe("fetchTransitRoutes: failures", () => {
  it("maps a timeout to GOOGLE_TIMEOUT (504)", async () => {
    const { fetchImpl } = fakeFetch(() => {
      throw new DOMException("The operation timed out", "TimeoutError");
    });
    await assert.rejects(run(fetchImpl), failsWith("GOOGLE_TIMEOUT", 504));
  });

  it("maps an aborted request to GOOGLE_TIMEOUT (504)", async () => {
    const { fetchImpl } = fakeFetch(() => {
      throw new DOMException("aborted", "AbortError");
    });
    await assert.rejects(run(fetchImpl), failsWith("GOOGLE_TIMEOUT", 504));
  });

  it("really times out a request that never answers", async () => {
    const { fetchImpl } = fakeFetch(
      (call) =>
        new Promise<Response>((_resolve, reject) => {
          call.init.signal?.addEventListener("abort", () => reject(call.init.signal?.reason));
        })
    );
    // AbortSignal.timeout() uses an unref'd timer, and this fake fetch holds no socket,
    // so without this ref'd timer the event loop would empty and the test runner would
    // give up. (A real fetch's open socket keeps the loop alive in production.)
    const keepAlive = setTimeout(() => {}, 5_000);
    try {
      await assert.rejects(run(fetchImpl, 20), failsWith("GOOGLE_TIMEOUT", 504));
    } finally {
      clearTimeout(keepAlive);
    }
  });

  it("maps HTTP 429 to GOOGLE_QUOTA_EXCEEDED (503) with a retry hint", async () => {
    const { fetchImpl } = fakeFetch(() =>
      jsonResponse({ error: { code: 429, status: "RESOURCE_EXHAUSTED", message: "quota" } }, 429)
    );
    await assert.rejects(run(fetchImpl), (error: unknown) => {
      assert.ok(error instanceof TransitRouteError);
      assert.equal(error.code, "GOOGLE_QUOTA_EXCEEDED");
      assert.equal(error.status, 503);
      assert.ok((error.retryAfterSeconds ?? 0) > 0);
      return true;
    });
  });

  it("treats RESOURCE_EXHAUSTED on other statuses as a quota error too", async () => {
    const { fetchImpl } = fakeFetch(() =>
      jsonResponse({ error: { code: 403, status: "RESOURCE_EXHAUSTED" } }, 403)
    );
    await assert.rejects(run(fetchImpl), failsWith("GOOGLE_QUOTA_EXCEEDED", 503));
  });

  it("maps 5xx to GOOGLE_API_ERROR (502) without leaking Google's message", async () => {
    const { fetchImpl } = fakeFetch(() =>
      jsonResponse({ error: { code: 500, status: "INTERNAL", message: "secret internal detail" } }, 500)
    );
    await assert.rejects(run(fetchImpl), (error: unknown) => {
      assert.ok(error instanceof TransitRouteError);
      assert.equal(error.code, "GOOGLE_API_ERROR");
      assert.equal(error.status, 502);
      assert.ok(!error.message.includes("secret internal detail"));
      return true;
    });
  });

  it("maps a rejected key (403 PERMISSION_DENIED) to GOOGLE_API_ERROR", async () => {
    const { fetchImpl } = fakeFetch(() =>
      jsonResponse({ error: { code: 403, status: "PERMISSION_DENIED" } }, 403)
    );
    await assert.rejects(run(fetchImpl), failsWith("GOOGLE_API_ERROR", 502));
  });

  it("maps a network failure to GOOGLE_API_ERROR (502)", async () => {
    const { fetchImpl } = fakeFetch(() => {
      throw new TypeError("fetch failed");
    });
    await assert.rejects(run(fetchImpl), failsWith("GOOGLE_API_ERROR", 502));
  });

  it("maps a non-JSON 200 body to GOOGLE_API_ERROR", async () => {
    const { fetchImpl } = fakeFetch(() => new Response("<html>sign in</html>", { status: 200 }));
    await assert.rejects(run(fetchImpl), failsWith("GOOGLE_API_ERROR", 502));
  });

  it("maps an unexpected routes shape to GOOGLE_API_ERROR", async () => {
    const { fetchImpl } = fakeFetch(() => jsonResponse({ routes: "nope" }));
    await assert.rejects(run(fetchImpl), failsWith("GOOGLE_API_ERROR", 502));
  });
});
