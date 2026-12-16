#!/usr/bin/env bash
# End-to-end test on an emulator: taps through every tab of a debug build with demo data,
# a simulated ELM327 (FakeElm327) and a mock Gemini server (mock_gemini.py), screenshots
# each step and writes PASS/FAIL lines to shots-e2e/results.txt.
# Needs: a running emulator, adb, python3, and app/build/outputs/apk/debug/app-debug.apk.
# None of this touches a real car or Google: OBD readings and AI replies are invented.
set -u
PKG=com.sarish.seltosconnect
OUT=shots-e2e
PORT=8089
HERE=$(cd "$(dirname "$0")" && pwd)
mkdir -p $OUT
: > $OUT/results.txt
: > $OUT/mock_gemini.log
N=0

log()  { echo "$*" | tee -a $OUT/results.txt; }
pass() { log "PASS  $*"; }
fail() { log "FAIL  $*"; }
shot() { N=$((N+1)); local f=$(printf "%02d_%s.png" $N "$1"); adb exec-out screencap -p > "$OUT/$f"; echo "  shot $f"; }

# Dump the UI tree (retries: live data keeps the screen busy).
dump() {
  for _ in 1 2 3 4 5; do
    adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb shell cat /sdcard/ui.xml > $OUT/ui.xml 2>/dev/null
    if grep -q "isn't responding" $OUT/ui.xml; then
      # A system app (usually Pixel Launcher on CI emulators) froze and its dialog covers our app.
      # Not our app: note it, choose "Wait", and look again.
      echo "  dismissing system dialog: $(grep -o "text=\"[^\"]*isn't responding\"" $OUT/ui.xml | head -1)"
      xy=$(python3 "$HERE/uifind.py" $OUT/ui.xml "^Wait$") && adb shell input tap $xy
      sleep 1; continue
    fi
    grep -q "<hierarchy" $OUT/ui.xml && return 0
    sleep 1
  done
  echo "  (uiautomator dump failed: $(adb shell uiautomator dump /sdcard/ui.xml 2>&1 | tail -1))" >&2; return 1
}
find_xy() { dump && python3 "$HERE/uifind.py" $OUT/ui.xml "$@"; }
# Tap the first node matching a regex, scrolling down up to 4 times to find it.
tap() {
  local re="$1"; shift
  for _ in 0 1 2 3 4; do
    local xy; xy=$(find_xy "$re" "$@") && { adb shell input tap $xy; sleep 1.5; return 0; }
    # let the fling settle: a tap on a list that is still moving only stops it
    adb shell input swipe 540 1600 540 900 300; sleep 2.5
  done
  echo "  could not find /$re/"; return 1
}
nav() { find_xy "^$1\$" --lowest >/dev/null && adb shell input tap $(python3 "$HERE/uifind.py" $OUT/ui.xml "^$1\$" --lowest); sleep 2; }
# Wait up to $2 seconds for text matching $1 to appear on screen (scrolling once if needed).
expect() {
  local re="$1" secs="${2:-8}" what="$3"
  for _ in $(seq 1 "$secs"); do
    find_xy "$re" >/dev/null && { pass "$what"; return 0; }
    sleep 1
  done
  for _ in 1 2 3; do   # not visible yet: scroll down a screen at a time and look again
    adb shell input swipe 540 1600 540 900 300; sleep 2
    find_xy "$re" >/dev/null && { pass "$what"; return 0; }
  done
  fail "$what (no /$re/ on screen)"; return 1
}
type_text() { adb shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 1; }
back() { adb shell input keyevent KEYCODE_BACK; sleep 1.5; }
top() { for _ in 1 2 3; do adb shell input swipe 540 700 540 1800 200; done; sleep 1; }
alive() { adb shell pidof $PKG >/dev/null; }
# Clear the focused text field (cursor to end, then delete), then type.
retype() { adb shell input keyevent KEYCODE_MOVE_END; for _ in $(seq 1 12); do adb shell input keyevent KEYCODE_DEL; done; type_text "$1"; }
# Pick the first image in the system photo picker (opened by "From gallery").
pick_photo() {
  sleep 3
  for re in "^Photo taken" "^Screenshot" "^Image" "Photo"; do
    xy=$(find_xy "$re") && { adb shell input tap $xy; sleep 3; return 0; }
  done
  echo "  photo picker: no image found"; dump && grep -o 'content-desc="[^"]*"' $OUT/ui.xml | head -20; return 1
}

# Put one real photo in the gallery as the newest image, so the photo picker lists it first.
push_photo() {
  local f="$1" name="seltos_$(date +%s)_$(basename "$1")"
  adb push "$f" "/sdcard/Pictures/$name" >/dev/null
  adb shell touch "/sdcard/Pictures/$name"
  adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/$name" >/dev/null 2>&1
  sleep 3
}
# Read the number shown after a label on screen (e.g. the value of the "Coolant" tile).
value_after() { dump >/dev/null && python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
t = [n.get("text") for n in ET.parse(sys.argv[1]).getroot().iter("node") if n.get("text")]
for i, x in enumerate(t):
    if x.strip().lower() == sys.argv[2].lower():
        for y in t[i + 1:i + 4]:
            if re.fullmatch(r"-?[\d,]+(\.\d+)?", y.strip()):
                print(y.replace(",", "")); sys.exit(0)
sys.exit(1)
PY
}

# ---------- real-world test data (downloaded, not stored in the repo) ----------
# Photos: a real dashboard with warning lights on, a real petrol-station receipt and a real
# motor-parts invoice, pinned to fixed commits. Recorded drives are in ci/testdata (see its README).
IMG=$PWD/testimg; mkdir -p $IMG
fetch() { curl -sfL --retry 3 -o "$IMG/$1" "$2" && echo "  downloaded $1 ($(stat -c %s "$IMG/$1") bytes)" || echo "  could not download $1"; }
fetch warning_lights.jpg https://raw.githubusercontent.com/kamalnaserMS/vehicle-dashboard-warning-light-detection/a553e9c1ba54f0752bc84a285ab2d0ffc96acd1a/test8.jpg
fetch fuel_receipt.jpg https://raw.githubusercontent.com/zzzDavid/ICDAR-2019-SROIE/27be4271b251c256f695acbade9a801bffe85994/data/img/181.jpg
fetch parts_invoice.jpg https://raw.githubusercontent.com/zzzDavid/ICDAR-2019-SROIE/27be4271b251c256f695acbade9a801bffe85994/data/img/007.jpg

# ---------- setup ----------
python3 "$HERE/mock_gemini.py" "$PWD/$OUT/mock_gemini.log" $PORT &
MOCK=$!
trap 'kill $MOCK 2>/dev/null' EXIT
adb reverse tcp:$PORT tcp:$PORT
adb install -r app/build/outputs/apk/debug/app-debug.apk
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION BLUETOOTH_CONNECT POST_NOTIFICATIONS RECORD_AUDIO; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
# Instant animations so uiautomator can read the screen; the smoke test keeps them on.
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb logcat -c

# ---------- 1. AI without a key (error path), simulated dongle starts linking ----------
log "== AI tab without an API key"
adb shell am start -S -W -n $PKG/.MainActivity --ez demo true --ez obd_sim true --ei tab 4
sleep 4
expect "Gemini API key" 5 "AI home asks for an API key when none is set"
shot ai_no_key
tap "Ask anything about your Seltos" && tap "Is my car healthy right now" \
  && expect "Add your Gemini API key" 8 "Chat without a key shows a clear error, no crash"
shot ai_chat_no_key
back

# Point AI at the mock server. --activity-clear-task recreates the screen with these extras
# (a plain am start would just bring the old task forward); the app process and OBD link stay up.
# The simulated dongle now replays a REAL recorded drive (1.5 L petrol Toyota Etios, cold start,
# carOBD dataset) at 4x speed, so the Live tab shows readings a real engine produced.
adb shell mkdir -p /sdcard/Android/data/$PKG/files
adb push ci/testdata/etios_drive_replay.csv ci/testdata/ved_trip_gps_obd.csv /sdcard/Android/data/$PKG/files/ >/dev/null \
  && pass "Recorded drives copied to the phone for the simulated dongle" || fail "Could not copy recorded drives"
adb shell am start -W --activity-clear-task -n $PKG/.MainActivity --es ai_key mock-key-not-real --es ai_base "http://127.0.0.1:$PORT" \
  --es obd_replay etios_drive_replay.csv --es obd_replay_speed 4 --ez obd_sim true --ei tab 0
REPLAY_T0=$(date +%s)
sleep 3

# ---------- 2. Live tab with the simulated dongle ----------
log "== Live tab (simulated dongle replaying a real recorded drive)"
expect "OBD linked" 15 "Simulated dongle links (status line says OBD linked)"
sleep 30   # 2 minutes into the recorded drive (4x): warming up and moving
# live data sits below the car and the home list: scroll down to it
adb shell input swipe 540 1800 540 600 400; sleep 1; adb shell input swipe 540 1800 540 600 400; sleep 2
shot live_driving
dump
python3 - "$OUT/ui.xml" <<'PY' | tee -a $OUT/results.txt
import re, sys, xml.etree.ElementTree as ET
t = [n.get("text") for n in ET.parse(sys.argv[1]).getroot().iter("node") if n.get("text")]
nums = [x for x in t if re.fullmatch(r"[\d,.]+", x)]
print(("PASS" if len(nums) >= 5 else "FAIL") + f"  Live tiles show numbers, not '--' (numbers seen: {nums[:12]})")
print(("PASS" if any(x.lower().startswith("efficiency (est") for x in t) else "FAIL") + "  Fuel efficiency falls back to MAP estimate (the recorded car has no MAF)")
PY
# Each Live reading must be one the real engine produced in this part of the recording.
NOWREC=$(( ($(date +%s) - REPLAY_T0) * 4 ))
COOL=$(value_after Coolant); BATT=$(value_after Battery)
# the engine-load tile is the last row: scroll a little further to bring it on screen
adb shell input swipe 540 1500 540 1000 400; sleep 2.5
LOAD=$(value_after "Engine load")
python3 - ci/testdata/etios_drive_replay.csv $NOWREC "$COOL" "$BATT" "$LOAD" <<'PY' | tee -a $OUT/results.txt
import csv, sys
rows = list(csv.DictReader(open(sys.argv[1]))); now = int(sys.argv[2])
win = [r for r in rows if now - 160 <= float(r["t_s"]) <= now + 40 and float(r["rpm"] or 0) >= 300]
def check(label, shown, col, slack):
    vals = [float(r[col]) for r in win if r[col]]
    if not shown or not vals:
        print(f"FAIL  Live {label} shows a recorded value (shown {shown!r}, recording window empty={not vals})"); return
    lo, hi = min(vals) - slack, max(vals) + slack; v = float(shown)
    print(("PASS" if lo <= v <= hi else "FAIL") + f"  Live {label} {v:g} is within what the real engine recorded then ({lo:g}-{hi:g}, drive second ~{now})")
check("coolant", sys.argv[3], "coolant", 1)
check("battery voltage", sys.argv[4], "volts", 0.1)
check("engine load", sys.argv[5], "load", 1)
PY

# ---------- 3. Health: scan, AI explain, clear ----------
log "== Health tab"
nav Health
shot health_top
tap "^Scan now$" && expect "P0301" 10 "Scan reads stored code P0301" \
  && expect "P0420" 3 "Scan reads stored code P0420" && expect "P0171" 3 "Scan reads pending code P0171"
expect "Check-engine light is ON" 3 "MIL shown as ON"
shot health_codes
tap "^Explain with AI$" && expect "MOCK: Misfire" 15 "Explain with AI renders the (mock) Gemini JSON"
shot health_ai_explained
tap "^Clear codes$" && expect "Clear fault codes" 4 "Clear asks for confirmation" && tap "^Clear$" \
  && expect "No fault codes stored" 10 "Codes cleared and rescanned"
shot health_cleared
top

# ---------- 4. My car: parking, trips, AI coach, fuel, trip recording ----------
log "== My car tab"
nav "My car"
shot car_top
tap "AI coach this journey" && expect "MOCK COACH" 15 "Journey AI coach shows the (mock) tip"
shot car_coach
top
if tap "^Add fuel$"; then
  tap "^Litres$" && type_text "30"
  tap "^Amount" && type_text "3000"
  shot car_add_fuel
  tap "^Save$"
  expect "30.0 L" 5 "Manual fuel fill-up is saved and listed"
fi
top
if tap "^Start trip$"; then
  sleep 5; shot car_trip_running
  expect "^End trip$" 5 "Trip recording starts (foreground service)" && tap "^End trip$"
  sleep 2; alive && pass "App still running after a trip start/stop" || fail "App died during trip start/stop"
fi
shot car_after_trip

# ---------- 5. Service reminders ----------
log "== Service tab"
nav Service
shot service_top
if tap "^Add reminder$"; then
  tap "^What$" && type_text "Wiper blades"
  tap "Due at odometer" && type_text "12000"
  shot service_new_reminder
  tap "^Save$"
  expect "Wiper blades" 5 "New reminder is saved and listed"
fi
shot service_after_add
top
if tap "^Update$"; then
  tap "EditText" --class && retype "9100"
  tap "^Save$"
  expect "9,100" 5 "Odometer update is saved and shown"
fi

# ---------- 6. AI tab with the mock server ----------
log "== AI tab (mock Gemini)"
nav AI
tap "Ask anything about your Seltos" && tap "Is my car healthy right now" \
  && expect "MOCK REPLY" 15 "Chat gets a (mock) Gemini answer"
shot ai_chat
back
for pane in "Audit a service bill" "Read a warning light" "Scan a document" "Check a noise" "Settings"; do
  if tap "^$pane"; then
    safe=$(echo "$pane" | tr ' A-Z' '_a-z' | cut -c1-20)
    shot "ai_$safe"; alive && pass "AI pane '$pane' opens" || fail "AI pane '$pane' crashed the app"
    back
  fi
done

# AI settings: change the daily limit and save (checked again after the restart)
if tap "^Settings"; then
  tap "^60$" && retype "77"
  back   # hide the keyboard so it doesn't cover the Save button
  tap "^Save settings$" && pass "AI settings: Save tapped (checked after the restart)"
  sleep 2
  dump && grep -qi 'AI settings' $OUT/ui.xml && back
fi

# AI photo flows with REAL photos (downloaded above) picked from the gallery
log "== AI photo tools with real photos (mock Gemini)"
nav Live; nav AI   # switching tabs always lands on the AI home page
push_photo $IMG/warning_lights.jpg
if tap "^Read a warning light"; then
  tap "^From gallery$" && pick_photo && expect "MOCK: Check-engine light" 15 "Warning-light scan shows the (mock) result"
  shot ai_lights_result; back
fi
push_photo $IMG/fuel_receipt.jpg
if tap "^Scan a document"; then
  if tap "^From gallery$" && pick_photo && expect "MOCK fuel receipt" 15 "Document scan reads the (mock) fuel receipt"; then
    shot ai_doc_result
    tap "^Add to fuel log$" && tap "^Save$" && pass "Scanned receipt saved to the fuel log"
  fi
  back
fi
push_photo $IMG/parts_invoice.jpg
if tap "^Audit a service bill"; then
  tap "^From gallery$" && pick_photo && tap "^Audit bill$" && expect "MOCK upsell" 15 "Bill audit flags the (mock) upsell"
  shot ai_audit_result; back
fi
if tap "^Check a noise"; then
  tap "^Over bumps$" && pass "Noise check: every situation chip is reachable (Over bumps)"
  if tap "^Record$"; then
    sleep 3; tap "^Stop$"
    tap "^Analyse$" && expect "MOCK noise" 15 "Noise check returns the (mock) diagnosis"
  fi
  shot ai_noise_result; back
fi

# ---------- 6b. A real recorded trip: GPS track + OBD (VED dataset, 7 min, 3.9 km) ----------
log "== Real recorded trip: emulator GPS follows the recorded track while the dongle replays its OBD data"
adb shell am start -W --activity-clear-task -n $PKG/.MainActivity --es obd_replay ved_trip_gps_obd.csv --es obd_replay_speed 1 \
  --ez obd_sim true --ei tab 2
python3 "$HERE/geo_replay.py" ci/testdata/ved_trip_gps_obd.csv --first; sleep 3
top
if tap "^Start trip$"; then
  python3 "$HERE/geo_replay.py" ci/testdata/ved_trip_gps_obd.csv > $OUT/geo_replay.log 2>&1 &
  GEO=$!
  sleep 200; top; shot real_trip_running
  MID=$(value_after "Recording journey"); echo "  distance on screen mid-trip: ${MID:-?} km"
  [ -n "$MID" ] && python3 -c "import sys; sys.exit(0 if 0.5 < float('$MID') < 3.9 else 1)" \
    && pass "Trip distance grows while driving the recorded route (${MID} km after ~3 min)" || fail "Trip distance not growing mid-trip (${MID:-none})"
  wait $GEO; cat $OUT/geo_replay.log
  sleep 5; top
  tap "^End trip$" && sleep 4
  top; expect "^Route and stops$" 4 "Journey saved after End trip"; shot real_trip_saved
  # newest journey: its distance and its km/l (the first ones under the "Journeys" header)
  read KM KMPL < <(dump >/dev/null; python3 - $OUT/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
t = [n.get("text") for n in ET.parse(sys.argv[1]).getroot().iter("node") if n.get("text")]
i = next((k for k, x in enumerate(t) if x.startswith("Journeys")), None)
km = kmpl = "-"
if i is not None:
    for k, x in enumerate(t[i + 1:i + 12]):
        if km == "-" and re.fullmatch(r"\d+\.\d", x): km = x
        elif km != "-" and re.fullmatch(r"[\d.]+ km/l", x): kmpl = x.split()[0]; break
        elif km != "-" and re.fullmatch(r"\d+ harsh", x): break   # past this journey's km/l slot
print(km, kmpl)
PY
)
  python3 -c "import sys; sys.exit(0 if 3.3 <= float('${KM/-/0}') <= 4.1 else 1)" \
    && pass "Saved journey distance ${KM} km matches the recorded route (3.9 km)" || fail "Saved journey distance ${KM} km, expected about 3.9 km"
  python3 -c "import sys; sys.exit(0 if 4 <= float('${KMPL/-/0}') <= 30 else 1)" \
    && pass "Journey fuel economy ${KMPL} km/l, from the recorded airflow (MAF) data" || fail "Journey has no plausible km/l from the OBD replay (${KMPL})"
  if tap "^Route and stops$"; then
    shot real_trip_route
    expect "^Export GPX$" 4 "Journey route is stored and shown on the map" && tap "^Export GPX$" && sleep 2 \
      && { dump >/dev/null; grep -qi 'Export journey\|Share\|Nearby' $OUT/ui.xml && pass "Export GPX opens the share sheet" || fail "Export GPX: no share sheet"; }
    shot real_trip_gpx_share; back
  fi
  alive && pass "App alive after the recorded trip" || fail "App died during the recorded trip"
fi

# ---------- 7. Restart: is everything still there? ----------
log "== After a force-stop and relaunch (data persistence)"
adb shell am force-stop $PKG
sleep 2
adb shell am start -W -n $PKG/.MainActivity --ei tab 3
sleep 4
expect "9,10[0-9]" 4 "Odometer survives a restart (9,100 typed in, plus the recorded trip)"
expect "Wiper blades" 6 "Reminder survives a restart"
shot restart_service
top
nav "My car"
expect "30.0 L" 6 "Manual fuel entry survives a restart"
expect "31.5 L" 4 "Fuel entry from the scanned receipt survives a restart"
expect "MOCK COACH" 6 "Journey AI coach tip survives a restart"
shot restart_car
top
nav AI
tap "Ask anything about your Seltos" && expect "MOCK REPLY" 6 "AI chat history survives a restart"
shot restart_ai_chat
back
tap "^Settings" && expect "^77$" 5 "AI settings (daily limit) survive a restart"
expect "API key" 2 "API key field still present"
back
adb shell run-as $PKG cat shared_prefs/seltos_store.xml > $OUT/store_keys.xml 2>/dev/null
python3 - "$OUT/store_keys.xml" <<'PY' | tee -a $OUT/results.txt
import re, sys
keys = re.findall(r'name="([^"]+)"', open(sys.argv[1]).read())
print("INFO  saved keys: " + ", ".join(k for k in sorted(set(keys)) if k != "ai_key"))
PY
rm -f $OUT/store_keys.xml

# ---------- 8. Reminder notifications ----------
log "== Reminder notifications"
adb shell am start -W --activity-clear-task -n $PKG/.MainActivity --ez run_reminders true --ei tab 3
sleep 8
adb shell dumpsys notification --noredact > $OUT/_notif.txt
grep -o 'android.title=String ([^)]*\(overdue\|due soon\))' $OUT/_notif.txt | sort -u | tee $OUT/notifications.txt
[ -s $OUT/notifications.txt ] && pass "Reminder check posts notifications for overdue / due-soon items ($(wc -l < $OUT/notifications.txt))" \
  || fail "No reminder notifications posted"
rm -f $OUT/_notif.txt
shot reminders_after_check

# ---------- 9. Real Gemini (only when the GEMINI_API_KEY repo secret is set) ----------
# Same real photos, real Google model. The key comes from the environment (GitHub masks it in logs);
# it is never written to results, and the app's saved-keys listing above leaves it out.
real_text() { dump >/dev/null && python3 - "$OUT/ui.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
print(" | ".join(n.get("text") for n in ET.parse(sys.argv[1]).getroot().iter("node") if n.get("text")))
PY
}
# Text shown after the last element matching $1 (the newest question, the tool's last button...).
real_after() { dump >/dev/null && python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
t = [n.get("text") for n in ET.parse(sys.argv[1]).getroot().iter("node") if n.get("text")]
idx = [i for i, x in enumerate(t) if re.search(sys.argv[2], x, re.I)]
nav = {"Live", "Health", "My car", "Service", "AI"}
print(" | ".join(x for x in (t[idx[-1] + 1:] if idx else []) if x not in nav))
PY
}
# Wait (up to $1 s) while the AI is still working ("Thinking…", "Reading the dashboard…", ...).
wait_ai() {
  local secs="${1:-150}" n=0
  sleep 5
  while [ $n -lt $secs ]; do
    dump >/dev/null
    grep -qE 'Thinking…|Reading the dashboard…|Reading the document…|Checking each line' $OUT/ui.xml || return 0
    sleep 5; n=$((n + 5))
  done
}
# Real-Gemini checks are informational: Google's speed and load are outside this app, so they log
# OK/WARN and never fail the run. (The key-leak check below still fails it.)
ok()   { echo "OK    $*" | tee -a $OUT/results.txt; }
warn() { echo "WARN  $*" | tee -a $OUT/results.txt; }
real_check() {
  local label="$1" re="$2" T="$3"
  if echo "$T" | grep -q "MOCK"; then warn "$label: still answered by the mock server"
  elif echo "$T" | grep -q "Gemini error\|rate limit\|refused\|didn't answer in time\|Network error"; then warn "$label: Google returned an error: $(echo "$T" | grep -o "Gemini error[^|]*\|[^|]*rate limit[^|]*\|[^|]*refused[^|]*\|[^|]*didn't answer in time[^|]*\|Network error[^|]*" | head -1)"
  elif [ ${#T} -lt 80 ]; then warn "$label: no answer on screen (${#T} chars)"
  elif echo "$T" | grep -qiE "$re"; then ok "$label"
  else warn "$label: answer does not mention /$re/"; fi
}
if [ -n "${GEMINI_API_KEY:-}" ]; then
  log "== Real Gemini (GEMINI_API_KEY secret is set)"
  : > $OUT/real_ai.txt
  # ai_base "google" = the real Google endpoint (an empty string would get lost on the adb command line)
  adb shell am start -W --activity-clear-task -n $PKG/.MainActivity --es ai_key "$GEMINI_API_KEY" --es ai_base google >/dev/null
  sleep 4; nav AI
  tap "Ask anything about your"; tap "^New chat$"; sleep 1
  Q="Is my car healthy right now"
  tap "$Q" || { tap "EditText" --class && type_text "$Q" && adb shell input keyevent KEYCODE_ENTER; }
  wait_ai 150
  T=$(real_after "^$Q"); echo "CHAT: $T" >> $OUT/real_ai.txt; shot real_ai_chat
  real_check "Real Gemini chat answers about the car" "battery|coolant|code|engine|health|service|fuel" "$T"
  back; nav Live; nav AI
  push_photo $IMG/warning_lights.jpg
  if tap "^Read a warning light"; then
    tap "^From gallery$" && pick_photo && wait_ai 150
    T=$(real_after "^From gallery$"); echo "LIGHTS: $T" >> $OUT/real_ai.txt; shot real_ai_lights
    real_check "Real Gemini reads the warning lights in the real dashboard photo" "check.engine|engine|EPC|ABS|traction|stability|steering|airbag|battery|brake|oil|light" "$T"
    back
  else warn "Real Gemini: could not open 'Read a warning light'"; fi
  nav Live; nav AI
  push_photo $IMG/fuel_receipt.jpg
  if tap "^Scan a document"; then
    tap "^From gallery$" && pick_photo && wait_ai 150
    T=$(real_after "^From gallery$"); echo "DOC: $T" >> $OUT/real_ai.txt; shot real_ai_doc
    real_check "Real Gemini reads the real petrol receipt" "BHP|petrol|fuel|6\.00|6\.0|litre|RM" "$T"
    back
  else warn "Real Gemini: could not open 'Scan a document'"; fi
  nav Live; nav AI
  push_photo $IMG/parts_invoice.jpg
  if tap "^Audit a service bill"; then
    tap "^From gallery$" && pick_photo && tap "^Audit bill$" && wait_ai 180
    T=$(real_after "^Clear$"); echo "AUDIT: $T" >> $OUT/real_ai.txt; shot real_ai_audit
    real_check "Real Gemini audits the real parts invoice" "tube|tyre|tire|20|RM|line|item" "$T"
    back
  else warn "Real Gemini: could not open 'Audit a service bill'"; fi
  # the key must not end up anywhere in what this test publishes
  grep -rqF "$GEMINI_API_KEY" $OUT && fail "API key found in test output" || pass "API key appears nowhere in the published test output"
else
  log "INFO  Real Gemini pass skipped: no GEMINI_API_KEY secret (AI answers above come from the mock server)"
fi

# ---------- wrap up ----------
adb logcat -d > $OUT/logcat.txt
grep -n -A25 "FATAL EXCEPTION\|ANR in $PKG" $OUT/logcat.txt > $OUT/crashes.txt && fail "Crash or ANR in logcat (see crashes.txt)" || echo "No crashes" > $OUT/crashes.txt
alive && pass "App process alive at the end" || fail "App process not running at the end"
python3 - "$OUT/mock_gemini.log" <<'PY' | tee -a $OUT/results.txt
import json, sys
rows = [json.loads(l) for l in open(sys.argv[1]) if l.strip()]
print(f"INFO  mock Gemini got {len(rows)} request(s)")
print(("PASS" if rows and all(r["has_key"] for r in rows) else "FAIL") + "  every AI request carried the API key header")
print(("PASS" if any(r["has_car_data"] for r in rows) else "FAIL") + "  AI requests include the car-data context")
def photo(kind, w, h, label):
    reqs = [r for r in rows if r.get("kind") == kind and r.get("media")]
    m = [x for r in reqs for x in r["media"] if (x.get("mime") or "").startswith("image/")]
    if not m:
        print(f"FAIL  {label}: no photo reached the AI"); return
    got = m[-1]; size = got.get("size")
    ok = size and abs(size[0] / size[1] - w / h) < 0.03 and max(size) >= 400
    print(("PASS" if ok else "FAIL") + f"  {label}: the real {w}x{h} photo reached the AI as {got['mime']} {size} ({got['bytes'] // 1024} KB)")
photo("lights", 710, 532, "Warning-light scan")
photo("doc", 831, 1331, "Document scan (petrol receipt)")
photo("audit", 463, 797, "Bill audit (motor-parts invoice)")
au = [x for r in rows if r.get("kind") == "noise" for x in r.get("media", [])]
print(("PASS" if au and au[-1]["bytes"] > 1000 else "FAIL") + f"  Noise check sent an audio recording ({au[-1]['mime'] if au else '-'}, {au[-1]['bytes'] // 1024 if au else 0} KB; the CI emulator's microphone is silent)")
chat = [r for r in rows if r.get("kind") == "chat" and r.get("car_data")]
if chat:
    open(sys.argv[1].replace("mock_gemini.log", "ai_car_data_sample.txt"), "w").write(chat[-1]["car_data"])
    print("INFO  car data sent with the last chat is in ai_car_data_sample.txt")
PY
echo; echo "Summary: $(grep -c '^PASS' $OUT/results.txt) passed, $(grep -c '^FAIL' $OUT/results.txt) failed; optional real-Gemini checks: $(grep -c '^OK' $OUT/results.txt) ok, $(grep -c '^WARN' $OUT/results.txt) warnings"
rm -f $OUT/ui.xml
