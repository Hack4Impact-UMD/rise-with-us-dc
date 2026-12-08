import { defineSecret } from "firebase-functions/params";
import { onRequest } from "firebase-functions/v2/https";

import { handleTransitRoute } from "./transit/route";
import { getRailStations, WmataApiError } from "./transit/wmata";

// Single HTTPS entry point; Hosting rewrites /api/** here (see ../firebase.json).
// Endpoints from the app spec get added as routes: /snap/*, /routes, /arrivals/*, /alerts.
// Keys (Gemini, Google Routes, WMATA) come from Secret Manager, never from the apps.
// Set one with `firebase functions:secrets:set WMATA_API_KEY`. The emulator reads
// functions/.secret.local instead (git-ignored; one KEY=value per line).
const wmataApiKey = defineSecret("WMATA_API_KEY");
// Server-side Google Routes API key for POST /transit/route (see transit/route.ts).
// Set it with `firebase functions:secrets:set GOOGLE_ROUTES_API_KEY`.
const googleRoutesApiKey = defineSecret("GOOGLE_ROUTES_API_KEY");

export const api = onRequest({ secrets: [wmataApiKey, googleRoutesApiKey] }, async (req, res) => {
  if (req.method === "GET" && req.path === "/health") {
    res.json({ ok: true });
    return;
  }

  // /transit/stations
  // The WMATA rail station list. The app finds the nearest station on the device,
  // so no user location is ever sent here.
  if (req.method === "GET" && req.path === "/transit/stations") {
    try {
      res.json(await getRailStations(wmataApiKey.value()));
    } catch (error) {
      console.error(error);
      if (error instanceof WmataApiError) {
        // WMATA is down or returned garbage: the app falls back to saved stations.
        res.status(502).json({ error: "WMATA stations are unavailable" });
      } else {
        // Our own bug or misconfiguration (e.g. missing API key).
        res.status(500).json({ error: "Failed to load stations" });
      }
    }
    return;
  }

  // /transit/route (POST)
  // The fastest WMATA-only route between two places. All validation, rate limiting
  // and error handling live in transit/route.ts, which always answers with JSON.
  if (req.path === "/transit/route") {
    await handleTransitRoute(req, res, {
      getApiKey: () => googleRoutesApiKey.value(),
    });
    return;
  }

  res.status(404).json({ error: "not found" });
});
