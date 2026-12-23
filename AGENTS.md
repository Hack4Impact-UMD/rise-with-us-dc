# RISE DC (code)

Kotlin Multiplatform + Compose Multiplatform apps for RISE DC: **Recipes** and **Transit**, on Android, iOS and web (wasmJs). Keyless services are called directly from the apps (wiki decision 0008); Gemini and WMATA go through one small API in `functions/`, so no key ships in the apps (decision 0017).

## Specs and decisions live in the wiki

The wiki repo sits next to this one: `../rise-dc-wiki/wiki/`. Read the feature page before working on a feature, and the decision pages before changing architecture. **Update the wiki page when you change a feature.**

## Layout

```
apps/<app>/              KMP module: all screens + navigation, iOS framework, web entry point
apps/<app>/androidApp/   thin Android application wrapper (AGP 9 keeps it separate)
core/ui/                 RiseTheme, shared composables
core/data/               models, repositories, Ktor clients for the key API, Transitous, Photon
core/common/             DI bootstrap (initKoin), expect/actual platform services
iosApp/<App>/            Xcode wrappers (open in Xcode on macOS)
build-logic/             convention plugins: risedc.kmp.library, .compose, .kmp.app, .android.app, .quality
functions/               the small key API (decision 0017): Gemini and WMATA behind App Check; see functions/README.md
```

Navigation: each app has a `navigation/<App>Route.kt` (type-safe `@Serializable` routes, one per spec screen) and a `<App>NavHost.kt`. Only Transit's My Trips, Places and Trip Builder are still a `PlaceholderScreen` (Ticket 9), and nothing a user can reach opens them.

DI: Koin. Each app has a `<app>Module` in `<App>App.kt`; every entry point calls `init<App>Koin()`.

## Commands

```bash
./gradlew ktlintCheck detekt                   # lint (ktlintFormat to auto-fix)
./gradlew allTests                             # Android host + wasm tests (wasm needs Chrome)
./gradlew :apps:recipes:androidApp:installDebug
./gradlew :apps:recipes:wasmJsBrowserDevelopmentRun
cd functions && npm install && npm test
```

iOS: open `iosApp/Recipes/iosApp.xcodeproj` (or Transit) in Xcode on macOS and run.

## Rules

- No API key ships in the apps: Gemini and WMATA are called through the key API (`KeyApi` in `core/data`, decision 0017). Debug builds use `rise-dc-dev` and release builds `rise-dc-prod`. A debug build needs `APPCHECK_DEBUG_TOKEN`, from `local.properties` on Android (see functions/README.md); never commit or print one. The Firebase values in `ApiEnvironment` aren't secret. External APIs are called from `core/data` (decision 0008): Transitous for trip planning and Photon for address search (no keys, open data; decision 0015). Transitous's policy: a User-Agent naming the app and a contact, a visible link to its sources, open-source and non-commercial use only, and a word with them before heavy use (~720 plans a day). Credit OpenStreetMap wherever its data shows.
- No participant names, photos, health or behavior details anywhere: code, fixtures, screenshots, commits.
- Accessibility rules in `../rise-dc-wiki/wiki/client/design-rules.md` are decisions, not suggestions.
