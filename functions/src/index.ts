import { initializeApp } from "firebase-admin/app";
import { getAppCheck } from "firebase-admin/app-check";
import { getFirestore } from "firebase-admin/firestore";
import { defineSecret } from "firebase-functions/params";
import { onRequest } from "firebase-functions/v2/https";

import { createApp } from "./app";
import { FirestoreCounters, MemoryCounters } from "./limits";
import { httpGeminiClient, modelFor } from "./snap/gemini";
import { policyFor } from "./snap/policy";
import { getRailStations } from "./transit/wmata";
import { WmataProxy } from "./transit/wmataProxy";

// The one small API for keyed services (wiki decision 0017). Hosting rewrites /api/** here
// (see ../firebase.json); the native apps call the function's own URL.
// Keys come from Secret Manager, never from the apps:
//   firebase functions:secrets:set WMATA_API_KEY
//   firebase functions:secrets:set GEMINI_API_KEY
// The emulator reads functions/.secret.local instead (git-ignored; one KEY=value per line).
const wmataApiKey = defineSecret("WMATA_API_KEY");
const geminiApiKey = defineSecret("GEMINI_API_KEY");

initializeApp();

const project = process.env.GCLOUD_PROJECT;
// The emulator without the Firestore emulator keeps counters in memory instead of reaching for real Firestore.
const inMemoryCounters = process.env.FUNCTIONS_EMULATOR === "true" && !process.env.FIRESTORE_EMULATOR_HOST;

const wmata = new WmataProxy(() => wmataApiKey.value());

const app = createApp({
  verifyAppCheck: async (token) => {
    try {
      return (await getAppCheck().verifyToken(token)).appId;
    } catch {
      return null;
    }
  },
  counters: inMemoryCounters ? new MemoryCounters() : new FirestoreCounters(getFirestore()),
  wmata,
  stations: () => getRailStations(wmataApiKey.value()),
  gemini: (photo, policy, signal) => httpGeminiClient(geminiApiKey.value(), modelFor(project))(photo, policy, signal),
  policy: policyFor(project),
});

export const api = onRequest(
  {
    region: "us-east4",
    // Its own account, with only Firestore and the two secrets: the default compute account is a project Editor.
    serviceAccount: `api-runtime@${project}.iam.gserviceaccount.com`,
    secrets: [wmataApiKey, geminiApiKey],
    // Snap & Cook can take up to 85 s.
    timeoutSeconds: 120,
    memory: "512MiB",
    // A ceiling on cost if something goes wrong; RISE's traffic needs one or two.
    maxInstances: 10,
    // Web builds served by Hosting call /api on their own origin. Dev also takes a local wasm dev server.
    cors: project === "rise-dc-prod" ? false : [/^http:\/\/localhost(:\d+)?$/],
  },
  app
);
