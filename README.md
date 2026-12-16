# Seltos Connect

A Kia Connect–style companion app for a Kia Seltos without built-in telematics (e.g. HTK(O)).
Native Android (Kotlin + Jetpack Compose), in an "Obsidian and Ice" luxury theme with Michroma and Inter type (both SIL Open Font License, see `licenses/`). Your data stays on your phone: no server, no account.

## What it does

| Tab | Feature | Needs |
|---|---|---|
| Live | RPM, speed, coolant temp, battery voltage, engine load, throttle, intake temp, fuel level* | OBD-II Bluetooth dongle |
| Health | Check-engine light status, stored + pending fault codes with plain-English meaning, clear codes | OBD-II Bluetooth dongle |
| My car | Auto-save parking spot when your phone leaves the car's Bluetooth, "Walk to car", GPS trip logging + history with each journey's route, stops and GPX export | Phone only |
| Service | Service, insurance, PUC, tyres, battery, FASTag; by date and/or odometer km, with daily notifications | Phone only |
| AI | AI mechanic chat (text or Hindi/English voice) that knows your data, service-bill auditor, warning-light scanner, document scanner, noise check | Gemini API key |

On-device AI (no internet, nothing leaves the phone): battery failure forecast from cranking voltage, IVT health model
(RPM flares and learned ratio per speed band), anomaly detection that learns your car's normal coolant, idle, charging
voltage and fuel trims. Also: live km/l, driving events (harsh accel/brake, idling, over-revving), trip coaching,
fuel log with real km/l and ₹/km, trip and stop rules after Traccar's (5-minute stops, no car-park-shuffle trips, GPS jumps filtered out), pothole logging with GeoJSON export, auto-recording trips when the phone joins the car's Bluetooth.

*Fuel level only shows if your engine computer reports PID 0x2F; many Kia ECUs don't.

## Get the app (no Android Studio needed)

Every push builds an APK on GitHub Actions. Open the repo's **Actions** tab → latest **Build APK** run →
download **seltos-connect-debug-apk**, unzip, and open the `.apk` on your phone (allow "install unknown apps").

### One signing key, so updates keep your data

Android only installs an update over the app if both are signed with the same key. CI signs every APK with one
fixed keystore kept in the repo's secrets (Settings → Secrets and variables → Actions):

| Secret | Value |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | the keystore file, base64-encoded |
| `SIGNING_STORE_PASSWORD` | the keystore password |
| `SIGNING_KEY_ALIAS` | the key's alias (e.g. `seltos`) |
| `SIGNING_KEY_PASSWORD` | the key's password (same as the store password for PKCS12) |

Make the keystore once, on your own computer (`keytool` ships with any JDK / Android Studio):

```
keytool -genkeypair -keystore seltos-connect.jks -storetype PKCS12 -alias seltos \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Seltos Connect"
base64 -i seltos-connect.jks | pbcopy                                       # macOS
base64 -w0 seltos-connect.jks                                               # Linux
[Convert]::ToBase64String([IO.File]::ReadAllBytes("seltos-connect.jks"))    # Windows PowerShell
```

Keep a backup of the `.jks` and its password outside the repo; never commit it. If it is lost, the next build
won't install over the old one. Without the secrets, CI still builds but warns and signs with a throwaway key.
Each CI build's `versionCode` is its run number.

## Build & install (Android Studio)

1. Install Android Studio (Ladybug or newer).
2. File → Open → pick this `SeltosConnect` folder. Let Gradle sync (it downloads everything).
3. Turn on USB debugging on your phone, plug it in, press Run ▶.
   Or Build → Build App Bundle(s)/APK(s) → Build APK(s) and copy the APK to your phone.

Requires Android 8.0+.

## First-time setup

1. Open the app and allow Location, Nearby devices (Bluetooth) and Notifications.
2. **My car** tab → *Choose car Bluetooth* → pick your Seltos infotainment, then *Allow 'All the time'* for location.
   From then on, turning the car off (phone disconnects) saves where you parked.
3. **Service** tab → *Update* odometer, then + to add your next service, insurance and PUC dates.
4. Later, with a dongle: plug an ELM327 Bluetooth dongle (Bluetooth Classic "v1.5" or a branded one like
   Vgate iCar 2 / OBDLink LX) into the OBD port under the steering column, pair it in Android Bluetooth
   settings (PIN 1234 or 0000), then **Live** → *Choose dongle*. Ignition must be ON.

## AI setup

1. Get a Gemini API key at https://aistudio.google.com (free tier available).
2. AI tab → Settings → paste the key. Default model `gemini-3.8-flash`; use `gemini-3.5-flash-lite` to spend less.
   A daily request limit (default 60) protects your bill.
3. Optional but recommended: Settings → Owner's manual → choose the Seltos owner's manual PDF.
   The mechanic chat and bill auditor then follow Kia's own schedule. It's re-uploaded automatically every ~2 days.
4. When you use an AI feature, your car data summary, photos or recording go to Google's Gemini API.
   The on-device predictions never leave the phone.

## Testing checklist (things only your car can confirm)

- MAF vs MAP: the app picks whichever your engine reports. On MAP, km/l is an estimate; compare with your fuel log and
  tweak `ve` in `FuelMath.mafFromMap` if it's consistently off.
- Battery forecast needs the dongle connected *before* you crank (ignition ON, connect, then start).
- IVT fluid temperature is off until you enter a community-documented request in AI → Settings; verify against a
  dealer scan before trusting it.
- Pothole and harsh-driving thresholds are in `TripService` (`POTHOLE_JOLT`, `HARSH_ACCEL`, `HARSH_BRAKE`).

## Notes

- Remote lock/unlock, remote start and remote AC are not possible without the factory telematics unit.
- Unplug cheap dongles when parking for days; some drain the battery slowly.
- Clearing fault codes resets emission readiness monitors; don't do it right before a PUC test.

## Code map

```
app/src/main/java/com/sarish/seltosconnect/
  App.kt                         app setup, notification channels, daily reminder job
  Notify.kt                      notification helpers
  MainActivity.kt                5-tab bottom navigation, permission prompts
  obd/ObdManager.kt              Bluetooth SPP link to ELM327, init, polling, read/clear DTCs
  obd/ObdParser.kt               PID / DTC / voltage reply parsing (CAN single + multi-frame, legacy)
  obd/DtcDescriptions.kt         code meanings
  location/TripService.kt        foreground GPS trip recorder
  location/CarBluetoothReceiver.kt  saves parking when phone disconnects from the car
  reminders/ReminderWorker.kt    daily due-soon/overdue notifications
  data/Store.kt                  on-device storage (SharedPreferences + JSON)
  data/DemoData.kt               sample data for the emulator smoke test (`--ez demo true`)
  ai/GeminiClient.kt             Gemini REST client (text, images, audio, PDF upload), settings, daily cap
  ai/AiContext.kt                your car data as JSON for the AI ("ask your data")
  ai/AiFeatures.kt               prompts: mechanic chat, code explainer, bill audit, lights, documents, noise, coach
  ai/Media.kt                    photo resize/rotation, audio recording
  predict/Math.kt                fuel economy, MAP→MAF, battery regression, running baseline (pure Kotlin)
  predict/Predictors.kt          anomaly detector, IVT health, crank capture
  predict/HealthScore.kt         overall health score and its lines
  ui/Theme.kt, ui/Widgets.kt     palette, fonts, shared components
  ui/*Screen.kt, ui/FuelUi.kt    one file per tab (Dashboard=Live, Diagnostics=Health, Car, Reminders=Service, Ai), fuel dialog
```
