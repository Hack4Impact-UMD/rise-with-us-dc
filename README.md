# rise-with-us-dc

RISE DC apps (Recipes, Transit) for Android, iOS and web. Kotlin Multiplatform + Compose Multiplatform. There are no accounts. Gemini and WMATA need keys, so the apps reach them through one small API in [`functions/`](functions/README.md) (a Firebase Cloud Function behind App Check); other services are called directly.

Scaffolded with the Kotlin Multiplatform wizard (the same generator as Android Studio's KMP wizard), then split into the `apps/` + `core/` + `build-logic/` layout from the app spec.

## Getting started

1. Open this folder in Android Studio (with the Kotlin Multiplatform plugin). Gradle downloads JDK 21 on its own.
2. Run the `androidApp` configuration of `apps/recipes` or `apps/transit`, or:
   - Android: `./gradlew :apps:recipes:androidApp:installDebug`
   - Web: `./gradlew :apps:recipes:wasmJsBrowserDevelopmentRun`
   - iOS (macOS): open `iosApp/Recipes/iosApp.xcodeproj` in Xcode

Debug builds use the `rise-dc-dev` project. On Android and iOS, live arrivals and the real Snap & Cook need an App Check debug token; see [functions/README.md](functions/README.md#debug-tokens-for-the-apps).

See [AGENTS.md](AGENTS.md) for the layout, commands and rules. Specs live in `../rise-dc-wiki/wiki/`.

## Not set up yet

- The release pipeline: a signed Android release, an App Store release, Play Integrity for it, and deploys to `rise-dc-prod` (by hand for now)
- Hosting for the web builds (`firebase.json` has the targets, but nothing deploys them)
- CODEOWNERS
