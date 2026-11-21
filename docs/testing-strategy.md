# Testing strategy

This document defines what Snipmood tests, at which layer, and with which tools. Test ids (for example T-SEC-LEAK) are referenced from [domain.md](../domain.md#critical-invariants), [privacy-security.md](privacy-security.md), and [plan.md](../plan.md). No test listed here exists yet. Each is **planned** until the task that creates it is `DONE` with evidence.

## Principles

- Test what a user or caller can observe: the pixels in the exported file, the files on disk, the manifest, the state the UI reads. Avoid tests that assert which internal function was called.
- Every critical invariant has at least one test that would fail if the invariant broke.
- Fixtures are synthetic. No real conversations, faces, or personal data in the repository (see [open-source.md](open-source.md#test-fixture-policy)).

## Tools

| Purpose | Tool | Notes |
|---|---|---|
| Kotlin unit tests | JUnit 5 on `core` | Plain JVM, fast. |
| Property-based tests | Kotest property testing (`kotest-property`) | Runs inside JUnit 5. |
| Android graphics on JVM | Robolectric with `@GraphicsMode(NATIVE)`, SDK 36 set in `src/test/resources/robolectric.properties` | Real `Bitmap`, `Canvas`, `ImageDecoder`, and `Bitmap.compress` on the JVM, with exact pixel round trips (confirmed in SNIP-M0-006). JUnit 4, because Robolectric runs on the JUnit 4 runner. |
| Instrumented tests | AndroidX Test, JUnit 4 runner, Gradle Managed Devices | Device `api36` exists (`./gradlew :app:api36DebugAndroidTest`). API 28, 31, and 34 devices are added when tests need them. |
| UI tests | Compose UI test (`createAndroidComposeRule`) | |
| Screenshot (visual regression) | Roborazzi on Robolectric | Goldens in each module's `src/test/snapshots/`. Record with `./gradlew recordRoborazziDebug`, compare with `./gradlew verifyRoborazziDebug`. A plain `test` run captures without comparing. |
| Python tools | pytest, Hypothesis, mypy, ruff | For `tools/` only. |
| Benchmarks | Jetpack Macrobenchmark, Microbenchmark | See [performance.md](performance.md#how-to-measure). |

## Test catalog

### Unit tests (`core`)

| Id | What it checks |
|---|---|
| T-GEO-RECT | `PixelRect.within` clamps to bounds and rejects empty rects. |
| T-GEO-VIEW | `ViewTransform` round trip. Viewport to source to viewport stays within 1 pixel at every zoom level. |
| T-GEO-OUTWARD | Converting a source rect to any scale at or below 1 covers every target pixel whose center lies in the source rect. |
| T-GEO-ROTATE | Rotation and crop map region rects correctly for all four `QuarterTurn` values. |
| T-STATE-REDUCER | Each `EditCommand` produces the expected document. Invalid commands return errors and leave the document unchanged. |
| T-STATE-HISTORY | Undo and redo across 100 steps. History cap drops the oldest entry. Revision never decreases. |
| T-STATE-SESSION | Every transition in the session table in [domain.md](../domain.md#session-lifecycle). Illegal transitions are rejected. |
| T-TPL-LAYOUT | Each preset produces the documented output size. `CHAT_CARD` height cap. Padding and radius limits. |
| T-DOC-SERIAL | `EditDocument` JSON round trip. Unknown `schemaVersion` fails with a typed error. |

### Property-based tests (`core`)

| Id | Property |
|---|---|
| T-GEO-PROP-BOUNDS | For random image sizes and random gestures, every created region lies within the image. |
| T-GEO-PROP-COVER | For random regions, crops, rotations, presets, and scales, every output pixel whose pre-image is inside a region is inside the planned redaction rect. |
| T-TPL-PROP-SIZE | For random documents, the planned output size equals the preset's rule. |
| T-STATE-PROP-UNDO | For random command sequences, applying N commands then N undos returns a document equal to the start, apart from `revision`. |

### Render and security regression tests

These run in `render` and `app`, with Robolectric native graphics or as instrumented tests.

| Id | What it checks |
|---|---|
| T-SEC-LEAK | Render a fixture whose pixels encode their own coordinates (each pixel unique). Export with random redactions. Decode the PNG. Every pixel inside each mapped redaction equals the fill color. No output pixel anywhere equals a source pixel value that existed only inside a redaction. |
| T-SEC-METADATA | Parse the exported PNG chunk list. Only allowed chunks are present (NFR-SEC-2). Run with JPEG sources that carry EXIF GPS data. |
| T-RENDER-DETERMINISM | Render the same inputs twice in one process and across two runs. Byte-identical PNG on the same device. |
| T-RENDER-PREVIEW-MATCH | Preview render downscaled from the export equals the preview render within a tolerance, and redaction areas match exactly after outward rounding. |
| T-SEC-LIMITS | Images just under and just over `MAX_SOURCE_PIXELS` and `MAX_SOURCE_BYTES`. A PNG whose header claims 50000 by 50000 is rejected before allocation. |
| T-SEC-MALFORMED | A corpus of truncated, corrupted, and type-mismatched files (PNG named `.jpg`, a text file with `image/png`). Each ends in a `FailureReason`, never a crash. |
| T-SEC-RETENTION | Session store and startup sweep against fixtures of partial state. The final directory listing matches the expected set. Running the sweep twice gives the same result. |
| T-SEC-SHARE | The share intent's `EXTRA_STREAM` and `ClipData` URI resolve to the export artifact file, whose hash equals `ExportArtifact.sha256`. A compile-time check is also present, since no API accepts a source. |
| T-SEC-PROVIDER | The `FileProvider` paths XML exposes only `cache/exports/`. A URI for a session file cannot be built. |
| T-SEC-LOGS | Lint rule bans `android.util.Log` outside `SafeLog`. An instrumented test runs the full flow with a caption and reads `logcat` for the caption text and fixture marker strings. |
| T-SEC-MANIFEST | Parse the merged release manifest. No `uses-permission` outside the allowlist. `debuggable` false. Exported components equal `tools/manifest_exported_components.txt`. Implemented as `./gradlew :app:verifyReleaseManifest`, which also runs the static part of T-SEC-BACKUP. |
| T-SEC-BACKUP | Manifest has `allowBackup="false"`, and both backup rules files exclude every domain. Manual `adb shell bmgr backupnow` check in SNIP-M6-001. |

Randomized render tests take their seed from the Gradle property `snipmood.seed`. Pull requests use the fixed default. The nightly CI run passes `-Psnipmood.seed=random`, and each test includes the seed in every failure message, so `./gradlew :render:testDebugUnitTest -Psnipmood.seed=<seed>` reproduces a failure. T-SEC-LEAK has three forms: an exact pixel check on the content path (crop, rotation, overlapping covers), a differential check over full templates (sources that differ only under covers must give byte-identical PNGs), and a preview check.

### Integration tests (instrumented)

| Id | What it checks |
|---|---|
| T-INT-IMPORT | `ACTION_SEND` with a test content provider. Photo Picker result handling through the AndroidX contract test API. Extras other than `EXTRA_STREAM` are ignored. |
| T-INT-DECODE | All formats and all 8 EXIF orientations decode into the expected source space. |
| T-INT-EXPORT | Save through `MediaStore` (API 29 and later) and `ACTION_CREATE_DOCUMENT`. Output readable, hash matches. |
| T-INT-RECOVERY | Kill the process during editing and during export. Restart. State matches the recovery rules. |

### End-to-end tests

| Id | Flow |
|---|---|
| T-E2E-MAIN | Share a fixture in, draw one redaction, pick Square, open export preview, export, share. Intercept the share intent, read the file, run the T-SEC-LEAK and T-SEC-METADATA checks on it. |
| T-E2E-PICKER | Same flow starting from Home and the picker. |
| T-E2E-CANCEL | Import, then close without exporting. Session directory is gone after the next background transition. |

### Visual regression

Roborazzi captures the editor, export preview, and each preset with fixed fixtures. Goldens are recorded per device configuration. Diffs fail CI. Redaction areas are also compared exactly by T-SEC-LEAK, so a tolerant visual diff can never hide a leak.

### Detection (Post-MVP)

| Id | What it checks |
|---|---|
| T-DET-MATCHERS | Deterministic matchers (email, phone, URL, invite link, handle) on a text corpus with expected matches. |
| T-DET-COVERAGE | A detector that throws or times out produces `Failed` coverage. The UI shows the failure message. |
| T-DET-EVAL | Python evaluation run against the golden dataset. Metrics compared to thresholds in [ai-ml-strategy.md](ai-ml-strategy.md). |

## Device matrix

The matrix is a target. It needs real devices or a device lab for the physical rows.

| Row | Device class | Android | Density | RAM | Why |
|---|---|---|---|---|---|
| E1 | Emulator, phone | 9 (API 28) | xhdpi | 2 GB | `minSdk`, no Photo Picker module by default |
| E2 | Emulator, phone | 12 (API 31) | xxhdpi | 4 GB | Backup rule change, splash API |
| E3 | Emulator, phone | 14 (API 34) | xxhdpi | 4 GB | Common in the field |
| E4 | Emulator, phone | 16 (API 36) | xxxhdpi | 8 GB | `targetSdk` |
| P1 | Physical, mid-range (reference device, to be chosen in SNIP-M0-002) | Current | xxhdpi | 4 to 6 GB | Performance targets |
| P2 | Physical, low-end | 11 or later | hdpi or xhdpi | 3 GB | Memory limits |
| P3 | Physical, Samsung One UI | Current | xxhdpi | 6 GB or more | OEM share and backup behavior |

Each row runs portrait and landscape, and the app goes to the background and returns during editing and during export. Image sizes tested on each row: 720 by 1600, 1080 by 2400, 1440 by 3200, a 1080 by 12000 scrolling capture, and the size just under `MAX_SOURCE_PIXELS`.

## CI gates

On every pull request: ktlint or Spotless, Android lint, the `checkNoRawLogging` scan, `core` unit and property tests, Robolectric render and security tests, Roborazzi verify, the merged-manifest check, the Python checks for `tools/`, and the docs checker (`uv run --project tools check-docs`). Instrumented tests on Gradle Managed Devices run on pull requests that touch `app` or `render`, and nightly on `main`.

## Reporting results

A task's evidence section in [plan.md](../plan.md) records the command that was run, the commit, and the pass or fail count. "Tests pass" without a command is not evidence.
