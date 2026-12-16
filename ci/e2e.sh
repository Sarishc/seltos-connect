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
    adb shell input swipe 540 1600 540 900 300; sleep 1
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
  adb shell input swipe 540 1600 540 900 300; sleep 1
  find_xy "$re" >/dev/null && { pass "$what"; return 0; }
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

# ---------- setup ----------
python3 "$HERE/mock_gemini.py" "$PWD/$OUT/mock_gemini.log" $PORT &
MOCK=$!
trap 'kill $MOCK 2>/dev/null; [ -n "${LAUNCHER:-}" ] && adb shell pm enable "$LAUNCHER" >/dev/null 2>&1' EXIT
adb reverse tcp:$PORT tcp:$PORT
adb install -r app/build/outputs/apk/debug/app-debug.apk
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION BLUETOOTH_CONNECT POST_NOTIFICATIONS RECORD_AUDIO; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
# Instant animations so uiautomator can read the screen; the smoke test keeps them on.
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# The CI emulator's launcher sometimes freezes and shows "isn't responding" over the app; we only run our own app,
# so turn the launcher off for the test (re-enabled at the end).
LAUNCHER=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1 | cut -d/ -f1 | tr -d '\r')
[ -n "$LAUNCHER" ] && [ "$LAUNCHER" != "android" ] && adb shell pm disable-user --user 0 "$LAUNCHER" >/dev/null 2>&1 && echo "  launcher $LAUNCHER disabled for the test"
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
adb shell am start -W --activity-clear-task -n $PKG/.MainActivity --es ai_key mock-key-not-real --es ai_base "http://127.0.0.1:$PORT" --ei tab 0
sleep 3

# ---------- 2. Live tab with the simulated dongle ----------
log "== Live tab (simulated OBD)"
expect "OBD linked" 15 "Simulated dongle links (status chip says OBD linked)"
sleep 14   # let the scripted drive reach cruising speed
shot live_driving
dump
python3 - "$OUT/ui.xml" <<'PY' | tee -a $OUT/results.txt
import re, sys, xml.etree.ElementTree as ET
t = [n.get("text") for n in ET.parse(sys.argv[1]).getroot().iter("node") if n.get("text")]
nums = [x for x in t if re.fullmatch(r"[\d,.]+", x)]
print(("PASS" if len(nums) >= 5 else "FAIL") + f"  Live tiles show numbers, not '--' (numbers seen: {nums[:12]})")
print(("PASS" if any(x.lower().startswith("efficiency (est") for x in t) else "FAIL") + "  Fuel efficiency falls back to MAP estimate (no MAF on simulator)")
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
  dump && grep -q 'AI SETTINGS' $OUT/ui.xml && back
fi

# AI photo flows, using a screenshot placed in the gallery as the "photo"
adb exec-out screencap -p > $OUT/_gallery.png
adb push $OUT/_gallery.png /sdcard/Pictures/seltos_test.png >/dev/null
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/seltos_test.png >/dev/null 2>&1
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1
rm -f $OUT/_gallery.png
sleep 2
log "== AI photo tools (mock Gemini)"
if tap "^Read a warning light"; then
  tap "^From gallery$" && pick_photo && expect "MOCK: Check-engine light" 15 "Warning-light scan shows the (mock) result"
  shot ai_lights_result; back
fi
if tap "^Scan a document"; then
  if tap "^From gallery$" && pick_photo && expect "MOCK fuel receipt" 15 "Document scan reads the (mock) fuel receipt"; then
    shot ai_doc_result
    tap "^Add to fuel log$" && tap "^Save$" && pass "Scanned receipt saved to the fuel log"
  fi
  back
fi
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

# ---------- 7. Restart: is everything still there? ----------
log "== After a force-stop and relaunch (data persistence)"
adb shell am force-stop $PKG
sleep 2
adb shell am start -W -n $PKG/.MainActivity --ei tab 3
sleep 4
expect "Wiper blades" 6 "Reminder survives a restart"
expect "9,100" 4 "Odometer survives a restart"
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
PY
echo; echo "Summary: $(grep -c '^PASS' $OUT/results.txt) passed, $(grep -c '^FAIL' $OUT/results.txt) failed"
rm -f $OUT/ui.xml
