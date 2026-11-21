#!/usr/bin/env bash
# Measure peak memory and export time for one image on a connected device or emulator.
# Usage: tools/device/measure_export.sh IMAGE.png
# Needs: adb on PATH, the debug or benchmark build of Snipmood installed, the screen unlocked.
# Prints PSS before export, the kernel RSS high-water mark after import and after export,
# and the SafeLog lines IMPORT_OPENED (width, height, bytes) and EXPORT_DONE (ms, width, height).
set -uo pipefail
PKG=io.github.michalkonwiak.snipmood
IMG=$1
NAME=$(basename "$IMG")
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

tap() {
	adb shell uiautomator dump /sdcard/ui.xml >/dev/null
	adb shell cat /sdcard/ui.xml >"$WORK/ui.xml"
	local xy
	xy=$(python3 - "$1" "$WORK/ui.xml" <<'PY'
import re, sys
pattern, path = sys.argv[1:]
xml = open(path).read()
nodes = [m.group(0) for m in re.finditer(r'<node [^>]*>', xml) if re.search(pattern, m.group(0))]
if nodes:
    l, t, r, b = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', nodes[0]).groups())
    print((l + r) // 2, (t + b) // 2)
PY
)
	[ -n "$xy" ] && adb shell input tap $xy
}
pss() { adb shell dumpsys meminfo $PKG | awk '/TOTAL PSS:/ {print $3; exit}'; }
hwm() { adb shell cat "/proc/$(adb shell pidof $PKG | tr -d '\r')/status" | awk '/VmHWM/ {print $2}'; }

adb shell rm -f /sdcard/Pictures/snipmood-measure-*.png
adb push "$IMG" "/sdcard/Pictures/snipmood-measure-$NAME" >/dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 2
adb shell am force-stop $PKG
adb shell run-as $PKG rm -rf no_backup/sessions cache/exports
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity >/dev/null
sleep 3
tap 'text="Got it"'; sleep 1
tap 'text="Pick a screenshot"'; sleep 4
tap 'content-desc="Photo taken on'; sleep 6
BEFORE=$(pss)
HWM_IMPORT=$(hwm)
tap 'text="Export"'
for _ in $(seq 1 120); do adb logcat -d -s Snipmood | grep -q "EXPORT_DONE\|EXPORT_FAILED" && break; sleep 0.5; done
echo "$NAME pss_before_export_kb=$BEFORE rss_high_water_after_import_kb=$HWM_IMPORT rss_high_water_after_export_kb=$(hwm)"
adb logcat -d -s Snipmood | grep -E "IMPORT_OPENED|IMPORT_FAILED|EXPORT_DONE|EXPORT_FAILED" | sed 's/.*Snipmood: //'
adb shell rm -f "/sdcard/Pictures/snipmood-measure-$NAME"
