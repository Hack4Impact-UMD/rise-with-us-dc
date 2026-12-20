# functions: the small key API

One Cloud Function, `api`, in front of the services that need a key: Gemini (Snap & Cook) and WMATA (arrivals, stations). The keys live in Secret Manager and never ship in the apps. See wiki decision 0017.

| Route | What it does | Rate limit per App Check token |
| --- | --- | --- |
| `GET /health` | `{ "ok": true }`. The only route without App Check. | none |
| `GET /transit/stations` | WMATA rail stations, in the app's `Station` shape | 10 a minute |
| `GET /transit/arrivals/rail?station=A01,C01` | WMATA `GetPrediction`, passed through, cached 20 s | 60 a minute (all transit routes) |
| `GET /transit/arrivals/bus?stop=1001195` | WMATA `jPredictions`, passed through, cached 20 s | |
| `GET /transit/lines` | WMATA `jLines`, cached a day | |
| `GET /transit/path?from=A15&to=B11` | WMATA `jPath`, cached a day | |
| `POST /snap` | Body: the photo (JPEG or PNG, 2 MB at most). Returns a `SnapResponse` (`snap/types.ts`). | 5 per 10 minutes, and 300 Gemini calls a day overall |

Every route but `/health` needs `X-Firebase-AppCheck: <token>`, and answers 401 without a valid one. WMATA routes add an `X-Fetched-At` header.

## Develop

```bash
npm install
npm test                                  # builds, then runs the node:test suites in lib/
printf 'WMATA_API_KEY=...\nGEMINI_API_KEY=...\n' > .secret.local   # git-ignored
npx firebase-tools emulators:start --only functions --project demo-rise-dc
curl http://127.0.0.1:5001/demo-rise-dc/us-east4/api/health
```

Use `npx firebase-tools` (Node 22 or newer). The standalone `firebase` binary bundles Node 20, which can't load `firebase-admin`'s App Check code.

`snap/catalog.generated.json` is written by `core/data`'s `SnapCatalogExportTest`. After changing a sticker or a recipe enum in the app, run:

```bash
UPDATE_SNAP_CATALOG=1 ./gradlew :core:data:testAndroidHostTest --tests '*SnapCatalogExportTest*'
```

## Set up a project (once per environment)

For `rise-dc-dev`, then again for `rise-dc-prod`:

1. Create the Firebase project, and move it to the **Blaze** plan. Add a budget alert in Google Cloud Billing (for example $10 a month).
2. Create **Firestore** in production mode, location `us-east4`. Then turn on TTL, so old counters delete themselves:
   `gcloud firestore fields ttls update expiresAt --collection-group=limits --enable-ttl --project=<project>`
3. Add the secrets: `firebase functions:secrets:set WMATA_API_KEY --project <project>`, and the same for `GEMINI_API_KEY`.
4. Register the apps under Project settings: two Android apps and two iOS apps (Recipes and Transit), and one web app.
5. Turn on **App Check** for each app: Play Integrity (Android, with the release signing key's SHA-256), App Attest (iOS), reCAPTCHA Enterprise (web). Add debug tokens for emulators and CI under "Manage debug tokens".
6. Deploy: `npx firebase-tools deploy --only functions,firestore:rules --project <project>`.

The Snap & Cook policy for each project is in `snap/policy.ts`. `rise-dc-prod` has none until the project lead confirms it (Ticket 4).

## CI deploys

`.github/workflows/ci.yml` deploys to `rise-dc-dev` on every push to `main`. GitHub signs in to Google with Workload Identity Federation, so no key file exists anywhere:

- Service account `github-deploy@rise-dc-dev.iam.gserviceaccount.com`, with the roles Cloud Functions Developer, Firebase Rules Admin, Service Usage Consumer, Firebase Viewer, Secret Manager Viewer, Artifact Registry Reader and Cloud Run Viewer. It also has Service Account User on the compute and App Engine default accounts, and Secret Manager Admin on the two secrets only (so a deploy can let the function read them).
- Pool `github`, OIDC provider `rise-dc`. Google accepts a token only from `Hack4Impact-UMD/rise-with-us-dc` on `refs/heads/main`.
- Repo secrets `FIREBASE_DEV_WIF_PROVIDER` and `FIREBASE_DEV_SERVICE_ACCOUNT` name the two.

Prod deploys by hand (`--project prod`) until the release pipeline (Ticket 2).
