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

Every route but `/health` needs `X-Firebase-AppCheck: <token>`, and answers 401 without a valid one. Rate limits count per token, with a ceiling for all callers on each instance (at most 10 instances), because a caller can always get a new token. The WMATA pass-through routes (`/transit/arrivals/*`, `/transit/lines`, `/transit/path`) add an `X-Fetched-At` header.

## Develop

```bash
npm install
npm test                                  # builds, then runs the node:test suites in lib/
npm run serve                             # emulator as demo-rise-dc: /health works, keyed routes answer 401
```

A token from a real project only verifies against that project. To call keyed routes locally, run the emulator as dev, with the keys in a git-ignored `.secret.local`. Counters are kept in memory when the Firestore emulator isn't running:

```bash
printf 'WMATA_API_KEY=...\nGEMINI_API_KEY=...\n' > .secret.local
npx firebase-tools@16.0.1 emulators:start --only functions --project dev
```

Use `npx firebase-tools` (Node 22 or newer). The standalone `firebase` binary bundles Node 20, which can't load `firebase-admin`'s App Check code.

`snap/catalog.generated.json` is written by `core/data`'s `SnapCatalogExportTest`. After changing a sticker or a recipe enum in the app, run:

```bash
UPDATE_SNAP_CATALOG=1 ./gradlew :core:data:testAndroidHostTest --tests '*SnapCatalogExportTest*'
```

## Debug tokens for the apps

Debug builds call `rise-dc-dev` with an App Check debug token. In the Firebase console, App Check > Apps > (each app you run) > Manage debug tokens, add the same token to each. Then, on your machine only:

- **Android:** `APPCHECK_DEBUG_TOKEN=...` in `local.properties`.
- **iOS:** `APPCHECK_DEBUG_TOKEN` in your own Xcode scheme's environment (Run > Arguments). Don't share the scheme.
- **Web on localhost:** `localStorage.setItem("APPCHECK_DEBUG_TOKEN", "...")` in the browser's console, then reload. Optional: without one, reCAPTCHA is used, which works on localhost too.

Without one, Transit has no live arrivals (except on web) and Recipes uses its fake Snap & Cook. Where there is no camera (web, the iOS simulator), a debug build of Recipes leaves Snap & Cook out, including its row in Settings. Release builds don't have Snap & Cook yet, so on every device its row in Settings says it isn't ready.

## Set up a project (once per environment)

For `rise-dc-dev`, then again for `rise-dc-prod`:

1. Create the Firebase project, and move it to the **Blaze** plan. Add a budget alert in Google Cloud Billing (for example $10 a month).
2. Create **Firestore** in production mode, location `us-east4`. Then turn on TTL, so old counters delete themselves:
   `gcloud firestore fields ttls update expiresAt --collection-group=limits --enable-ttl --project=<project>`
3. Add the secrets: `firebase functions:secrets:set WMATA_API_KEY --project <project>`, and the same for `GEMINI_API_KEY`.
4. Register the apps under Project settings: two Android apps and two iOS apps (Recipes and Transit), and one web app.
5. Turn on **App Check** for each app: Play Integrity (Android, with the release signing key's SHA-256), App Attest (iOS), reCAPTCHA Enterprise (web). Add debug tokens for emulators and CI under "Manage debug tokens".
6. Create the runtime account `api-runtime`, with Firestore User on the project and Secret Accessor on the two secrets. Replace the default compute account's Editor role with Cloud Build Builder, and remove Editor from the App Engine default account.
7. Deploy: `npx firebase-tools@16.0.1 deploy --only functions,firestore:rules --project <project>`.

Snap & Cook asks `gemini-helium` in every project (`snap/gemini.ts`). The dev key is on Gemini's free tier, where Google may use what is sent: only test photos go to dev, never photos taken at RISE.

The Snap & Cook policy for each project is in `snap/policy.ts`. `rise-dc-prod` has none until the project lead confirms it (Ticket 4).

## CI deploys

`.github/workflows/ci.yml` deploys to `rise-dc-dev` on every push to `main`. GitHub signs in to Google with Workload Identity Federation, so no key file exists anywhere:

- Service account `github-deploy@rise-dc-dev.iam.gserviceaccount.com`, with the roles Cloud Functions Developer, Firebase Rules Admin, Service Usage Consumer, Firebase Viewer, Secret Manager Viewer, Artifact Registry Reader and Cloud Run Viewer. It can act as three accounts, which a deploy needs:
  - `api-runtime@`, the function's own account: Firestore User, and Secret Accessor on the two secrets only.
  - The default compute account, which runs the build. Its Editor role is replaced by Cloud Build Builder.
  - The App Engine default account. firebase-tools insists on this check, but nothing runs as that account, and it has no roles.
- Pool `github`, OIDC provider `rise-dc`. Google accepts a token only from `Hack4Impact-UMD/rise-with-us-dc` on `refs/heads/main`.
- Repo secrets `FIREBASE_DEV_WIF_PROVIDER` and `FIREBASE_DEV_SERVICE_ACCOUNT` name the two.

Prod deploys by hand (`--project prod`) until the release pipeline (Ticket 2).
