# Seltos Connect

Native Android app (Kotlin + Jetpack Compose) — a Kia Connect–style companion for a Kia Seltos HTK(O)
(1.5 petrol, IVT) that has no factory telematics. OBD-II over an ELM327 **Bluetooth Classic (SPP)** dongle,
phone GPS for trips/parking, Gemini API for AI features. All data stays on the phone (SharedPreferences + JSON).

## Build

- Requirements: JDK 17 and the Android SDK (platform 35). Android Studio provides both;
  otherwise set `ANDROID_HOME` (or `sdk.dir` in `local.properties`).
- `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- `./gradlew testDebugUnitTest` → JVM unit tests in `app/src/test` (OBD parsing, fuel/battery/health maths, GPS filter, stops, routes/GPX). ELM327 reply fixtures are in `obd/ElmReplies.kt`; real recorded drives (OBD + GPS) in `ci/testdata` drive `RealDriveReplayTest` and `RealTrackTest`.
- CI: `.github/workflows/build.yml` builds, runs an emulator smoke test, and publishes the APK as a GitHub Release.

## Run

- Phone: `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- Emulator: start an AVD (API 34), then the same `adb install`.
- With sample data (empty install only): `adb shell am start -n com.sarish.seltosconnect/.MainActivity --ez demo true --ei tab 0`
  (`tab`: 0 Live, 1 Health, 2 My car, 3 Service, 4 AI)
- Smoke test with screenshots: `bash ci/smoke.sh` (needs a running emulator and a built APK). Exits non-zero, failing CI,
  if the install fails, the app crashes/ANRs, or it isn't running after a tab opens; reasons in `shots/failures.txt`
- End-to-end test: `bash ci/e2e.sh` needs a test build, `gradle assembleDebug -PtestHooks=true`. Only test builds accept the test
  extras (`obd_sim`, `obd_replay`, `ai_base`, `ai_key`, `run_reminders`), and `ai_base` must point at this device (127.0.0.1,
  localhost, 10.0.2.2). The APKs CI publishes are built without the flag. Real-Gemini checks (with the `GEMINI_API_KEY`
  secret) log OK/WARN and don't fail the run.

## Code map

- `obd/` — ELM327 link (`ObdManager`), reply parsing (`ObdParser`), code meanings
- `predict/` — `Math.kt` (fuel/battery maths), `HealthScore.kt`, `Predictors.kt` (anomaly detector, IVT health, crank capture); pure Kotlin where possible
- `ai/` — Gemini REST client, prompts (`AiFeatures`), car-data context, media helpers
- `location/` — trip foreground service, car-Bluetooth receiver (auto parking / auto trips); pure Kotlin trip logic after
  Traccar's: `TrackFilter` (GPS clean-up), `TripSegmenter` (stops, which trips to keep), `Route.kt` (route thinning, storage, GPX)
- `reminders/` — `ReminderWorker` (daily due-soon/overdue notifications); `Notify.kt` at the package root
- `ui/` — `Theme.kt` (flat minimal palette, `Motion` curves/timings, Michroma + Inter, and the components: LuxCard, Pill, ChoiceChip/ChipGroup, QuickAction, MenuRow,
  SectionHeader, RollingText/Metric, RoundIconButton, BackHeader, ThinkingDots, Reveal), `Widgets.kt` (gauges, hero, maps, `CarRender` and `CarTopView` car artwork drawn in code), one file per screen
  (tab 3 "Service" is `RemindersScreen.kt`). The nav bar and tab transitions are in `MainActivity.kt`.
- `data/Store.kt` — all persistence (trip routes are files in `files/routes/<trip id>.csv`); `data/DemoData.kt` — sample data

## Conventions

- Keep the palette and components in `ui/Theme.kt`; screens shouldn't hard-code colours or animation timings (use `Motion`).
- Anything tappable gives press feedback (ripple + spring) and hover feedback for a pointer; static cards take no `onClick`.
- Numbers drawn with `RollingText` keep their whole value as one accessibility text, so UI tests can still read them.
- Nothing can be verified against a real car without the dongle: say so rather than assuming readings.
- Fonts in `res/font/` are SIL OFL (licences in `licenses/`).
