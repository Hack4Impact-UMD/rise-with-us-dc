import assert from "node:assert/strict";
import { describe, it } from "node:test";

import { RateLimiter } from "../../src/transit/rateLimit";
import {
  handleTransitRoute,
  type TransitRouteDeps,
} from "../../src/transit/route";
import type { GoogleRoute, TransitRouteResponse } from "../../src/transit/types";
import {
  DUPONT,
  fakeFetch,
  fakeFetchWithRoutes,
  fakeRequest,
  FakeResponse,
  installNetworkGuard,
  jsonResponse,
  METRO_CENTER,
  mixedRoute,
  otherAgencyRoute,
  route,
  transitStep,
  walkStep,
  wmataRoute,
} from "./fixtures";

installNetworkGuard();

const VALID_BODY = {
  origin: "Metro Center, Washington, DC",
  destination: "Dupont Circle, Washington, DC",
};

function deps(fetchImpl: typeof fetch, extra: Partial<TransitRouteDeps> = {}): TransitRouteDeps {
  return { getApiKey: () => "test-key", fetchImpl, rateLimiter: null, ...extra };
}

async function call(
  body: unknown,
  routeDeps: TransitRouteDeps,
  options: { method?: string; ip?: string } = {}
): Promise<FakeResponse> {
  const res = new FakeResponse();
  await handleTransitRoute(fakeRequest(body, options), res, routeDeps);
  return res;
}

function assertError(res: FakeResponse, status: number, code: string): void {
  assert.equal(res.statusCode, status);
  const body = res.body as { error: unknown; code: unknown };
  assert.equal(typeof body.error, "string");
  assert.equal(body.code, code);
}

describe("handleTransitRoute: success", () => {
  it("returns a valid WMATA-only route as normalized JSON", async () => {
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute(900)]);
    const res = await call(VALID_BODY, deps(fetchImpl));

    assert.equal(res.statusCode, 200);
    assert.equal(res.headers["Cache-Control"], "no-store");
    assert.equal(calls.length, 1);

    const body = res.body as TransitRouteResponse;
    assert.equal(body.route.durationSeconds, 900);
    assert.equal(body.route.distanceMeters, 5300);
    assert.equal(body.route.transferCount, 0);
    assert.deepEqual(
      body.route.steps.map((s) => s.type),
      ["walking", "transit", "walking"]
    );
    assert.equal(body.route.start.name, "Metro Center, Washington, DC");
    assert.equal(body.route.end.name, "Dupont Circle, Washington, DC");
    assert.deepEqual(body.meta, { alternativesEvaluated: 1, wmataOnlyAlternatives: 1 });
  });

  it("returns a valid alternative when Google's first route is not WMATA-only", async () => {
    const routes: GoogleRoute[] = [otherAgencyRoute(300), mixedRoute(400), wmataRoute(1100)];
    const res = await call(VALID_BODY, deps(fakeFetchWithRoutes(routes).fetchImpl));

    assert.equal(res.statusCode, 200);
    const body = res.body as TransitRouteResponse;
    assert.equal(body.route.durationSeconds, 1100);
    assert.deepEqual(body.meta, { alternativesEvaluated: 3, wmataOnlyAlternatives: 1 });
  });

  it("returns the fastest of several WMATA-only alternatives, not Google's first", async () => {
    const routes = [wmataRoute(1500), wmataRoute(700), wmataRoute(1000)];
    const res = await call(VALID_BODY, deps(fakeFetchWithRoutes(routes).fetchImpl));

    assert.equal((res.body as TransitRouteResponse).route.durationSeconds, 700);
  });

  it("accepts coordinates and leaves the end names empty", async () => {
    const { fetchImpl } = fakeFetchWithRoutes([wmataRoute()]);
    const res = await call(
      {
        origin: { lat: METRO_CENTER[0], lng: METRO_CENTER[1] },
        destination: { lat: DUPONT[0], lng: DUPONT[1] },
      },
      deps(fetchImpl)
    );
    assert.equal(res.statusCode, 200);
    assert.equal((res.body as TransitRouteResponse).route.start.name, null);
  });

  it("never exposes Google's raw response", async () => {
    const res = await call(VALID_BODY, deps(fakeFetchWithRoutes([wmataRoute()]).fetchImpl));
    const text = JSON.stringify(res.body);
    for (const raw of ["transitDetails", "staticDuration", "phoneNumber", "agencies", "latLng", "routes"]) {
      assert.ok(!text.includes(raw), `response should not contain ${raw}`);
    }
  });
});

describe("handleTransitRoute: no WMATA-only route", () => {
  it("returns 422 NO_WMATA_ROUTE when every route uses another agency", async () => {
    const res = await call(
      VALID_BODY,
      deps(fakeFetchWithRoutes([otherAgencyRoute(), otherAgencyRoute(700)]).fetchImpl)
    );
    assertError(res, 422, "NO_WMATA_ROUTE");
  });

  it("returns 422 NO_WMATA_ROUTE for mixed-agency routes", async () => {
    const res = await call(VALID_BODY, deps(fakeFetchWithRoutes([mixedRoute()]).fetchImpl));
    assertError(res, 422, "NO_WMATA_ROUTE");
  });

  it("returns 422 NO_WMATA_ROUTE when agency information is missing or ambiguous", async () => {
    const missing = route([walkStep(), transitStep({ agencies: null })]);
    const empty = route([walkStep(), transitStep({ agencies: [] })]);
    const conflicting = route([
      transitStep({ agencies: [{ name: "Ride On", uri: "https://www.wmata.com/" }] }),
    ]);
    const res = await call(
      VALID_BODY,
      deps(fakeFetchWithRoutes([missing, empty, conflicting]).fetchImpl)
    );
    assertError(res, 422, "NO_WMATA_ROUTE");
  });
});

describe("handleTransitRoute: no route and unsupported locations", () => {
  it("returns 404 NO_ROUTE_FOUND when Google returns no routes", async () => {
    for (const reply of [{}, { routes: [] }]) {
      const res = await call(VALID_BODY, deps(fakeFetch(() => jsonResponse(reply)).fetchImpl));
      assertError(res, 404, "NO_ROUTE_FOUND");
    }
  });

  it("rejects coordinates outside the service area before calling Google", async () => {
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
    const res = await call(
      {
        origin: { lat: 40.7128, lng: -74.006 }, // New York
        destination: { lat: DUPONT[0], lng: DUPONT[1] },
      },
      deps(fetchImpl)
    );
    assertError(res, 422, "UNSUPPORTED_LOCATION");
    assert.equal(calls.length, 0);
  });

  it("rejects an address that Google places outside the service area", async () => {
    const farAway = route([walkStep(), transitStep({})], { end: [39.2904, -76.6122] }); // Baltimore
    const res = await call(VALID_BODY, deps(fakeFetchWithRoutes([farAway]).fetchImpl));
    assertError(res, 422, "UNSUPPORTED_LOCATION");
    assert.deepEqual((res.body as { details: unknown }).details, {
      destination: "destination is outside the WMATA service area",
    });
  });
});

describe("handleTransitRoute: invalid input", () => {
  for (const [label, body] of [
    ["a missing body", undefined],
    ["a missing destination", { origin: "Metro Center" }],
    ["an empty origin", { origin: "  ", destination: "Dupont Circle" }],
    ["a malformed origin", { origin: { lat: "x", lng: 1 }, destination: "Dupont Circle" }],
    ["identical locations", { origin: "Metro Center", destination: "metro center" }],
  ] as const) {
    it(`returns 400 INVALID_INPUT for ${label} without calling Google`, async () => {
      const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
      const res = await call(body, deps(fetchImpl));
      assertError(res, 400, "INVALID_INPUT");
      assert.equal(calls.length, 0);
    });
  }

  it("returns 405 for non-POST methods", async () => {
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
    const res = await call(VALID_BODY, deps(fetchImpl), { method: "GET" });
    assertError(res, 405, "METHOD_NOT_ALLOWED");
    assert.equal(res.headers.Allow, "POST");
    assert.equal(calls.length, 0);
  });
});

describe("handleTransitRoute: Google failures", () => {
  it("returns 504 GOOGLE_TIMEOUT when Google times out", async () => {
    const { fetchImpl } = fakeFetch(() => {
      throw new DOMException("timed out", "TimeoutError");
    });
    assertError(await call(VALID_BODY, deps(fetchImpl)), 504, "GOOGLE_TIMEOUT");
  });

  it("returns 503 GOOGLE_QUOTA_EXCEEDED with Retry-After on quota errors", async () => {
    const { fetchImpl } = fakeFetch(() =>
      jsonResponse({ error: { status: "RESOURCE_EXHAUSTED" } }, 429)
    );
    const res = await call(VALID_BODY, deps(fetchImpl));
    assertError(res, 503, "GOOGLE_QUOTA_EXCEEDED");
    assert.ok(Number(res.headers["Retry-After"]) > 0);
  });

  it("returns 502 GOOGLE_API_ERROR on Google server errors, without Google's message", async () => {
    const { fetchImpl } = fakeFetch(() =>
      jsonResponse({ error: { status: "INTERNAL", message: "private upstream detail" } }, 500)
    );
    const res = await call(VALID_BODY, deps(fetchImpl));
    assertError(res, 502, "GOOGLE_API_ERROR");
    assert.ok(!JSON.stringify(res.body).includes("private upstream detail"));
  });
});

describe("handleTransitRoute: internal errors and abuse protection", () => {
  it("returns 500 INTERNAL_ERROR when the API key is not configured, without calling Google", async () => {
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
    const res = await call(VALID_BODY, deps(fetchImpl, { getApiKey: () => "" }));
    assertError(res, 500, "INTERNAL_ERROR");
    assert.equal(calls.length, 0);
    assert.ok(!JSON.stringify(res.body).includes("GOOGLE_ROUTES_API_KEY"));
  });

  it("returns 500 INTERNAL_ERROR for unexpected exceptions", async () => {
    const { fetchImpl } = fakeFetchWithRoutes([wmataRoute()]);
    const res = await call(
      VALID_BODY,
      deps(fetchImpl, {
        getApiKey: () => {
          throw new Error("secret store exploded: do-not-leak");
        },
      })
    );
    assertError(res, 500, "INTERNAL_ERROR");
    assert.ok(!JSON.stringify(res.body).includes("do-not-leak"));
  });

  it("returns 429 RATE_LIMITED with Retry-After after too many requests from one client", async () => {
    const limiter = new RateLimiter({ limit: 2, windowMs: 60_000, now: () => 0 });
    const { fetchImpl, calls } = fakeFetchWithRoutes([wmataRoute()]);
    const routeDeps = deps(fetchImpl, { rateLimiter: limiter });

    assert.equal((await call(VALID_BODY, routeDeps, { ip: "198.51.100.1" })).statusCode, 200);
    assert.equal((await call(VALID_BODY, routeDeps, { ip: "198.51.100.1" })).statusCode, 200);

    const blocked = await call(VALID_BODY, routeDeps, { ip: "198.51.100.1" });
    assertError(blocked, 429, "RATE_LIMITED");
    assert.ok(Number(blocked.headers["Retry-After"]) > 0);
    assert.equal(calls.length, 2); // the blocked request never reached Google

    // A different client is unaffected.
    assert.equal((await call(VALID_BODY, routeDeps, { ip: "198.51.100.2" })).statusCode, 200);
  });

  it("counts invalid requests toward the rate limit", async () => {
    const limiter = new RateLimiter({ limit: 1, windowMs: 60_000, now: () => 0 });
    const routeDeps = deps(fakeFetchWithRoutes([wmataRoute()]).fetchImpl, { rateLimiter: limiter });

    assertError(await call({}, routeDeps), 400, "INVALID_INPUT");
    assertError(await call({}, routeDeps), 429, "RATE_LIMITED");
  });

  it("uses one error shape for every failure", async () => {
    const failures = [
      await call({}, deps(fakeFetchWithRoutes([]).fetchImpl)),
      await call(VALID_BODY, deps(fakeFetchWithRoutes([]).fetchImpl)),
      await call(VALID_BODY, deps(fakeFetchWithRoutes([mixedRoute()]).fetchImpl)),
      await call(VALID_BODY, deps(fakeFetchWithRoutes([wmataRoute()]).fetchImpl), { method: "PUT" }),
    ];
    for (const res of failures) {
      const keys = Object.keys(res.body as object);
      assert.ok(keys.includes("error") && keys.includes("code"));
      assert.ok(keys.every((key) => ["error", "code", "details"].includes(key)));
    }
  });
});
