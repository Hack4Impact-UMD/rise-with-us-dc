import assert from "node:assert/strict";
import { describe, it } from "node:test";

import type { Response } from "express";
import type { Request } from "firebase-functions/v2/https";

import { type AppDeps, createApp } from "./app";
import { MemoryCounters, RATE_LIMITS, SNAP_DAILY_LIMIT } from "./limits";
import { WmataApiError } from "./transit/wmata";
import { WmataProxy } from "./transit/wmataProxy";

type Sent = { status: number; headers: Record<string, string>; body: unknown };

function call(
  app: ReturnType<typeof createApp>,
  method: string,
  path: string,
  options: { token?: string; query?: Record<string, string>; body?: Buffer } = {}
): Promise<Sent> {
  const req = {
    method,
    path,
    query: options.query ?? {},
    rawBody: options.body,
    header: (name: string) => (name.toLowerCase() === "x-firebase-appcheck" ? options.token : undefined),
  } as unknown as Request;
  const sent: Sent = { status: 200, headers: {}, body: undefined };
  const res = {
    status(code: number) { sent.status = code; return this; },
    set(name: string, value: string) { sent.headers[name] = value; return this; },
    json(body: unknown) { sent.body = body; return this; },
    send(body: string) { sent.body = JSON.parse(body); return this; },
  } as unknown as Response;
  return app(req, res).then(() => sent);
}

function testApp(overrides: Partial<AppDeps> = {}) {
  const wmataCalls: string[] = [];
  const wmata = new WmataProxy(
    () => "k",
    async (url) => {
      wmataCalls.push(url);
      return new Response(JSON.stringify({ from: url }));
    },
    () => 0
  );
  const counters = new MemoryCounters();
  const app = createApp({
    verifyAppCheck: async (token) => (token === "good" || token === "other" ? "1:123:android:abc" : null),
    counters,
    wmata,
    stations: async () => [],
    gemini: async () => ({ ok: true, reply: { foodFound: false, recipes: [] } }),
    policy: { neverUseIngredients: [], allowedTools: ["spoon"] },
    now: () => 0,
    ...overrides,
  });
  return { app, wmataCalls, counters };
}

describe("api", () => {
  it("answers /health without App Check", async () => {
    assert.deepEqual(await call(testApp().app, "GET", "/health"), { status: 200, headers: {}, body: { ok: true } });
  });

  it("refuses every keyed route without a valid App Check token", async () => {
    const { app, wmataCalls } = testApp();
    const routes: [string, string][] = [
      ["GET", "/transit/stations"], ["GET", "/transit/arrivals/rail"], ["GET", "/transit/arrivals/bus"],
      ["GET", "/transit/lines"], ["GET", "/transit/path"], ["POST", "/snap"],
    ];
    for (const [method, path] of routes) {
      assert.equal((await call(app, method, path)).status, 401, path);
      assert.equal((await call(app, method, path, { token: "forged" })).status, 401, path);
    }
    assert.equal(wmataCalls.length, 0);
  });

  it("passes WMATA arrivals through with when they were fetched", async () => {
    const { app, wmataCalls } = testApp();
    const rail = await call(app, "GET", "/transit/arrivals/rail", { token: "good", query: { station: "A01,C01" } });
    assert.equal(rail.status, 200);
    assert.equal(rail.headers["X-Fetched-At"], "1970-01-01T00:00:00.000Z");
    const bus = await call(app, "GET", "/api/transit/arrivals/bus", { token: "good", query: { stop: "1001195" } });
    assert.equal(bus.status, 200, "Hosting's /api prefix is accepted");
    assert.deepEqual(wmataCalls, [
      "https://api.wmata.com/StationPrediction.svc/json/GetPrediction/A01,C01",
      "https://api.wmata.com/NextBusService.svc/json/jPredictions?StopID=1001195",
    ]);
  });

  it("rejects bad stop and station codes before calling WMATA", async () => {
    const { app, wmataCalls } = testApp();
    const bad: [string, Record<string, string>][] = [
      ["/transit/arrivals/rail", {}],
      ["/transit/arrivals/rail", { station: "A01,../x" }],
      ["/transit/arrivals/rail", { station: "A01,A02,A03,A04,A05" }],
      ["/transit/arrivals/bus", { stop: "12a" }],
      ["/transit/path", { from: "A15" }],
    ];
    for (const [path, query] of bad) {
      assert.equal((await call(app, "GET", path, { token: "good", query })).status, 400, JSON.stringify(query));
    }
    assert.equal(wmataCalls.length, 0);
  });

  it("rate limits each token separately", async () => {
    const { app } = testApp();
    const query = { stop: "1" };
    for (let i = 0; i < RATE_LIMITS.transit.limit; i++) {
      assert.equal((await call(app, "GET", "/transit/arrivals/bus", { token: "good", query })).status, 200);
    }
    const limited = await call(app, "GET", "/transit/arrivals/bus", { token: "good", query });
    assert.equal(limited.status, 429);
    assert.equal(limited.headers["Retry-After"], "60");
    assert.equal((await call(app, "GET", "/transit/arrivals/bus", { token: "other", query })).status, 200);
  });

  it("caps all callers on an instance, however many tokens they bring", async () => {
    const { app } = testApp({ verifyAppCheck: async () => "1:123:android:abc" });
    const query = { stop: "1" };
    for (let i = 0; i < RATE_LIMITS.stations.instanceLimit; i++) {
      assert.equal((await call(app, "GET", "/transit/stations", { token: `fresh-${i}`, query })).status, 200);
    }
    assert.equal((await call(app, "GET", "/transit/stations", { token: "fresh-again", query })).status, 429);
  });

  it("says how long is left in the window", async () => {
    let now = 45_000;
    const { app } = testApp({ now: () => now });
    for (let i = 0; i < RATE_LIMITS.stations.limit; i++) await call(app, "GET", "/transit/stations", { token: "good" });
    const limited = await call(app, "GET", "/transit/stations", { token: "good" });
    assert.equal(limited.headers["Retry-After"], "15");
  });

  it("turns a WMATA outage into a 502", async () => {
    const { app } = testApp({ stations: async () => { throw new WmataApiError("down"); } });
    assert.equal((await call(app, "GET", "/transit/stations", { token: "good" })).status, 502);
  });

  it("answers /snap with a SnapResponse and counts the daily budget", async () => {
    const { app, counters } = testApp();
    const photo = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0, 0, 0, 0, 0]);
    const sent = await call(app, "POST", "/snap", { token: "good", body: photo });
    assert.deepEqual(sent, { status: 200, headers: {}, body: { result: "BAD_PHOTO" } });
    const [budget] = [...counters.counts].filter(([id]) => id.startsWith("snap_"));
    assert.deepEqual(budget, ["snap_1969-12-31", 1]);
    assert.ok(SNAP_DAILY_LIMIT > 0);
    assert.deepEqual((await call(app, "POST", "/snap", { token: "good" })).body, { result: "BAD_PHOTO" });
  });

  it("knows the wrong method from an unknown path", async () => {
    const { app } = testApp();
    assert.equal((await call(app, "GET", "/snap", { token: "good" })).status, 405);
    assert.equal((await call(app, "GET", "/nope", { token: "good" })).status, 404);
  });
});
