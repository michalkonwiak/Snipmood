#!/usr/bin/env bash
# Run the instrumented suite on one emulator, in portrait and landscape.
# Usage: tools/device/run_matrix.sh AVD RAM_MB DENSITY WIDTHxHEIGHT RESULT_DIR [TEST_CLASS,...]
# Needs: ANDROID_HOME, and the debug and androidTest APKs built. Starts and stops the emulator on port 5580.
set -uo pipefail
AVD=$1 RAM=$2 DENSITY=$3 SIZE=$4 OUT=$5
FILTER=${6:+-e class $6}
PKG=io.github.michalkonwiak.snipmood
APK=app/build/outputs/apk
export PATH="$ANDROID_HOME/platform-tools:$PATH" ANDROID_SERIAL=emulator-5580
mkdir -p "$OUT"
"$ANDROID_HOME/emulator/emulator" -avd "$AVD" -port 5580 -memory "$RAM" -no-window -no-audio -no-boot-anim -no-snapshot >"$OUT/$AVD-emulator.log" 2>&1 &
# Settings outlive the emulator in its data, so a later suite on the same AVD would run rotated or rescaled.
restore() {
	adb shell wm size reset
	adb shell wm density reset
	adb shell cmd window fixed-to-user-rotation default >/dev/null 2>&1
	adb shell cmd window user-rotation free >/dev/null 2>&1
	adb shell settings put system user_rotation 0
	adb emu kill >/dev/null 2>&1
	wait
}
trap restore EXIT
for _ in $(seq 150); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
sleep 10
adb shell wm size "$SIZE"
adb shell wm density "$DENSITY"
adb shell input keyevent 82
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $setting 0; done
adb shell settings put system accelerometer_rotation 0
echo "$AVD $(adb shell getprop ro.build.fingerprint | tr -d '\r') $(adb shell getprop ro.build.version.security_patch | tr -d '\r') $SIZE $DENSITY $(adb shell grep MemTotal /proc/meminfo | tr -s ' ')"
adb install -r -t "$APK/debug/app-debug.apk" >/dev/null && adb install -r -t "$APK/androidTest/debug/app-debug-androidTest.apk" >/dev/null || exit 1
for rotation in 0 1; do
	adb shell settings put system user_rotation $rotation
	# Android 14 and later ignore the setting on some images.
	adb shell cmd window user-rotation lock $rotation >/dev/null 2>&1
	adb shell cmd window fixed-to-user-rotation enabled >/dev/null 2>&1
	adb shell am start -W -n "$PKG/.MainActivity" >/dev/null
	sleep 3
	echo "$AVD window: $(adb shell dumpsys window displays | grep -oE 'cur=[0-9]+x[0-9]+ app=[0-9]+x[0-9]+' | head -1)"
	adb shell am force-stop "$PKG"
	adb shell am instrument -w -r $FILTER "$PKG.test/androidx.test.runner.AndroidJUnitRunner" >"$OUT/$AVD-$rotation.txt" 2>&1
	echo "$AVD rotation $rotation: $(grep -E '^(OK|Tests run|INSTRUMENTATION_(FAILED|RESULT: shortMsg))' "$OUT/$AVD-$rotation.txt" | tr '\n' ' ')"
	awk '/STATUS: class=/{c=$0} /STATUS: test=/{t=$0} /STATUS_CODE: -2/{sub(/.*class=/,"",c); sub(/.*test=/,"",t); print "  FAILED " c "#" t}' "$OUT/$AVD-$rotation.txt"
done
