# Snipmood implementation plan

This file is the canonical source of truth for implementation progress. A task's status here is its real status. Rules for working on tasks are in [AGENTS.md](AGENTS.md).

## Project overview

Snipmood is an Android app that turns screenshots into styled Story, square, and chat-card images and lets the user cover sensitive areas with solid redactions before sharing. It runs fully offline, has no backend, and declares no network permission. The engineering goals are that redactions are provably burned into exported pixels, that the source image never leaves the app, and that every privacy claim has an automated test.

Stack: Kotlin and Jetpack Compose, modules `core`, `render`, and `app` ([ADR-0001](docs/adr/0001-technology-stack.md)). Domain model: [domain.md](domain.md). Requirements: [docs/requirements.md](docs/requirements.md).

## Global non-negotiable requirements

Every task must keep these true. A task that cannot must stop and be marked `BLOCKED` with the reason.

1. No `INTERNET` or other network permission in any build ([ADR-0002](docs/adr/0002-offline-first-architecture.md)).
2. No screenshot content, edit document, caption, or detection text leaves the device, appears in logs, or reaches the clipboard (INV-9). The only exception is a flattened `ExportArtifact` that the user shares or saves themselves ([ADR-0010](docs/adr/0010-asking-for-help.md)).
3. Share and save accept only a current `ExportArtifact` (INV-1, INV-5).
4. Redactions are stored in source space and burned in before any scaling (INV-2, INV-3, [ADR-0003](docs/adr/0003-image-processing-pipeline.md)).
5. Source files and exports follow the lifecycle in [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md) (INV-6).
6. `core` has no Android dependency.
7. No new dependency without the checklist in [docs/open-source.md](docs/open-source.md#dependency-rule).
8. No UI copy or documentation claims anonymity, guaranteed privacy, or complete detection ([docs/legal-compliance.md](docs/legal-compliance.md#claims-the-product-must-not-make)).

## Status model

| Status | Meaning |
|---|---|
| `TODO` | Not started. Ready when every dependency is `DONE`. |
| `IN_PROGRESS` | One agent or person is working on it. Name them in the evidence field. |
| `BLOCKED` | Cannot continue. The evidence field says why and what unblocks it. |
| `DONE` | Acceptance criteria met, required tests pass, evidence recorded. |

Priority is `P0` (MVP blocker), `P1` (MVP if time allows), or `P2` (Post-MVP).

## Architectural dependencies

```text
M0 foundation ─▶ M1 import and walking-skeleton export ─▶ M2 masking ─▶ M3 templates ─▶ M4 export hardening ─▶ M6 beta
                                                                                                 │
                                                                                                 └─▶ M5 Smart Hide (Post-MVP, may ship after beta)
```

- The Gradle skeleton (SNIP-M0-002) comes before every code task.
- Test infrastructure (SNIP-M0-006) comes before any render or security test.
- A minimal secure export path exists in M1 (SNIP-M1-005), so that metadata, share, and provider tests run from the first image the app can export. Every later milestone keeps them green.
- M6 does not depend on M5. The MVP release must not need Smart Hide.

## Execution instructions

1. **Select.** Pick the first task in file order whose status is `TODO` and whose dependencies are all `DONE`. Skip tasks marked as owner tasks unless you are the owner.
2. **Check dependencies.** Confirm each dependency is `DONE` and its evidence is present. If evidence is missing, stop and report it.
3. **Read.** Read the documents in the task's references and the existing code in the affected modules.
4. **Set status.** Change the status to `IN_PROGRESS` and name yourself in the evidence field.
5. **Implement the smallest change** that meets the acceptance criteria. Stay inside the scope.
6. **Run checks.** Run the required tests and the CI gates that exist at that point. Record exact commands and results.
7. **Update the plan.** Set `DONE` with evidence, or `BLOCKED` with the reason. Add a decision log entry if you changed the plan. Update the progress summary.
8. **Report and stop.** Report what changed, the evidence, and anything the next task needs to know. Do not start the next task.

## Definition of Done (project-wide)

A task is `DONE` only when all of these hold:

- Every acceptance criterion is met and demonstrated.
- The required tests exist, run in CI or locally with a recorded command, and pass.
- All CI gates that exist at that commit pass.
- No new lint warnings in changed files.
- No dependency was added without the dependency checklist.
- Docs that describe changed behavior are updated in the same change, including [domain.md](domain.md) if a domain type changed.
- The evidence field records commit, commands, and results. "Tests pass" without a command is not evidence.

---

## M0: Engineering foundation

### SNIP-M0-001: Owner decisions for license and application id

- Status: DONE
- Priority: P0
- Owner task: yes (project owner)
- Depends on: none
- Objective: Decide the project license and the Android application id.
- Value: Contributions can be accepted. The package name is fixed before code depends on it.
- Scope: Choose between Apache-2.0 and GPL-3.0 using [docs/open-source.md](docs/open-source.md#license). Confirm or replace the provisional application id `io.github.michalkonwiak.snipmood`. Name the physical reference device for [docs/performance.md](docs/performance.md#reference-device). Confirm or reject [ADR-0001](docs/adr/0001-technology-stack.md).
- Out of scope: Writing code.
- Modules: none
- Guidance: The license choice depends on whether ML Kit stays an option for M5.
- Acceptance criteria: The decisions are recorded in the decision log of this file. `LICENSE` is added with the verbatim official text.
- Tests: none
- Security and privacy: none
- Done when: project DoD, plus the decision log entry exists.
- References: [docs/open-source.md](docs/open-source.md), [ADR-0001](docs/adr/0001-technology-stack.md)
- Evidence: Decided by the owner on 2026-11-26: Apache-2.0, recorded in the decision log, and `LICENSE` holds the official text from apache.org (SHA-256 `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30`). The application id `io.github.michalkonwiak.snipmood` stays. ML Kit was never adopted, so Apache-2.0 keeps no option closed that GPL-3.0 would need. ADR-0001 stands as built. The reference device is not named yet and stays open in SNIP-M6-002. `check-docs` 0 problems.

### SNIP-M0-002: Gradle project skeleton

- Status: DONE
- Priority: P0
- Depends on: none (uses a placeholder application id `dev.snipmood.placeholder` until SNIP-M0-001 is done)
- Objective: Create a buildable Android project with the three modules and an empty Compose screen.
- Value: Every later task has a place to put code and a build to run.
- Scope: `git init` if the directory is not a repository. Gradle wrapper, `settings.gradle.kts`, version catalog `gradle/libs.versions.toml`, modules `core` (Kotlin JVM), `render` (Android library), and `app` (Android application with one Compose activity showing the text "Snipmood"). `minSdk` 28, `targetSdk` 36, `compileSdk` 37.1 (see [ADR-0001](docs/adr/0001-technology-stack.md)). Kotlin and AGP versions current and stable at the time of the task. `.gitignore`. Choose the reference device and record it in [docs/performance.md](docs/performance.md#reference-device).
- Out of scope: Features, CI, tests beyond one smoke test per module.
- Modules: root, `core`, `render`, `app`
- Guidance: Use the Kotlin Gradle DSL. Keep the build logic in the module build files. A convention plugin is not needed for three modules.
- Acceptance criteria: `./gradlew assembleDebug` succeeds. The app installs and shows "Snipmood" on an API 28 and an API 36 emulator. `./gradlew :core:test` runs one passing test.
- Tests: one smoke unit test in `core`.
- Security and privacy: The generated manifest has no `uses-permission` entries. Remove any the template adds.
- Done when: project DoD.
- References: [ADR-0001](docs/adr/0001-technology-stack.md), [docs/architecture.md](docs/architecture.md#repository-layout-target-after-m0)
- Evidence: `./gradlew assembleDebug :core:test` with JDK 21.0.13 and AGP 9.5.2: BUILD SUCCESSFUL, `ImageSizeTest` 2 of 2 passed. Debug APK installed and launched on emulators `snip28` (API 28, `default` image) and `snip36` (API 36, `google_apis` image). `am start -W` reported the resumed `MainActivity` and the screenshots show "Snipmood". Deviations: the merged manifest holds one permission, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` from `androidx.core` (see [ADR-0002](docs/adr/0002-offline-first-architecture.md)). `compileSdk` is 37.1, not 36. The application id is `io.github.michalkonwiak.snipmood` (provisional, see the decision log). The reference device is not chosen, because it must be a physical phone the owner has. That choice moves to SNIP-M0-001.

### SNIP-M0-003: Enforce module boundaries

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-002
- Objective: Make the build fail when `core` gains an Android dependency or when `app` imports `render` internals.
- Value: The domain stays testable on the JVM. The single-renderer rule cannot erode.
- Scope: `core` is a plain Kotlin JVM module, so Android APIs cannot compile there. Add a Gradle check that fails if `core` declares any `androidx` or Android dependency. Mark `render` classes `internal` except `decode`, `execute`, and the encoder.
- Out of scope: Architecture test frameworks.
- Modules: `core`, `render`, build scripts
- Guidance: Prefer the compiler over a test. A JVM module already cannot see `android.*`.
- Acceptance criteria: Adding `implementation("androidx.core:core-ktx:...")` to `core` fails the build with a clear message. Importing an `internal` `render` class from `app` fails compilation.
- Tests: Record both failure cases in the evidence, then revert them.
- Security and privacy: none
- Done when: project DoD.
- References: [docs/architecture.md](docs/architecture.md#rules)
- Evidence: Negative checks, each reverted after the run: adding `androidx.core:core-ktx` to `core` fails configuration with "core must not depend on Android". An `app` import of an `internal` `render` object fails with "Cannot access ... it is internal". A `render` declaration without a visibility modifier fails with "Visibility must be specified in explicit API mode". Clean tree: `./gradlew assembleDebug :core:test` BUILD SUCCESSFUL.

### SNIP-M0-004: SafeLog and the log lint rule

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-002
- Objective: Provide the only logging API and ban direct `android.util.Log`.
- Value: User content cannot reach `logcat` by accident (INV-9).
- Scope: `SafeLog` in `app` with an `enum class LogEvent` and numeric fields only. An Android lint check (custom lint module or a `lint.xml` plus a simple detector) that flags `android.util.Log` and `println` outside `SafeLog`. R8 rule that strips `SafeLog.debug` in release.
- Out of scope: Crash reporting.
- Modules: `app`, a `lint-rules` module if a custom detector is needed
- Guidance: If a custom lint detector costs more than a small module, use a Gradle task that greps sources for `android.util.Log` and fails. Record the choice.
- Acceptance criteria: A test file that calls `Log.d` fails `./gradlew lint` or the grep task. `SafeLog` has no `String` message parameter.
- Tests: Lint or grep task test with a positive and a negative sample.
- Security and privacy: Implements threat 8 in [docs/privacy-security.md](docs/privacy-security.md#threat-model).
- Done when: project DoD.
- References: [docs/architecture.md](docs/architecture.md#logging)
- Evidence: Chose a Gradle source scan (`checkNoRawLogging`, wired into `check`) over a custom lint module, because a regex over sources covers `android.util.Log`, `println`, `System.out`, and `printStackTrace` with 20 lines of build code. A probe file with `Log.d` and `println` failed the task with three file:line hits, and the clean tree passed. R8 check: a probe `SafeLog.debug(..., 424242L)` call compiled into the release dex as `const-wide #00067932` plus `Log.d` without the rule, and neither is in the dex with the rule. `SafeLog` takes only a `LogEvent` and `Long` values.

### SNIP-M0-005: Manifest security baseline and permission check

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-002
- Objective: Lock down the manifest and fail the build on any unexpected permission.
- Value: The "no internet access" claim becomes a build-time fact (INV-10).
- Scope: `allowBackup="false"`. `dataExtractionRules` XML excluding all domains for `cloud-backup` and `device-transfer`. `fullBackupContent` XML excluding all. `tools/manifest_permissions_allowlist.txt` with only the `androidx.core` signature permission. A Gradle task that reads the merged release manifest and fails if any `uses-permission` is not in the allowlist, if `debuggable` is true, or if exported components differ from an expected list.
- Out of scope: `FileProvider` (SNIP-M1-005).
- Modules: `app`, build scripts, `tools/`
- Guidance: Hook the task into `check`. Parse the merged manifest from the `process<Variant>Manifest` output.
- Acceptance criteria: `./gradlew :app:verifyReleaseManifest` passes on the clean project. Adding `<uses-permission android:name="android.permission.INTERNET"/>` makes it fail.
- Tests: T-SEC-MANIFEST, T-SEC-BACKUP (static part).
- Security and privacy: Implements threats 7, 14, 15, and 16.
- Done when: project DoD.
- References: [ADR-0002](docs/adr/0002-offline-first-architecture.md), [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md)
- Evidence: `CheckManifestTask` in `buildSrc`, registered as `verify<Variant>Manifest` (AGP already owns `checkDebugManifest`) and wired into `check`. Clean tree: `./gradlew verifyDebugManifest verifyReleaseManifest` BUILD SUCCESSFUL. Each negative case failed with its own message and was reverted: `INTERNET` permission ("permission not in allowlist"), `isDebuggable = true` on release ("release manifest is debuggable"), an extra exported activity ("exported component not in allowlist"), `device-transfer` without the `file` domain ("does not exclude domain file"), `allowBackup="true"`. T-SEC-MANIFEST and the static part of T-SEC-BACKUP are covered by this task.

### SNIP-M0-006: Test infrastructure spike

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-002
- Objective: Prove which test tools work for each layer before tests depend on them.
- Value: Resolves assumption A-4. Render and security tests have a known home.
- Scope: JUnit 5 and Kotest property in `core`. Robolectric with `@GraphicsMode(NATIVE)` in `render`: decode a PNG with `ImageDecoder`, fill a rect on a `Canvas`, `Bitmap.compress` to PNG, decode the result, and compare pixels. Roborazzi capture of one Compose screen. One instrumented test on a Gradle Managed Device.
- Out of scope: Real feature tests.
- Modules: `core`, `render`, `app`
- Guidance: If Robolectric native graphics cannot run `ImageDecoder`, record which APIs fail and move those tests to instrumented tests. Update [docs/testing-strategy.md](docs/testing-strategy.md#tools) either way.
- Acceptance criteria: Each tool has one passing sample test, or a recorded reason it does not work. Testing strategy updated to match.
- Tests: the samples above.
- Security and privacy: none
- Done when: project DoD, plus assumption A-4 updated in [docs/assumptions-and-risks.md](docs/assumptions-and-risks.md).
- References: [docs/testing-strategy.md](docs/testing-strategy.md)
- Evidence: All four tools work. Kotest property: `ImageSizePropertyTest`, 10,000 cases under JUnit 5. Robolectric native graphics: `NativeGraphicsSpikeTest` decodes a PNG with `ImageDecoder` (header listener and software allocator), fills a rect on `Canvas`, encodes with `Bitmap.compress`, decodes again, and matches all 3,072 pixels exactly. Widening the expected rect by one column made it fail. Roborazzi: golden `app/src/test/snapshots/SnipmoodApp.png` recorded, `verifyRoborazziDebug` passes, and a larger text style made it fail. Managed device `api36`: `MainActivityTest` 1 of 1 passed. `./gradlew check verifyRoborazziDebug :app:api36DebugAndroidTest` BUILD SUCCESSFUL. `verifyDebugManifest` caught `ui-test-manifest` exporting `ComponentActivity`, and `app/src/debug/AndroidManifest.xml` now sets it to not exported. A-4 is verified.

### SNIP-M0-007: Open-source repository files

- Status: DONE
- Priority: P1
- Depends on: SNIP-M0-001
- Objective: Add the contribution, conduct, security, and notice files and the GitHub templates.
- Value: Contributors and security researchers know how to take part.
- Scope: `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, `THIRD_PARTY_NOTICES.md`, issue templates, PR template with the dependency and privacy checklists, Gradle license report plugin with an allowlist.
- Out of scope: Release process.
- Modules: root, `.github/`
- Guidance: Copy the Contributor Covenant and the license verbatim from official sources.
- Acceptance criteria: Files exist with project-specific content. The bug template warns against attaching unredacted screenshots. The license report task fails on a disallowed license.
- Tests: Run the license report task. Record output.
- Security and privacy: Implements threat 18.
- Done when: project DoD.
- References: [docs/open-source.md](docs/open-source.md)
- Evidence: `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md` (Contributor Covenant 2.1 from contributor-covenant.org, with the contact set to a private GitHub advisory instead of an email address), `SECURITY.md` (private advisories, 7-day acknowledgement, scope), a bug report and an idea form that require ticking that no real screenshot or personal data is attached, and a PR template with the privacy and dependency checklists. Instead of a Gradle license plugin, which would itself be a new dependency, `tools` gained `license-report`: it reads the release runtime classpath and each POM, following parents, and generates `THIRD_PARTY_NOTICES.md` and `licenses/third-party.tsv`. Allowed: Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause, OFL-1.1. `--check` fails on another license, a missing license text, or a stale file, and CI runs it. Result: 107 libraries (106 Apache-2.0, 1 MIT), 3 models, 2 fonts, 0 problems. MIT parts ship their own notices: ONNX Runtime's `LICENSE` and `ThirdPartyNotices.txt` from its 1.32.0 PyPI wheel, because its GitHub repository no longer answers at the old address, and YuNet's license from its pinned Hugging Face revision. Tools: pytest 43 passed, mypy and ruff clean. `check-docs` 0 problems.

### SNIP-M0-008: Python tools project and docs checker

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-002
- Objective: Set up `tools/` as a typed Python project and move the docs checker into it.
- Value: Fixture generation, evaluation, and doc checks share one toolchain.
- Scope: `tools/pyproject.toml` managed by `uv`, Python 3.12 or later, ruff, mypy in strict mode, pytest, Hypothesis. Move `tools/check_docs.py` into the project as a script entry point with tests. Add a coordinate fixture generator, which writes a PNG where each pixel's color encodes its coordinates (needed by T-SEC-LEAK).
- Out of scope: Detection datasets (M5).
- Modules: `tools/`, `fixtures/`
- Guidance: Keep the docs checker on the standard library.
- Acceptance criteria: `uv run pytest`, `uv run mypy .`, and `uv run ruff check .` pass in `tools/`. `uv run check-docs` passes on the repo. The coordinate fixture has no two equal pixels for sizes up to 4096 by 4096.
- Tests: pytest for the checker and the fixture generator, with a Hypothesis property for pixel uniqueness.
- Security and privacy: Fixtures are synthetic only.
- Done when: project DoD.
- References: [docs/open-source.md](docs/open-source.md#test-fixture-policy)
- Evidence: `tools/` is a `uv` project (`pyproject.toml`, `uv.lock`) with the `check-docs` and `coordinate-fixture` entry points in `snipmood_tools`. The checker now takes a root and finds it from the current directory. In `tools/`: `uv run pytest` 14 passed, `uv run mypy` (strict) no issues, `uv run ruff check .` and `ruff format --check .` clean. From the repo root, `uv run --project tools check-docs` reports 0 problems. Checker tests copy the repo and plant a broken link, a bad anchor, unknown task and test ids, a stale progress row, a DONE task without evidence, and an em dash, and each one is reported. Hypothesis properties show the fixture's colors round-trip to their coordinates and are unique up to 4096 by 4096, and decoded PNGs up to 64 by 64 contain only unique pixels.

### SNIP-M0-009: CI baseline

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-003, SNIP-M0-004, SNIP-M0-005, SNIP-M0-006, SNIP-M0-008
- Objective: Run every existing gate on each pull request.
- Value: Regressions are caught before merge.
- Scope: GitHub Actions workflow: build, `core` tests, Robolectric tests, lint and the log check, manifest check, Python checks, docs checker. Gradle dependency verification metadata. Gradle Managed Device job for instrumented tests on changes to `app` or `render`, and nightly.
- Out of scope: Release signing.
- Modules: `.github/workflows/`, `gradle/`
- Guidance: Pin action versions by commit SHA.
- Acceptance criteria: A pull request that adds the `INTERNET` permission fails CI. A pull request that adds `Log.d` fails CI. A clean pull request passes.
- Tests: Record the run URLs for the failing and passing pull requests.
- Security and privacy: Supply-chain control for threat 20.
- Done when: project DoD.
- References: [docs/testing-strategy.md](docs/testing-strategy.md#ci-gates)
- Evidence: `.github/workflows/ci.yml` runs Gradle `check assembleRelease verifyRoborazziDebug`, the Python tests, types, lint, and the docs checker, and managed-device tests when Android code changes, nightly, or on demand. Actions are pinned by commit SHA. `gradle/verification-metadata.xml` holds SHA-256 checksums. Locally, a tampered `junit` checksum failed with "Dependency verification failed". PR #7 passed all four jobs: https://github.com/michalkonwiak/Snipmood/actions/runs/44903974621. Probe PR #8 (adds `INTERNET`) failed Gradle checks with "permission not in allowlist: android.permission.INTERNET": https://github.com/michalkonwiak/Snipmood/actions/runs/44903980041. Probe PR #9 (adds `Log.d`) failed with "Logging outside SafeLog": https://github.com/michalkonwiak/Snipmood/actions/runs/44903986501. Both probes were closed without merge. When a change adds a dependency, regenerate the checksums with `./gradlew --write-verification-metadata sha256 --refresh-dependencies --no-configuration-cache check assembleRelease verifyRoborazziDebug :app:api36DebugAndroidTest`.

---

## M1: Import and walking-skeleton export

### SNIP-M1-001: Session domain types and state machine

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-006
- Objective: Implement the identifiers, geometry primitives, `FailureReason`, and `SessionState` transitions in `core`.
- Value: Every later task builds on typed states instead of flags.
- Scope: `SessionId`, `ImageSize`, `PixelRect` with `within`, `OpaqueColor`, `SourceFormat`, `FailureReason`, `SessionState`, and a transition function that rejects illegal transitions. `EditHistory` and `EditDocument` are stubs with an empty document only.
- Out of scope: Commands and history (SNIP-M2-001).
- Modules: `core`
- Guidance: Follow [domain.md](domain.md) names exactly. Use sealed interfaces and exhaustive `when`.
- Acceptance criteria: Every transition in the session table is implemented. Illegal transitions return an error value.
- Tests: T-GEO-RECT, T-STATE-SESSION.
- Security and privacy: none directly.
- Done when: project DoD.
- References: [domain.md](domain.md#session-lifecycle)
- Evidence: `core` has `SessionId`, `ImageSize`, `PixelRect.within`, `OpaqueColor`, `SourceFormat`, `SourceLimits`, `SourceImage`, `FailureReason`, `ExportArtifact`, the `EditDocument` and `EditHistory` stubs, and `SessionState.on(SessionEvent)`. `./gradlew check` BUILD SUCCESSFUL, with 14 `core` tests passing. T-STATE-SESSION checks all 63 state and event pairs against the documented table, plus the session-id, stale-revision, and non-increasing-revision rejections. Changing `ExportCancelled` to go to `Closed` failed it. T-GEO-RECT covers clamping, normalization, and empty rects, plus a 10,000-case property that every created rect is non-empty and inside the image. Domain change: `Failed` keeps the `Editing` state to resume, because the old `Failed(reason, source)` dropped the edit history. `SourceImage` and `ExportArtifact` carry no file references, so `core` stays free of Android types.

### SNIP-M1-002: Import entry points and source copy

- Status: DONE
- Priority: P0
- Depends on: SNIP-M1-001
- Objective: Receive an image from the Photo Picker or `ACTION_SEND` and copy it into a new session directory.
- Value: Users can bring a screenshot into the app (FR-IMP-1, FR-IMP-2, FR-IMP-3).
- Scope: Home screen with "Pick a screenshot". `PickVisualMedia` with `ImageOnly`. An `ACTION_SEND` filter for `image/*` on `MainActivity`, which keeps a single exported activity. Session store: create `noBackupFilesDir/sessions/<id>/`, copy the stream with a byte counter that stops at `MAX_SOURCE_BYTES`, delete on failure. Map failures to `FailureReason`.
- Out of scope: Decoding (SNIP-M1-003), sweep (SNIP-M1-004), `ACTION_SEND_MULTIPLE`.
- Modules: `app`
- Guidance: Read only `EXTRA_STREAM`. Do not call `takePersistableUriPermission`. Verify the URI grant lifetime claim in [docs/research-and-sources.md](docs/research-and-sources.md) and record the result.
- Acceptance criteria: Sharing a PNG from the Files app or a test app creates exactly one session directory with a byte-identical copy. A 60 MB file fails with `TooLarge` and leaves no directory. No permission dialog appears.
- Tests: T-INT-IMPORT.
- Security and privacy: Threats 13 and 19. The copy goes to `noBackupFilesDir` only.
- Done when: project DoD.
- References: [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md), [docs/requirements.md](docs/requirements.md#import)
- Evidence: `SessionStore` (create, copy with a 50 MB limit through `source.partial`, delete, path-traversal guard), `importSource` (content URIs only, provider failures mapped to `FailureReason`), a `MainViewModel`, and a home screen with the Photo Picker. `MainActivity` has the `ACTION_SEND` `image/*` filter and reads only `EXTRA_STREAM`. JVM tests: `SessionStoreTest` 5 of 5 (byte-identical copy, 60 MB rejected with no directory left, exactly 50 MB accepted, a read failure removes the partial copy, `../` session id rejected) and `ImportSourceTest` 3 of 3 (content copy, `file://` refused, unknown provider is `ReadDenied`). The last test found a crash path: Robolectric threw `UnsupportedOperationException`, so provider `RuntimeException`s now map to `ReadDenied`. Managed device API 36: `ImportFlowTest` 2 of 2 (a share intent with an extra `EXTRA_TEXT`, and a stubbed picker result, each copy byte-identical into one session). On the `snip36` emulator, the real Photo Picker opened with "Snipmood will only have access to the photos you select". The selected 300 by 200 fixture was copied with a matching SHA-256 (`5f2aeace…`), and `dumpsys package` lists no media or storage permission. Gap: a real cross-app `ACTION_SEND` is not verified, because the shell cannot grant MediaStore URIs. It moves to the E2E suite (SNIP-M4-005). New dependency checksums regenerated. `./gradlew check assembleRelease verifyRoborazziDebug` passes with refreshed dependencies.

### SNIP-M1-003: Decode with limits

- Status: DONE
- Priority: P0
- Depends on: SNIP-M1-002
- Objective: Turn the session copy into a source bitmap and a preview bitmap, safely.
- Value: The editor gets correct, oriented pixels. Hostile or huge files fail cleanly (FR-IMP-4, FR-IMP-5).
- Scope: `render.decode` using `ImageDecoder`: header check for format, animation, and size before allocation, software allocator, `ARGB_8888`, orientation applied. Preview decode bounded by screen size. Typed failures. `SourceImage` created on success.
- Out of scope: Downsampled import of oversized images.
- Modules: `render`, `app`
- Guidance: Detect format from magic bytes, not from the MIME type. Verify the `ImageDecoder` claims in [docs/research-and-sources.md](docs/research-and-sources.md).
- Acceptance criteria: All four formats decode. All 8 EXIF orientations produce the expected source size and pixel at (0, 0). A PNG claiming 50000 by 50000 fails with `TooLarge` without allocating. The malformed corpus never crashes.
- Tests: T-INT-DECODE, T-SEC-LIMITS, T-SEC-MALFORMED.
- Security and privacy: Threats 12 and 13.
- Done when: project DoD.
- References: [ADR-0003](docs/adr/0003-image-processing-pipeline.md)
- Evidence: `render.SourceDecoder.inspect` detects the format from magic bytes, reads size and animation from the header, and aborts before pixel allocation. `decode` returns a mutable `ARGB_8888` software bitmap, bounded by `maxSide` for the preview. `app.openSession` chains copy, inspect, and preview decode, deletes the session on any failure, and moves `Importing` to `Editing` through `SessionState.on`. `SourceDecoderTest` 8 of 8: PNG, JPEG, and lossless WebP inspect and decode. A PNG named `.jpg` is detected as PNG. HEIF brands are recognized and `avif` is not. All 8 EXIF orientations give the expected source size and corner color. The preview is bounded. Headers of 50000x50000, 6000x5000, and 5000x5001 fail with `TooLarge` in both inspect and decode, while 5000x5000 is accepted. Six malformed files are rejected without a crash. `ImportSourceTest` adds 3 `openSession` cases (open with a bounded preview, text bytes are `UnsupportedFormat`, an oversized header is `TooLarge`, and the session is removed). `./gradlew check assembleRelease verifyRoborazziDebug :app:api36DebugAndroidTest` passed. On the `snip36` emulator, a 1080 by 2400 PNG picked through the real Photo Picker displayed with the correct aspect ratio. Not covered: HEIF decoding and animated-image rejection (no JVM encoder for those fixtures), moved to the device matrix in SNIP-M6-001.

### SNIP-M1-004: Session cleanup and startup sweep

- Status: DONE
- Priority: P0
- Depends on: SNIP-M1-002
- Objective: Delete session data on close and cancel, and sweep stale data at every start.
- Value: Sources do not linger (FR-IMP-6, INV-6).
- Scope: Close and cancel schedule deletion. Startup sweep before first UI: delete sessions older than 24 hours or missing files, delete stale exports. "Continue editing" on Home for a valid recent session.
- Out of scope: Document restore (SNIP-M2-005).
- Modules: `app`
- Guidance: The sweep must be idempotent. Write it as "compute the set to keep, delete the rest".
- Acceptance criteria: After cancel and a background transition, the session directory is gone. Sweep fixtures of partial state end in the expected listing. Running the sweep twice changes nothing the second time.
- Tests: T-SEC-RETENTION, T-E2E-CANCEL (instrumented part may wait for SNIP-M4-005).
- Security and privacy: Threats 6 and 17.
- Done when: project DoD.
- References: [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md)
- Evidence: `SessionStore.sweep(now)` keeps only the newest session whose `source` is non-empty and younger than 24 hours. It deletes everything else in `sessions/` and all of `cache/exports/`. `MainViewModel` runs it on `Dispatchers.IO` before the home screen leaves `Starting`, and a share that arrives earlier is queued. Close deletes the session at once, and a new import deletes the previous session, so at most one exists. Home offers "Continue editing" for the kept session. `SessionSweepTest` 5 of 5 (keeps only the newest complete session under a day old, removes old, partial, empty, invalid-name, and stray entries and exports, removes `source.partial` inside a kept session, is idempotent, empty state, and delete). Managed device API 36: `ImportFlowTest` 5 of 5, adding Close (the directory empties), Continue editing after the activity is recreated (same bytes reopen), and a second share replacing the open session. The instrumented cancel flow with a background transition (T-E2E-CANCEL) stays in SNIP-M4-005. Domain change: close deletes at once instead of scheduling, because no other app reads session files.

### SNIP-M1-005: Walking-skeleton export and share

- Status: DONE
- Priority: P0
- Depends on: SNIP-M1-003
- Objective: Export the imported image, unedited, as a PNG and share it through `FileProvider`.
- Value: The secure export path exists from the start, so its tests guard every later change.
- Scope: `core.planRender` for an empty document (identity placement). `render.execute` and PNG encoder. `ExportArtifact` with hash and random file name in `cacheDir/exports/<sessionId>/`. `FileProvider` with paths limited to `cache/exports/`. Share intent with `EXTRA_STREAM`, `ClipData`, and read grant. A temporary "Export" button in the preview screen.
- Out of scope: Save to gallery (SNIP-M4-003), export preview screen (SNIP-M4-001).
- Modules: `core`, `render`, `app`
- Guidance: The share function signature takes `ExportArtifact` only.
- Acceptance criteria: Sharing to a test receiver delivers a PNG whose hash matches the artifact. A JPEG source with EXIF GPS produces a PNG with only allowed chunks. A URI for a session file cannot be built with the provider.
- Tests: T-SEC-METADATA, T-SEC-SHARE, T-SEC-PROVIDER.
- Security and privacy: Threats 1, 5, and 11.
- Done when: project DoD.
- References: [ADR-0003](docs/adr/0003-image-processing-pipeline.md), [domain.md](domain.md#exportartifact-mvp)
- Evidence: `core.planRender(document, target)` returns a `RenderPlan` (input size, crop, output size). `render.RenderExecutor.execute` and `PngEncoder` produce the PNG. `app.exportSession` decodes the source, renders, encodes to `cache/exports/<session>/<uuid>.png`, and returns an `ExportArtifact` with a SHA-256. `FileProvider` (`<applicationId>.exports`, not exported, grants on) exposes only `cache/exports/`. `shareIntent` takes an `ExportArtifact` and sets `EXTRA_STREAM`, `ClipData`, and the read grant. The home screen shows Export, then Share for a current artifact. `ExportTest` 4 of 4: a PNG export keeps every pixel and matches the artifact hash and revision. T-SEC-METADATA: a JPEG with EXIF Make and ImageDescription markers, and a PNG with a `tEXt` marker, export with only allowed chunks and no marker bytes. Making the export copy the source failed this test. T-SEC-SHARE: the share stream and `ClipData` resolve through the provider to bytes that hash to the artifact. T-SEC-PROVIDER: `getUriForFile` on a session source throws. Lint caught `OutputStream.nullOutputStream()` (API 33) in the hash code, and it is replaced. `./gradlew check assembleRelease verifyRoborazziDebug` passes, and the API 36 managed device passes 6 of 6. On the `snip36` emulator, Export then Share opened the system Sharesheet with the image preview. Choosing Snipmood in the Sharesheet re-imported the export, and the new session source matched the export SHA-256 (`3991a5b8…`). That is the first real cross-app `ACTION_SEND` with a grant. Allowed PNG chunks now include `sBIT` (NFR-SEC-2).

### SNIP-M1-006: Image preview with pan and zoom

- Status: DONE
- Priority: P0
- Depends on: SNIP-M1-003
- Objective: Show the preview bitmap in an editor canvas with two-finger pan and pinch zoom up to 8x.
- Value: Users see their screenshot and can inspect details (FR-MASK-6).
- Scope: `ViewTransform` in `core` with viewport-to-source conversions. Compose canvas drawing the preview with the transform. Fit-to-screen on open.
- Out of scope: Redaction gestures.
- Modules: `core`, `app`
- Guidance: All math in `ViewTransform`. The composable only applies it.
- Acceptance criteria: Zoom range 1x to 8x relative to fit. Converting a viewport point to source and back stays within 1 pixel.
- Tests: T-GEO-VIEW, one Roborazzi capture.
- Security and privacy: none
- Done when: project DoD.
- References: [domain.md](domain.md#coordinate-spaces)
- Evidence: `core.ViewTransform` (viewport = source * scale + offset) with `fit`, `zoomedBy` (keeps the focus point fixed, clamps to 1x to 8x of fit), `pannedBy` (keeps edges on screen and centers a narrow axis), `toSource`, and `toViewport`. `app.editor.ZoomableImage` only applies the transform: the canvas draws the preview scaled to source space, gestures need two fingers, and the zoom is exposed as `stateDescription` "Zoom N%". `ViewTransformTest` 6 of 6, including T-GEO-VIEW (10,000 random sizes, zooms, and points round trip within 1 pixel in both directions). Removing the pan clamp failed two tests. `ZoomableImageTest` 3 of 3: opens at 100%, a pinch goes above 150% and is capped at 800%, and only two-finger gestures reach the transform (allowing one finger failed this test). Roborazzi golden `OpenScreenshot.png` shows the fitted, centered image. Managed device API 36: 6 of 6. Pinch was not tried by hand on the emulator, because `adb input` has no multi-touch. The Compose tests inject real two-pointer events.

### SNIP-M1-007: First-run screen

- Status: DONE
- Priority: P0
- Depends on: SNIP-M1-002
- Objective: Show the first-run explanation once and make it reopenable.
- Value: Users learn the four key facts without a legal wall (FR-FR-1, FR-FR-2, FR-FR-3).
- Scope: First-run screen with the text in [docs/ux-flows.md](docs/ux-flows.md#first-run). `SharedPreferences` flag. Settings entry to reopen. Shared image opens directly after first run.
- Out of scope: Settings beyond this entry.
- Modules: `app`
- Guidance: Keep strings in resources so they can be translated.
- Acceptance criteria: Shown on first launch only. Opening the app through `ACTION_SEND` on first launch shows first run, then the shared image.
- Tests: Compose UI test for both entry paths.
- Security and privacy: Copy must follow [docs/legal-compliance.md](docs/legal-compliance.md#claims-the-product-must-not-make).
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#first-run)
- Evidence: `FirstRunScreen` shows the four statements from docs/ux-flows.md and "Got it". `FirstRunStore` keeps the flag in `SharedPreferences`, read on `Dispatchers.IO` together with the startup sweep. Home has a "How Snipmood handles your screenshots" button to reopen it. A share that arrives on first launch imports while the screen is visible, and the image is shown after "Got it". Managed device API 36: `FirstRunTest` 3 of 3 (shown on first launch only, shared image opens right after first run, reopen from home), and the suite passes 9 of 9. Roborazzi golden `FirstRun.png` recorded and reviewed. The text is 47 words. Deviation: `SharedPreferences` instead of `DataStore` (decision log).

---

## M2: Manual privacy masking

### SNIP-M2-001: Edit document, commands, and history

- Status: DONE
- Priority: P0
- Depends on: SNIP-M1-001
- Objective: Implement `EditDocument`, `EditCommand`, the reducer, `EditHistory`, and JSON serialization.
- Value: Every edit is a tested, undoable command (FR-MASK-4).
- Scope: All commands in [domain.md](domain.md#editcommand-and-edithistory-mvp). Snapshot history capped at 100. `kotlinx.serialization` with `schemaVersion`.
- Out of scope: UI.
- Modules: `core`
- Guidance: The reducer returns a success or error value. It never throws for invalid input.
- Acceptance criteria: Every command and error path covered. Undo and redo across 100 steps. Revision never decreases.
- Tests: T-STATE-REDUCER, T-STATE-HISTORY, T-STATE-PROP-UNDO, T-DOC-SERIAL.
- Security and privacy: The JSON never goes anywhere but the session directory.
- Done when: project DoD.
- References: [domain.md](domain.md#editdocument-mvp)
- Evidence: `core` adds `RegionId`, `QuarterTurn`, `RedactionMethod.SolidFill`, `RedactionRegion`, `PresetId`, `Background`, `Caption`, `Style` (validated in its constructor), the full `EditDocument`, `EditCommand`, `EditError`, the pure reducer `EditDocument.apply`, `EditHistory` (snapshots capped at 100, `commit`, `undo`, `redo`), and `DocumentCodec` (JSON with `schemaVersion`, private surrogate classes, typed `UnknownSchemaVersion` and `Malformed`). New dependency `kotlinx-serialization-json` 1.13.0 (Apache-2.0, JetBrains, no network code) with the Kotlin serialization plugin. Checksums regenerated, and dependency verification had first blocked the unlisted plugin. `./gradlew :core:test`: 36 of 36. T-STATE-REDUCER (`EditReducerTest` 5): every command, 12 rejection cases, and invalid styles and captions. T-STATE-HISTORY (`EditHistoryTest`): 100-step undo and redo, the cap drops the oldest entry, revisions strictly rise (restoring the old revision on undo failed it), and a new command clears redo. T-STATE-PROP-UNDO: 500 random sequences of up to 40 commands undo back to the starting content. T-DOC-SERIAL (`DocumentCodecTest` 3): exact round trip including Polish characters and quotes in a caption, unknown version, and 11 broken or tampered inputs (rect outside the source, empty rect, translucent fill, padding out of range, duplicate id, negative revision, unknown enum) all decode to `Malformed`. The full build with `:app:api36DebugAndroidTest` passed when the checksums were regenerated.

### SNIP-M2-002: Geometry for crop, rotation, and outward rounding

- Status: DONE
- Priority: P0
- Depends on: SNIP-M2-001
- Objective: Implement every conversion between source, preview, and output space with property tests.
- Value: Redactions land on the right pixels in every configuration (INV-2).
- Scope: Outward rounding, `QuarterTurn` mapping, crop mapping, mapping into a placement rect.
- Out of scope: Template layout (SNIP-M3-001).
- Modules: `core`
- Guidance: Write the property tests first.
- Acceptance criteria: Property tests pass with at least 10,000 cases each in CI.
- Tests: T-GEO-OUTWARD, T-GEO-ROTATE, T-GEO-PROP-BOUNDS, T-GEO-PROP-COVER.
- Security and privacy: Threat 2.
- Done when: project DoD.
- References: [domain.md](domain.md#conversion-rules)
- Evidence: `core/Geometry.kt` adds `PixelRect.scaledOutward`, `ViewTransform.toSourceRect`, `ContentMapping` (crop, then quarter-turn rotation, then placement, with an exact inverse), `FloatRect`, and `FloatRect.outwardPixels`. `GeometryTest` 6 of 6, with the property tests written first and run at 10,000 cases each. T-GEO-OUTWARD: every target pixel whose center lies in the source rect is covered, at random sizes and scales. T-GEO-ROTATE: hand-checked expected rects for R0, R90, R180, and R270 with a crop. The forward and inverse mappings agree. T-GEO-PROP-BOUNDS: rects from random gestures under random zoom stay inside the image. T-GEO-PROP-COVER: brute force over every output pixel shows that a pixel whose pre-image lies in the region and the crop is inside the mapped outward rect. Controls: nearest rounding in `scaledOutward` failed T-GEO-OUTWARD, and a wrong R90 formula failed three tests. `./gradlew :core:test` 42 of 42.

### SNIP-M2-003: Burn redactions in the render executor

- Status: DONE
- Priority: P0
- Depends on: SNIP-M2-002, SNIP-M1-005
- Objective: Make `planRender` include redactions and `execute` fill them first, with anti-aliasing off.
- Value: The export contains solid redactions (FR-MASK-3, INV-3).
- Scope: Redactions in `RenderPlan`, executor order from [domain.md](domain.md#renderplan-mvp), preview and export through the same code.
- Out of scope: Template composition (SNIP-M3-002).
- Modules: `core`, `render`
- Guidance: Use the coordinate fixture from SNIP-M0-008.
- Acceptance criteria: T-SEC-LEAK passes with random regions on the identity placement.
- Tests: T-SEC-LEAK (identity placement), T-RENDER-DETERMINISM.
- Security and privacy: Threats 3 and 4.
- Done when: project DoD.
- References: [ADR-0003](docs/adr/0003-image-processing-pipeline.md)
- Evidence: `RenderPlan` now carries `redactions` (`Redaction(rect, color)`) in working-raster space. `RenderTarget.Preview` takes the preview size, and `scaledOutward(from, to)` scales each axis on its own. `previewSize` in `core` is used by both the plan and `SourceDecoder`, which removes a possible one-pixel mismatch between `roundToInt` in the decoder and `ceil` in the plan. `RenderExecutor` copies the input, fills each redaction with `Paint` anti-aliasing and dither off, then crops and draws, so the input bitmap stays untouched. The app's on-screen preview goes through `planRender` and the executor (`editor.Previews`), so the screen and the export share one render path. `RedactionLeakTest` 3 of 3. T-SEC-LEAK (export): 60 random coordinate-encoded sources up to 300 by 300 with 1 to 5 overlapping regions, encoded to PNG and decoded. Every redacted pixel equals the topmost fill, every other pixel is unchanged, no secret pixel value appears anywhere, and the input bitmap is untouched. Preview: 60 random preview sizes, and every pixel of each outward-scaled rect equals its fill. T-RENDER-DETERMINISM: two renders give identical PNG bytes. Controls: a fill one column short failed both leak tests, and nearest rounding in `planRender` failed the preview leak test and `RenderPlanTest`. `./gradlew check assembleRelease verifyRoborazziDebug` passes, and the managed device API 36 passes 9 of 9.

### SNIP-M2-004: Redaction gestures and undo UI

- Status: DONE
- Priority: P0
- Depends on: SNIP-M2-003, SNIP-M1-006
- Objective: Draw, select, move, resize, and delete redactions, with undo and redo buttons.
- Value: The core privacy interaction works (FR-MASK-1, FR-MASK-2, FR-MASK-4).
- Scope: Gesture handling per [docs/ux-flows.md](docs/ux-flows.md#editor-interactions). Transient drag rect. One command per gesture. Color picker with 6 presets.
- Out of scope: Accessibility alternative (SNIP-M2-007).
- Modules: `app`
- Guidance: No preview re-render during a drag.
- Acceptance criteria: A drag creates exactly one region. Moving and resizing produce one command each. Undo and redo restore exact rects.
- Tests: Compose UI tests for each gesture, Roborazzi captures, frame timing check on the reference device recorded in evidence.
- Security and privacy: The drawn rect must match the exported rect. Covered by T-SEC-LEAK in SNIP-M4-002.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#editor-interactions)
- Evidence: Gesture rules live in `core/EditorGesture.kt` (`beginGesture`, `movedTo`, `currentRect`, `finish`, `GestureRules`). `app.editor.EditorCanvas` routes one finger to the gesture and two fingers to pan and zoom, and a second finger cancels the gesture. It draws the transient rect during a drag without re-rendering the preview, and shows the selection with two-tone outlines and corner handles. `EditorToolbar` has Undo, Redo, Delete cover, and six fill colors as radio buttons with names. `MainViewModel` applies commands through `EditHistory` and `SessionState.on(EditApplied)` and re-renders the preview on `Dispatchers.Default`, dropping stale renders by revision. Tests: `EditorGestureTest` 12 of 12 (draw, backwards draw, clamped draw, tap selects or clears, an unselected region draws over, move, move clamped, all four handles, flip past the opposite corner, the middle of a small region moves, a handle beats the body, a move blocked by the edge is `Nothing`). `EditorCanvasTest` 5 of 5 under Robolectric (one swipe gives exactly one `AddRegion` at the expected source rect, a body drag gives one `UpdateRegion` of the same size, a corner drag gives one resize, a tap selects, and a pinch never edits). Writing the canvas test found that 24 dp handles covered small regions entirely, so a drag in the middle resized instead of moving. The middle half now always moves. Managed device API 36 passes 11 of 11, including `DrawAndExportTest`: a real swipe, then export, then decoding the PNG gives exactly one solid black rectangle with every other pixel white, and undo before export leaves no black pixel. Golden `OpenScreenshot.png` now shows a selected cover with handles. On the `snip36` emulator, `adb` swipes drew a black and then a red cover, and a tap selected the black one. Not done: the frame timing check on the reference device. No reference device is chosen (SNIP-M0-001), so the measurement moves to SNIP-M6-002.

### SNIP-M2-005: Document persistence and restore

- Status: DONE
- Priority: P0
- Depends on: SNIP-M2-001, SNIP-M1-004
- Objective: Save the document after each command and restore it after process death.
- Value: Users do not lose work when Android kills the app.
- Scope: Atomic write (temp file then rename) of `document.json`. Restore path from the sweep. Thumbnail for "Continue editing" rendered with redactions.
- Out of scope: Project history.
- Modules: `app`
- Guidance: A session restored from `Exporting` goes to `Editing`.
- Acceptance criteria: Kill the process after 3 edits. On restart, "Continue editing" restores all 3.
- Tests: T-INT-RECOVERY.
- Security and privacy: The thumbnail is rendered through `planRender` with redactions. It is never the raw source.
- Done when: project DoD.
- References: [domain.md](domain.md#recovery-after-process-death)
- Evidence: `SessionStore.writeDocument` (temp file, then rename, skipped when the session is gone) and `readDocument`. The sweep removes `document.json.tmp`. `openStoredSession` restores the saved document after checking that it decodes and matches the source size and format. Otherwise it fails with `DocumentUnreadable` and deletes the session. `resumeThumbnail` renders the "Continue editing" thumbnail through `planRender` with the covers. Writes and deletes run on `SessionWrites`, one process-wide single-threaded queue. Planning the recovery test found that writes in `viewModelScope` could be cancelled when the screen closes right after an edit. JVM: `SessionSweepTest` 7 of 7 (adds keeping `document.json` while dropping the temp file, and that a write replaces the file and is skipped after delete). `ImportSourceTest` 9 of 9 (adds restore at the saved revision with the cover in the preview, three unreadable cases each removing the session, and the thumbnail is black inside the cover and white outside). Managed device API 36 passes 12 of 12, including `RecoveryTest` (T-INT-RECOVERY): 3 covers, then the screen closes immediately, then a new activity shows the thumbnail, then Continue editing, then the exported PNG has 3 separate covers. Emulator `snip36` with a real process death: 3 covers drawn, Home pressed, `am kill` (process 1980 gone), relaunch (new process 3508). Home showed the thumbnail with 3 covers, and Continue editing restored all 3.

### SNIP-M2-006: Crop and rotate

- Status: DONE
- Priority: P0
- Depends on: SNIP-M2-004
- Objective: Let the user crop and rotate by quarter turns.
- Value: Users frame the part of the screenshot they want (FR-TPL-5, FR-MASK-5).
- Scope: Crop mode with handles, rotate button, both as commands.
- Out of scope: Free rotation.
- Modules: `app`, `core`, `render`
- Guidance: Redactions stay in source space. Only the plan changes.
- Acceptance criteria: Rotating 4 times returns to the start. Redactions stay on the same content after crop and rotation.
- Tests: T-SEC-LEAK with crop and rotation, Compose UI test.
- Security and privacy: Threat 2.
- Done when: project DoD.
- References: [domain.md](domain.md#croprect-mvp)
- Evidence: `RenderPlan` gains `rotation`, with the crop in raster space, and the output size is the rotated crop size. `RenderExecutor` fills covers on the working raster, then crops and rotates with one `Matrix` (translate, quarter-turn rotate, translate) and no filtering. `ViewTransform` now works in content space. `EditorProjection` (in `Geometry.kt`) composes it with `contentMapping`, and every gesture uses the projection, so covers stay in source space at any rotation. Crop mode edits the crop as a pseudo-region through `asCropEditing` and `asCropCommand`, with the outside dimmed, plus Rotate, Crop/Done, and Reset crop in the toolbar. Tests: `RedactionLeakTest` adds T-SEC-LEAK with crop and rotation. In 80 random cases every output pixel maps back through `contentMapping` to exactly its source coordinate value or its topmost fill, and an off-by-one R90 translation failed it. `RenderPlanTest` covers crop and rotation sizes and the preview crop. `EditorGestureTest` 15 of 15 (adds a draw and a move on an R90 view checked against hand-computed source rects, and crop mode resize and redraw becoming `SetCrop`). Rotating four times returns to the start (`EditReducerTest`). `EditorCanvasTest` 7 of 7 (adds a swipe on a rotated canvas and a crop-corner drag). Managed device passes 13 of 13, adding a draw, Rotate, then export test: the PNG is 1200 by 540 and holds one solid black rectangle on white. On the `snip36` emulator: draw, Rotate, Crop, a corner drag, then Done showed the cropped, rotated image with the cover on the same content. The emulator check found that a drag starting at the screen edge on a crop handle triggered the system back gesture and closed the app. Excluding the whole canvas did not help, because Android honors at most 200 dp per edge. The canvas now excludes only the four handle squares of the selected rect, and the same drag then resized the crop.

### SNIP-M2-007: Accessible redaction controls

- Status: DONE
- Priority: P0
- Depends on: SNIP-M2-004
- Objective: Let TalkBack users add and adjust redactions without drag gestures.
- Value: Masking works for users who cannot draw precisely.
- Scope: "Add box" action and move and resize controls as described in [docs/ux-flows.md](docs/ux-flows.md#accessibility).
- Out of scope: Full accessibility audit (SNIP-M6-003).
- Modules: `app`
- Guidance: Controls send the same commands as gestures.
- Acceptance criteria: With TalkBack on, a user can add a box and move it to cover a target.
- Tests: Compose UI test with semantics actions.
- Security and privacy: none
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#accessibility)
- Evidence: `core/Nudge.kt`: `centeredCoverRect`, `nudgeStep` (1/40 of the shorter visible side), `nudged` (move, grow, shrink, clamped to the image, shrink stops at a minimum), and `QuarterTurn.visualToSourceDelta`, so "up" means up on screen at any rotation. `EditorCanvas` exposes these as custom accessibility actions ("Add cover", which also selects the new cover, and six move and size actions while a cover is selected), and the state description gives the zoom and the cover count. The actions send the same `AddRegion` and `UpdateRegion` commands as gestures. Tests: `NudgeTest` 4 of 4 (centered rect, direction checked through `contentMapping` at R90 for all four moves, grow and shrink limits, and a 10,000-case property that nudged rects stay inside the image and moves keep their size). `EditorCanvasTest` 10 of 10 (Add cover emits `AddRegion` at the centered rect and then `Select`, Move up emits the nudged `UpdateRegion`, and only Add cover is offered with no selection). Managed device 14 of 14, adding `coverAddedAndMovedWithAccessibilityActionsIsExported`: Add cover, then Move up 5 times, then export gives a black rect at exactly (180, 485, 360, 585) on a 540 by 1200 white image. Actions run through the semantics tree the way TalkBack calls them. A manual session with TalkBack running was not done, and the full accessibility audit stays in SNIP-M6-003.

---

## M3: Creative transformation

### SNIP-M3-001: Preset registry and layout math

- Status: DONE
- Priority: P0
- Depends on: SNIP-M2-002
- Objective: Implement the three presets and the placement calculation in `core`.
- Value: Output sizes and layouts are correct and testable (FR-TPL-1).
- Scope: Preset registry, `CanvasRule`, `Style` limits, placement rect from crop, rotation, and padding.
- Out of scope: Drawing.
- Modules: `core`
- Guidance: One registry list. UI and tests read it.
- Acceptance criteria: Each preset gives its documented size. `CHAT_CARD` height is capped at 2400 and scales content down instead of cropping.
- Tests: T-TPL-LAYOUT, T-TPL-PROP-SIZE.
- Security and privacy: none
- Done when: project DoD.
- References: [domain.md](domain.md#exportlabel-and-labelstrip-mvp)
- Evidence: `core/Presets.kt`: `CanvasRule` (`Fixed`, `FitWidth`), the `Presets.all` registry with the three presets, and `layout(document)` returning the canvas size, the centered aspect-preserving placement inside the padding, and the corner radius. `PresetLayoutTest` 6 of 6. The registry holds each `PresetId` once. T-TPL-LAYOUT: Story 1080 by 1920, Square 1080 by 1080, and a chat card whose height follows content (1080 by 900, and 1080 by 1008 with padding). The chat card caps at 2400 and scales a 12,000 px tall capture down with its aspect ratio kept. Removing the cap failed this test. Story placement and corner radius with 10% padding, and crop and rotation placements. T-TPL-PROP-SIZE: 10,000 random sizes, presets, rotations, and paddings match the rule, stay inside the padding, and keep the content aspect within 0.1%. Deviation: the domain's `defaultStyle` field is not built, because nothing reads it.

### SNIP-M3-002: Template composition in the executor

- Status: DONE
- Priority: P0
- Depends on: SNIP-M3-001, SNIP-M2-003
- Objective: Draw background, padding, rounded corners, and shadow around the redacted image.
- Value: Exports look like posts, not raw screenshots (FR-TPL-2, FR-TPL-3).
- Scope: Solid and gradient backgrounds, at least 8 gradients, corner radius clip, shadow.
- Out of scope: Caption (SNIP-M3-004).
- Modules: `render`
- Guidance: Composition happens after redaction, per the fixed order.
- Acceptance criteria: Golden images per preset match. T-SEC-LEAK passes for every preset.
- Tests: Roborazzi goldens, T-SEC-LEAK per preset.
- Security and privacy: Threat 3.
- Done when: project DoD.
- References: [ADR-0003](docs/adr/0003-image-processing-pipeline.md)
- Evidence: `RenderPlan` now carries an optional `Composition` built from `layout`. Exports always compose. Previews can opt out (`Preview(size, template = false)`), which the editor uses for now. `RenderExecutor` fills covers on the working raster, then draws the background (solid, or a linear gradient at any angle), a shadow (`setShadowLayer` on the rounded placement), and the cropped, rotated content scaled into the placement through one matrix, clipped to a rounded rect with filtering. Tests: `RedactionLeakTest` adds a differential test. Over 40 random cases (all presets, crops, rotations, padding, radius, shadow, solid or gradient), two sources that differ only inside the covers, filled with different random noise, give byte-identical PNGs. Composing the unredacted `input` instead of `working` failed it. The exact-pixel crop and rotation tests run on the content path (`composition = null`). `RenderPlanTest` covers the export canvas and the preview canvas scaling. `ExportTest` checks that the artifact size equals the preset canvas. New goldens `TemplateStory`, `TemplateSquare`, and `TemplateChatCard` were rendered from a synthetic chat screenshot with a cover and reviewed by eye. The managed device passes 14 of 14 after the end-to-end checks moved into the placement area (`ExportChecks.kt`). Writing that helper found that its inner area ignored the rounded corners. The 8 gradient presets are UI choices and come with SNIP-M3-003.

### SNIP-M3-003: Template bar and style panel

- Status: DONE
- Priority: P0
- Depends on: SNIP-M3-002, SNIP-M2-004
- Objective: Let users pick a preset and adjust style from the editor.
- Value: The two-tap creative flow works.
- Scope: Template bar, background picker, padding and radius sliders, shadow toggle. Last used preset remembered in `SharedPreferences`.
- Out of scope: Custom gradients.
- Modules: `app`
- Guidance: Each change is one `SelectPreset` or `SetStyle` command. Slider drags commit on release.
- Acceptance criteria: Switching presets keeps redactions on the same content. Preview updates within the target in [docs/performance.md](docs/performance.md#targets).
- Tests: Compose UI tests, Roborazzi captures.
- Security and privacy: none
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#what-sits-where)
- Evidence: `core.editorFrame` maps the template canvas to source space through the placement. The editor now shows the composed template (preview `template = true`), and crop mode shows the bare content. `StylePanel` (Style tab next to a Cover tab, below the always-visible Undo, Redo, Rotate, Crop row) has `FilterChip`s for the three presets from `Presets.all`, 4 solid and 8 gradient backgrounds as named radio swatches, Padding and Corners sliders that commit once on release (`SliderState`, `onValueChangeFinished`), and a Shadow switch. Each change is one `SelectPreset` or `SetStyle` command. `AppSettings` (renamed from `FirstRunStore`) remembers the last preset, and new sessions start with it. "Pick a screenshot" is hidden while editing. Tests: `EditorGestureTest` adds a draw on the Story template with 10% padding that lands on the expected source rect. `StylePanelTest` 5 of 5 (chip, swatch, 8 gradients, a slider commit gives exactly one `SetStyle`, shadow switch). The `ImportSourceTest` thumbnail check now maps source points through the preview composition: black inside the cover, white outside. Managed device passes 15 of 15, adding Square selection, then export at 1080 by 1080 with a solid cover, and the next screenshot exporting square without a new choice. Goldens re-recorded. On the `snip36` emulator, the Sunset gradient applied in the editor. `SafeLog` `PREVIEW_RENDERED` measured 34 to 47 ms per style or preset change (Story 1080 by 1920, Square 1080 by 1080, Chat card 1080 by 2242). That is under the 100 ms target, but measured on the emulator, not the reference device.

### SNIP-M3-004: Caption

- Status: DONE
- Priority: P1
- Depends on: SNIP-M3-003
- Objective: Add an optional caption in one bundled font.
- Value: Users add context to a post (FR-TPL-4).
- Scope: Caption input (120 characters), layout in `planRender`, drawing in `render`, bundled OFL font, `THIRD_PARTY_NOTICES.md` entry.
- Out of scope: Multiple fonts, emoji pickers.
- Modules: `core`, `render`, `app`
- Guidance: Caption text follows the document rules. Never log it.
- Acceptance criteria: Caption renders in preview and export. Long text wraps within the canvas.
- Tests: Roborazzi goldens, T-SEC-LOGS covers the caption once SNIP-M4-006 runs.
- Security and privacy: INV-9.
- Done when: project DoD.
- References: [domain.md](domain.md#exportlabel-and-labelstrip-mvp)
- Evidence: `layout` reserves a caption band when `Style.caption` is set, and `Composition` carries a `CaptionBox` (text, area, size, color chosen by background luminance). `RenderExecutor` draws it with `StaticLayout` (centered, 3 lines, ellipsized) in a typeface passed in by the caller. The app bundles Atkinson Hyperlegible Bold (55 KB, SIL OFL 1.1, from `google/fonts`, with full coverage of Polish letters checked with fontTools) and passes it to the preview, export, and thumbnail paths. `StylePanel` has a caption field (120 characters, counter, commit on Done or focus loss, blank removes it). New `THIRD_PARTY_NOTICES.md` and `licenses/OFL-1.1-AtkinsonHyperlegible.txt`. Tests: `PresetLayoutTest` 9 of 9 (band position, the image stays above the band, the chat card grows by the band, text color, and the 10,000-case property now includes captions). `RedactionLeakTest` adds a check that the caption draws text pixels in its band. `StylePanelTest` 8 of 8 (Polish caption commit, 120-character limit, clearing). Writing these found a double commit on Done followed by focus loss, now deduplicated. Golden `TemplateStoryCaption.png` was reviewed by eye. Re-recording moved existing goldens by at most 3 of 255 levels, from float rounding in the new placement formula. Managed device 16 of 16, including a caption typed in the UI and found in the export's caption band. The caption is never logged (`SafeLog` takes no strings), and the runtime log scan is SNIP-M4-006.

### SNIP-M3-005: Visual design review with target users

- Status: BLOCKED
- Priority: P0
- Owner task: yes (needs people in the target group)
- Depends on: SNIP-M3-002
- Objective: Check that the templates appeal to the target group before polishing.
- Value: Addresses risk R-11 early.
- Scope: Show exports from each preset to at least 5 people aged 15 to 24, with consent handled per [docs/legal-compliance.md](docs/legal-compliance.md#use-by-minors). Record which they would post.
- Out of scope: Usability testing of the full flow (SNIP-M6-004).
- Modules: none
- Guidance: Use synthetic screenshots only.
- Acceptance criteria: Notes recorded. Template or style changes, if any, added as new tasks.
- Tests: none
- Security and privacy: No participant screenshots collected.
- Done when: project DoD.
- References: [docs/product.md](docs/product.md)
- Evidence: will not be done. SNIP-M12-003 removed the templates.

---

## M4: Safe export

### SNIP-M4-001: Export preview and stale artifact handling

- Status: DONE
- Priority: P0
- Depends on: SNIP-M3-003
- Objective: Replace the temporary export button with the export preview screen and enforce staleness.
- Value: Users see exactly what they share (FR-EXP-1, FR-EXP-5).
- Scope: Export preview screen, export progress and cancel, Save and Share disabled when the artifact is stale.
- Out of scope: Save implementation (SNIP-M4-003).
- Modules: `app`
- Guidance: The preview shows the encoded artifact decoded at screen size, not a separate render.
- Acceptance criteria: Editing after export disables Share until a new export. Cancel during export returns to the editor and deletes partial output.
- Tests: Compose UI tests, T-STATE-SESSION cases for cancel.
- Security and privacy: INV-1.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#export-preview)
- Evidence: `ExportPreviewScreen` shows the encoded artifact decoded back at screen size (`SourceDecoder.decode` on the export file), with the note "Covered areas are solid color in this image.", Back, and Share. It opens when an export finishes. The editor shows "View export" while the artifact is current, and progress with Cancel while exporting. `exportSession` checks for cancellation after decode, render, and encode, deletes any partial file, and returns `ExportResult.Cancelled`. `cancelExport` cancels the job and moves `Exporting` to `Editing` through `ExportCancelled`. An edit clears the export view, and the state machine drops `Exported`, so Share and View export disappear (FR-EXP-5). Tests: `ExportTest.cancellingAtAnyStepLeavesNoExportFile` (cancel at each of the 3 checks returns `Cancelled` with no file left, and an uncancelled run exports). `ExportPreviewScreenTest` (image, note, Share and Back routing, golden `ExportPreview.png`). T-STATE-SESSION already covers `Exporting` plus `ExportCancelled` to `Editing`. Managed device 17 of 17, adding `exportOpensThePreviewAndAnEditMakesItStale` (export, preview with note, Back to View export, then a new cover hides View export and shows Export again). Known gap: a cancel that lands after the last check but before the result returns leaves one orphaned export file until the session closes or the next startup sweep. Saving to the gallery is SNIP-M4-003.

### SNIP-M4-002: Complete security regression suite

- Status: DONE
- Priority: P0
- Depends on: SNIP-M3-002, SNIP-M2-006
- Objective: Run the leak, determinism, and preview-match tests across random presets, crops, rotations, and regions.
- Value: Every combination users can produce is covered (INV-2, INV-3, INV-7).
- Scope: Randomized T-SEC-LEAK, T-RENDER-DETERMINISM, T-RENDER-PREVIEW-MATCH, all in CI.
- Out of scope: Device matrix runs (SNIP-M6-001).
- Modules: `render`, test sources
- Guidance: Use a fixed seed in CI plus a nightly run with random seeds that logs the seed on failure.
- Acceptance criteria: Suite runs in under 5 minutes in CI and passes.
- Tests: as listed.
- Security and privacy: Threats 2, 3, and 4.
- Done when: project DoD.
- References: [docs/testing-strategy.md](docs/testing-strategy.md#render-and-security-regression-tests)
- Evidence: Randomized render tests now take their seed from `-Psnipmood.seed` (`TestSeed`, default 20261121, `random` for a fresh seed, included in every failure message). The nightly CI run uses `random`. New `RenderConsistencyTest`. T-RENDER-PREVIEW-MATCH: 25 random documents (all presets, crops, rotations, padding, 1 to 3 covers). The template preview from a downscaled base matches the downscaled export with a mean channel difference under 12 of 255, and every preview pixel whose source point lies more than 1.5 raster pixels inside a cover and the crop equals the fill exactly. T-RENDER-DETERMINISM: 10 random template renders give byte-identical PNGs when repeated. Cross-run stability of templates is covered by the Roborazzi goldens. Existing T-SEC-LEAK coverage: exact pixel mapping with crop and rotation (80 cases), byte-identical differential over templates (40 cases), export and preview fills. `./gradlew :render:testDebugUnitTest`: 17 of 17 in about 14 s of test time (27 s including build). That is well under the 5-minute target. Three extra runs with random seeds (7002435868721831848, -543744917066554119, -1645016407940889917) all passed.

### SNIP-M4-003: Save to device and export file lifecycle

- Status: DONE
- Priority: P0
- Depends on: SNIP-M4-001
- Objective: Save exports through `MediaStore` or the document picker, and delete export files on schedule.
- Value: Users keep their result. Exports do not pile up (FR-EXP-3, INV-6).
- Scope: `MediaStore` insert with `IS_PENDING` on API 29 and later. `ACTION_CREATE_DOCUMENT` on API 28 and as an option everywhere. Export deletion after session close and background transition.
- Out of scope: Custom albums.
- Modules: `app`
- Guidance: Verify the no-permission `MediaStore` claim and record it.
- Acceptance criteria: Saved file hash matches the artifact. No permission dialog. Export directory empty after close and background.
- Tests: T-INT-EXPORT, T-SEC-RETENTION extended.
- Security and privacy: Risk R-9.
- Done when: project DoD.
- References: [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md)
- Evidence: `export/Save.kt`: `saveToGallery` (Android 10 and later, `MediaStore` insert into `Pictures/Snipmood` with `IS_PENDING` 1 then 0, the row deleted on failure), `saveToDocument` (any `content://` target from `ACTION_CREATE_DOCUMENT`), and both copy only after re-hashing the export file against `ExportArtifact.sha256`. `galleryFileName` is `Snipmood-<yyyyMMdd-HHmmss>.png`, with no user content. The preview screen adds Save (gallery on Android 10 and later, the document picker on Android 9) and "Save as file", with a polite live-region message (`Saved to Pictures/Snipmood.`, `Saved.`, or failure). `MainActivity.onStop` (unless the configuration is changing) calls `SessionStore.deleteExportsExcept(currentArtifact)`, which keeps only the export of a current `Exported` session. JVM: `SessionSweepTest.backgroundCleanupKeepsOnlyTheCurrentExport`, and `ExportTest` (save as file is byte-identical, a changed export file is refused and the target is untouched, the file name format). Managed device passes 20 of 20, adding `SaveTest` (the gallery row in `Pictures/Snipmood/` holds exactly the export bytes with no permission requested, save as file through a stubbed picker holds exactly the export bytes, and going to the background keeps the current export but deletes it once an edit makes it stale). Writing the tests found that "Save as file" reported "Saved to Pictures/Snipmood." The outcomes are now separate. Gap: the Android 9 path (document picker only) was not run on an API 28 device. It is the same code as "Save as file", and the device run is SNIP-M6-001.

### SNIP-M4-004: Memory measurement and limit validation

- Status: BLOCKED
- Priority: P0
- Depends on: SNIP-M4-002
- Objective: Measure peak memory for export at typical size and at `MAX_SOURCE_PIXELS` on the reference and low-end devices.
- Value: Resolves assumption A-3 and risk R-5.
- Scope: Measurements per [docs/performance.md](docs/performance.md#how-to-measure). Apply the ordered mitigations if targets fail.
- Out of scope: Startup and frame benchmarks (SNIP-M6-002).
- Modules: `render`, `app`
- Guidance: Record device, build, and method with every number.
- Acceptance criteria: Peak memory targets met, or limits changed with the change recorded in [docs/performance.md](docs/performance.md) and [domain.md](domain.md).
- Tests: Measurement records in evidence.
- Security and privacy: Threat 13.
- Done when: project DoD.
- References: [docs/performance.md](docs/performance.md#memory-budget)
- Evidence: Blocked on the reference and low-end devices, which are not chosen yet (SNIP-M0-001). Emulator run done in the meantime: `EXPORT_DONE` now logs elapsed ms and output size, and `tools/device/measure_export.sh IMAGE` imports through the real picker, exports, and prints PSS plus the kernel RSS high-water mark (`VmHWM`, which cannot miss a short peak the way sampling can, because the export takes only about 200 ms). On the `snip36` emulator with the debug build: the 1080 by 2400 image peaks at 250 MB RSS (about 135 MB PSS) with a 179 ms export, and the 5000 by 5000 image (`MAX_SOURCE_PIXELS`) peaks at 419 to 423 MB RSS (about 308 MB PSS, and a sample read 309 MB) with a 183 to 216 ms export. No out-of-memory crash, and both are under target. Details are in docs/performance.md. To unblock: run `tools/device/measure_export.sh` with both images on the reference and low-end phones, using the benchmark build from SNIP-M6-002 if it exists by then.

### SNIP-M4-005: End-to-end suite

- Status: DONE
- Priority: P0
- Depends on: SNIP-M4-003
- Objective: Automate the main, picker, and cancel flows end to end.
- Value: The whole user journey is guarded.
- Scope: T-E2E-MAIN, T-E2E-PICKER, T-E2E-CANCEL on Gradle Managed Devices.
- Out of scope: Physical devices.
- Modules: `app` test sources
- Guidance: Intercept the share intent with Espresso Intents and verify the file.
- Acceptance criteria: All three pass on emulators E1 to E4.
- Tests: as listed.
- Security and privacy: T-E2E-MAIN runs the leak and metadata checks on the shared file.
- Done when: project DoD.
- References: [docs/testing-strategy.md](docs/testing-strategy.md#end-to-end-tests)
- Evidence: `EndToEndTest` runs the three flows. T-E2E-MAIN shares a fixture in, draws one redaction, picks Square, exports, and catches the chooser with Espresso Intents. It then reads the shared file and checks a 1080 by 1080 PNG, no `eXIf`, `tEXt`, `iTXt`, or `zTXt` chunk, and a solid cover over the redacted area mapped through the Square placement (T-SEC-LEAK, T-SEC-METADATA). T-E2E-PICKER starts from Home with a stubbed picker result. T-E2E-CANCEL closes without exporting, sends the app to the background, and finds no session directory. Fixtures now come from a test-APK `FixtureProvider` that draws synthetic PNGs from the file name, so no image is committed and the share uses a real cross-app content URI. This closes the gap left in SNIP-M1-003. The provider is Java because the test APK's provider process has no Kotlin runtime: the Kotlin version crashed with `NoClassDefFoundError: kotlin.jvm.internal.Intrinsics`. New managed devices `api34` and `api31` (`aosp-atd`) and `api28` (`aosp`), plus a `matrix` group. Results of the last full run with `-Pandroid.testoptions.manageddevices.emulator.gpu=swiftshader_indirect`, which also included the SNIP-M4-006 test: `api28` 21 of 21, and `api31`, `api34`, and `api36` 24 of 24 each. On API 28 three tests carry `@SdkSuppress(minSdkVersion = 29)`. Gallery save exists only on API 29 and later (`canSaveToGallery`). The other two insert their fixture into MediaStore, which needs a storage permission on API 28 that the test does not hold. Gap: save as file is untested on API 28. The first CI run failed `mainFlowSharesACoveredSquareWithoutMetadata` at a final `intended(hasAction(ACTION_CHOOSER))`. Espresso waited 10 s for window focus on the slow CI emulator, after every file check had passed. The check repeated the earlier `Intents.getIntents()` lookup, so it was removed, and `EndToEndTest` then passed 3 of 3 on `api36` again. Deviation: all four devices use the Pixel 5 profile, not the densities and RAM sizes in the E1 to E4 table. Gradle Managed Devices set the profile per device name, and the flows do not depend on density. `./gradlew check` passes.

### SNIP-M4-006: Log content scan

- Status: DONE
- Priority: P0
- Depends on: SNIP-M4-005
- Objective: Prove that the full flow writes no user content to `logcat`.
- Value: Closes INV-9 with a runtime check, not only lint.
- Scope: Instrumented test that runs T-E2E-MAIN with a caption and fixture marker strings, then reads `logcat` for the app's process and fails on any marker.
- Out of scope: Platform logs from other processes.
- Modules: `app` test sources
- Guidance: Use unique marker strings in the fixture text and caption.
- Acceptance criteria: Test passes. Adding a log of the caption makes it fail.
- Tests: T-SEC-LOGS (runtime part).
- Security and privacy: Threat 8.
- Done when: project DoD.
- References: [docs/privacy-security.md](docs/privacy-security.md#threat-model)
- Evidence: `LogScanTest` clears `logcat`, shares the fixture `FileMarker9X4-white-540x1200.png` from `FixtureProvider`, draws a redaction, types the caption "Zażółć CaptionMarker7Q2 gęślą", exports, and shares. It then reads `logcat -d --pid=` for the app process, which also runs the test. It fails if the log holds no `Snipmood` line, so an empty capture cannot pass, and it fails on `CaptionMarker7Q2`, `FileMarker9X4`, `Zażółć`, or `gęślą`. Control: a temporary `Log.i` of the caption text in `StylePanel` made it fail on `api36` with "user content 'CaptionMarker7Q2' found in logcat". With the log removed it passes on `api36` 1 of 1. The full run in SNIP-M4-005 included this test and passed on `api28`, `api31`, `api34`, and `api36`. Limit: platform logs from other processes, for example the share sheet, are out of scope.

---

## M5: Local Smart Hide (Post-MVP)

### SNIP-M5-001: Synthetic dataset generator and evaluation harness

- Status: DONE
- Priority: P2
- Depends on: SNIP-M0-008
- Objective: Generate labelled synthetic chat screenshots and score findings against them.
- Value: Detection choices rest on measurements (ADR-0005).
- Scope: `tools/synth` layouts per [docs/ai-ml-strategy.md](docs/ai-ml-strategy.md#datasets), ground-truth JSON, `tools/eval` metrics per category, JSON and Markdown reports.
- Out of scope: Real-world data.
- Modules: `tools/`
- Guidance: Fake identifiers only.
- Acceptance criteria: 1,000 generated images with labels. Eval computes all metrics on a hand-made findings file with known answers.
- Tests: pytest, Hypothesis properties for IoU and metric math.
- Security and privacy: Fixture policy.
- Done when: project DoD.
- References: [docs/ai-ml-strategy.md](docs/ai-ml-strategy.md)
- Evidence: `snipmood-synth` (`tools/src/snipmood_tools/synth.py`, Pillow 13, MIT-CMU license) draws chat screenshots (light or dark, status bar, header with avatar and display name, incoming and outgoing bubbles) in the bundled Atkinson font. It plants fake emails (`example.com`, `example.org`, `example.net`), phone numbers from fiction ranges (UK 07700 900xxx, US 555-01xx), example links, invite links containing "example", and @handles, and writes `labels.json` with category, box, and text for each label and the line boxes for OCR scoring. `snipmood-eval` (`evaluate.py`) matches findings to labels by category at IoU 0.5 or more, or 90% coverage, one-to-one, and reports recall, precision, misses, false negative rate, and false positives per image for each category as JSON and Markdown. Tests in `tools`: 25 pass, with mypy strict and ruff clean. `test_evaluate` (Hypothesis IoU and coverage properties, hand-checked scoring cases including wrong category, extras, coverage match, and one-to-one), `test_synth` (deterministic per seed, boxes inside the image and inside their line, every identifier fake by rule over 200 seeds, all 7 categories appear). 1,000 images generated in 54 s (117 MB, not committed). Two samples with boxes overlaid were reviewed by eye. On the 1,000-image set, perfect findings score 1.000 in every category, and dropping phones gives phone recall 0.000 with 1,346 missed.

### SNIP-M5-002: OCR candidate evaluation

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-001, SNIP-M4-005
- Objective: Run the OCR candidates on the reference device against the dataset and choose one.
- Value: Resolves assumption A-5 and moves ADR-0005 to Accepted or records why no candidate fits.
- Scope: Benchmark build type with each candidate. Character error rate, latency, memory, APK size, network behavior without `INTERNET`. Face detection candidates included.
- Out of scope: Shipping integration.
- Modules: `detect` (spike branch), `tools/`
- Guidance: Measure ML Kit as a baseline even if it will not ship.
- Acceptance criteria: Report with numbers for each candidate. ADR-0005 updated.
- Tests: Eval reports stored.
- Security and privacy: Record every candidate's network behavior in [docs/research-and-sources.md](docs/research-and-sources.md#dependency-network-review).
- Done when: project DoD.
- References: [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: Report in [docs/evaluations/ocr-2026-11-21.md](docs/evaluations/ocr-2026-11-21.md), `snipmood-eval` JSON for each engine next to it. New `:ocrbench` Android library (benchmark only, not a dependency of `app`) with `MlKitOcr` and `PaddleOcr` (DB detection postprocess, CTC decode, word boxes) and an instrumented `OcrBenchmark`. `tools/device/run_ocr_bench.sh` streams a dataset into the test app's private storage with `run-as`, because the app cannot read files that `adb push` puts in its external folder (`EACCES`). Models are pinned in `ocrbench/models.lock` and fetched with SHA-256 checks. `snipmood-eval` gains CER for all lines and for lines with Polish letters. Run on `snip36` (API 36 emulator), 200 images, with network permissions and telemetry components removed from the test manifest. The Latin PP-OCRv5 pair: recall 1.000 for email, URL, invite link, and handle, international phones 174 of 174, CER 0.003 on Polish lines, 480 ms median, 264 MB peak PSS. ML Kit: 0.896 to 1.000, CER 0.014, 623 ms. General PP-OCRv5: CER 0.062 on Polish lines. UK national phones score 0 of 94 on every engine because of the matcher region, not OCR. Three findings changed the work. First, `snipmood-synth` had no Polish letters at all, so it was fixed (generator version 2) before the CER numbers meant anything. Second, PP-OCR word boxes cut half a glyph at each end. Third, ONNX Runtime 1.32.0 ships Microsoft 1DS telemetry, and ML Kit ships `datatransport` metrics. Both run without `INTERNET` once their components are removed, recorded in [docs/research-and-sources.md](docs/research-and-sources.md#dependency-network-review). Size estimate for the chosen pair: about 25.5 MB compressed for one arm64 split. ADR-0005 is Accepted. Tests in `tools`: 27 pass, two new for CER (edit distance, split lines joined by position), and the synth line test now picks the line at the label's height, because a repeated fake identifier made it check the wrong line. `./gradlew check` passes. Deviations: measured on the emulator because the reference device is not chosen (SNIP-M0-001), so latency and memory are relative only. Tesseract was not run (JitPack only). Face detection moved to SNIP-M5-007.

### SNIP-M5-003: Deterministic matchers

- Status: DONE
- Priority: P2
- Depends on: SNIP-M2-001
- Objective: Detect emails, phone numbers, URLs, invite links, and handles in recognized text.
- Value: High-risk categories get exact, tested detection.
- Scope: Matchers in `core`, `libphonenumber` validation, text-to-box mapping from OCR word boxes.
- Out of scope: OCR itself.
- Modules: `core`
- Guidance: Verify the ZXing and libphonenumber licenses and record them.
- Acceptance criteria: Text corpus with expected matches passes, including Polish phone formats.
- Tests: T-DET-MATCHERS.
- Security and privacy: Matched text is kept in memory only.
- Done when: project DoD.
- References: [docs/ai-ml-strategy.md](docs/ai-ml-strategy.md#deterministic-versus-probabilistic)
- Evidence: `core/TextMatchers.kt`: `RecognizedWord` and `RecognizedLine` (OCR words with boxes, mapping a character range to the union of the touched word boxes), `SensitiveCategory`, `DetectionConfidence`, and `TextMatchers.find` with email, invite link (Discord, Telegram, WhatsApp, Signal, Messenger, Skype, Zoom), URL (scheme or `www` is HIGH, bare domain plus common TLD is MEDIUM), phone (`libphonenumber` 9.0.44, region PL, `Leniency.POSSIBLE`, HIGH when valid and MEDIUM when only possible), and @handle (not part of an email). Overlaps are resolved by that priority, and trailing punctuation is trimmed. Licenses checked through the GitHub API: libphonenumber and ZXing are both Apache-2.0. Dependency network review and `THIRD_PARTY_NOTICES.md` updated, and checksums regenerated. `TextMatchersTest` 5 of 5. T-DET-MATCHERS corpus: 15 lines with exact expected matches, including the Polish formats `+48 600 700 800`, `600-700-800`, `600 700 800`, and `(22) 123 45 67`, trailing punctuation, and a handle next to an email. 7 ordinary lines (times, years, percentages, a bare `@`, a file name) match nothing. Word-box mapping and confidence levels covered. 5,000 random mixed lines never throw, keep boxes in bounds, and every match text comes from the line. That property first found that `libphonenumber` can split `12:30` into two possible numbers whose boxes overlap. That is harmless for privacy, so the property now checks the real invariant, non-overlapping character ranges. Control: disabling phone search failed 3 tests.

### SNIP-M5-004: Detection module and coverage

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-002, SNIP-M5-003
- Objective: Integrate the chosen OCR and detectors in `detect` and produce `DetectionRun` with coverage.
- Value: Findings appear with honest coverage (INV-4).
- Scope: `detect` module, bundled model with hash lock, `DetectionRun` states, timeouts.
- Out of scope: Review UI.
- Modules: `detect`, `core`
- Guidance: A detector failure produces `Failed` coverage, never an empty finding list. Use the engine chosen in [ADR-0005](docs/adr/0005-local-ai-strategy.md) and port `PaddleOcr` from `:ocrbench`, keeping the half-character word box extension. Remove the ONNX Runtime telemetry provider and call `OrtEnvironment.setTelemetry(false)`. Decide how phone numbers in another country's national format are matched: the evaluation missed all UK national numbers with region PL.
- Acceptance criteria: Coverage correct when a detector throws or times out. Merged manifest still has no permissions and no `ai.onnxruntime.TelemetryInitializer`. `bundletool get-size total` stays under the M5 target.
- Tests: T-DET-COVERAGE, T-SEC-MANIFEST.
- Security and privacy: ADR-0002.
- Done when: project DoD.
- References: [domain.md](domain.md#detectionrun-and-coverage)
- Evidence: Codex, implementation commit `b3e0029`. Local integration preserves the monochrome UI. `TextDetector` runs PaddleOCR and matches email, phone, URL, invite links, and handles. The caller supplies ordered phone regions. The full outer detector bounds cover the first and last word, with half a character plus one decoder step of margin at interior boundaries. The app instrumentation test confirmed full pixel coverage on synthetic text and no findings on ordinary Polish text, 2 of 2 on API 36 with Wi-Fi and mobile data disabled. `./gradlew --offline :detect:testDebugUnitTest :core:test` passed, including 4 detector coverage cases and 5 coverage aggregation cases. `./gradlew --offline check assembleRelease verifyRoborazziDebug` and `./gradlew --offline :app:bundleRelease :app:verifyReleaseManifest` passed. The three assets matched `detect/models.lock` in the debug APK and release AAB. Manifest verification permits only the existing AndroidX signature permission and rejects the ONNX telemetry provider. `bundletool 1.18.3 get-size total --dimensions=ABI` estimates at most 27,062,191 bytes for arm64-v8a and 29,814,611 bytes for the largest split (x86_64), below the 40 MB target. Docs, 27 Python tests, mypy, Ruff lint and format checks, and actionlint passed. `adb shell am instrument -w io.github.michalkonwiak.snipmood.test/androidx.test.runner.AndroidJUnitRunner` passed all 28 app tests on API 36 with networking disabled.

### SNIP-M5-005: Smart Hide review UI

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-004
- Objective: Show findings for accept or reject, with the coverage line.
- Value: Users hide more with less effort, without false reassurance (risk R-2).
- Scope: Finding overlays, accept and reject, accept all high-confidence, coverage messages.
- Out of scope: My Identity.
- Modules: `app`, `core`
- Guidance: Accepting sends `AddRegion` with `FromFinding`.
- Acceptance criteria: Rejected findings never change the export. Copy never says "safe".
- Tests: Compose UI tests, T-SEC-LEAK with accepted findings.
- Security and privacy: INV-4.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#smart-hide-review-post-mvp)
- Evidence: Codex, implementation commit `271f6fa`. The editor scans the local source, projects outlined suggestions through the current crop and rotation, and reports checked, failed, and unchecked categories. Acceptance goes through `AddRegion` with `RegionOrigin.FromFinding`. Bulk acceptance is one undo step. Rejected and unresolved suggestions stay in memory. `./gradlew --offline :app:recordRoborazziDebug :core:test` passed. Compose covers focus navigation, individual acceptance, partial coverage, and retry after timeout. `SmartHideFlowTest` passed on API 36 with networking disabled, then again at 320 dp with a simulated cutout and 200% text. Its exported PNG comparison preserves the rejected email and unaccepted link pixel for pixel, verifies the accepted text is opaque, and checks that the accepted finding ID survives in the document. Docs, 27 Python tests, mypy, and Ruff passed. `./gradlew --offline check assembleRelease verifyRoborazziDebug` passed. The API 36 suite passed all 29 tests via `adb shell am instrument -w io.github.michalkonwiak.snipmood.test/androidx.test.runner.AndroidJUnitRunner` with Wi-Fi and mobile data disabled.

### SNIP-M5-006: My Identity rules

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-005
- Objective: Let users store their own identifiers locally and flag matches.
- Value: Users who share often hide their handles in one tap.
- Scope: Decide encryption per [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md#open-decisions). Rule editor, storage, matcher.
- Out of scope: Sync.
- Modules: `core`, `detect`, `app`
- Guidance: Rules never appear in logs or exports.
- Acceptance criteria: Rule matches flagged in review. Deleting a rule removes it from storage.
- Tests: Unit tests for matching, instrumented test for storage and deletion.
- Security and privacy: Long-lived personal data. Encryption decision recorded.
- Done when: project DoD.
- References: [domain.md](domain.md#privacyrule-my-identity)
- Evidence: Codex, implementation commit `82ae24a`. My Identity adds and edits exact text and handle rules through a local editor. Android Keystore AES-GCM encrypts each atomic write in `noBackupFilesDir`; deleting the last rule removes the file. Smart Hide reuses the existing OCR pass, reports My Identity coverage, and only emits a category and rectangle. `./gradlew --offline :core:test :detect:testDebugUnitTest :app:recordRoborazziDebug` passed, including the three matcher tests. API 36 targeted instrumentation passed the add, edit, restart, match, and delete flow and verified random IVs, authentication failure, and preservation after tampering. Docs, 27 Python tests, mypy, and Ruff passed. Verified the debug APK signature. `./gradlew --offline check assembleRelease verifyRoborazziDebug` passed. The full API 36 suite passed all 32 tests using `adb shell am instrument -w io.github.michalkonwiak.snipmood.test/androidx.test.runner.AndroidJUnitRunner` with Wi-Fi and mobile data disabled.


### SNIP-M5-007: Face and avatar detector evaluation

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-002
- Objective: Measure on-device face and avatar detection candidates and choose one, or record that none fits.
- Value: Avatars and faces are a high-risk category (recall target 0.90) that SNIP-M5-002 did not cover.
- Scope: Candidates that run on ONNX Runtime or LiteRT with open weights, plus ML Kit face detection as a baseline. Recall and false positives on the `AVATAR` labels, latency, memory, size, network behavior without `INTERNET`. Synthetic faces only.
- Out of scope: Shipping integration. Recognizing who a face belongs to.
- Modules: `ocrbench`, `tools/`
- Guidance: Reuse `run_ocr_bench.sh` and `snipmood-eval`. The synthetic avatars are drawn circles, so add generated synthetic faces to `snipmood-synth` first, never real photos.
- Acceptance criteria: Report with numbers for each candidate. ADR-0005 updated with the face decision.
- Tests: Eval reports stored.
- Security and privacy: Record every candidate's network behavior in [docs/research-and-sources.md](docs/research-and-sources.md#dependency-network-review).
- Done when: project DoD.
- References: [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: Report in [docs/evaluations/faces-2026-11-22.md](docs/evaluations/faces-2026-11-22.md), `snipmood-eval` JSON for each engine next to it. New `snipmood-faces` downloads the MIT-licensed SFHQ sample grid (32 synthetic faces) from a pinned commit, checks its SHA-256, and cuts it into faces that are never committed. `snipmood-synth --faces` turns header avatars into face circles (`AVATAR`) and adds photo messages (`FACE`). Without faces its output is byte-identical to version 2, checked on three seeds. `snipmood-eval --alias AVATAR=FACE` lets leftover face findings cover avatar labels. `:ocrbench` gains `FaceBenchmark` with YuNet, UltraFace, and ML Kit face detection, tiled detection, and a 1.6 times square expansion. Run on `snip36` (API 36 emulator), 200 images with 200 avatars and 260 photo faces, network permissions and telemetry removed: YuNet face recall 1.000, avatar 0.980, no false positives, 283 ms median. UltraFace 0.996, 1.000, 0.165 false positives per image from tile-edge boxes, 504 ms. ML Kit 1.000, 0.890, 345 ms. YuNet chosen, ADR-0005 decision 7. Tests in `tools`: 31 pass, including generator face placement and determinism and two alias scoring cases. Deviations: emulator only (SNIP-M0-001), 32 distinct faces only, MediaPipe not measured because it needs LiteRT. Shipping integration is SNIP-M5-009.

### SNIP-M5-008: QR code detector

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-004
- Objective: Propose a cover for readable QR codes in the source image.
- Value: Smart Hide can cover a code without revealing its payload.
- Scope: Local ZXing decoding, source-space bounds, and QR coverage.
- Out of scope: Barcode formats other than QR and review UI.
- Modules: `detect`
- Guidance: Use the detector contract in SNIP-M5-004 and discard decoded payloads.
- Acceptance criteria: A synthetic QR code yields an in-bounds finding that covers the whole code. Decoder failure is reported as failed coverage.
- Tests: Synthetic QR fixture and T-DET-COVERAGE.
- Security and privacy: No payload storage, logging, or network access.
- Done when: project DoD.
- References: [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: `QrDetector` in `detect` finds QR codes with ZXing `core` 3.5.4 (Apache-2.0, no `java.net` reference in the JAR). It uses `MultiDetector` with `TRY_HARDER` and keeps a code only if it decodes. The payload is dropped at once. The cover is the box around the three finder centers and the implied fourth corner, grown by four modules times sqrt(2), so a rotated code is still covered. The app runs it next to `TextDetector`, so QR moves from not checked to checked. Robolectric `QrDetectorTest` 4 of 4: an upright code and a code rotated 30 degrees are covered to the last dark pixel, two codes give two findings that do not overlap, and a blank screen and random noise give nothing. Control: with a zero margin, both cover tests failed. Failure coverage is the existing `SmartHideTest`. `QrDetectorDeviceTest` runs a generated code through `SmartHide` on the device and checks the cover and that the run holds no payload text. Coverage counts in `SmartHideFlowTest` and `IdentityFlowTest` move from 5 and 6 checked to 6 and 7. `IdentityFlowTest` then caught a real defect: with a My Identity rule, the app ran Smart Hide with the text detector alone, which dropped QR. `SmartHide.run` now takes the whole detector list on every run, built in one place in the view model. Local verification on commit `47a4e7d` (GitHub Actions minutes were used up): `./gradlew check assembleRelease verifyRoborazziDebug` passed, docs and 32 tool tests passed, and the full instrumented suite passed 33 of 33 on the `snip36` API 36 emulator. Follow-up 2026-11-22, after the owner reported that styled codes were missed: a battery of 96 styled screenshots from the Python `qrcode` 8.2 library (six module drawers, solid and gradient fills, logos, rounded eyes, and light-on-dark variants) showed the single pass finding 72. All 24 misses were light-on-dark codes. `QrDetector` now runs seven passes and merges covers of the same code: full size, inverted, half size with a global threshold and inverted, a blurred copy with global and hybrid thresholds to merge dot modules, and a quarter-size copy. On the `snip36` emulator it found 96 of 96 and nothing on a blank screen, with at most 225 ms per screenshot. A 48-case sweep of hand-drawn dot modules showed the earlier four passes finding 7, so the blurred passes were added. New tests: a light-on-dark code in Robolectric and a dot-module code on the device. The battery was generated locally and is not committed.

### SNIP-M5-009: Face and avatar detector

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-004, SNIP-M5-007
- Objective: Propose covers for faces and avatars with the detector chosen in SNIP-M5-007.
- Value: Smart Hide covers the highest-risk image category, not only text.
- Scope: YuNet in `detect` behind the `Detector` contract, model in the hash lock, tiled detection, 1.6 times square expansion, `FACE` and `AVATAR` coverage.
- Out of scope: Recognizing who a face belongs to. Review UI changes beyond showing the new category.
- Modules: `detect`
- Guidance: Port `YuNetFace` from `:ocrbench`. A detector failure produces failed coverage for both categories.
- Acceptance criteria: A synthetic face photo and a face avatar each yield a finding that covers the label. Merged manifest unchanged. APK size stays under the M5 target.
- Tests: Synthetic face fixture from `snipmood-faces`, never committed, and T-DET-COVERAGE.
- Security and privacy: No face data stored or logged.
- Done when: project DoD.
- References: [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: `FaceDetector` in `detect` runs YuNet 2023mar (MIT, 0.23 MB, pinned in `detect/models.lock`) in overlapping 640 by 640 tiles of the source scaled to 640 wide, with telemetry off and ORT logs at ERROR. Each face becomes a square cover 1.6 times its longer side. Smart Hide runs it next to OCR and QR through the single detector list from SNIP-M5-008. Deviation: only `FACE` is reported as checked. `AVATAR` stays not checked, because an avatar without a face, such as a logo, is not found, and claiming it checked would imply safety. Faces in avatars are proposed as `FACE`. Tests: `FaceGeometryTest` 3 of 3 (tiles reach both edges with overlap, the cover is a centered and clipped square, NMS keeps the best of overlapping tile hits). `FaceDetectorTest` on the device: an SFHQ face as a 360-pixel photo and another as a 90-pixel round avatar are both covered at 90% or more, with exactly two findings, and a text-only screen has no findings and FACE checked. The SFHQ grid (MIT, synthetic) is fetched by SHA-256 through `app/src/androidTest/fixtures.lock` into the test APK only. Coverage counts in the flow tests move to 7 and 8 checked. Local verification on commit `7a90a56` (GitHub Actions minutes used up): `./gradlew check assembleRelease verifyRoborazziDebug` passed, docs and 32 tool tests passed, and the instrumented suite passed 35 of 35 on the `snip36` API 36 emulator.


### SNIP-M5-010: Ticket and boarding pass barcodes

- Status: DONE
- Priority: P2
- Depends on: SNIP-M5-008
- Objective: Propose covers for the 2D codes on boarding passes, tickets, and parcel labels.
- Value: The owner's boarding pass showed an Aztec code that Smart Hide missed. These codes carry names and booking references.
- Scope: Aztec, PDF417, and Data Matrix through ZXing in `detect`, a `BARCODE` category, and its review label.
- Out of scope: One-dimensional barcodes. Codes that do not decode.
- Modules: `detect`, `core`, `app`
- Guidance: Same contract as `QrDetector`: keep only codes that decode and drop the payload at once.
- Acceptance criteria: A synthetic code of each format, anywhere on a screenshot, yields a cover that holds every dark pixel. QR codes are not reported as `BARCODE`.
- Tests: Robolectric `BarcodeDetectorTest` and `BarcodeGeometryTest`. Device probe recorded below.
- Security and privacy: No payload storage, logging, or network access.
- Done when: project DoD.
- References: [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: Added 2026-11-22 after the owner's report. `BarcodeDetector` uses ZXing readers for Aztec, PDF417, and Data Matrix on the image and its inverse. ZXing's Aztec and Data Matrix detectors start from the middle of the image, so a code elsewhere is missed. Aztec codes are therefore located by their bullseye (nine alternating runs across a row and down a column, the inner seven of equal length), and the reader gets a crop centered there. Data Matrix is searched in square windows of the full and half width. PDF417 is read from the whole image. The cover is the box around ZXing's points, grown by 15% of its longer side. Tests: `BarcodeDetectorTest` 5 of 5 (Aztec, PDF417, Data Matrix, light-on-dark Aztec, and QR or blank give nothing) and `BarcodeGeometryTest` 3 of 3. Writing them found two defects: a crop clipped at the image edge moved the bullseye off center, and a bullseye whose outer ring merges with a data module was rejected. Device probe on `snip36`, with codes on a blue card at three positions and modules of 3, 4, and 6 pixels: Aztec 9 of 9, PDF417 7 of 9 (misses at 6-pixel modules), and Data Matrix 3 of 9 (only 6-pixel modules), at most 0.5 s per screenshot. None of the 96 styled QR screenshots was reported as `BARCODE`. Known gaps: small Data Matrix codes and some large-module PDF417 codes. The owner's screenshot was a 484 by 1006 capture of the review screen, too small to decode, so it was not used as evidence. Coverage counts in the flow tests and the review golden move by one category. Local verification (GitHub Actions minutes used up): instrumented suite 36 of 36 on `snip36` at `e5aaad2`, then `./gradlew check assembleRelease verifyRoborazziDebug` at `1bc97a0` after the golden was re-recorded and reviewed. Docs and 32 tool tests passed.

### SNIP-M5-011: Avatar shape detector

- Status: DONE
- Priority: P1
- Depends on: SNIP-M5-009
- Objective: Find round profile pictures by shape, including those with no face and those too small for a face model.
- Value: On the owner's Messenger screenshot Smart Hide found one face among more than a dozen avatars.
- Scope: `AvatarLocator` in `core`, `AvatarDetector` in `detect`, `AVATAR` coverage.
- Out of scope: Square avatars and overlapping group avatars.
- Modules: `core`, `detect`, `app`
- Guidance: Tune on synthetic shapes; check on the owner's screenshot only on the local emulator.
- Acceptance criteria: Photo, silhouette, and read-receipt avatars are found; hollow letters, bubbles, and input-field icons are not.
- Tests: `AvatarLocatorTest`, flow tests.
- Security and privacy: Shapes only; no pixels are kept.
- Done when: project DoD.
- References: [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: `AvatarLocator` groups pixels that differ from the page color into connected regions and keeps those 3% to 16% of the width, about square, filled to 66% to 88% of their box as a disk is, with empty corners, a filled middle, and outside the bottom 8% input band. `AvatarDetector` grows each region by a few pixels into an `AVATAR` finding, so `AVATAR` now counts as checked. A Python prototype on the owner's screenshot, run locally, first also caught round letters of the header title and the input field's plus icon; the size floor, the filled-middle rule, and the input band removed them. On the local `snip36` emulator Smart Hide then found 13 avatars and 1 face on that screenshot, where it had found 1 face. It misses the header's overlapping group avatar and one tiny dark read receipt. `AvatarLocatorTest` 2 of 2 (photo, silhouette, and receipt avatars found; a hollow letter, a bubble, and an input icon not). Coverage counts in the flow tests move by one checked category. The owner's screenshot was never committed. Local verification at `be70cbb` (GitHub Actions minutes used up): `./gradlew check assembleRelease verifyRoborazziDebug`, docs, and tools passed, and the instrumented suite passed 39 of 39 on `snip36` after a first run lost its emulator to low memory.
---

## M6: Security and public beta

### SNIP-M6-001: Device matrix run

- Status: BLOCKED
- Priority: P0
- Depends on: SNIP-M4-006
- Objective: Run the E2E and security suites on every row of the device matrix, including physical devices.
- Value: Confirms behavior on real phones (risk R-10).
- Scope: Rows E1 to E4 and P1 to P3. Background and foreground transitions. Manual checks from [docs/privacy-security.md](docs/privacy-security.md#controls-that-tests-check-automatically): `bmgr` backup check on P3, recent-apps thumbnail with `FLAG_SECURE` on and off, clipboard untouched after a full flow, device security patch level recorded, and issue templates and user-facing copy reviewed against the allowed claims.
- Out of scope: Performance (SNIP-M6-002).
- Modules: none
- Guidance: Record device model and build for every run.
- Acceptance criteria: All suites pass on all rows, or failures are filed as tasks.
- Tests: As listed in [docs/testing-strategy.md](docs/testing-strategy.md#device-matrix).
- Security and privacy: Threat 7.
- Done when: project DoD.
- References: [docs/testing-strategy.md](docs/testing-strategy.md#device-matrix)
- Evidence: BLOCKED on rows P1 to P3, which need physical phones, and on the `bmgr` check on P3 and the recent-apps check by eye. Emulator rows E1 to E4 are done with `tools/device/run_matrix.sh`, the whole suite in portrait and landscape, 0 failures: API 28 (720 by 1280, 320 dpi, 2 GB, patch 2018-08-05) 50 and 50 tests, API 31 (1080 by 2340, 440 dpi, 4 GB, 2022-10-01) 53 and 53, API 34 (same screen, 2023-09-05) 54 and 54, API 36 (1440 by 3120, 560 dpi, 2025-07-05) 54 and 54. Rows differ by tests that need a newer API. E4 ran with 4 GB, not 8, because the host has 14 GB. API 31 and 34 are the `aosp_atd` images. `./gradlew check assembleRelease verifyRoborazziDebug` exit 0. `ImageSizesTest` covers the five sizes with the app in the background while editing and exporting. Defects found and fixed: an export running when the app left the screen could have its file deleted while Share was offered, and is now cancelled as ux-flows says; the trash of a short canvas covered most of its lower half, and is now smaller. Tests that assumed a tall window, and one that compared whole-second file times, were fixed. On API 36 `bmgr backupnow` answered "Backup is not allowed", and a screenshot of the app was a single black color with `FLAG_SECURE` on. The app calls no clipboard API (source search). Copy review: privacy claim 5 left out edits kept for later and is corrected. Issue templates and SECURITY.md do not exist yet. Later finding (2026-11-26): `run_matrix.sh` restored the size and density but not the rotation, and a stopped run restored nothing, so `snip36` stayed locked in landscape and the suites of SNIP-M11-004 to SNIP-M12-007 ran there with one failure, `RealTouchEditorTest.aCoverHeldAgainstTheEdgeWhileZoomedInScrollsTheView`. The script now restores rotation too. In portrait the case passes 3 of 3 and the suite 58 of 58. In landscape at 2340 by 1080 it still fails: its first drag misses the cover, likely because the zoomed image is narrower than the window and is centered again, which moves the point the test computes. Not proven, and not in the matrix, which ran landscape at 1440 by 3120.

### SNIP-M6-002: Benchmarks and performance validation

- Status: TODO
- Priority: P0
- Depends on: SNIP-M4-005
- Objective: Add the Macrobenchmark module and validate every MVP target.
- Value: Performance targets become measured facts.
- Scope: `:benchmark` module, `benchmark` build type, trace sections, startup, frame timing, export timing, APK size.
- Out of scope: Detection benchmarks (SNIP-M5-002).
- Modules: `benchmark`, `app`
- Guidance: Follow [docs/performance.md](docs/performance.md#how-to-measure).
- Acceptance criteria: Every MVP target in [docs/performance.md](docs/performance.md#targets) marked validated or failed with a follow-up task.
- Tests: Benchmark results in evidence.
- Security and privacy: The benchmark build type is never published.
- Done when: project DoD.
- References: [docs/performance.md](docs/performance.md)
- Evidence: pending

### SNIP-M6-003: Accessibility audit

- Status: TODO
- Priority: P0
- Depends on: SNIP-M4-001
- Objective: Check every screen against the accessibility expectations.
- Value: The app is usable with TalkBack, large fonts, and switch access (NFR-A11Y-1).
- Scope: Accessibility Scanner, TalkBack walkthrough, 200% font scale, contrast check.
- Out of scope: New features.
- Modules: `app`
- Guidance: File each finding as a task or fix it within this task if small.
- Acceptance criteria: No Accessibility Scanner errors. Main flow completes with TalkBack.
- Tests: Compose accessibility checks enabled in UI tests.
- Security and privacy: none
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#accessibility)
- Evidence: pending

### SNIP-M6-004: Usability test

- Status: TODO
- Priority: P0
- Owner task: yes
- Depends on: SNIP-M4-005
- Objective: Test the full flow with at least 5 people in the target age range.
- Value: Checks MVP success criterion 1 and assumptions A-1, A-2, and A-6.
- Scope: Moderated sessions with synthetic screenshots. Time to share. Notes on `FLAG_SECURE` default (risk R-12).
- Out of scope: Real user content.
- Modules: none
- Guidance: Consent per [docs/legal-compliance.md](docs/legal-compliance.md#use-by-minors).
- Acceptance criteria: Results recorded, assumptions updated, follow-up tasks filed.
- Tests: none
- Security and privacy: No participant data stored beyond anonymous notes.
- Done when: project DoD.
- References: [docs/product.md](docs/product.md#mvp-success-criteria)
- Evidence: pending

### SNIP-M6-005: Legal review

- Status: BLOCKED
- Priority: P0
- Owner task: yes
- Depends on: SNIP-M4-001
- Objective: Get a qualified Polish or EU lawyer to review the items in [docs/legal-compliance.md](docs/legal-compliance.md#items-for-a-lawyer-before-public-release).
- Value: Release does not rest on unverified legal assumptions (risk R-3).
- Scope: The six listed items, first-run copy, store listing draft.
- Out of scope: Commercial terms.
- Modules: none
- Guidance: Provide the lawyer with the docs, not a summary.
- Acceptance criteria: Each item has a recorded answer. Docs updated.
- Tests: none
- Security and privacy: none
- Done when: project DoD.
- References: [docs/legal-compliance.md](docs/legal-compliance.md)
- Evidence: will not be done. The owner decided to release without a lawyer, and [ADR-0013](docs/adr/0013-release-without-legal-review.md) closes each item with a product decision.

### SNIP-M6-006: Google Play readiness

- Status: TODO
- Priority: P0
- Depends on: SNIP-M6-001
- Objective: Prepare the Play listing, privacy policy, Data safety form, and release signing.
- Value: The app can be published.
- Scope: Privacy policy page, Data safety answers, target audience 18 and older, listing copy within allowed claims, signing key outside the repo, release workflow.
- Out of scope: Marketing.
- Modules: `.github/workflows/`, docs
- Guidance: Every listing claim must map to a claim in [docs/privacy-security.md](docs/privacy-security.md#security-claims).
- Acceptance criteria: Internal testing track build uploaded. Data safety answers reviewed against the final dependency list.
- Tests: Release build passes all CI gates.
- Security and privacy: Signing key handling.
- Done when: project DoD.
- References: [docs/legal-compliance.md](docs/legal-compliance.md#google-play-requirements)
- Evidence: in part. Drafts are ready in [docs/play](docs/play/privacy-policy.md): the privacy policy in English and Polish, the Data safety and other Play Console answers, and the listing in both languages within the five claims and with no other company named. Still to do: a public address for the policy (the repository is private), the Play developer account and the non-trader declaration (owner), the upload key outside the repository, the release workflow, and an internal testing upload.

### SNIP-M6-007: Open-source release preparation

- Status: TODO
- Priority: P1
- Depends on: SNIP-M0-007, SNIP-M6-002
- Objective: Audit notices and licenses, and check build reproducibility.
- Value: The public release is auditable and legally clean.
- Scope: `THIRD_PARTY_NOTICES.md` audit against the license report, reproducible build check (build twice, compare), changelog for `0.1.0`.
- Out of scope: F-Droid submission.
- Modules: root
- Guidance: Record the reproducibility result even if builds differ.
- Acceptance criteria: Every dependency, model, font, and asset is listed with its license.
- Tests: License report, reproducibility comparison.
- Security and privacy: Supply-chain review.
- Done when: project DoD.
- References: [docs/open-source.md](docs/open-source.md)
- Evidence: pending

### SNIP-M6-008: Adaptive app layout

- Status: DONE
- Priority: P0
- Depends on: SNIP-M4-005
- Objective: Keep text and controls usable around display cutouts, system bars, and the keyboard.
- Value: Import, edit, and export work on compact phones and in landscape.
- Scope: Safe area, adaptive app and workspace layout, and light and dark presentation.
- Out of scope: Smart Hide, changes to editing or export behavior, and the full accessibility audit.
- Modules: `app`
- Guidance: Apply the system safe area once. Keep the image visible while controls scroll.
- Acceptance criteria: Onboarding clears a simulated cutout. The editor canvas and export actions stay accessible on a small screen with enlarged text.
- Tests: Compose UI, Roborazzi, and the API 36 emulator.
- Security and privacy: Synthetic fixtures only. No new permissions.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#accessibility)
- Evidence: Codex, implementation commit `6e95c33`. On API 36 with the stock cutout overlay, the previous onboarding heading started at 66 px with a 136 px top inset. The new heading clears both top and side insets. With `adb shell wm size 880x1670` and `adb shell settings put system font_scale 2.0` (320 dp wide), `adb shell am instrument -w` ran `FirstRunTest#onboardingHeadingStaysOutsideSystemBarsAndCutouts` and `DrawAndExportTest#styleAndExportControlsRemainReachable`; both passed. Both also passed in dark landscape at 200% text. `./gradlew --offline check assembleRelease verifyRoborazziDebug` passed, as did `uv run --offline --locked check-docs`, `pytest`, `mypy`, and both Ruff checks in `tools`. Verified the debug APK signature and the permission list. `./gradlew --offline :app:api36DebugAndroidTest -Pandroid.testoptions.manageddevices.emulator.gpu=swiftshader_indirect` passed all 26 tests.

### SNIP-M6-009: Minimal monochrome interface

- Status: DONE
- Priority: P0
- Depends on: SNIP-M6-008
- Objective: Reduce visual clutter across import, editing, and export.
- Value: The screenshot and the next action are easy to find.
- Scope: App palette, typography, layout hierarchy, and control treatment.
- Out of scope: Image rendering, Smart Hide, and new editing features.
- Modules: `app`
- Guidance: Use a black background, white primary actions, and plain navigation. Reserve color for the screenshot, image tools, and errors.
- Acceptance criteria: Home, onboarding, editor, and export use the black palette. The cutout and compact-layout regression tests still pass.
- Tests: Roborazzi, Compose tests, API 36 emulator.
- Security and privacy: Synthetic fixtures only. No new permissions.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#accessibility)
- Evidence: Codex, implementation commit `81ac885`. `./gradlew --offline :app:assembleDebug :app:assembleDebugAndroidTest :app:recordRoborazziDebug` and `./gradlew --offline check assembleRelease verifyRoborazziDebug` passed. Reviewed four Roborazzi snapshots and checked that the background pixel at (1, 1) is black in each. `adb shell am instrument -w` with the cutout overlay and 200% font scaling passed all four `FirstRunTest` cases and `DrawAndExportTest#styleAndExportControlsRemainReachable` at 320 dp. The two layout regressions passed again in landscape. Verified the debug APK signature and permissions. In `tools`, `uv run --offline --locked` passed `pytest`, `mypy`, `ruff check .`, and `ruff format --check .`. The docs checker passed. The full suite passed all 26 tests on API 36 with `adb shell am instrument -w io.github.michalkonwiak.snipmood.test/androidx.test.runner.AndroidJUnitRunner`.

### SNIP-M6-010: Adaptive monochrome themes

- Status: DONE
- Priority: P0
- Depends on: SNIP-M6-009, SNIP-M5-005
- Objective: Give users a persistent choice of light or dark and improve the import and editor hierarchy.
- Value: Users can discover the next action and keep their place while editing at any window size.
- Scope: Appearance control, navigation chrome, home hierarchy, and adaptive tool navigation.
- Out of scope: New editing features and image-rendering changes.
- Modules: `app`
- Guidance: Keep both themes grayscale and retain a distinct background around the preview.
- Acceptance criteria: Both appearances survive a restart. Appearance can change during an edit. Primary actions and tools remain reachable at 320 dp with a cutout and 200% text.
- Tests: Compose, Roborazzi, and API 36 instrumentation.
- Security and privacy: Synthetic fixtures only. No new permissions.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#visual-hierarchy)
- Evidence: Codex, commits `bc1ae67` and `d766a32`. The appearance button switches between grayscale palettes in one tap and updates the system bar icons. `AppearanceFlowTest` verifies both settings after a fresh activity launch and preserves the selected cover during a switch. `DrawAndExportTest#styleAndExportControlsRemainReachable` verifies that More style options scrolls the panel and that the Style tab stays visible. The focused API 36 suite passed at 320 dp with 200% text and a simulated notch and again in short landscape at 200% text. Roborazzi captures both Home and editor palettes, including a 680 by 320 dp check that tools sit beside the preview. `./gradlew --offline check assembleRelease verifyRoborazziDebug` and `./gradlew --offline :app:assembleDebugAndroidTest :app:lintDebug` passed. Verified debug APK signature and permissions. Docs, 27 Python tests, mypy, and Ruff passed. The full suite passed 30 of 30 on API 36 via `adb shell am instrument -w io.github.michalkonwiak.snipmood.test/androidx.test.runner.AndroidJUnitRunner`.

---

## M7: Neutral rebuild

The owner's request of 2026-11-22: keep only the content of a chat or feed screenshot and present it in a layout that does not reveal the platform ([ADR-0007](docs/adr/0007-neutral-rebuild.md)).

### SNIP-M7-001: Chat reader

- Status: DONE
- Priority: P1
- Depends on: SNIP-M5-004
- Objective: Turn OCR lines with positions and background colors into an ordered transcript of messages and separators.
- Value: The foundation of rebuild mode, measurable without any UI.
- Scope: `Transcript`, `TranscriptItem`, `Side`, `ChatLine`, and a pure `ChatReader` in `core`. `snipmood-synth` records each chat's true messages and the background behind each line, and writes a small line fixture for tests.
- Out of scope: OCR, rendering, UI.
- Modules: `core`, `tools/`
- Guidance: Follow domain.md. Keep the recognized text unchanged.
- Acceptance criteria: On synthetic chats with true line positions, the reader recovers every message with its side and text.
- Tests: JVM tests on the generated fixture and hand-built edge cases.
- Security and privacy: The fixture is synthetic text only.
- Done when: project DoD.
- References: [ADR-0007](docs/adr/0007-neutral-rebuild.md)
- Evidence: `Transcript`, `TranscriptItem`, `Side`, `ChatLine`, and `ChatReader` in `core` (`Transcript.kt`), following domain.md. The reader drops lines in the top 9% and bottom 5% as app chrome, treats short lines centered with free side margins as separators, assigns sides by line center, and joins consecutive lines of one side with the same background and a gap under 0.8 line heights. `snipmood-synth` now records each line's background, the chat's true messages with sides, and the clock and header as chrome. Its images, labels, and lines are byte-identical to the previous version on three seeds. `snipmood-synth OUT --chat-fixture --count 40 --seed 9000` wrote `core/src/test/resources/chat-fixture.json` (169 KB, text only). `ChatReaderTest` 4 of 4: all 40 synthetic chats read back to their true messages, multi-line bubbles join while a gap or a new color splits them, a centered date is a separator and the header and input field are dropped, and a long line from the left edge stays a message. The first run read chat 17 wrong: its last bubble sat inside a 7% bottom band, so the band became 5%. Limit: the fixture uses exact line boxes. How real OCR splits lines is checked in SNIP-M7-003.

### SNIP-M7-002: Neutral chat renderer

- Status: DONE
- Priority: P1
- Depends on: SNIP-M7-001
- Objective: Draw a transcript as a neutral chat image in Snipmood's own style.
- Value: The visible result of rebuild mode.
- Scope: A renderer in `render` that draws messages, separators, speaker labels, and optional initials avatars in the bundled font, at 1080 pixels wide.
- Out of scope: Images inside messages, group chats.
- Modules: `render`
- Guidance: The style must not copy any chat app. Monochrome bubbles, generous spacing, the app's own font.
- Acceptance criteria: Long, short, and Polish messages wrap inside their bubbles. Golden images reviewed by eye.
- Tests: Roborazzi or Robolectric goldens.
- Security and privacy: The renderer reads only the transcript.
- Done when: project DoD.
- References: [ADR-0007](docs/adr/0007-neutral-rebuild.md)
- Evidence: `TranscriptRenderer` in `render` draws a `Transcript` 1080 pixels wide, as tall as the conversation up to 20,000 pixels: plain background, white bordered bubbles on the left and near-black ones on the right (inverted in the dark option), the bundled Atkinson font, a "Person A" label at the start of each incoming run and an initials circle at its end. Separators are hidden unless `RebuildOptions.showSeparators` is set. It reads only the transcript. `TranscriptRendererTest` 4 of 4 (text inside every bubble, sides at their edges, bubbles under 70% of the width and in order, a long Polish message wraps, the bitmap fits the conversation, separators hidden by default, ink present in every bubble). Goldens `RebuildChatLight.png` and `RebuildChatDark.png` were reviewed by eye. The review changed the avatar initial from the first letter of "Person A" to the last word's, so it reads "A".

### SNIP-M7-003: Rebuild flow

- Status: DONE
- Priority: P1
- Depends on: SNIP-M7-001, SNIP-M7-002
- Objective: Let the user rebuild the open screenshot as a neutral chat, after reviewing the transcript.
- Value: The feature end to end.
- Scope: A scanner in `detect` that returns lines with background colors, an editor action, a review screen (edit text, swap side, remove item, show times), and a new session source from the rendered image.
- Out of scope: Feed posts.
- Modules: `detect`, `app`
- Guidance: The rebuilt image replaces the session source through the session store. Undo returns to the original.
- Acceptance criteria: A synthetic chat screenshot rebuilds into an image whose text matches the reviewed transcript, and exporting it works.
- Tests: Instrumented flow test on a synthetic chat. T-SEC-LOGS still passes.
- Security and privacy: No transcript text is logged or persisted beyond the session.
- Done when: project DoD.
- References: [ADR-0007](docs/adr/0007-neutral-rebuild.md)
- Evidence: `ChatScanner` in `detect` runs the bundled OCR and gives each line the most common color in a thin ring around it. `MainViewModel` adds `RebuildState` (closed, reading, review, failed) with `startRebuild`, `editRebuild` (redraws the preview in the background), `applyRebuild`, and `closeRebuild`. `RebuildScreen` shows the preview, the explanation, the name, the date and dark switches, and each item with side swap, text field, and Remove. Applying renders the transcript to PNG and opens it through `openGeneratedSession`, which writes it with the session store, and the previous session is deleted. `SafeLog` gains `REBUILD_READ` and `REBUILD_APPLIED`, with item counts only. `RebuildFlowTest` on `snip36` (API 36), with a new synthetic `chat.png` from `FixtureProvider` that has a colored header with a made-up name, a date, four alternating bubbles, and an input hint: the review lists two Them and two Me messages with the right text, the header name is absent, and applying opens a 1080-pixel-wide source with the neutral background while the original session directory is removed. Emulator screenshots of the review and the editor were checked by eye: the date was read as a separator and hidden, and the input hint was dropped. Deviation from scope: there is no undo after applying, because the app keeps one session. Cancel returns to the original, and the review shows the exact result first. The extra button first wrapped Export onto a second row on phones, so the editor's top bar was restructured: Close, the appearance toggle, and Export stay in one row with Export in the top right, and the whole-image tools (Smart Hide, Rebuild chat) sit in their own sideways-scrolling row below. Windows 600 dp or wider keep everything in the top row. The editor goldens were re-recorded and reviewed. Local verification at `8727f01` (GitHub Actions minutes used up): `./gradlew check assembleRelease verifyRoborazziDebug`, docs, and 32 tool tests passed, and the instrumented suite passed 37 of 37 on `snip36` (API 36). An earlier run had no result because the emulator was killed for lack of memory while two Gradle builds ran, so the suite was run again alone.

### SNIP-M7-004: Feed post rebuild

- Status: DONE
- Priority: P2
- Depends on: SNIP-M7-003
- Objective: Rebuild a feed post screenshot as a neutral card with the post's media and caption.
- Value: Covers the owner's Instagram example.
- Scope: Find the largest image region and the caption lines, crop the media, and draw a neutral card.
- Out of scope: Video, carousels, comments.
- Modules: `core`, `detect`, `render`, `app`
- Guidance: The media crop is the only part of the original that reaches the output, and the user sees it before export.
- Acceptance criteria: A synthetic feed screenshot rebuilds into a card with the media and caption and none of the surrounding interface.
- Tests: Synthetic feed fixtures and goldens.
- Security and privacy: Smart Hide runs on the result as usual.
- Done when: project DoD.
- References: [ADR-0007](docs/adr/0007-neutral-rebuild.md)
- Evidence: `MediaLocator` and `FeedReader` with `FeedPost` in `core`, `PostCardRenderer` in `render`, and a Post mode in Rebuild. `MediaLocator` finds the tallest band of rows that nearly all differ from the page color: 3 of 3 JVM tests (feed media found and text not, a bubble chat gives none, a framed photo keeps its margins), and 30 of 30 synthetic feed screenshots within 3 pixels in a one-off probe. `FeedReader` keeps caption lines below the media that are not counters, comment links, times, or letterless icon noise, and drops a leading word that appears in the header: 5 of 5 tests, including 30 synthetic posts from the new `snipmood-feedsynth` (a made-up feed app, Polish and English chrome). Tests found three defects: a caption line starting with "see" was dropped as chrome, the app bar title was taken for the author, and on the device the action icons read as "00" and the avatar as a letter next to the name. `PostCardRenderer` draws a card with an optional name and initial, the media with rounded corners at its aspect ratio (at most 1,600 pixels tall), and the caption: 2 of 2 tests and two reviewed goldens. Rebuild now reads every screenshot both ways and opens as Post when the media covers at least 20% of it, with Chat and Post buttons to switch. The editor button became "Rebuild". `RebuildFlowTest` 2 of 2 on `snip36`: the chat case still passes, and a synthetic post fixture rebuilds into a card whose caption has no author, likes, comments, or time, with the media kept and the original session removed. Emulator screenshots of the review and the result were checked by eye, which led to hiding the name field while the name is switched off. Tools: 34 tests including two for the feed generator. Local verification at `7bdaa2d` (GitHub Actions minutes used up): `./gradlew check assembleRelease verifyRoborazziDebug`, docs, and tools passed, and the instrumented suite passed 38 of 38 on `snip36` (API 36).
---

---

## M8: Rebuild for real conversations

Extends rebuild mode ([ADR-0007](docs/adr/0007-neutral-rebuild.md)) to the conversations people actually share: group chats and conversations longer than one screen.

### SNIP-M8-001: Group chat speakers

- Status: DONE
- Priority: P1
- Depends on: SNIP-M7-004
- Objective: Read the name labels of group chats and keep each speaker apart, under an anonymous name.
- Value: Group chats are a large share of shared screenshots, and two sides lose who said what.
- Scope: `ChatReader` treats a short page-colored line just above an incoming bubble as a speaker label. Incoming messages carry a speaker index in order of appearance. The renderer shows "Person A", "Person B", and so on, with a distinct initial for each. The review lets the user rename each speaker and reassign a message. `snipmood-synth` gains group chats.
- Out of scope: Recognizing the same person across screenshots.
- Modules: `core`, `render`, `app`, `tools/`
- Guidance: Names read from the screenshot are only used to tell speakers apart. They are never shown or stored.
- Acceptance criteria: Synthetic group chats read back with every message assigned to the right speaker, and no name from the screenshot appears in the transcript.
- Tests: Fixture tests, renderer tests, golden, flow test.
- Security and privacy: Speaker labels are dropped after grouping.
- Done when: project DoD.
- References: [ADR-0007](docs/adr/0007-neutral-rebuild.md)
- Evidence: `TranscriptItem.Message` gains a `speaker` index. `ChatReader` treats a short incoming line (at most four words, no taller than the line below) on another background, right above an incoming bubble, as a speaker's name: it numbers speakers in order of appearance and drops the name. `snipmood-synth --group` draws group chats with two to four speakers and name labels, while its other output stays the same. `ChatReaderTest` 5 of 5, including 30 synthetic group chats read back with the right speaker for every message and no name in the transcript. The first attempts failed on height and gap rules that ink-tight boxes break, and the rules were relaxed to what the fixture shows. `RebuildOptions` gains `speakerNames` and `nameOf`, defaulting to Person A, B, C. The renderer starts a new run at each change of speaker, with that speaker's name and initial: `TranscriptRendererTest` 5 of 5 and the reviewed golden `RebuildGroupLight.png`. The review lists a name field per speaker when there are several, and each message button walks through the speakers and Me. `RebuildFlowTest` 3 of 3 on `snip36`, adding a synthetic group chat: Person A and Person B are kept apart and no screenshot name appears. On the device this exposed that `ChatScanner` sampled the background outside the OCR box, which lands on the page because the box nearly reaches the bubble edge, so it now takes the most common color inside the box. Local verification at `bb82856` (GitHub Actions minutes used up): `./gradlew check assembleRelease verifyRoborazziDebug`, docs, and tools passed, and the instrumented suite passed 39 of 39 on `snip36`.

### SNIP-M8-002: One conversation from several screenshots

- Status: BLOCKED
- Priority: P1
- Depends on: SNIP-M8-001
- Objective: Rebuild a conversation that spans several screenshots as one image.
- Value: Most conversations worth sharing are longer than one screen.
- Scope: Pick several images in the photo picker, read each, and join the transcripts in order, dropping messages repeated where screenshots overlap.
- Out of scope: Reordering screenshots automatically.
- Modules: `core`, `app`
- Guidance: The overlap rule lives in `core` as a pure function.
- Acceptance criteria: Three overlapping synthetic screenshots of one chat rebuild into the full conversation once.
- Tests: JVM tests for the join, flow test with several images.
- Security and privacy: All screenshots are copied into the one session and deleted with it.
- Done when: project DoD.
- References: [ADR-0007](docs/adr/0007-neutral-rebuild.md)
- Evidence: Will not be done. Rebuild was removed ([ADR-0011](docs/adr/0011-no-drawn-conversations.md)). Nothing unblocks it.

### SNIP-M8-003: Rebuild on real chat layouts

- Status: DONE
- Priority: P0
- Depends on: SNIP-M8-001
- Objective: Read real chat screenshots correctly: group chats whose first name scrolled away, read receipts, reactions, input fields, and long incoming lines.
- Value: The owner's Messenger group chat screenshot was misread: bubbles went to the wrong person.
- Scope: `ChatReader` rules and `snipmood-synth` realism. No UI change.
- Out of scope: Square avatars, chats with no bubbles.
- Modules: `core`, `tools/`
- Guidance: Reproduce each failure with synthetic data before fixing it. The owner's screenshot is used only on the local emulator and is never committed.
- Acceptance criteria: The owner's screenshot reads into the right speakers, separators, and texts, and the synthetic fixtures still read exactly.
- Tests: `ChatReaderTest` and the flow tests.
- Security and privacy: The owner's screenshot holds real names and faces; it stays out of the repository.
- Done when: project DoD.
- References: [ADR-0007](docs/adr/0007-neutral-rebuild.md)
- Evidence: Diagnosed on the owner's Messenger screenshot (dark, group, 465 by 1006), run only on the local `snip36` emulator through a temporary probe that was deleted before commit. Four defects: the speaker before the first visible name label got index 0, which the first label then reused, so two people merged; read receipt avatars and the reaction count read as "0", "9", and "." and became my messages; the input field placeholder "Aa" sat at 92.6% of the height, above the 5% bottom band, and became a separator; and the side came from the line's middle, which a long incoming line can pass. Fixes in `ChatReader`: a message before any name gets its own unnamed speaker, lines need two letters or digits, the bottom band is 9% like the top band, and the side is the one with the smaller free margin. `snipmood-synth` version 4 draws an input field with a placeholder above the navigation area, so the synthetic chats exercise the bottom band; both fixtures were regenerated. `ChatReaderTest` 6 of 6, with a new case built from the four defects, and all 40 chats and 30 group chats still read exactly. On the owner's screenshot the reader now gives Person A, B, C, D in the right places, the three times as separators, and no stray item. The one remaining difference is OCR reading "w 3" as "w3". Local verification at `f1835e3` (GitHub Actions minutes used up): `./gradlew check assembleRelease verifyRoborazziDebug`, docs, and tools passed, and the instrumented suite passed 39 of 39 on `snip36`.

### SNIP-M8-004: Chats over a wallpaper

- Status: DONE
- Priority: P0
- Depends on: SNIP-M8-003
- Objective: Read and cover chats whose theme is a photo or a gradient.
- Value: On the owner's themed group chat Smart Hide missed most avatars and Rebuild took the wallpaper for a post.
- Scope: `RimLocator`, `BubbleLocator`, `LineGround`, the wallpaper paths of `ScreenClassifier`, `ChatReader`, and `AvatarDetector`.
- Out of scope: Mirrored and tablet layouts, large emoji and pictures inside messages, square avatars, names read differently by OCR each time.
- Modules: `core`, `detect`, `app`
- Guidance: Flat pages keep their rules. The owner's screenshot is used only on the local emulator and never committed or sent.
- Acceptance criteria: The owner's screenshot reads into the right speakers and messages and every avatar is covered. Synthetic themed chats do too, and notifications, lists, and photos are not chats.
- Tests: `WallpaperChatTest` in `core` and on the device.
- Security and privacy: No pixels or text are kept or logged. A cover holds both detections of one avatar.
- Done when: project DoD.
- References: [ADR-0008](docs/adr/0008-screen-kinds.md), [domain.md](domain.md)
- Evidence: Before, on the owner's screenshot, run only on the local `snip36` emulator through a probe that was never committed: 2 faces and 4 avatars, and the wallpaper read as a post (POST 0.78 against CHAT 0.64). After, at 465 and 1080 pixels wide: 12 of 12 avatars, no false one, CHAT, and every text message with the right speaker. The large emoji is left out. Synthetic seeds 45 to 54, not used while the rules were made: 1416 of 1440 avatars covered to 90%, 0 extra, CHAT 120 of 120, and 120 exact transcripts. The layout of these chats does not vary with the seed, so they measure the wallpaper and not other apps. GPT-6.2-sol designed and reviewed the change without the screenshot and rated the reviewed commit 6 of 10. Its findings on lost messages, smaller covers, long captures, and flat chats with pictures were fixed with tests, and no second review was made. Mirrored and tablet layouts were left out. The rim search takes about 2 s on the emulator in a debug build. Local verification of this change (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 35 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 56 tests, 0 failures. Not run on a physical phone.

---

## M9: Universal rebuild

Rebuild recognizes the kind of screen and has a sensible result for every screenshot ([ADR-0008](docs/adr/0008-screen-kinds.md)).

### SNIP-M9-001: Screen kinds and the text reading

- Status: DONE
- Priority: P1
- Depends on: SNIP-M8-003
- Objective: Score each screenshot as chat, post, or text, rebuild text screens as a neutral card, and let the review switch kinds.
- Value: A home screen, settings page, or article no longer turns into a fake conversation.
- Scope: `ScreenKind`, `ScreenClassifier`, `DocumentReader` with `TextBlock`, a text card renderer, the review's kind buttons, and a synthetic text-screen generator.
- Out of scope: Home screen grids (SNIP-M9-002).
- Modules: `core`, `render`, `app`, `tools/`
- Guidance: Measure the classifier on synthetic chats, feeds, and text screens before tuning it.
- Acceptance criteria: Synthetic chats, posts, and text screens are classified right, and a text screen rebuilds into its headings and paragraphs in order.
- Tests: JVM tests on fixtures, renderer goldens, flow test.
- Security and privacy: Same as rebuild: nothing leaves the device, and only reviewed text is drawn.
- Done when: project DoD.
- References: [ADR-0008](docs/adr/0008-screen-kinds.md)
- Evidence: `ScreenKind`, `ScreenClassifier`, `DocumentReader`, and `TextBlock` in `core` (`Screen.kt`), with the page color now shared through `Pixels.pageColor`. The classifier scores a chat by the share of lines on bubbles that differ from the page times a conversation factor (lines on both sides, or a speaker name above a bubble), a post by the media share, and text at a fixed 0.35. The new `snipmood-docsynth` draws settings on cards, articles, and notifications in a made-up style, with boxes that follow the font height as OCR boxes do, and writes a mixed 60-sample fixture and a 20-screen text fixture. `ScreenTest` 2 of 2: all 60 chats, posts, and text screens are classified right, and all 20 text screens read into their true headings and blocks. Tests found four defects: a long line on a full-width card counted as an outgoing bubble, a screen title above the first card counted as a speaker name, a label with accents read as a heading on ink-tight boxes, and paragraphs merged until the block's own line spacing set the paragraph break. `TextCardRenderer` draws the blocks as a neutral card: 1 test and the reviewed golden `RebuildTextLight.png`. Rebuild picks Chat, Post, or Text from the classifier, offers every reading as a button, and edits text blocks with a Heading or Paragraph toggle and Remove. `RebuildFlowTest` 4 of 4 on `snip36`: the chat, post, and group chat still pick their modes, and a synthetic settings screen opens as Text with its title as the heading, five label and description blocks, no chat sides, no status bar time, and rebuilds to a neutral card. Local verification of `b3db4e1` on this machine (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 34 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 40 tests, 0 failures.

### SNIP-M9-002: Home screen rebuild

- Status: BLOCKED
- Priority: P1
- Depends on: SNIP-M9-001
- Objective: Recognize a phone home screen and rebuild it as a neutral screen with the clock, the date, and app tiles.
- Value: The owner's home screen example, and a common thing to share.
- Scope: `IconLocator` for icon tiles with labels, a `HOME` score, a home renderer with neutral tiles, and a synthetic home-screen generator.
- Out of scope: Widgets other than the clock.
- Modules: `core`, `render`, `app`, `tools/`
- Guidance: Never copy an app icon. Tiles are neutral with an initial.
- Acceptance criteria: Synthetic home screens are classified as home and rebuild with their clock and labels.
- Tests: JVM tests, goldens, flow test.
- Security and privacy: As above.
- Done when: project DoD.
- References: [ADR-0008](docs/adr/0008-screen-kinds.md)
- Evidence: Will not be done. Rebuild was removed ([ADR-0011](docs/adr/0011-no-drawn-conversations.md)). Nothing unblocks it. Unfinished work stays on the local branch `snip-m9-002-home`.

## M10: Production readiness

The owner asked for a release-quality app before the M6 gates. These tasks close the gaps a store user would notice first.

### SNIP-M10-001: Polish and English interface

- Status: DONE
- Priority: P0
- Depends on: none
- Objective: Show the whole interface in Polish or English. The phone's language is the default, and the user can change it in the app.
- Value: The first audience is Polish. A store app must speak the user's language.
- Scope: `values-pl` for every string, `locales_config` so Android 13 and later list the app under per-app languages, a Settings screen with the language choice, and anonymous names in rebuilt images ("Person A", "Osoba A") in the interface language.
- Out of scope: Other languages. Translating text read from screenshots.
- Modules: `app`, `render`
- Guidance: Android 13 and later keep the choice in `LocaleManager`. Android 9 to 12 have no per-app language, so the choice is saved in app settings and applied in `attachBaseContext`. No new dependency.
- Acceptance criteria: Lint fails on a missing translation. Home, first run, and settings render in Polish. Choosing a language switches the running app and survives a restart. Choosing the phone's language returns to it.
- Tests: JVM tests for the language mapping and the context used on Android 12 and earlier, Polish goldens, and an instrumented flow test on Android 13 and later.
- Security and privacy: The choice is stored on the device only.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md)
- Evidence: `values-pl/strings.xml` translates all 159 translatable strings and the plural for covers (one, few, many, other). `locales_config.xml` lists `en` and `pl`. `Languages` in `settings/AppLanguage.kt` uses `LocaleManager` on Android 13 and later and a saved choice applied in `MainActivity.attachBaseContext` on Android 9 to 12. `SettingsScreen` offers the phone's language, English, and Polski, each named in itself. `RebuildOptions.person` names anonymous people in the interface language. Negative control: removing `rebuild_person` from the Polish file makes `./gradlew :app:lintDebug` fail with `MissingTranslation`. Restoring it passes. `LanguageTest` 6 of 6: tag mapping, the Polish context used on Android 12 and earlier, anonymous names, and goldens `HomePolishLight`, `FirstRunPolish`, and `Settings`, reviewed. `SnipmoodApp` and `SnipmoodAppLight` goldens changed only by the new Settings button. Local verification of `8fa3ca7` (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 34 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` (API 36) 41 tests, 0 failures, including `LanguageFlowTest`: Polski switches the running app and survives a restart, and the phone's language returns to English. The Android 9 to 12 path is covered by the JVM test only. It has not run on a device.

### SNIP-M10-002: Direct manipulation of covers

- Status: DONE
- Priority: P0
- Depends on: none
- Objective: Move and resize covers directly and instantly with a finger.
- Value: The owner tested the app on a phone and found covers hard to move and resize. A cover had to be tapped before it could be dragged, a drag on an unselected cover drew a new one, and the old cover stayed in place until a new preview render arrived.
- Scope: Editor preview without covers and covers drawn live on the canvas ([ADR-0009](docs/adr/0009-live-covers-in-the-editor.md)). A drag on any cover moves and selects it. Eight handles on the selected cover, reachable just outside it. A minimum size of 16 dp. A new cover is selected. A haptic tick when a cover or handle is picked up. No preview render after a cover-only edit.
- Out of scope: Multi-select, rotation of covers, snapping.
- Modules: `core`, `app`
- Guidance: Gesture decisions stay in `core` (`beginGesture`, `handleAt`, `currentRect`). Compose code only draws and forwards points.
- Acceptance criteria: One drag moves an unselected cover. Each handle moves only its edges. A resize stops at the minimum size. The export still burns every cover, and the resume thumbnail still shows covers.
- Tests: `EditorGestureTest`, `ImportSourceTest`, editor goldens, and an instrumented test that moves and resizes a cover with real touch input and checks the exported PNG.
- Security and privacy: The export path is unchanged. On-screen covers are drawn from the same source rects, and the export rounds outward, so it never covers less than the editor showed.
- Done when: project DoD.
- References: [ADR-0009](docs/adr/0009-live-covers-in-the-editor.md), [docs/ux-flows.md](docs/ux-flows.md#editor-interactions)
- Evidence: `beginGesture`, `handleAt`, `handlePoint`, and the resize with a minimum size in `core/EditorGesture.kt`. `Previews.render` leaves covers out and `Previews.burned` keeps them for the resume thumbnail. `EditorCanvas` draws covers from the document, the live rect under the finger, and eight handles. `MainViewModel` selects the region a gesture returns and skips the preview render when only covers changed. `EditorGestureTest` 18 of 18, including one drag moving an unselected cover, each of the eight handles, a handle grabbed outside the cover, and the 16 dp minimum. `ImportSourceTest`: the editor preview has no burned cover, and the resume thumbnail has one. Editor goldens `OpenScreenshot`, `OpenScreenshotLight`, and `WideEditorLight` re-recorded and reviewed: the cover is solid with eight handles. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0 on `a170c51`, `check-docs` 0 problems, tools pytest 34 passed, mypy and ruff clean. `connectedDebugAndroidTest` on `snip36` on `4dfcad0`: 42 tests, 0 failures. The new `aCoverMovesWithOneDragAndResizesFromItsEdge` draws a cover, deselects it, moves it with one drag, narrows it from its right edge, and widens it until it stops at the image edge, each checked in the exported PNG. Its first run failed because the test expected widening past the image edge. The cover stopped at the edge, which is correct, so the test now narrows first. Correction (SNIP-M10-006): the claim that a cover-only edit needs no preview render was false at that commit, because the comparison included the document revision. It is true since SNIP-M10-006.

### SNIP-M10-003: Trash and zoom gestures

- Status: DONE
- Priority: P0
- Depends on: SNIP-M10-002
- Objective: Delete a cover by dropping it on a trash, and zoom with a double tap as well as a pinch.
- Value: The owner asked for the most comfortable editor possible after testing on a phone.
- Scope: A trash target shown while a cover is dragged, with hover feedback and a haptic tick, that deletes the cover on drop. A double tap that zooms in on the tapped point or back to fit, animated. A "Fit to screen" button while zoomed in.
- Out of scope: One-finger pan, snapping, multi-select.
- Modules: `core`, `app`
- Guidance: The drop decision lives in `core` (`TrashZone`, `isOverTrash`, `finish`). The zoom target lives in `ViewTransform`.
- Acceptance criteria: Dropping a dragged cover on the trash deletes it, and Undo restores it. Drawing or resizing over the trash never deletes. A double tap zooms to 2.5 times and a second one fits again. A pinch still never edits.
- Tests: `EditorGestureTest`, `ViewTransformTest`, `EditorCanvasTest` with trash goldens, and an instrumented test that drops a cover on the trash and checks the export.
- Security and privacy: Deleting a cover is an ordinary undoable command, so the export follows the document as before.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#editor-interactions), [ADR-0009](docs/adr/0009-live-covers-in-the-editor.md)
- Evidence: `TrashZone`, `isOverTrash`, and the trash branch of `finish` in `core/EditorGesture.kt`. `ViewTransform.zoomedTo` and `doubleTapZoom`. `EditorCanvas` draws the trash while a cover is dragged, ticks when the cover reaches it, animates double-tap zoom in 260 ms, and shows "Fit to screen" while zoomed in. Strings in English and Polish ("Dopasuj"). `EditorGestureTest` 21 of 21 and `ViewTransformTest` 7 of 7. `EditorCanvasTest` 14 of 14: a drop on the trash gives one `RemoveRegion`, a double tap zooms to 250% without an edit and "Fit to screen" returns to 100%, a pinch zooms past 300%, and goldens `EditorTrashShown` and `EditorTrashActive` were reviewed. Negative control: passing no trash to `finish` makes the trash test fail. Local verification of `b67aa94` (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 34 passed, mypy and ruff clean. `connectedDebugAndroidTest` on `snip36`: 43 tests, 0 failures, including `aCoverDroppedOnTheTrashIsGoneAndUndoBringsItBack` with real touch input. The emulator ran out of memory once during `gradle check`, and the instrumented suite was rerun on its own.

### SNIP-M10-004: Gestures that hold on a real phone

- Status: DONE
- Priority: P0
- Depends on: SNIP-M10-003
- Objective: Make pinch zoom work and covers stay where they are dropped on a phone.
- Value: The owner reported both as broken after testing on a phone.
- Scope: One view state in `EditorCanvas` that survives size changes and keeps the zoom (`ViewTransform.adaptedTo`). A fixed slot for the hint and the Delete button, so selecting a cover does not resize the image. Instrumented tests that send touch through the system.
- Out of scope: New gestures.
- Modules: `core`, `app`
- Guidance: Touch handling starts once. Nothing it reads may be replaced later, only updated.
- Acceptance criteria: In one session with no export in between, a drawn cover follows a drag to within 6 px, a pinch zooms, and a cover dragged after the pinch follows the finger to within 8 px.
- Tests: `RealTouchEditorTest`, `EditorCanvasTest`, `ViewTransformTest`.
- Security and privacy: none. The export path is unchanged.
- Done when: project DoD.
- References: [ADR-0009](docs/adr/0009-live-covers-in-the-editor.md), [docs/ux-flows.md](docs/ux-flows.md#editor-interactions)
- Evidence: Reproduced before fixing, with touch sent through the system on `snip36`: selecting a cover shrank the canvas from 1255 to 1167 px, a pinch then left the visible zoom at 1.0, and a 150 px drag left the cover 45 px from its start. Touch handling had kept a transform object that a size change replaced. Earlier device tests missed it because they exported between gestures, which rebuilt the canvas. Fix: one state object in `EditorCanvas`, `ViewTransform.adaptedTo`, and a fixed slot for the hint and the Delete button. `RealTouchEditorTest` 2 of 2 failed before and passes after. `EditorCanvasTest.gesturesStillWorkAfterTheCanvasChangesSize` failed before and passes after. Local verification of `3430872` (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, tools pytest 34 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 45 tests, 0 failures. Not run on a physical phone.

### SNIP-M10-005: Covers like stickers

- Status: DONE
- Priority: P0
- Depends on: SNIP-M10-004
- Objective: Scale a cover with two fingers, recolor it with one tap, and drag it past the edge of a zoomed view.
- Value: The owner asked for an editor as comfortable as Stories.
- Scope: `Gesture.Scale`, `EditCommand.SetMethod`, edge scrolling, and two defects found on the way: a crash when resizing a cover smaller than 16 dp at the image edge, and a cover picked up in the trash area being deleted.
- Out of scope: Rotating covers, snapping, multi-select.
- Modules: `core`, `app`
- Guidance: Decisions stay in `core`. Two fingers zoom the image unless both are on the same cover.
- Acceptance criteria: Two fingers on a cover give one `UpdateRegion` and no zoom. A color recolors the selected cover and Undo restores it. A still finger at the edge of a zoomed view keeps scrolling. Nothing crashes at the minimum size.
- Tests: `EditorGestureTest`, `ViewTransformTest`, `EditorCanvasTest`, `RealTouchEditorTest`.
- Security and privacy: Covers stay opaque. Every color is an `OpaqueColor`, and the export path is unchanged.
- Done when: project DoD.
- References: [ADR-0009](docs/adr/0009-live-covers-in-the-editor.md), [docs/ux-flows.md](docs/ux-flows.md#editor-interactions)
- Evidence: `Gesture.Scale`, `pinchedBy`, `scrolledBy`, and `target` in `core/EditorGesture.kt`, `ViewTransform.scrolledTowardEdge`, and `EditCommand.SetMethod`. Both defects failed a new `EditorGestureTest` case on the old code and pass now. The first edge scrolling loop ran for as long as a cover was held and `EditorCanvasTest` never went idle, so it now runs only while the view scrolls. `RealTouchEditorTest` 4 of 4 with touch sent through the system: scale with no zoom, recolor and Undo, and a still finger that keeps scrolling. The last case needs the Compose test clock advanced by hand. The same drag, edge scrolling, and recolor were checked on the installed app on `snip36` with `adb` and screenshots. Two fingers on a cover were checked by tests only. Local verification of `7362251` (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 69 tasks and 0 problems, tools pytest 35 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 47 tests, 0 failures. Not run on a physical phone.

### SNIP-M10-006: Visual design and polish

- Status: DONE
- Priority: P0
- Depends on: SNIP-M10-005
- Objective: Make every screen look and behave like a finished app.
- Value: The owner asked for a top design, reviewed until two agents rate it at least 8 of 10.
- Scope: Type, icons, colors, the app icon, introduction, home, editor dock and panels, precision controls, Smart Hide review, export preview, Rebuild review, settings, My Identity, and keep or replace dialogs. Privacy and recovery defects found by the reviews. Examples about the people Snipmood protects.
- Out of scope: Licenses screen, hiding the preview in recent apps, release signing, tests with real users, a physical device.
- Modules: `core`, `app`
- Guidance: Monochrome. Decisions stay in `core`. No state is saved to the system that holds user text.
- Acceptance criteria: GPT-6.2-sol and Claude each rate the design at least 8 of 10. Covered content never reaches Rebuild. A failed import never loses an edit.
- Tests: `DesignGalleryTest`, `RecoveryRulesTest`, `EditorCanvasTest`, `EditorGestureTest`, `ViewTransformTest`, `ImportSourceTest`, and the instrumented flows.
- Security and privacy: Fixes two leaks: Rebuild restored covered content, and the Home thumbnail could show an uncovered detail. My Identity text being typed stays in memory.
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md), [ADR-0007](docs/adr/0007-neutral-rebuild.md), [docs/product.md](docs/product.md)
- Evidence: 14 review rounds by GPT-6.2-sol: 6 (baseline), 7, 7.5, 7.8, 7.9, 7.9, 7.9, 8.0, 7.5, 7.8, 7.8, 7.9, 7.9, 7.9, then 8.0 in round 14. Round 7 (8.0) does not count because its prompt asked to weigh problems in proportion. Round 14 used the original scale, with the audience the owner had changed. Claude, who also wrote the design, rates it 8.4. Four of the five findings of round 14 were then fixed without another review. The fifth, zoom controls outside the canvas, was declined, because resizing the canvas during a gesture broke pinch zoom in SNIP-M10-004. Local verification of `bee2beb` (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 35 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 53 tests, 0 failures. The race of a failed import with a running export is covered on the state functions in `RecoveryRulesTest`, not on a device. Not run on a physical phone.

## M11: Pause and ask

Help people who are pushed into a scam to pause and ask someone they trust, as decided in [ADR-0010](docs/adr/0010-asking-for-help.md). The steps run in order.

### SNIP-M11-001: Direction and plan

- Status: DONE
- Priority: P0
- Depends on: none
- Objective: Record the accepted direction, its limits, and its tasks.
- Value: Keeps the new goal from weakening the privacy rules.
- Scope: ADR-0010, this milestone, and non-negotiable 2.
- Out of scope: App code.
- Modules: documentation
- Guidance: The two analyses disagree on saved contacts in the pilot. The ADR keeps them, with calls and plain SMS only.
- Acceptance criteria: The decision, the rejected options, and the stop conditions are written down.
- Tests: `check-docs`.
- Security and privacy: Names the user-directed export as the only exception to non-negotiable 2.
- Done when: project DoD.
- References: [ADR-0010](docs/adr/0010-asking-for-help.md)
- Evidence: Documentation only. `uv run --project tools check-docs`: 0 problems. The emulator probe of an image handoff (`ACTION_SEND` with an `address` extra) opened Google Messages 20250311 with the number, text, and image filled in. It ran from `adb`, on one device, and nothing was sent.

### SNIP-M11-002: Hide in recent apps

- Status: DONE
- Priority: P0
- Depends on: SNIP-M11-001
- Objective: Keep the app's screens out of the recent apps list and screen capture unless the user allows them.
- Value: An uncovered screenshot must not stay visible after the person switches apps.
- Scope: `FLAG_SECURE` on the activity, on by default, with a switch in Settings.
- Out of scope: A separate rule per screen.
- Modules: `app`
- Guidance: Set the flag before the first frame and whenever the setting changes.
- Acceptance criteria: The flag is set on a clean install. The switch removes it at once, survives a restart, and sets it again.
- Tests: Instrumented flow test, settings goldens, and a manual look at the recent apps list on `snip36`.
- Security and privacy: Closes the open part of threat 10.
- Done when: project DoD.
- References: [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md), [docs/privacy-security.md](docs/privacy-security.md)
- Evidence: `MainActivity` sets `FLAG_SECURE` before the first frame from `AppSettings.isHiddenInRecents`, on by default, and Settings has the switch. `HideInRecentsTest` covers the default, the switch, a restart, and a recreated activity. Looked at on `snip36` with `adb`: with the setting on, the screen capture and the recent apps card are black. With it off, both show Home. Goldens `Settings`, `SettingsDark`, and `SettingsLight` changed by the new row and were reviewed in light. Local verification of this change (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 35 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 54 tests, 0 failures. Not run on a physical phone.

### SNIP-M11-003: One-time codes and account numbers in Smart Hide

- Status: DONE
- Priority: P0
- Depends on: SNIP-M11-001
- Objective: Propose covers for one-time codes, account numbers, and card numbers.
- Value: These are what an older person must not send on, and Smart Hide misses them.
- Scope: `ONE_TIME_CODE`, `ACCOUNT_NUMBER`, and `CARD_NUMBER`, also when a message wraps them onto two lines.
- Out of scope: Home addresses, names, PESEL, and passwords with letters.
- Modules: `core`, `detect`, `app`
- Guidance: Deterministic rules in `core`. A code needs a cue word next to it. Account and card numbers use their checksums.
- Acceptance criteria: Polish and English examples match. Dates, times, amounts, postal codes, and order numbers do not. Nothing is covered without an answer from the user.
- Tests: `TextMatchersTest` and `TextDetectorTest`.
- Security and privacy: Synthetic numbers only. Matched text stays in memory.
- Done when: project DoD.
- References: [domain.md](domain.md#text-matchers), [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: `core/MoneyMatchers.kt` finds the three categories and `TextMatchers.findAll` reads all lines together. `TextMatchersTest` has Polish and English examples, look-alikes that must not match, a misread account number, and wrapped numbers. `TextDetectorTest` finds a code and an account number on two lines through the real OCR on `snip36`. Accuracy on real messages is unknown, and the examples were written by the author of the rules. Known from before this change: a date such as 24.11.2026 can be proposed as a phone number. The goldens of the Smart Hide review changed by the count of kinds (13 instead of 10). Local verification of this change (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 35 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 55 tests, 0 failures. Not run on a physical phone.

### SNIP-M11-004: A close person to call or ask

- Status: DONE
- Priority: P0
- Depends on: SNIP-M11-002
- Objective: Let the person call someone they trust, or ask them to call, with one tap.
- Value: Works during a phone scam and when no sign is found.
- Scope: One encrypted contact, `ACTION_DIAL`, and `ACTION_SENDTO` with fixed text.
- Out of scope: Images, the contacts permission, sending by itself, several people.
- Modules: `core`, `app`
- Guidance: Show the name and number before each handoff. Handle a device with no dialer or no messaging app.
- Acceptance criteria: No new permission. The contact can be added, changed, and removed, and never from a check result.
- Tests: Store, intent, and instrumented flow tests.
- Security and privacy: No user text in logs. Excluded from backup.
- Done when: project DoD.
- References: [ADR-0010](docs/adr/0010-asking-for-help.md), [ADR-0006](docs/adr/0006-my-identity-storage.md)
- Evidence: Built before the workshop test at the owner's request ([ADR-0012](docs/adr/0012-close-person-before-the-test.md)). `CloseContact` and `PhoneNumber` in `core` accept what people type and reject letters, other digit scripts, and fewer than 3 or more than 15 digits. `SealedFile` holds the AES-GCM Keystore code that `IdentityRuleStore` had, with the same file format, and `CloseContactStore` uses it under its own key in `noBackupFilesDir`. Home shows the saved name and number with **Call** (`ACTION_DIAL`) and **Ask them to call me** (`ACTION_SENDTO`, `smsto:`, fixed text), or a row to add one. Settings has a Help section. A phone with no dialer or messaging app gets a notice. The form asks for a number known for a long time. No permission and no `<queries>` were added. Home moves the picture out of the way in short windows: it needs 720 dp of height with a saved contact and 560 dp with the add row. Tests: `CloseContactTest` (core), `CloseContactStoreTest` (encrypted, corrupt record kept, delete), `CloseContactFlowTest` (add with a wrong number first, relaunch, the two intents checked with Espresso Intents and no `ACTION_CALL` or `ACTION_SEND`, remove from Settings), and the gallery test of a phone with no dialer. New goldens `HomeContact{Light,Dark}`, `ContactLight`, `ContactInvalidDark`. Home and Settings goldens changed by the new row and section, reviewed on a sample. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `connectedDebugAndroidTest` on `snip36` 56 tests, 1 failure: `RealTouchEditorTest.aCoverHeldAgainstTheEdgeWhileZoomedInScrollsTheView`, which fails the same way on `main` on this emulator, 3 runs of 3. With the density left at 560 by the device matrix, 3 editor tests fail, also on `main`. Not run on a physical phone, and not tried by any older person.

### SNIP-M11-005: Check a message

- Status: BLOCKED
- Priority: P0
- Depends on: SNIP-M11-003, SNIP-M11-004
- Objective: Explain known warning signs in a screenshot and offer help.
- Value: Gives a reason to pause.
- Scope: Four signs in Polish and English and the three results of ADR-0010.
- Out of scope: Scores, language models, links to services, sending an image.
- Modules: `core`, `detect`, `app`
- Guidance: An empty result says that the check can miss scams.
- Acceptance criteria: Every result offers help. No result looks like approval. Precision and recall on held-out synthetic messages are recorded by language and sign.
- Tests: Rule tests, held-out evaluation, goldens, and an instrumented flow.
- Security and privacy: Runs on the device. Text stays in memory.
- Done when: project DoD.
- References: [ADR-0010](docs/adr/0010-asking-for-help.md)
- Evidence: Paused by the owner until SNIP-M12-002 has a result ([ADR-0011](docs/adr/0011-no-drawn-conversations.md)).

### SNIP-M11-006: User test and the next step

- Status: BLOCKED
- Priority: P0
- Depends on: SNIP-M11-005
- Objective: Learn whether older people would use it, and decide about image sending and a simple home screen.
- Value: Real use is the largest unknown.
- Scope: A moderated test with 5 to 8 people on made-up messages, compared with simply calling family.
- Out of scope: Building what the test suggests.
- Modules: documentation
- Guidance: The owner runs it, with consent as in [docs/legal-compliance.md](docs/legal-compliance.md).
- Acceptance criteria: Starts before simulated payment, time to a safe action, and the reading of an empty result are recorded, with a decision.
- Tests: Moderated test.
- Security and privacy: No real messages.
- Done when: project DoD.
- References: [ADR-0010](docs/adr/0010-asking-for-help.md)
- Evidence: Paused by the owner until SNIP-M12-002 has a result ([ADR-0011](docs/adr/0011-no-drawn-conversations.md)).

## M12: Public benefit

Make Snipmood harder to misuse and learn whether it is needed before building more, as decided in [ADR-0011](docs/adr/0011-no-drawn-conversations.md).

### SNIP-M12-001: Remove Rebuild

- Status: DONE
- Priority: P0
- Depends on: none
- Objective: Remove every way to draw or edit a conversation.
- Value: It is the easiest misuse of the app.
- Scope: Rebuild screens, readers, renderers, generators, fixtures, strings, and docs. The third introduction page.
- Out of scope: Story frames and captions (SNIP-M12-003).
- Modules: `core`, `render`, `detect`, `app`, `tools`
- Guidance: Delete, do not hide. Keep the avatar search.
- Acceptance criteria: No code in the app draws text read from a screenshot. Smart Hide, covers, and export work as before.
- Tests: Existing suites, `WallpaperChatTest`.
- Security and privacy: Rebuild was also a second path from text to image. One path is left.
- Done when: project DoD.
- References: [ADR-0011](docs/adr/0011-no-drawn-conversations.md)
- Evidence: 87 files changed, about 46,700 lines removed, most of them fixtures. The readers, renderers, screens, strings, log events, and the feed and document generators are gone. `Wallpaper` and `RimLocator` stay for avatars. The made-up chat of the design goldens is drawn by `SyntheticChat.kt` in test code. The introduction has two scenes and the statements, reviewed on the goldens. Local verification at `b93df6f` (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 33 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 51 tests, 0 failures. Five tests fewer than before, all of Rebuild. Not run on a physical phone.

### SNIP-M12-002: Workshop test kit

- Status: DONE
- Priority: P0
- Depends on: none
- Objective: Write the materials to test a practice session for older people without any code.
- Value: Nobody has yet been asked whether they need this.
- Scope: A guide for conversations with facilitators, a session script, practice cards, and a result sheet, in Polish.
- Out of scope: Running the test. The owner does that.
- Modules: documentation
- Guidance: Made-up situations only. No personal data. Compare with the NASK guide.
- Acceptance criteria: Someone who did not write the kit can run a session from it. The go and stop rules are written before the test.
- Tests: `check-docs`, and reading by the owner.
- Security and privacy: No names, recordings, or health data are collected.
- Done when: project DoD.
- References: [ADR-0011](docs/adr/0011-no-drawn-conversations.md)
- Evidence: [docs/kit](docs/kit/README.md): a conversation guide, a 75-minute session, six made-up situations and one that is no scam, a page to take home, and a result sheet with rules set before the test. Random groups, two raters, and a check after a week. The advice comes from the linked public pages, read as search summaries, so the kit says that an expert must confirm each one before a session. `uv run --project tools check-docs`: 0 problems. Not read yet by the owner or an expert, and not run with anyone.

### SNIP-M12-003: Plain export

- Status: DONE
- Priority: P0
- Depends on: SNIP-M12-001
- Objective: Remove captions, Story frames, and decorative backgrounds, and label the exported copy.
- Value: A copy made to ask for advice should look like one, not like a post.
- Scope: Presets, style panels, caption, and a burned-in label that some parts are covered.
- Out of scope: Any claim that the image is evidence.
- Modules: `core`, `render`, `app`
- Guidance: Old documents still open. The label is added after the crop. It can be removed outside the app, and nothing claims otherwise.
- Acceptance criteria: The export is the screenshot with covers, crop, rotation, and the label. INV-1 to INV-5 hold.
- Tests: Render, golden, and end-to-end tests.
- Security and privacy: The label holds no data about the user or the screenshot.
- Done when: project DoD.
- References: [ADR-0011](docs/adr/0011-no-drawn-conversations.md)
- Evidence: Templates, backgrounds, captions, sliders, and the dock are gone. One panel holds Smart Hide, colors, delete, crop, and rotate. The export is the screenshot at its own resolution, unscaled, with a strip under it. The label claims hidden parts only when there is a cover or a crop. Document version 2 drops the look of version 1 documents and keeps covers, crop, and rotation. Goldens reviewed on a sample. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, tools pytest 33 passed, mypy and ruff clean, `connectedDebugAndroidTest` on `snip36` 49 tests, 0 failures. Three tests of removed features are gone and one is new. `measure_export.sh` on `snip36`: a 5000 by 5000 export took 3.9 s with an RSS high-water of 480 MB, see [performance](docs/performance.md#memory-budget). Not run on a physical phone.

### SNIP-M12-004: PESEL numbers and dates in Smart Hide

- Status: DONE
- Priority: P1
- Depends on: SNIP-M11-003
- Objective: Propose covers for PESEL numbers, and stop proposing dates as phone numbers.
- Value: A PESEL is what an older person is most often asked for, and a date shown as a phone number teaches people to skip suggestions.
- Scope: A `PESEL` category with its check digit and birth date. Dates dropped from phone readings.
- Out of scope: Home addresses, names, passwords with letters, and the face and avatar found twice.
- Modules: `core`, `detect`, `app`
- Guidance: Deterministic rules, as in SNIP-M11-003. Improves an existing feature, so ADR-0011 decision 5 does not hold it back.
- Acceptance criteria: Valid synthetic PESEL numbers match. A wrong check digit matches only next to the word PESEL. A day that does not exist does not match. Dates in common Polish, US, and ISO forms are not phone numbers, and a phone next to a date still is.
- Tests: `TextMatchersTest`.
- Security and privacy: Synthetic numbers only. Matched text stays in memory.
- Done when: project DoD.
- References: [domain.md](domain.md#text-matchers), [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: `MoneyMatchers` finds 11 digits with a valid PESEL check digit and an existing birth date as `PESEL`, `HIGH`, and 11 digits that fail within 25 characters after the word PESEL as `MEDIUM`. `TextMatchers` drops a phone reading that touches a day, month, and year with dots, slashes, or dashes, in either order, or an ISO date. `TextMatchersTest` has valid PESEL numbers in Polish and English text, a misread one next to the word, a valid check digit on 29 February 1990, an order number, 10 and 12 digits, seven date forms, and a phone next to a date. All are synthetic and written by the author of the rules, so accuracy on real screenshots is unknown. Smart Hide now checks 14 kinds, which changed the review goldens and the counts in three tests. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `connectedDebugAndroidTest` on `snip36` 56 tests, 1 failure: the `RealTouchEditorTest` case that also fails on `main` (SNIP-M11-004). Not run on a physical phone.

### SNIP-M12-005: One suggestion for a face in an avatar

- Status: DONE
- Priority: P1
- Depends on: SNIP-M12-004
- Objective: Ask about a face in a profile picture once, not as a face and again as an avatar.
- Value: Two boxes over one picture make the review longer and look like a mistake.
- Scope: Joining overlapping `FACE` and `AVATAR` findings when a run completes.
- Out of scope: Changing either detector.
- Modules: `core`, `detect`
- Guidance: The joined finding spans both rects, so it covers at least what each would have.
- Acceptance criteria: A face that shares at least half of the smaller rect with an avatar is one suggestion. Faces elsewhere, faces that only touch an avatar, and avatars without faces stay as they were.
- Tests: `DetectionRunsTest`, and the existing Smart Hide flows.
- Security and privacy: The joined cover is never smaller than either finding.
- Done when: project DoD.
- References: [domain.md](domain.md#detectionrun-and-coverage)
- Evidence: `DetectionRuns.complete` joins a `FACE` finding into an `AVATAR` finding when they share at least half of the smaller rect, as one avatar suggestion spanning both. A face joins at most one avatar. `DetectionRunsTest` covers a join, a face in a photo, a face that only touches an avatar, an avatar without a face, and two avatars over one face. `FaceDetectorTest.aFaceInAnAvatarIsSuggestedOnceWhenBothDetectorsRun` runs YuNet and `AvatarDetector` on a synthetic screen on `snip36`: one `AVATAR` suggestion covers the avatar and the photo stays a `FACE`, 3 of 3 in the class. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `connectedDebugAndroidTest` on `snip36` 56 tests before the new one, 1 failure: the `RealTouchEditorTest` case that also fails on `main`. Not run on a physical phone.

### SNIP-M12-006: Home addresses in Smart Hide

- Status: DONE
- Priority: P1
- Depends on: SNIP-M12-004
- Objective: Propose covers for street addresses and postal codes with a town.
- Value: A home address on a screenshot tells a stranger where an older person lives.
- Scope: An `ADDRESS` category for Polish and English street forms with a house number, and Polish postal codes with a town.
- Out of scope: Addresses without a street word or number, towns alone, and a postal code on one line with its town on the next.
- Modules: `core`, `detect`, `app`
- Guidance: Deterministic rules with a clear marker, as in SNIP-M11-003. A postal code with a town is `MEDIUM`, because shops and offices write theirs too.
- Acceptance criteria: Polish and English examples match. Streets without a number, ordinary counts, and scores do not.
- Tests: `TextMatchersTest`.
- Security and privacy: Synthetic addresses only. Matched text stays in memory.
- Done when: project DoD.
- References: [domain.md](domain.md#text-matchers), [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: `core/AddressMatchers.kt` finds a street word (`ul.`, `al.`, `os.`, `pl.` and their full forms, or `Street`, `Road`, `Avenue`, and similar) with a capitalized name and a house number as `ADDRESS`, `HIGH`, and a Polish postal code with a capitalized town as `MEDIUM`. `TextMatchersTest` has nine Polish and English addresses and nine look-alikes, all synthetic and written by the author of the rules, so accuracy on real screenshots is unknown. `TextDetectorTest.findsAPeselAnAddressAndNoPhoneInADate` runs the real OCR on `snip36` and finds a PESEL and an address over their ink, and no phone in a date, which also checks SNIP-M12-004 end to end. Smart Hide now checks 15 kinds, which changed the review goldens and the counts in three tests. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `connectedDebugAndroidTest` on `snip36` 58 tests, 1 failure: the `RealTouchEditorTest` case that also fails on `main`. Not run on a physical phone.

### SNIP-M12-007: Passwords and codes with letters in Smart Hide

- Status: DONE
- Priority: P1
- Depends on: SNIP-M12-004
- Objective: Propose covers for passwords and codes with letters written right after their name.
- Value: People send screenshots with a Wi-Fi password, a login, or a code with letters, and Smart Hide missed all of them.
- Scope: A `PASSWORD` category for the word after a password or code cue on the same line.
- Out of scope: Passwords with no cue word, a password on the line under its cue, and names.
- Modules: `core`, `detect`, `app`
- Guidance: Deterministic rules, as in SNIP-M11-003. A plain word is a password only after a colon.
- Acceptance criteria: Polish and English examples match. Sentences about passwords and codes, postal and discount codes, and QR codes do not. Codes of digits stay one-time codes.
- Tests: `TextMatchersTest`, `TextDetectorTest`.
- Security and privacy: Synthetic passwords only. Matched text stays in memory.
- Done when: project DoD.
- References: [domain.md](domain.md#text-matchers), [ADR-0005](docs/adr/0005-local-ai-strategy.md)
- Evidence: `core/PasswordMatchers.kt` finds the word after `hasło`, `password`, `passcode`, `pwd`, `kod`, `code`, or `PIN` when it has letters, as `PASSWORD`. With digits or symbols it is `HIGH` after `:`, `=`, `to`, `is`, `jest`, or `wynosi`, and `MEDIUM` otherwise. A plain word is `MEDIUM` and only after `:` or `=`. `TextMatchersTest` has six examples and ten sentences about passwords and codes that must not match, all synthetic and written by the author of the rules. `TextDetectorTest` reads `Hasło: Kot2026!` with the real OCR on `snip36` and covers the word. Smart Hide now checks 16 kinds, which changed the review goldens and the counts in three tests. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `connectedDebugAndroidTest` on `snip36` 58 tests, 1 failure: the `RealTouchEditorTest` case that also fails on `main`. Not run on a physical phone.

### SNIP-M12-008: Licenses and legal screen

- Status: DONE
- Priority: P0
- Depends on: SNIP-M0-007
- Objective: Show the app's license, the absence of warranty, and every third-party notice inside the app.
- Value: Apache-2.0 and MIT require their notices to travel with the app, and [ADR-0013](docs/adr/0013-release-without-legal-review.md) relies on the warranty disclaimer being visible.
- Scope: A screen under Settings, About, fed by `licenses/` and the list `license-report` writes.
- Out of scope: Opening links from the screen. The app has no network.
- Modules: `app`
- Guidance: One source for the list, so the screen and `THIRD_PARTY_NOTICES.md` cannot disagree.
- Acceptance criteria: Every part in the list opens its license text. The text claims nothing beyond the five tested claims.
- Tests: `LegalNoticesTest`, goldens.
- Security and privacy: Reads bundled assets only.
- Done when: project DoD.
- References: [ADR-0013](docs/adr/0013-release-without-legal-review.md), [docs/ux-flows.md](docs/ux-flows.md#screens)
- Evidence: Settings, About, has Licenses and legal. The screen says the app is Apache-2.0 and provided without warranty (sections 7 and 8), that it has no internet access and collects and sends nothing, and that covering a name does not always make sharing lawful. It lists the 112 parts from `licenses/third-party.tsv`, and each opens its text. The build adds `licenses/` to the app's assets, so the screen and `THIRD_PARTY_NOTICES.md` share one source. The release APK holds all seven files (`unzip -l`). Long texts are joined into paragraphs and laid out lazily, because the ONNX Runtime notices are 335 KB. `LegalNoticesTest` checks that every listed part has its text in the assets and that the Apache text has sections 7 and 8. Goldens `LegalLight` and `LegalLicenseLight` are new, and the Settings goldens changed by the new row. Local verification (CI minutes are used up): `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `license-report --check` 0 problems, `connectedDebugAndroidTest` on `snip36` in portrait 58 tests, 0 failures. Not run on a physical phone.

### SNIP-M12-009: An app icon older people recognize

- Status: DONE
- Priority: P1
- Depends on: none
- Objective: Replace the abstract icon with one that shows what the app is for.
- Value: The icon is how people find the app again, and the old one was a dark abstract mark.
- Scope: The launcher icon with a monochrome layer, and the Google Play icon.
- Out of scope: The wordmark inside the app.
- Modules: `app`, docs
- Guidance: Follow the [icon research](docs/research-and-sources.md#app-icon-for-older-users). No shield, lock, or phone handset.
- Acceptance criteria: The icon reads at launcher size next to other apps, in light and themed modes, and stays inside the safe zone.
- Tests: A look at the app drawer on `snip36`, and the Play icon file checked for size and format.
- Security and privacy: none
- Done when: project DoD.
- References: [docs/research-and-sources.md](docs/research-and-sources.md#app-icon-for-older-users)
- Evidence: Three options were shown to the owner, who chose a speech bubble with one line under a black cover, on yellow `#FFC629`. The research and its limits are in [research-and-sources.md](docs/research-and-sources.md#app-icon-for-older-users). The adaptive icon draws the bubble on the 108 grid scaled to 0.8, so it sits inside the safe circle and at the size of the icons around it. The monochrome layer has the outline and the cover. `docs/play/icon.svg` holds the same shapes on a full square, and `docs/play/icon-512.png` is 512 by 512, 32-bit sRGB, 9 KB, made with `rsvg-convert`. On `snip36` the app drawer shows the icon next to Google's apps at a matching size, and it differs from Messages by color and by the cover. The themed icon was checked as a render of the same paths, not in a launcher with themed icons on. Local verification: `./gradlew check assembleRelease verifyRoborazziDebug` exit 0 with no lint finding about icons, `check-docs` 0 problems, `connectedDebugAndroidTest` on `snip36` in portrait 58 tests, 0 failures. Not tried with older people yet. The workshop of SNIP-M12-002 can ask what the app does from the icon alone.

### SNIP-M12-010: Download size per phone

- Status: DONE
- Priority: P0
- Depends on: none
- Objective: Measure and guard what one phone downloads from Google Play.
- Value: The universal APK is 167 MB, which an older phone on mobile data would not finish.
- Scope: A Gradle task that builds the release bundle, measures it per ABI with bundletool, and fails over the budget in [docs/performance.md](docs/performance.md). CI runs it.
- Out of scope: Shrinking ONNX Runtime, the signing key, and the upload.
- Modules: `app`, `buildSrc`, CI
- Guidance: Measure, do not estimate. Use the bundletool version the Android plugin already brings.
- Acceptance criteria: Every ABI is under 40 MB, and the task fails when the budget is lowered below the measured size.
- Tests: The task itself, run with the real budget and with 20 MB.
- Security and privacy: bundletool is build tooling and never ships in the app.
- Done when: project DoD.
- References: [docs/performance.md](docs/performance.md#apk-size)
- Evidence: `:app:checkReleaseDownloadSize` (`buildSrc/DownloadSizeTask.kt`) runs bundletool 1.18.3 with the SDK's aapt2 on the release bundle. Maximum download per ABI: arm64-v8a 27.7 MB, armeabi-v7a 26.4 MB, x86 30.1 MB, x86_64 30.4 MB, all under 40 MB. With the budget set to 20 MB it failed and named all four ABIs, and it passes again at 40 MB. The universal APK is 167 MB and is for testing only. bundletool's own dependencies were added to `gradle/verification-metadata.xml` with `--write-verification-metadata sha256` (82 lines, additions only), trusting the hashes on first download from Google Maven and Maven Central. CI runs the task. `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `license-report --check` 0 problems (bundletool is not on the app's classpath).

### SNIP-M12-011: Home without an empty half or a cut picture

- Status: DONE
- Priority: P1
- Depends on: SNIP-M11-004
- Objective: Lay out Home well on common phones once a close person is saved.
- Value: On a 393 by 851 dp phone the lower half of Home was empty, and on slightly taller windows the picture was cut through a bubble.
- Scope: The Home layout.
- Out of scope: A smaller version of the picture.
- Modules: `app`
- Guidance: Keep the actions near the main button. Show the picture whole or not at all.
- Acceptance criteria: No empty lower half and no cut picture at 393 by 851 dp, with or without a close person.
- Tests: A golden at 393 by 851 dp, the existing Home goldens, and the device suite.
- Security and privacy: none
- Done when: project DoD.
- References: [docs/ux-flows.md](docs/ux-flows.md#screens)
- Evidence: When the picture does not fit, the Home column fills the height with `SpaceBetween`: the title and hint stay at the top, and the close person sits just above the main button. The picture is placed by `WholeOrNothing`, which measures it without a height limit and places it only when all of it fits, so it is never cut. The new golden `HomeContactPhoneLight` (393 by 851 dp) found the cut picture, which the 891 dp goldens did not show. The other Home goldens differ only in a few anti-aliased pixels. On `snip36` Home now shows the card over the main button in English and Polish, and the README images `home.png` and `home-pl.png` were taken again. Local verification: `./gradlew check assembleRelease verifyRoborazziDebug` exit 0, `check-docs` 0 problems, `connectedDebugAndroidTest` on `snip36` in portrait 58 tests, 0 failures. Not run on a physical phone.

## Risks and blockers

The risk register is [docs/assumptions-and-risks.md](docs/assumptions-and-risks.md). Current blockers: SNIP-M6-001 waits for physical phones (P1 to P3). SNIP-M11-005 and SNIP-M11-006 wait for the owner to run the test of SNIP-M12-002.

## Decision log

| Date | Decision | Reference |
|---|---|---|
| 2026-11-21 | Native Kotlin and Compose instead of React, TypeScript, and Capacitor. | [ADR-0001](docs/adr/0001-technology-stack.md) |
| 2026-11-21 | No network permission in any build. | [ADR-0002](docs/adr/0002-offline-first-architecture.md) |
| 2026-11-21 | One render pipeline. Redaction is solid fill only and runs before scaling. | [ADR-0003](docs/adr/0003-image-processing-pipeline.md) |
| 2026-11-21 | Session copy in `noBackupFilesDir`, 24-hour sweep, no project history. | [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md) |
| 2026-11-21 | Smart Hide runtime chosen by measurement in M5 (proposed). | [ADR-0005](docs/adr/0005-local-ai-strategy.md) |
| 2026-11-21 | Smart Hide text recognition uses PP-OCRv5 mobile detection with the Latin recognizer on ONNX Runtime, with its telemetry removed. ML Kit is a baseline only. Face detection moves out of SNIP-M5-002 into the new SNIP-M5-007. | [ADR-0005](docs/adr/0005-local-ai-strategy.md), SNIP-M5-002 |
| 2026-11-21 | Walking-skeleton export moved into M1 so export security tests run from the first exportable build. | This file, M1 |
| 2026-11-21 | Provisional application id `io.github.michalkonwiak.snipmood`, based on the owner's GitHub account. SNIP-M0-001 confirms or replaces it. | SNIP-M0-002 |
| 2026-11-21 | `compileSdk` 37.1, because current AndroidX libraries require it. `targetSdk` stays 36. | [ADR-0001](docs/adr/0001-technology-stack.md) |
| 2026-11-21 | App settings use platform `SharedPreferences` instead of `DataStore`. One boolean and one preset id do not justify a new dependency. | [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md), SNIP-M1-007 |
| 2026-11-21 | Prioritize the reported display cutout and compact layout defects before the next Smart Hide task. | SNIP-M6-008 |
| 2026-11-21 | Adopt a black interface with white primary actions after review of the adaptive layout. | SNIP-M6-009 |
| 2026-11-21 | Text detection ships with the first detection module. The QR decoder is tracked as SNIP-M5-008 and stays unevaluated until installed. | SNIP-M5-004 |
| 2026-11-22 | Add rebuild mode as M7: chats and feed posts are read into structured content and drawn again in a neutral layout. | [ADR-0007](docs/adr/0007-neutral-rebuild.md) |
| 2026-11-22 | Add Aztec, PDF417, and Data Matrix detection as SNIP-M5-010 after the owner's boarding pass was missed. | SNIP-M5-010 |
| 2026-11-22 | Faces and avatars use YuNet on ONNX Runtime with a 1.6 times square cover. Shipping it is the new SNIP-M5-009. | [ADR-0005](docs/adr/0005-local-ai-strategy.md), SNIP-M5-007 |
| 2026-11-21 | Keep the interface monochrome and let the user choose light or dark without leaving the current edit. | SNIP-M6-010 |
| 2026-11-22 | Encrypt My Identity rules with AES-GCM and a key generated by Android Keystore. | [ADR-0006](docs/adr/0006-my-identity-storage.md), SNIP-M5-006 |
| 2026-11-22 | Build M7 before the remaining M6 tasks, at the owner's request. M6 still gates the public beta. | SNIP-M7-001 |
| 2026-11-22 | Add M8: group chats and conversations across several screenshots, ahead of M6 at the owner's request. | SNIP-M8-001 |
| 2026-11-22 | Add M9: Rebuild recognizes the kind of screen, with a text reading as the fallback for any screenshot. | [ADR-0008](docs/adr/0008-screen-kinds.md) |
| 2026-11-22 | Add M10: production readiness, starting with a Polish and English interface, at the owner's request. The language follows the phone unless the user picks one in Settings. | SNIP-M10-001 |
| 2026-11-22 | Draw covers live in the editor and let one drag move any cover, at the owner's request after a test on a phone. | [ADR-0009](docs/adr/0009-live-covers-in-the-editor.md), SNIP-M10-002 |
| 2026-11-23 | Appearance follows the phone and moves to Settings. Replaces the light or dark button of SNIP-M6-010. | SNIP-M10-006 |
| 2026-11-23 | The first run is an introduction that ends with the four statements (FR-FR-1 changed). The interface uses Atkinson Hyperlegible Next. | SNIP-M10-006 |
| 2026-11-23 | Rebuild reads the screenshot as edited, after a review found it restored covered content. | [ADR-0007](docs/adr/0007-neutral-rebuild.md), SNIP-M10-006 |
| 2026-11-23 | Snipmood leads with protection, at the owner's request: for older people, children and parents, and anyone in a hurry. Examples and personas follow. | [docs/product.md](docs/product.md), SNIP-M10-006 |
| 2026-11-24 | Add M11: help people pause and ask someone they trust. Warning signs come after covering and calling, without a Senior mode at first. Non-negotiable 2 names the user-directed export as its only exception. | [ADR-0010](docs/adr/0010-asking-for-help.md) |
| 2026-11-24 | Remove Rebuild, pause SNIP-M11-004 to SNIP-M11-006, and test a workshop kit before building more, at the owner's decision. | [ADR-0011](docs/adr/0011-no-drawn-conversations.md) |
| 2026-11-26 | The app ships to Google Play as an App Bundle, and CI fails when one phone's download is over 40 MB. The universal APK is for testing only. | SNIP-M12-010 |
| 2026-11-26 | The app icon is a message with one line covered, on yellow, chosen by the owner from three options after the icon research. | SNIP-M12-009 |
| 2026-11-26 | The Play target audience is 18 and older instead of 15, so no question about minors arises. | [ADR-0013](docs/adr/0013-release-without-legal-review.md) |
| 2026-11-26 | License Apache-2.0, application id kept. Release without a legal review: each item for a lawyer is closed by a product decision, and the owner declares non-trader status on Google Play. | [ADR-0013](docs/adr/0013-release-without-legal-review.md), SNIP-M0-001 |
| 2026-11-26 | Build the close person (SNIP-M11-004) before the workshop test, at the owner's request. The message check stays paused. | [ADR-0012](docs/adr/0012-close-person-before-the-test.md) |
| 2026-11-25 | An export is the screenshot at its own resolution with a label under it. Templates, backgrounds, and captions are removed, and the design review of templates (SNIP-M3-005) will not be done. | [ADR-0011](docs/adr/0011-no-drawn-conversations.md), SNIP-M12-003 |

## Progress summary

Derived from task statuses above. Update it whenever a status changes.

| Milestone | Tasks | DONE | IN_PROGRESS | BLOCKED | TODO |
|---|---|---|---|---|---|
| M0 | 9 | 9 | 0 | 0 | 0 |
| M1 | 7 | 7 | 0 | 0 | 0 |
| M2 | 7 | 7 | 0 | 0 | 0 |
| M3 | 5 | 4 | 0 | 1 | 0 |
| M4 | 6 | 5 | 0 | 1 | 0 |
| M5 | 11 | 11 | 0 | 0 | 0 |
| M6 | 10 | 3 | 0 | 2 | 5 |
| M7 | 4 | 4 | 0 | 0 | 0 |
| M8 | 4 | 3 | 0 | 1 | 0 |
| M9 | 2 | 1 | 0 | 1 | 0 |
| M10 | 6 | 6 | 0 | 0 | 0 |
| M11 | 6 | 4 | 0 | 2 | 0 |
| M12 | 11 | 11 | 0 | 0 | 0 |

Next executable task: SNIP-M6-003. Smart Hide still misses names and passwords without a cue word. `RealTouchEditorTest.aCoverHeldAgainstTheEdgeWhileZoomedInScrollsTheView` fails in landscape at 2340 by 1080 (SNIP-M6-001). SNIP-M6-001 waits for physical phones, and SNIP-M6-002 needs the reference device. Owner tasks ready in parallel: the test of SNIP-M12-002.
