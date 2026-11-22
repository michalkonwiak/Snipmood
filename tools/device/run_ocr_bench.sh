#!/usr/bin/env bash
# Run the OCR benchmark on one device and score it.
# Usage: [BENCH=FaceBenchmark EVAL_ARGS="--alias AVATAR=FACE"] ANDROID_SERIAL=<device> tools/device/run_ocr_bench.sh DATASET_DIR OUT_DIR [LIMIT]
# DATASET_DIR comes from `uv run snipmood-synth`. Needs adb, uv, and the models from fetch_ocr_models.sh.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
DATASET=$1
OUT=$2
LIMIT=${3:-200}
PKG=io.github.michalkonwiak.snipmood.ocrbench.test
: "${ANDROID_SERIAL:?set ANDROID_SERIAL so the benchmark never lands on the wrong device}"
"$ROOT/tools/device/fetch_ocr_models.sh" >/dev/null
(cd "$ROOT" && ./gradlew -q :ocrbench:assembleDebugAndroidTest)
adb install -r -t "$ROOT/ocrbench/build/outputs/apk/androidTest/debug/ocrbench-debug-androidTest.apk" >/dev/null
STAGE=$(mktemp -d)
trap 'rm -rf "$STAGE"' EXIT
mkdir -p "$STAGE/images"
python3 - "$DATASET" "$LIMIT" "$STAGE" <<'PY'
import json, shutil, sys
dataset, limit, stage = sys.argv[1], int(sys.argv[2]), sys.argv[3]
data = json.load(open(f"{dataset}/labels.json"))
data["samples"] = data["samples"][:limit]
json.dump(data, open(f"{stage}/labels.json", "w"))
for sample in data["samples"]:
    shutil.copy(f"{dataset}/images/{sample['name']}", f"{stage}/images/{sample['name']}")
PY
adb shell "run-as $PKG rm -rf files/dataset files/results"
tar -C "$STAGE" -cf - . | adb exec-in run-as $PKG sh -c 'mkdir -p files/dataset && tar -x -C files/dataset'
adb shell am instrument -w -e class "io.github.michalkonwiak.snipmood.ocrbench.${BENCH:-OcrBenchmark}" "$PKG/androidx.test.runner.AndroidJUnitRunner"
mkdir -p "$OUT"
cp "$STAGE/labels.json" "$OUT/labels.json"
adb exec-out run-as $PKG tar -c -C files/results . | tar -x -C "$OUT"
for findings in "$OUT"/*.json; do
	name=$(basename "$findings" .json)
	[ "$name" = labels ] && continue
	(cd "$ROOT/tools" && uv run -q snipmood-eval "$OUT/labels.json" "$findings" --out "$OUT/report-$name" ${EVAL_ARGS:-})
done
