import { defineSecret } from "firebase-functions/params";
import { onRequest } from "firebase-functions/v2/https";

import { getRailStations, WmataApiError } from "./transit/wmata";

// Single HTTPS entry point; Hosting rewrites /api/** here (see ../firebase.json).
// Endpoints from the app spec get added as routes: /snap/*, /routes, /arrivals/*, /alerts.
// Keys (Gemini, Google Routes, WMATA) come from Secret Manager, never from the apps.
// Set one with `firebase functions:secrets:set WMATA_API_KEY`. The emulator reads
// functions/.secret.local instead (git-ignored; one KEY=value per line).
const wmataApiKey = defineSecret("WMATA_API_KEY");

export const api = onRequest({ secrets: [wmataApiKey] }, async (req, res) => {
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

  res.status(404).json({ error: "not found" });
});
