import assert from "node:assert/strict";
import { describe, it } from "node:test";

import { TransitRouteError } from "../../src/transit/errors";
import {
  isInWmataServiceArea,
  MAX_ADDRESS_LENGTH,
  validateRouteRequest,
} from "../../src/transit/validation";

function isInvalidInput(error: unknown): boolean {
  return (
    error instanceof TransitRouteError &&
    error.code === "INVALID_INPUT" &&
    error.status === 400
  );
}

function detailsOf(body: unknown): Record<string, string> | undefined {
  try {
    validateRouteRequest(body);
  } catch (error) {
    return (error as TransitRouteError).details;
  }
  return undefined;
}

describe("validateRouteRequest: valid input", () => {
  it("accepts address strings and cleans whitespace", () => {
    const result = validateRouteRequest({
      origin: "  Union   Station, Washington, DC ",
      destination: "Shady Grove Metro",
    });
    assert.deepEqual(result.origin, {
      kind: "address",
      address: "Union Station, Washington, DC",
    });
    assert.deepEqual(result.destination, {
      kind: "address",
      address: "Shady Grove Metro",
    });
  });

  it("accepts coordinate objects", () => {
    const result = validateRouteRequest({
      origin: { lat: 38.8983, lng: -77.0281 },
      destination: { lat: 39.1204, lng: -77.1646 },
    });
    assert.deepEqual(result.origin, { kind: "coordinates", lat: 38.8983, lng: -77.0281 });
  });

  it("treats a 'lat,lng' string as coordinates", () => {
    const result = validateRouteRequest({
      origin: "38.8983, -77.0281",
      destination: "Shady Grove Metro",
    });
    assert.deepEqual(result.origin, { kind: "coordinates", lat: 38.8983, lng: -77.0281 });
  });

  it("accepts an address for one end and coordinates for the other", () => {
    assert.doesNotThrow(() =>
      validateRouteRequest({
        origin: "Metro Center",
        destination: { lat: 39.1204, lng: -77.1646 },
      })
    );
  });
});

describe("validateRouteRequest: invalid input", () => {
  for (const [label, body] of [
    ["undefined body", undefined],
    ["null body", null],
    ["string body", "origin=a&destination=b"],
    ["array body", []],
    ["number body", 5],
  ] as const) {
    it(`rejects ${label}`, () => {
      assert.throws(() => validateRouteRequest(body), isInvalidInput);
    });
  }

  it("rejects a missing origin and a missing destination", () => {
    assert.throws(() => validateRouteRequest({ destination: "Metro Center" }), isInvalidInput);
    assert.throws(() => validateRouteRequest({ origin: "Metro Center" }), isInvalidInput);
    assert.throws(
      () => validateRouteRequest({ origin: null, destination: "Metro Center" }),
      isInvalidInput
    );
  });

  it("rejects empty and whitespace-only strings", () => {
    assert.throws(() => validateRouteRequest({ origin: "", destination: "Metro Center" }), isInvalidInput);
    assert.throws(() => validateRouteRequest({ origin: "   \t ", destination: "Metro Center" }), isInvalidInput);
  });

  it("rejects strings that are too long", () => {
    assert.throws(
      () =>
        validateRouteRequest({
          origin: "a".repeat(MAX_ADDRESS_LENGTH + 1),
          destination: "Metro Center",
        }),
      isInvalidInput
    );
  });

  it("rejects control characters", () => {
    assert.throws(
      () => validateRouteRequest({ origin: "Metro\u0000Center", destination: "Shady Grove" }),
      isInvalidInput
    );
    assert.throws(
      () => validateRouteRequest({ origin: "Metro\nCenter", destination: "Shady Grove" }),
      isInvalidInput
    );
  });

  it("rejects strings with no letters or digits", () => {
    assert.throws(() => validateRouteRequest({ origin: "???", destination: "Shady Grove" }), isInvalidInput);
  });

  it("rejects values that are not a string or an object", () => {
    for (const bad of [42, true, ["Metro Center"]]) {
      assert.throws(
        () => validateRouteRequest({ origin: bad, destination: "Shady Grove" }),
        isInvalidInput
      );
    }
  });

  it("rejects malformed or out-of-range coordinates", () => {
    const destination = "Shady Grove";
    for (const bad of [
      { lat: "38.9", lng: "-77.0" },
      { lat: 38.9 },
      { lng: -77.0 },
      { lat: Number.NaN, lng: -77 },
      { lat: Number.POSITIVE_INFINITY, lng: -77 },
      { lat: 91, lng: -77 },
      { lat: -91, lng: -77 },
      { lat: 38.9, lng: 181 },
      { lat: 38.9, lng: -181 },
      {},
    ]) {
      assert.throws(() => validateRouteRequest({ origin: bad, destination }), isInvalidInput);
    }
    assert.throws(
      () => validateRouteRequest({ origin: "95.0, 10.0", destination }),
      isInvalidInput
    );
  });

  it("rejects identical addresses, ignoring case, spacing and punctuation", () => {
    assert.throws(
      () =>
        validateRouteRequest({
          origin: "Metro Center",
          destination: "  metro   center! ",
        }),
      isInvalidInput
    );
  });

  it("rejects identical coordinates (within about a meter)", () => {
    assert.throws(
      () =>
        validateRouteRequest({
          origin: { lat: 38.8983, lng: -77.0281 },
          destination: { lat: 38.898300001, lng: -77.0281 },
        }),
      isInvalidInput
    );
    assert.throws(
      () =>
        validateRouteRequest({
          origin: "38.8983,-77.0281",
          destination: { lat: 38.8983, lng: -77.0281 },
        }),
      isInvalidInput
    );
  });

  it("reports problems for both fields at once", () => {
    assert.deepEqual(Object.keys(detailsOf({ origin: "", destination: 5 }) ?? {}).sort(), [
      "destination",
      "origin",
    ]);
  });
});

describe("isInWmataServiceArea", () => {
  it("accepts points around DC, Shady Grove and Ashburn", () => {
    assert.equal(isInWmataServiceArea(38.8983, -77.0281), true);
    assert.equal(isInWmataServiceArea(39.1204, -77.1646), true);
    assert.equal(isInWmataServiceArea(39.005, -77.49), true);
  });

  it("rejects points far away", () => {
    assert.equal(isInWmataServiceArea(40.7128, -74.006), false); // New York
    assert.equal(isInWmataServiceArea(39.2904, -76.6122), false); // Baltimore
    assert.equal(isInWmataServiceArea(0, 0), false);
  });
});
