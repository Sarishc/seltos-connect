#!/usr/bin/env bash
# Install the APK on the emulator, open every tab with demo data, screenshot each, collect crashes.
# Exits non-zero (failing the CI job) if the install fails, the app crashes or ANRs,
# or the app is not running after a tab is opened. Screenshots and logs are still written to shots/.
set -u
PKG=com.sarish.seltosconnect
OUT=shots
mkdir -p $OUT
FAILURES=()

fail() { echo "SMOKE FAIL: $*"; FAILURES+=("$*"); }

# Is the app process up? Retries briefly, since pidof can race a cold start.
alive() {
  for _ in 1 2 3; do
    adb shell pidof $PKG >/dev/null 2>&1 && return 0
    sleep 1
  done
  return 1
}

# Launch a tab; record a failure if the activity can't start or the process is gone afterwards.
launch() { # $1 = tab, $2 = settle seconds, rest = extra am args
  local tab=$1 settle=$2 out
  shift 2
  out=$(adb shell am start -S -W -n $PKG/.MainActivity --ei tab "$tab" "$@" 2>&1)
  echo "$out"
  if echo "$out" | grep -qE "^Error|Exception|Status: (error|timeout)"; then
    fail "tab $tab: activity did not start"
  fi
  sleep "$settle"
  alive || fail "tab $tab: app not running ${settle}s after launch"
}

if ! adb install -r app/build/outputs/apk/debug/app-debug.apk; then
  echo "SMOKE FAIL: adb install failed"
  exit 1
fi
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION BLUETOOTH_CONNECT POST_NOTIFICATIONS RECORD_AUDIO; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
adb shell settings put global window_animation_scale 1
adb logcat -c

for t in 0 1 2 3 4; do
  launch $t 7 --ez demo true
  adb exec-out screencap -p > $OUT/tab$t.png
done
# Scroll the longer screens once to see their lower half
for t in 1 2; do
  launch $t 5
  adb shell input swipe 540 1700 540 500 400
  sleep 2
  alive || fail "tab $t: app not running after scrolling"
  adb exec-out screencap -p > $OUT/tab${t}_scrolled.png
done

adb logcat -d > $OUT/logcat.txt

# Crashes in our process only (AndroidRuntime prints "Process: <pkg>, PID: n" right after FATAL EXCEPTION).
awk -v pkg="$PKG" '
  /FATAL EXCEPTION/ { if (grab && ours) printf "%s\n", block; grab = 1; n = 0; block = ""; ours = 0 }
  grab { block = block $0 "\n"; if (index($0, "Process: " pkg ",")) ours = 1
         if (++n > 40) { if (ours) printf "%s\n", block; grab = 0 } }
  END { if (grab && ours) printf "%s\n", block }
' $OUT/logcat.txt > $OUT/crashes.txt
grep -E "ANR in $PKG" $OUT/logcat.txt >> $OUT/crashes.txt || true

if [ -s $OUT/crashes.txt ]; then
  fail "crash or ANR in logcat (see $OUT/crashes.txt)"
  cat $OUT/crashes.txt
else
  echo "No crashes" > $OUT/crashes.txt
fi

if alive; then adb shell pidof $PKG > $OUT/alive.txt; else echo "not running" > $OUT/alive.txt; fail "app not running at end"; fi

if [ ${#FAILURES[@]} -gt 0 ]; then
  printf '%s\n' "${FAILURES[@]}" > $OUT/failures.txt
  echo "Smoke test FAILED (${#FAILURES[@]}):"
  printf '  - %s\n' "${FAILURES[@]}"
  exit 1
fi
echo "Smoke test passed: all tabs opened, no crashes."
