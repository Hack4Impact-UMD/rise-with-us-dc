import assert from "node:assert/strict";
import { describe, it } from "node:test";

import type { GeminiClient, GeminiReply } from "./gemini";
import { decode, generateRequest, httpGeminiClient } from "./gemini";
import { MAX_PHOTO_BYTES, readPhoto, snap, type SnapDeps } from "./snap";
import type { GeneratedRecipe, SafetyPolicy } from "./types";

const policy: SafetyPolicy = { neverUseIngredients: ["peanut"], allowedTools: ["spoon"] };
const recipe: GeneratedRecipe = {
  title: "Beans",
  mealType: "LUNCH",
  minutes: 2,
  servings: 1,
  ingredients: [{ name: "canned beans", amount: "1 can" }],
  utensils: [{ name: "spoon" }],
  steps: [{ instruction: "Mix the beans." }],
};
const invalid = { ...recipe, minutes: 16 };
const jpeg = readPhoto(Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0, 0, 0, 0, 0]));

function deps(reply: () => Promise<GeminiReply> | GeminiReply, budget = Infinity) {
  let calls = 0;
  let reserved = 0;
  const value: SnapDeps = {
    gemini: async () => {
      calls++;
      return reply();
    },
    policy,
    reserve: async () => reserved++ < budget,
    retryDelayMs: 0,
  };
  return { value, calls: () => calls };
}

const recipes = (...list: GeneratedRecipe[]): GeminiReply => ({ ok: true, reply: { foodFound: true, recipes: list } });

describe("readPhoto", () => {
  it("takes only JPEG and PNG within the size limit", () => {
    assert.equal(jpeg?.mimeType, "image/jpeg");
    assert.equal(readPhoto(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0]))?.mimeType, "image/png");
    assert.equal(readPhoto(Buffer.from("GIF89a....")), null);
    assert.equal(readPhoto(Buffer.alloc(0)), null);
    assert.equal(readPhoto(undefined), null);
    const big = Buffer.alloc(MAX_PHOTO_BYTES + 1);
    big.set([0xff, 0xd8, 0xff]);
    assert.equal(readPhoto(big), null);
  });
});

describe("snap", () => {
  it("returns the safe recipes", async () => {
    const d = deps(() => recipes(recipe, invalid));
    assert.deepEqual(await snap(jpeg, d.value), { result: "RECIPES", recipes: [recipe] });
    assert.equal(d.calls(), 1);
  });

  it("makes no call without a policy or with a bad photo", async () => {
    const d = deps(() => assert.fail("unexpected call"));
    assert.deepEqual(await snap(jpeg, { ...d.value, policy: null }), { result: "FAILED", reason: "NOT_CONFIGURED" });
    assert.deepEqual(await snap(null, d.value), { result: "BAD_PHOTO" });
  });

  it("retries when no recipe is safe, then fails", async () => {
    for (const reply of [recipes(), recipes(invalid, invalid)]) {
      const d = deps(() => reply);
      assert.deepEqual(await snap(jpeg, d.value), { result: "FAILED", reason: "INVALID_REPLY" });
      assert.equal(d.calls(), 2);
    }
  });

  it("does not let an oversized reply through", async () => {
    const d = deps(() => recipes(recipe, recipe, recipe));
    assert.deepEqual(await snap(jpeg, d.value), { result: "FAILED", reason: "INVALID_REPLY" });
  });

  it("reports no food as a bad photo", async () => {
    const d = deps(() => ({ ok: true, reply: { foodFound: false, recipes: [] } }));
    assert.deepEqual(await snap(jpeg, d.value), { result: "BAD_PHOTO" });
  });

  it("retries a passing failure but not a permanent one", async () => {
    const retryable = deps(() => ({ ok: false, reason: "SERVICE_UNAVAILABLE", retryable: true }));
    assert.deepEqual(await snap(jpeg, retryable.value), { result: "FAILED", reason: "SERVICE_UNAVAILABLE" });
    assert.equal(retryable.calls(), 2);
    const permanent = deps(() => ({ ok: false, reason: "REQUEST", retryable: false }));
    assert.deepEqual(await snap(jpeg, permanent.value), { result: "FAILED", reason: "REQUEST" });
    assert.equal(permanent.calls(), 1);
  });

  it("counts each attempt against the daily budget", async () => {
    const d = deps(() => ({ ok: false, reason: "NETWORK", retryable: true }), 1);
    assert.deepEqual(await snap(jpeg, d.value), { result: "LIMIT_REACHED" });
    assert.equal(d.calls(), 1);
  });

  it("times out at the deadline", async () => {
    const slow: GeminiClient = (_photo, _policy, signal) =>
      new Promise((_resolve, reject) => signal.addEventListener("abort", () => reject(signal.reason)));
    const d = deps(() => recipes(recipe));
    assert.deepEqual(await snap(jpeg, { ...d.value, gemini: slow, deadlineMs: 20 }), { result: "TIMED_OUT" });
  });
});

describe("gemini", () => {
  it("sends the fixed prompt, the policy and the photo, and no key", () => {
    const body = JSON.stringify(generateRequest(jpeg!, policy));
    assert.match(body, /First decide whether any food is visible/);
    assert.match(body, /Sticker lists/);
    assert.match(body, /"neverUseIngredients\\":\[\\"peanut\\"\]/);
    assert.match(body, /"mimeType":"image\/jpeg"/);
    assert.doesNotMatch(body, /api.?key/i);
  });

  it("decodes Gemini's terminal states", () => {
    assert.deepEqual(decode({}), { ok: false, reason: "BLOCKED", retryable: false });
    assert.deepEqual(decode({ candidates: [{ finishReason: "MAX_TOKENS" }] }), {
      ok: false, reason: "INVALID_REPLY", retryable: true,
    });
    assert.deepEqual(decode({ candidates: [{ finishReason: "SAFETY" }] }), {
      ok: false, reason: "INVALID_REPLY", retryable: false,
    });
    const text = JSON.stringify({ foodFound: true, recipes: [recipe] });
    const halves = [{ text: text.slice(0, 10) }, { text: text.slice(10) }];
    assert.deepEqual(decode({ candidates: [{ finishReason: "STOP", content: { parts: halves } }] }), {
      ok: true, reply: { foodFound: true, recipes: [recipe] },
    });
    assert.deepEqual(decode({ candidates: [{ finishReason: "STOP", content: { parts: [{ text: "{nope" }] } }] }), {
      ok: false, reason: "INVALID_REPLY", retryable: true,
    });
  });
});

describe("httpGeminiClient", () => {
  const ask = (signal = new AbortController().signal) => httpGeminiClient("key")(jpeg!, policy, signal);

  it("asks Gemini Helium, with the key in a header and not in the URL", async (t) => {
    const mock = t.mock.method(globalThis, "fetch", async () => new Response("{}"));
    await ask();
    const [url, init] = mock.mock.calls[0].arguments as [string, RequestInit];
    assert.equal(url, "https://generativelanguage.googleapis.com/v1beta/models/gemini-helium:generateContent");
    assert.equal((init.headers as Record<string, string>)["x-goog-api-key"], "key");
  });

  it("sorts HTTP errors and unreadable replies into reasons, and says which to retry", async (t) => {
    const cases: [number, string, string, boolean][] = [
      [400, "{}", "REQUEST", false],
      [429, "{}", "RATE_LIMITED", false],
      [503, "{}", "SERVICE_UNAVAILABLE", true],
      [200, "<html>", "INVALID_REPLY", true],
      [200, "{}", "BLOCKED", false],
    ];
    for (const [status, body, reason, retryable] of cases) {
      const mock = t.mock.method(globalThis, "fetch", async () => new Response(body, { status }));
      assert.deepEqual(await ask(), { ok: false, reason, retryable }, `${status} ${body}`);
      mock.mock.restore();
    }
  });

  it("retries a network failure but passes the deadline on", async (t) => {
    t.mock.method(globalThis, "fetch", async () => {
      throw new TypeError("fetch failed");
    });
    assert.deepEqual(await ask(), { ok: false, reason: "NETWORK", retryable: true });
    await assert.rejects(ask(AbortSignal.abort()), TypeError);
  });
});
