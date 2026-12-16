#!/usr/bin/env bash
# Install the APK on the emulator, open every tab with demo data, screenshot each, collect crashes.
set -u
PKG=com.sarish.seltosconnect
OUT=shots
mkdir -p $OUT
adb install -r app/build/outputs/apk/debug/app-debug.apk
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION BLUETOOTH_CONNECT POST_NOTIFICATIONS RECORD_AUDIO; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
adb shell settings put global window_animation_scale 1
adb logcat -c
for t in 0 1 2 3 4; do
  adb shell am start -S -W -n $PKG/.MainActivity --ei tab $t --ez demo true
  sleep 7
  adb exec-out screencap -p > $OUT/tab$t.png
done
# Scroll the longer screens once to see their lower half
for t in 1 2; do
  adb shell am start -S -W -n $PKG/.MainActivity --ei tab $t
  sleep 5
  adb shell input swipe 540 1700 540 500 400
  sleep 2
  adb exec-out screencap -p > $OUT/tab${t}_scrolled.png
done
adb logcat -d > $OUT/logcat.txt
grep -n -A25 "FATAL EXCEPTION" $OUT/logcat.txt > $OUT/crashes.txt || echo "No crashes" > $OUT/crashes.txt
adb shell pidof $PKG > $OUT/alive.txt || echo "not running" > $OUT/alive.txt
cat $OUT/crashes.txt
