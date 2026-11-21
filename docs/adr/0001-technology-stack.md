# ADR-0001: Native Kotlin and Jetpack Compose for the Android app

- Status: Accepted
- Date: 2026-11-21
- Deciders: project owner (pending review), initial architecture pass

## Context

Snipmood is an Android-first app whose core job is pixel-exact image editing: decode a screenshot, let the user draw redactions, compose the result onto a template, and export a flattened PNG. The privacy promise depends on one property above all others. The pixels the user sees in the preview must be the pixels the export produces, with redactions burned in.

The initial brief proposed React, TypeScript, and Capacitor, with native Kotlin where needed. The brief also asked for an explicit evaluation against fully native Kotlin and Jetpack Compose.

## Problem

Which UI and application stack gives the most reliable path to correct, private, fast image editing on mid-range Android phones, with a codebase that outside contributors can audit?

## Considered alternatives

### A. React, TypeScript, and Capacitor, with native plugins for image work

The UI runs in a WebView. Image decode, redaction, render, and export run in a Kotlin plugin.

- The editor needs to draw the image and the masks while the user drags. In a WebView that means an HTML canvas renderer. Export must run natively for memory and metadata control. That gives two renderers that must agree pixel for pixel, which is the exact failure the privacy promise cannot tolerate.
- Sending pixels across the Capacitor bridge means base64 strings or file URLs. Both add copies of the source image in memory or on disk.
- The WebView adds an engine whose caching, logging, and network behavior the app does not fully control. The default Capacitor Android template declares `INTERNET`. Reports suggest a production build that loads bundled assets can work without it, but that is not verified for current Capacitor 8 (see [research](../research-and-sources.md)).
- Benefits are real. Web skills are common among contributors, and the same UI code could later target iOS.

### B. Kotlin and Jetpack Compose, with a pure Kotlin domain module (chosen)

- One language from touch input to encoded file. The preview and the export run the same render code at different scales.
- Direct control over `Bitmap` allocation, decode limits, and threads.
- No WebView, so no `INTERNET` permission is needed for the UI layer.
- The domain logic (geometry, commands, render planning) lives in a Kotlin JVM module that runs in plain unit tests.
- Cost. Contributors need Kotlin and Compose. There is no iOS path without more work.

### C. Flutter

- Has its own renderer (Skia or Impeller), so preview and export could share code.
- Adds a second runtime, a Dart toolchain, and platform channels for Android intents and `FileProvider`. It solves the renderer problem of option A but brings in a stack the brief did not ask for.

### D. React Native

- Same split-renderer problem as A unless every canvas operation runs natively, at which point the TypeScript layer only lays out buttons.

## Decision

Build the Android app in Kotlin with Jetpack Compose. Organize it as three Gradle modules for the MVP:

| Module | Kind | Owns |
|---|---|---|
| `core` | Kotlin JVM library, no Android dependency | Domain types from [domain.md](../../domain.md), geometry, `EditCommand` reducer, `EditHistory`, preset registry, `planRender`, session state machine. |
| `render` | Android library | Decoding with limits, executing a `RenderPlan` on `Canvas`, PNG encoding. |
| `app` | Android application | Compose UI, intents and Photo Picker, session storage, `FileProvider`, share and save. |

A `detect` Android library joins in M5 for Smart Hide. Python lives in `tools/` for evaluation, dataset generation, and docs checks. It is never shipped in the app. TypeScript is not used.

Proposed platform levels, to confirm in SNIP-M0-002:

- `minSdk` 28 (Android 9). `ImageDecoder` exists from API 28 and gives target-size decoding, header inspection before allocation, and HEIF support without extra libraries.
- `targetSdk` 36. Google Play requires API 36 for new apps and updates from 31 August 2026 (checked 2026-11-21).
- `compileSdk` 37.1. Compose BOM 2026.11.01 and `androidx.core` 1.19 refuse to build against a lower level (found in SNIP-M0-002). `compileSdk` only changes which APIs are visible at build time, so it does not change behavior on devices.

## Rationale

The single-renderer property decides it. Option B makes "the preview shows the export" true by construction instead of by testing two implementations against each other. Every other factor (memory control, no WebView, no network permission, testable domain) points the same way. The main benefit of option A, web familiarity and a path to iOS, does not help the MVP, which is Android only.

## Trade-offs

- Fewer potential contributors than a web stack.
- iOS requires new UI code later. `core` has no Android dependency, so Kotlin Multiplatform could share it if iOS becomes a goal.
- `minSdk` 28 excludes Android 8.1 and earlier. The share of active devices below API 28 must be checked against current distribution data before release.

## Consequences

- `core` must stay free of `android.*` imports. A Gradle check fails the build if it gains an Android dependency (SNIP-M0-003).
- UI state flows one way. Compose screens read `SessionState` and send `EditCommand` values. Screens never mutate documents.
- Render tests need real Android graphics. They run with Robolectric native graphics on the JVM where it works, and as instrumented tests otherwise (see [testing strategy](../testing-strategy.md)).

## Revisit when

- iOS becomes a committed target. Evaluate Kotlin Multiplatform for `core` and Compose Multiplatform for UI first.
- Compose cannot hold 60 fps for mask dragging on the reference mid-range device after profiling.
- The project owner has a constraint this ADR did not consider, such as a team that only knows TypeScript.
