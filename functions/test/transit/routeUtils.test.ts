import assert from "node:assert/strict";
import { describe, it } from "node:test";

import {
  classifyAgency,
  getRouteEndpoints,
  normalizeRoute,
  parseDurationSeconds,
  selectBestWmataRoute,
  verifyWmataOnly,
} from "../../src/transit/routeUtils";
import type { TransitStep, WalkingStep } from "../../src/transit/types";
import {
  COLLEGE_PARK,
  DUPONT,
  FARRAGUT_NORTH,
  METRO_CENTER,
  mixedRoute,
  OTHER_AGENCY,
  otherAgencyRoute,
  route,
  transitStep,
  walkStep,
  WMATA_AGENCY,
  wmataRoute,
} from "./fixtures";

describe("parseDurationSeconds", () => {
  it("parses Google durations", () => {
    assert.equal(parseDurationSeconds("1563s"), 1563);
    assert.equal(parseDurationSeconds("12.5s"), 12.5);
    assert.equal(parseDurationSeconds("0s"), 0);
  });

  it("returns null for anything else", () => {
    for (const bad of [undefined, null, "", "12", "12m", "-5s", "abc", 12]) {
      assert.equal(parseDurationSeconds(bad), null);
    }
  });
});

describe("classifyAgency", () => {
  it("recognizes WMATA by name and website", () => {
    assert.equal(classifyAgency(WMATA_AGENCY), "wmata");
    assert.equal(classifyAgency({ name: "WMATA", uri: "https://wmata.com" }), "wmata");
  });

  it("accepts a single clear WMATA signal", () => {
    assert.equal(classifyAgency({ name: "Washington Metropolitan Area Transit Authority" }), "wmata");
    assert.equal(classifyAgency({ uri: "https://www.wmata.com/rail/" }), "wmata");
  });

  it("recognizes other agencies", () => {
    assert.equal(classifyAgency(OTHER_AGENCY), "other");
    assert.equal(classifyAgency({ name: "MARC Train" }), "other");
    assert.equal(classifyAgency({ uri: "https://www.vre.org" }), "other");
  });

  it("does not match look-alike hosts or names", () => {
    assert.equal(classifyAgency({ uri: "https://wmata.com.evil.example/" }), "other");
    assert.equal(classifyAgency({ uri: "https://notwmata.com/" }), "other");
    assert.equal(classifyAgency({ name: "Metro" }), "other");
  });

  it("is unknown when the signals conflict or are missing", () => {
    assert.equal(classifyAgency({ name: "Ride On", uri: "https://www.wmata.com/" }), "unknown");
    assert.equal(classifyAgency({ name: "WMATA", uri: "https://example.org/" }), "unknown");
    assert.equal(classifyAgency({}), "unknown");
    assert.equal(classifyAgency({ name: "   ", uri: "" }), "unknown");
    assert.equal(classifyAgency(null), "unknown");
    assert.equal(classifyAgency("WMATA"), "unknown");
  });
});

describe("verifyWmataOnly", () => {
  it("accepts a walk + WMATA + walk route", () => {
    assert.deepEqual(verifyWmataOnly(wmataRoute()), { ok: true });
  });

  it("accepts several WMATA legs (rail and bus) with walking between", () => {
    const r = route([
      walkStep(),
      transitStep({}),
      walkStep(),
      transitStep({ line: "70", vehicleType: "BUS" }),
      walkStep(),
    ]);
    assert.deepEqual(verifyWmataOnly(r), { ok: true });
  });

  it("rejects a route on another agency", () => {
    assert.deepEqual(verifyWmataOnly(otherAgencyRoute()), {
      ok: false,
      reason: "NON_WMATA_AGENCY",
    });
  });

  it("rejects a mixed-agency route", () => {
    assert.deepEqual(verifyWmataOnly(mixedRoute()), {
      ok: false,
      reason: "NON_WMATA_AGENCY",
    });
  });

  it("rejects a line served by WMATA plus another agency", () => {
    const r = route([transitStep({ agencies: [WMATA_AGENCY, OTHER_AGENCY] })]);
    assert.deepEqual(verifyWmataOnly(r), { ok: false, reason: "NON_WMATA_AGENCY" });
  });

  it("rejects when agency information is missing", () => {
    for (const r of [
      route([walkStep(), transitStep({ agencies: null })]), // no agencies array
      route([walkStep(), transitStep({ agencies: [] })]), // empty array
      route([walkStep(), transitStep({ omitDetails: true })]), // TRANSIT without details
      route([walkStep(), transitStep({ agencies: [{}] })]), // agency with no name or uri
    ]) {
      assert.deepEqual(verifyWmataOnly(r), { ok: false, reason: "AMBIGUOUS_AGENCY" });
    }
  });

  it("rejects when agency information is ambiguous (name and website disagree)", () => {
    const r = route([
      transitStep({ agencies: [{ name: "Ride On", uri: "https://www.wmata.com/" }] }),
    ]);
    assert.deepEqual(verifyWmataOnly(r), { ok: false, reason: "AMBIGUOUS_AGENCY" });
  });

  it("rejects the whole route if only one of several transit steps is ambiguous", () => {
    const r = route([transitStep({}), walkStep(), transitStep({ agencies: null })]);
    assert.deepEqual(verifyWmataOnly(r), { ok: false, reason: "AMBIGUOUS_AGENCY" });
  });

  it("rejects a walking-only route (not a transit route)", () => {
    assert.deepEqual(verifyWmataOnly(route([walkStep()])), {
      ok: false,
      reason: "NO_TRANSIT_STEPS",
    });
  });

  it("rejects routes with no steps or unsupported travel modes", () => {
    assert.deepEqual(verifyWmataOnly({}), { ok: false, reason: "MALFORMED_ROUTE" });
    assert.deepEqual(verifyWmataOnly({ legs: [{ steps: [] }] }), {
      ok: false,
      reason: "MALFORMED_ROUTE",
    });
    assert.deepEqual(
      verifyWmataOnly(route([transitStep({}), walkStep({ travelMode: "DRIVE" })])),
      { ok: false, reason: "MALFORMED_ROUTE" }
    );
  });
});

describe("selectBestWmataRoute", () => {
  it("picks the WMATA-only route with the shortest duration", () => {
    const selection = selectBestWmataRoute([wmataRoute(1200), wmataRoute(800), wmataRoute(1000)]);
    assert.equal(selection.best?.index, 1);
    assert.equal(selection.best?.durationSeconds, 800);
    assert.equal(selection.wmataOnly, 3);
    assert.equal(selection.evaluated, 3);
  });

  it("returns a later alternative when Google's first route is not WMATA-only", () => {
    const selection = selectBestWmataRoute([
      otherAgencyRoute(500), // fastest overall, but not WMATA
      mixedRoute(600),
      wmataRoute(1500),
    ]);
    assert.equal(selection.best?.index, 2);
    assert.equal(selection.wmataOnly, 1);
    assert.equal(selection.rejections.NON_WMATA_AGENCY, 2);
  });

  it("does not trust a fast route with ambiguous agency data", () => {
    const ambiguous = route([walkStep(), transitStep({ agencies: null })], {
      durationSeconds: 100,
    });
    const selection = selectBestWmataRoute([ambiguous, wmataRoute(2000)]);
    assert.equal(selection.best?.index, 1);
    assert.equal(selection.rejections.AMBIGUOUS_AGENCY, 1);
  });

  it("returns null when nothing is WMATA-only", () => {
    const selection = selectBestWmataRoute([otherAgencyRoute(), mixedRoute()]);
    assert.equal(selection.best, null);
    assert.equal(selection.wmataOnly, 0);
  });

  it("returns null for an empty list", () => {
    assert.equal(selectBestWmataRoute([]).best, null);
  });

  it("breaks duration ties by fewer transfers, then less walking, then Google's order", () => {
    const oneRide = route([transitStep({})], { durationSeconds: 900 });
    const twoRides = route([transitStep({}), transitStep({})], { durationSeconds: 900 });
    assert.equal(selectBestWmataRoute([twoRides, oneRide]).best?.index, 1);

    const lessWalking = route([walkStep({ seconds: 60 }), transitStep({})], { durationSeconds: 900 });
    const moreWalking = route([walkStep({ seconds: 600 }), transitStep({})], { durationSeconds: 900 });
    assert.equal(selectBestWmataRoute([moreWalking, lessWalking]).best?.index, 1);

    assert.equal(selectBestWmataRoute([wmataRoute(900), wmataRoute(900)]).best?.index, 0);
  });

  it("falls back to the sum of step durations when the route duration is missing", () => {
    const noDuration = route(
      [walkStep({ seconds: 100 }), transitStep({ seconds: 200 }), walkStep({ seconds: 100 })],
      { durationSeconds: null }
    );
    const selection = selectBestWmataRoute([wmataRoute(900), noDuration]);
    assert.equal(selection.best?.index, 1);
    assert.equal(selection.best?.durationSeconds, 400);
  });
});

describe("normalizeRoute", () => {
  // walk -> Red Line -> walk (transfer) -> bus -> walk
  const original = route(
    [
      walkStep({ seconds: 180, meters: 200, from: FARRAGUT_NORTH, to: METRO_CENTER, instruction: "Head south" }),
      transitStep({
        from: "Metro Center",
        to: "Dupont Circle",
        fromCoord: METRO_CENTER,
        toCoord: DUPONT,
        departureTime: "2026-12-07T15:00:00Z",
        arrivalTime: "2026-12-07T15:10:00Z",
        seconds: 600,
        meters: 2500,
        stopCount: 3,
        headsign: "Shady Grove",
      }),
      walkStep({ seconds: 240, meters: 300, from: DUPONT, to: FARRAGUT_NORTH }),
      transitStep({
        line: "D6",
        shortName: "D6",
        vehicleType: "BUS",
        from: "Connecticut Ave & R St",
        to: "College Park Metro",
        fromCoord: FARRAGUT_NORTH,
        toCoord: COLLEGE_PARK,
        departureTime: "2026-12-07T15:20:00Z",
        arrivalTime: "2026-12-07T15:40:00Z",
        seconds: 1200,
        meters: 9000,
      }),
      walkStep({ seconds: 60, meters: 80, from: COLLEGE_PARK, to: COLLEGE_PARK }),
    ],
    { durationSeconds: 2400, distanceMeters: 12080 }
  );

  const normalized = normalizeRoute(original, {
    originLabel: "Farragut North, Washington, DC",
    destinationLabel: "University of Maryland, College Park",
  });
  const steps = normalized.steps;

  it("reports totals, transfers and walking", () => {
    assert.equal(normalized.durationSeconds, 2400);
    assert.equal(normalized.distanceMeters, 12080);
    assert.equal(normalized.transferCount, 1);
    assert.equal(normalized.walkingDurationSeconds, 180 + 240 + 60);
    assert.equal(normalized.walkingDistanceMeters, 200 + 300 + 80);
  });

  it("keeps steps in order with a type, index, duration and distance", () => {
    assert.deepEqual(
      steps.map((s) => [s.index, s.type]),
      [
        [0, "walking"],
        [1, "transit"],
        [2, "walking"],
        [3, "transit"],
        [4, "walking"],
      ]
    );
    assert.equal(steps[1].durationSeconds, 600);
    assert.equal(steps[1].distanceMeters, 2500);
  });

  it("formats transit steps: agency, line, stops, coordinates and times", () => {
    const step = steps[1] as TransitStep;
    assert.equal(step.agency, "WMATA");
    assert.deepEqual(step.line, {
      name: "Red Line",
      shortName: "RD",
      color: "#bf0d3e",
      textColor: "#ffffff",
      vehicleType: "SUBWAY",
    });
    assert.deepEqual(step.start, {
      name: "Metro Center",
      location: { lat: METRO_CENTER[0], lng: METRO_CENTER[1] },
    });
    assert.deepEqual(step.end, {
      name: "Dupont Circle",
      location: { lat: DUPONT[0], lng: DUPONT[1] },
    });
    assert.equal(step.departureTime, "2026-12-07T15:00:00Z");
    assert.equal(step.arrivalTime, "2026-12-07T15:10:00Z");
    assert.equal(step.headsign, "Shady Grove");
    assert.equal(step.stopCount, 3);

    const bus = steps[3] as TransitStep;
    assert.equal(bus.line.vehicleType, "BUS");
    assert.equal(bus.agency, "WMATA");
  });

  it("formats walking steps and names their ends after the neighboring stops", () => {
    const first = steps[0] as WalkingStep;
    assert.equal(first.instruction, "Head south");
    assert.equal(first.start.name, "Farragut North, Washington, DC"); // typed origin
    assert.equal(first.end.name, "Metro Center");
    assert.deepEqual(first.start.location, { lat: FARRAGUT_NORTH[0], lng: FARRAGUT_NORTH[1] });

    const last = steps[4] as WalkingStep;
    assert.equal(last.start.name, "College Park Metro");
    assert.equal(last.end.name, "University of Maryland, College Park"); // typed destination
  });

  it("flags only the walk between two transit steps as a transfer", () => {
    assert.deepEqual(
      steps.filter((s) => s.type === "walking").map((s) => (s as WalkingStep).isTransfer),
      [false, true, false]
    );
  });

  it("gives the trip's start and end", () => {
    assert.equal(normalized.start.name, "Farragut North, Washington, DC");
    assert.equal(normalized.end.name, "University of Maryland, College Park");
    assert.deepEqual(normalized.end.location, { lat: COLLEGE_PARK[0], lng: COLLEGE_PARK[1] });
  });

  it("leaves end names null when the person sent coordinates", () => {
    const result = normalizeRoute(wmataRoute(), { originLabel: null, destinationLabel: null });
    assert.equal(result.start.name, null);
    assert.equal(result.end.name, null);
  });

  it("does not copy Google's raw fields into the output", () => {
    const text = JSON.stringify(normalized);
    for (const raw of [
      "transitDetails",
      "staticDuration",
      "transitLine",
      "phoneNumber",
      "+1 202-637-7000",
      "agencies",
      "latLng",
      "stopDetails",
      "navigationInstruction",
    ]) {
      assert.ok(!text.includes(raw), `output should not contain ${raw}`);
    }
  });

  it("uses null for details Google leaves out", () => {
    const sparse = route([
      transitStep({}),
    ]);
    const step = sparse.legs?.[0]?.steps?.[0];
    if (step?.transitDetails) {
      delete step.transitDetails.stopDetails?.departureTime;
      delete step.transitDetails.stopDetails?.arrivalTime;
      delete step.transitDetails.headsign;
      delete step.transitDetails.stopCount;
    }
    const result = normalizeRoute(sparse, { originLabel: null, destinationLabel: null });
    const transit = result.steps[0] as TransitStep;
    assert.equal(transit.departureTime, null);
    assert.equal(transit.arrivalTime, null);
    assert.equal(transit.headsign, null);
    assert.equal(transit.stopCount, null);
  });
});

describe("getRouteEndpoints", () => {
  it("reads the leg start and end", () => {
    const endpoints = getRouteEndpoints(wmataRoute());
    assert.deepEqual(endpoints.start, { lat: METRO_CENTER[0], lng: METRO_CENTER[1] });
    assert.deepEqual(endpoints.end, { lat: DUPONT[0], lng: DUPONT[1] });
  });

  it("returns nulls when Google gives no locations", () => {
    assert.deepEqual(getRouteEndpoints({}), { start: null, end: null });
  });
});
