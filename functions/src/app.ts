/*
 * functions/src/app.ts
 *
 * The routes behind the single `api` function (index.ts). Kept free of Firebase
 * setup so tests can drive it with fakes.
 *
 * Every route but /health needs a valid App Check token in the X-Firebase-AppCheck
 * header: that is what proves a request comes from our real app, so the proxy
 * can't be used by anyone who reads its URL. Each token is then rate limited.
 */

import type { Request } from "firebase-functions/v2/https";
import type { Response } from "express";

import {
  type Counters, InstanceLimits, type RateLimit, RATE_LIMITS, secondsLeft, takeRate, takeSnapBudget,
} from "./limits";
import type { GeminiClient } from "./snap/gemini";
import { readPhoto, snap } from "./snap/snap";
import type { SafetyPolicy } from "./snap/types";
import { type Station, WmataApiError } from "./transit/wmata";
import type { WmataBody, WmataProxy } from "./transit/wmataProxy";

// Resolves to the verified token's app id, or null if the token is missing, expired or forged.
export type AppCheckVerifier = (token: string) => Promise<string | null>;

export type AppDeps = {
  verifyAppCheck: AppCheckVerifier;
  counters: Counters;
  wmata: WmataProxy;
  stations: () => Promise<Station[]>;
  gemini: GeminiClient;
  policy: SafetyPolicy | null;
  now?: () => number;
  snapDeadlineMs?: number;
};

type Handler = (req: Request, res: Response) => Promise<void>;
type Route = { method: string; path: string; rate: RateLimit | null; handle: Handler };

const STATION = /^[A-Z]\d{2}$/;
const BUS_STOP = /^\d{1,12}$/;
const MAX_STATIONS = 4;

export function createApp(deps: AppDeps): Handler {
  const now = deps.now ?? Date.now;
  const instanceLimits = new InstanceLimits();

  const routes: Route[] = [
    { method: "GET", path: "/health", rate: null, handle: async (_req, res) => void res.json({ ok: true }) },

    // The WMATA rail station list. The app finds the nearest station on the device,
    // so no user location is ever sent here.
    {
      method: "GET", path: "/transit/stations", rate: RATE_LIMITS.stations,
      handle: async (_req, res) => void res.json(await deps.stations()),
    },

    // ?station=A01 or ?station=A01,C01 (both platform codes of a transfer station).
    {
      method: "GET", path: "/transit/arrivals/rail", rate: RATE_LIMITS.transit,
      handle: async (req, res) => {
        const codes = String(req.query.station ?? "").split(",");
        if (codes.length > MAX_STATIONS || !codes.every((code) => STATION.test(code))) {
          return badRequest(res, "station must be 1 to 4 WMATA station codes, such as A01,C01");
        }
        sendWmata(res, await deps.wmata.railPredictions(codes));
      },
    },

    // ?stop=1001195 (a WMATA bus stop id).
    {
      method: "GET", path: "/transit/arrivals/bus", rate: RATE_LIMITS.transit,
      handle: async (req, res) => {
        const stop = String(req.query.stop ?? "");
        if (!BUS_STOP.test(stop)) return badRequest(res, "stop must be a WMATA bus stop id");
        sendWmata(res, await deps.wmata.busPredictions(stop));
      },
    },

    // The rail lines and the stations along each, which the app uses to tell train directions apart.
    {
      method: "GET", path: "/transit/lines", rate: RATE_LIMITS.transit,
      handle: async (_req, res) => sendWmata(res, await deps.wmata.lines()),
    },
    {
      method: "GET", path: "/transit/path", rate: RATE_LIMITS.transit,
      handle: async (req, res) => {
        const from = String(req.query.from ?? "");
        const to = String(req.query.to ?? "");
        if (!STATION.test(from) || !STATION.test(to)) return badRequest(res, "from and to must be station codes");
        sendWmata(res, await deps.wmata.path(from, to));
      },
    },

    // The body is the photo itself (image/jpeg or image/png). Always 200 with a SnapResponse,
    // unless the request itself is wrong, so the app can show the right message.
    {
      method: "POST", path: "/snap", rate: RATE_LIMITS.snap,
      handle: async (req, res) => {
        const result = await snap(readPhoto(req.rawBody), {
          gemini: deps.gemini,
          policy: deps.policy,
          reserve: () => takeSnapBudget(deps.counters, now()),
          deadlineMs: deps.snapDeadlineMs,
        });
        res.json(result);
      },
    },
  ];

  return async (req, res) => {
    // Hosting's rewrite keeps the /api prefix; the function's own URL has none.
    const path = req.path.replace(/^\/api(?=\/)/, "");
    const route = routes.find((it) => it.path === path);
    if (!route) return void res.status(404).json({ error: "not found" });
    if (route.method !== req.method) return void res.status(405).set("Allow", route.method).json({ error: "method not allowed" });

    try {
      if (route.rate) {
        const token = req.header("X-Firebase-AppCheck");
        if (!token || !(await deps.verifyAppCheck(token))) {
          return void res.status(401).json({ error: "a valid App Check token is required" });
        }
        const at = now();
        if (!instanceLimits.take(route.rate, at) || !(await takeRate(deps.counters, route.rate, token, at))) {
          return void res.status(429).set("Retry-After", String(secondsLeft(route.rate, at))).json({ error: "too many requests" });
        }
      }
      await route.handle(req, res);
    } catch (error) {
      console.error(`${req.method} ${path} failed:`, error);
      if (error instanceof WmataApiError) {
        // WMATA is down or returned garbage: the app shows arrivals as unavailable.
        res.status(502).json({ error: "WMATA is unavailable" });
      } else {
        // Our own bug or misconfiguration (e.g. a missing secret).
        res.status(500).json({ error: "internal error" });
      }
    }
  };
}

function badRequest(res: Response, message: string) {
  res.status(400).json({ error: message });
}

// WMATA's own JSON, with when it was fetched so the app can age cached predictions.
function sendWmata(res: Response, wmata: WmataBody) {
  res
    .status(200)
    .set("Content-Type", "application/json")
    .set("X-Fetched-At", new Date(wmata.fetchedAt).toISOString())
    // The app takes the copy's age from these two, not from its own clock. Exposed for a local wasm dev server.
    .set("Access-Control-Expose-Headers", "X-Fetched-At, Date")
    .set("Cache-Control", "no-store")
    .send(wmata.body);
}
