# Performance

This document sets proposed performance targets and explains how to measure them. Every number here is **proposed**. None has been measured. A number becomes **validated** only when a task in [plan.md](../plan.md) records a measurement on the reference device.

## Reference device

A mid-range phone with 4 to 6 GB of RAM, chosen in SNIP-M0-002 and recorded here. Targets apply to this device, with the low-end device (row P2 in the [device matrix](testing-strategy.md#device-matrix)) allowed 2 times the time targets.

Reference device: not chosen yet.

## Targets

| Metric | Proposed target | Scope | How measured |
|---|---|---|---|
| Cold start to first frame of Home | Under 1.0 s, median of 10 runs | MVP | Macrobenchmark `StartupTimingMetric` |
| Share received to editable preview, 1080 by 2400 PNG | Under 800 ms | MVP | Trace sections `import.copy`, `import.decode`, `editor.firstFrame` |
| Same, 1080 by 12000 scrolling capture | Under 2.0 s | MVP | Same |
| Mask drag | 95% of frames under 16.7 ms on a 60 Hz display | MVP | Macrobenchmark `FrameTimingMetric` during a scripted drag |
| Preview re-render after a crop or rotation | Under 100 ms | MVP | Trace section `render.preview` |
| Export, 1080 by 2400 source | Under 1.5 s from tap to file written | MVP | Trace section `render.export` plus `encode.png` |
| Peak memory during export, 1080 by 2400 source | Under 200 MB PSS | MVP | `dumpsys meminfo` sampled during export, Perfetto memory counters |
| Peak memory during export, source at `MAX_SOURCE_PIXELS` | Under 400 MB PSS | MVP | Same |
| APK size without detection | Under 12 MB download size for one ABI split | MVP | `bundletool get-size total` |
| APK size with bundled OCR | Under 40 MB download size | M5 | Same, enforced by `:app:checkReleaseDownloadSize` |
| OCR plus matchers, 1080 by 2400 screenshot | Under 1.5 s | M5 | Trace section `detect.total` on device |
| Battery | No background work. No wake locks. | MVP | Static check: no `WorkManager`, `AlarmManager`, or wake lock use |

Battery impact of foreground work is not measured as a separate number. The app does no background work, so foreground CPU time (covered by the export and detection targets) is the cost.

## Memory budget

`MAX_SOURCE_PIXELS` is proposed at 25,000,000 and `MAX_SOURCE_BYTES` at 50 MB. At 4 bytes per pixel, a source at the limit is 100 MB. During export the app holds the source bitmap, in which covers are filled in place, and the output bitmap at the same resolution (100 MB). That totals about 200 MB plus the app baseline.

If the reference device cannot meet the 400 MB target, apply these changes in order and re-measure after each:

1. Lower `MAX_SOURCE_PIXELS`.
2. Crop before redaction when the crop discards most of the image. This changes the order in [ADR-0003](adr/0003-image-processing-pipeline.md) and needs that ADR updated.

### Emulator measurements (not validated)

Measured 2026-11-21 with `tools/device/measure_export.sh` on the `snip36` emulator (x86_64, API 36, 2.5 GB RAM, `heapgrowthlimit` 192 MB), using the debug build. They predate the plain export of SNIP-M12-003, which holds the same number of full-size bitmaps but writes a much larger file. These numbers show no gross problem. They do not validate the targets, which apply to the reference device.

| Image | PSS before export | RSS high-water after import | RSS high-water after export | Export time (`EXPORT_DONE`) |
|---|---|---|---|---|
| 1080 by 2400 PNG | 101 MB | 216 MB | 250 MB | 179 ms |
| 5000 by 5000 PNG (`MAX_SOURCE_PIXELS`) | 120 MB | 235 MB | 419 to 423 MB | 183 to 216 ms |

RSS counts about 115 MB of shared framework pages that PSS mostly does not. That puts estimated peak PSS at about 135 MB and about 308 MB, under the 200 MB and 400 MB targets. A `dumpsys meminfo` sample during the 25 MP export read 309 MB PSS, consistent with that estimate. The jump from the typical image to the limit, about 173 MB, matches the source bitmap plus its working copy. The working copy is gone since SNIP-M12-003, and the output now takes its place.

After SNIP-M12-003, measured 2026-11-25 the same way: a 1080 by 2400 export took 291 ms with an RSS high-water of 282 MB, and a 5000 by 5000 export took 3.9 s with 480 MB. With the same 115 MB of shared pages that is an estimated peak PSS of about 167 MB and 365 MB, under the targets but closer to them. The file is larger, because it keeps the full resolution. Not measured on a reference device.

## Rules that keep the app fast

- Decode the source once per session, and decode the preview at screen size.
- Never put a bitmap in a `Bundle`, `Intent`, or `ViewModel` saved state.
- A drag gesture updates a transient rect drawn over the preview. It does not re-render the preview until the finger lifts.
- One preview render in flight. A new request cancels the previous one.
- No unbounded caches. The app caches exactly two bitmaps per session (source and preview).
- Image work never runs on the main thread. StrictMode in debug builds flags disk reads on the main thread.

## How to measure

1. Add `androidx.tracing` sections with the names in the targets table. Names are stable so traces stay comparable.
2. Run the Macrobenchmark module (`:benchmark`, added in SNIP-M6-002) on the reference device with `--rerun-tasks` and a release-like build type (`benchmark`, minified, not debuggable).
3. Record results in the task's evidence with device model, Android build, app commit, and median and p90 values.
4. Treat a median that regresses by more than 10% from the last recorded value as a regression.

## APK size

Track the size with `bundletool get-size total` on every release build in CI and record it as a CI artifact. A bundled OCR model is the largest expected addition. Its size counts toward the M5 target before the model is chosen.

`./gradlew :app:checkReleaseDownloadSize` builds the release bundle, runs `bundletool build-apks` and `get-size total --dimensions=ABI`, writes `app/build/reports/download-size-release.csv`, and fails when any ABI is over 40 MB. CI runs it. The app ships to Google Play as an App Bundle, so each phone gets only its own ABI. The universal APK from `assembleRelease` holds all four and is about 167 MB. It is for testing only, never for release.

Measured 2026-11-26 with bundletool 1.18.3, release bundle, maximum download size per ABI:

| ABI | Download |
|---|---|
| arm64-v8a | 27.7 MB |
| armeabi-v7a | 26.4 MB |
| x86 | 30.1 MB |
| x86_64 | 30.4 MB |

ONNX Runtime is the largest part: 36 MB uncompressed for arm64. The three models add 13 MB. A reduced ONNX Runtime build with only the operators the models use could cut the runtime, and is not attempted yet.
