import assert from "node:assert/strict";
import { describe, it } from "node:test";

import { WmataApiError } from "./wmata";
import { MAX_ENTRIES, PREDICTIONS, WmataProxy } from "./wmataProxy";

function fakeWmata(respond: (url: string) => Response | Promise<Response>) {
  const calls: { url: string; key: string | undefined }[] = [];
  const fetcher = async (url: string, init: RequestInit) => {
    calls.push({ url, key: (init.headers as Record<string, string>).api_key });
    return respond(url);
  };
  return { fetcher, calls };
}

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });

describe("WmataProxy", () => {
  it("adds the key, builds WMATA's URLs and passes the body through", async () => {
    const wmata = fakeWmata(() => json({ Trains: [] }));
    const proxy = new WmataProxy(() => "secret", wmata.fetcher, () => 0);
    assert.equal((await proxy.railPredictions(["A01", "C01"])).body, '{"Trains":[]}');
    await proxy.busPredictions("1001195");
    await proxy.path("A15", "B11");
    assert.deepEqual(
      wmata.calls.map((it) => it.url),
      [
        "https://api.wmata.com/StationPrediction.svc/json/GetPrediction/A01,C01",
        "https://api.wmata.com/NextBusService.svc/json/jPredictions?StopID=1001195",
        "https://api.wmata.com/Rail.svc/json/jPath?FromStationCode=A15&ToStationCode=B11",
      ]
    );
    assert.ok(wmata.calls.every((it) => it.key === "secret"));
  });

  it("shares predictions for 20 s, then asks again", async () => {
    let now = 0;
    const wmata = fakeWmata(() => json({ Predictions: [] }));
    const proxy = new WmataProxy(() => "k", wmata.fetcher, () => now);
    await proxy.busPredictions("1");
    now = PREDICTIONS.freshMs - 1;
    await proxy.busPredictions("1");
    assert.equal(wmata.calls.length, 1);
    now = PREDICTIONS.freshMs;
    assert.equal((await proxy.busPredictions("1")).fetchedAt, PREDICTIONS.freshMs);
    assert.equal(wmata.calls.length, 2);
  });

  it("makes one call for requests that arrive together", async () => {
    const wmata = fakeWmata(() => json({ Lines: [] }));
    const proxy = new WmataProxy(() => "k", wmata.fetcher, () => 0);
    await Promise.all([proxy.lines(), proxy.lines(), proxy.lines()]);
    assert.equal(wmata.calls.length, 1);
  });

  it("serves a recent copy when WMATA fails, and fails once it is too old", async () => {
    let now = 0;
    let up = true;
    const wmata = fakeWmata(() => (up ? json({ Predictions: [] }) : new Response("", { status: 503 })));
    const proxy = new WmataProxy(() => "k", wmata.fetcher, () => now);
    await proxy.busPredictions("1");
    up = false;
    now = PREDICTIONS.staleMs - 1;
    assert.equal((await proxy.busPredictions("1")).fetchedAt, 0);
    now = PREDICTIONS.staleMs;
    await assert.rejects(proxy.busPredictions("1"), WmataApiError);
  });

  it("waits a little before asking a failing WMATA again", async () => {
    let now = 0;
    let up = true;
    const wmata = fakeWmata(() => (up ? json({ Predictions: [] }) : new Response("", { status: 503 })));
    const proxy = new WmataProxy(() => "k", wmata.fetcher, () => now);
    await proxy.busPredictions("1");
    up = false;
    now = PREDICTIONS.freshMs;
    await proxy.busPredictions("1"); // fails, serves the copy
    now = PREDICTIONS.freshMs + 1;
    await proxy.busPredictions("1"); // within the pause: no new call
    assert.equal(wmata.calls.length, 2);
  });

  it("shares rail predictions whichever platform code comes first", async () => {
    const wmata = fakeWmata(() => json({ Trains: [] }));
    const proxy = new WmataProxy(() => "k", wmata.fetcher, () => 0);
    await proxy.railPredictions(["C01", "A01"]);
    await proxy.railPredictions(["A01", "C01"]);
    assert.equal(wmata.calls.length, 1);
    assert.match(wmata.calls[0].url, /GetPrediction\/A01,C01$/);
  });

  it("keeps at most MAX_ENTRIES and drops expired predictions", async () => {
    let now = 0;
    const wmata = fakeWmata(() => json({}));
    const proxy = new WmataProxy(() => "k", wmata.fetcher, () => now);
    for (let i = 0; i < MAX_ENTRIES + 5; i++) await proxy.busPredictions(String(i));
    const cache = (proxy as unknown as { cache: Map<string, unknown> }).cache;
    assert.equal(cache.size, MAX_ENTRIES);
    now = PREDICTIONS.staleMs;
    await proxy.lines();
    assert.equal(cache.size, 1, "every prediction is past its stale limit");
  });

  it("turns a body that can't be read into a WmataApiError", async () => {
    const broken = { ok: true, status: 200, text: () => Promise.reject(new TypeError("socket reset")) } as unknown as Response;
    const proxy = new WmataProxy(() => "k", async () => broken, () => 0);
    await assert.rejects(proxy.lines(), WmataApiError);
  });

  it("never caches a body that isn't JSON", async () => {
    const wmata = fakeWmata(() => new Response("<html>", { status: 200 }));
    const proxy = new WmataProxy(() => "k", wmata.fetcher, () => 0);
    await assert.rejects(proxy.lines(), WmataApiError);
    await assert.rejects(proxy.lines(), WmataApiError);
    assert.equal(wmata.calls.length, 2);
  });

  it("refuses to call WMATA without a key", async () => {
    const wmata = fakeWmata(() => json({}));
    await assert.rejects(new WmataProxy(() => "", wmata.fetcher).lines(), /not configured/);
    assert.equal(wmata.calls.length, 0);
  });
});
