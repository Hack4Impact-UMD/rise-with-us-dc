import assert from "node:assert/strict";
import { describe, it } from "node:test";

import { RateLimiter } from "../../src/transit/rateLimit";

describe("RateLimiter", () => {
  it("allows up to the limit, then blocks with a retry time", () => {
    let now = 1_000;
    const limiter = new RateLimiter({ limit: 2, windowMs: 10_000, now: () => now });

    assert.equal(limiter.check("a").allowed, true);
    assert.equal(limiter.check("a").allowed, true);

    now += 4_000;
    const blocked = limiter.check("a");
    assert.equal(blocked.allowed, false);
    assert.equal(blocked.retryAfterSeconds, 6);
  });

  it("tracks keys separately", () => {
    const limiter = new RateLimiter({ limit: 1, windowMs: 10_000, now: () => 0 });
    assert.equal(limiter.check("a").allowed, true);
    assert.equal(limiter.check("b").allowed, true);
    assert.equal(limiter.check("a").allowed, false);
  });

  it("starts a new window after the old one ends", () => {
    let now = 0;
    const limiter = new RateLimiter({ limit: 1, windowMs: 1_000, now: () => now });
    assert.equal(limiter.check("a").allowed, true);
    assert.equal(limiter.check("a").allowed, false);
    now = 1_000;
    assert.equal(limiter.check("a").allowed, true);
  });

  it("stays bounded when many different keys show up", () => {
    const limiter = new RateLimiter({ limit: 1, windowMs: 60_000, maxKeys: 3, now: () => 0 });
    for (let i = 0; i < 50; i += 1) {
      assert.equal(limiter.check(`ip-${i}`).allowed, true);
    }
    // Oldest keys were evicted, so the newest is still tracked and limited.
    assert.equal(limiter.check("ip-49").allowed, false);
  });
});
