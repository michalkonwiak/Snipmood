# Architecture

This document explains how Snipmood is put together and why. Domain types are defined in [domain.md](../domain.md). Decisions with alternatives are in the [ADRs](adr/).

## System context

Snipmood is one Android app with no backend. It talks to Android only.

```text
 Other apps ──ACTION_SEND──▶ ┌──────────────────────────┐ ──FileProvider URI──▶ Share targets
 Photo Picker ─content URI─▶ │        Snipmood          │ ──MediaStore / SAF──▶ User's gallery or files
                             │  (no INTERNET permission) │
                             └──────────────────────────┘
                                         │
                              app-private storage only
```

Trust boundaries are drawn in [privacy-security.md](privacy-security.md#trust-boundaries).

## Modules and dependency direction

```text
app ──▶ render ──▶ core
 │                  ▲
 └──────────────────┘
detect (M5) ──▶ core
app ──▶ detect (M5)
ocrbench ──▶ core
```

Arrows point from the dependent module to its dependency. `core` depends on nothing in the project and on no Android API.

| Brief concern | Owner | Notes |
|---|---|---|
| Android platform adapters | `app` | Intents, Photo Picker, `ContentResolver`, `FileProvider`, `MediaStore`, lifecycle. |
| Image import and decoding | `app` (copy and session files), `render` (header check and decode) | Import copies bytes. `render` turns bytes into bitmaps with limits. |
| Domain logic | `core` | Types, geometry, reducer, history, preset registry, session state machine. |
| Privacy detection | `detect` (M5), deterministic matchers in `core` | Produces findings only. |
| Redaction operations | `core` decides which pixels, `render` fills them | Split so the geometry is testable without Android. |
| Creative transformations | `core` (presets, layout math), `render` (drawing) | |
| Export and sharing | `render` (encode), `app` (artifact files, share and save intents) | |
| Local persistence | `app` session store | The only writer of session files. |
| Presentation and UI | `app` | Compose screens and view models. |

This is three modules, not nine layers. A concern gets its own module only when a dependency rule needs enforcing, such as "domain code cannot import Android".

### Rules

- `core` has no `android.*` or `androidx.*` imports. It is a Kotlin JVM module, so Android APIs do not compile there, and `core/build.gradle.kts` rejects any Android dependency at configuration time.
- `render` exposes two public entry points, `decode(...)` and `execute(plan, ...)`, plus the encoder. Everything else is `internal`. Kotlin explicit API mode is on in `render`, so every public declaration needs a visibility modifier.
- Only the session store in `app` creates or deletes files under `sessions/` and `exports/`.
- Share and save functions accept `ExportArtifact`. No public function accepts a source `Bitmap` or source file and returns a URI.
- View models hold `SessionState` and send `EditCommand` to `core`. Compose code does not compute geometry. It calls `ViewTransform`.
- `ocrbench` is a benchmark library for OCR candidates. No module depends on it, so its dependencies, including ML Kit and its telemetry, never reach the app. Its test manifest removes network permissions so candidates run as they would ship.

## Runtime flow

```text
Intent or picker result
  └▶ ImportUseCase (app): copy URI to session dir, byte limit
       └▶ render.decode: header check, size limits, decode source + preview
            └▶ SessionState.Editing
                 │  user gestures ─▶ EditCommand ─▶ core reducer ─▶ new EditDocument ─▶ save JSON
                 │  preview: core.planRender(doc, Preview) ─▶ render.execute ─▶ preview bitmap
                 └▶ Export: core.planRender(doc, Export) ─▶ render.execute ─▶ PNG file ─▶ ExportArtifact
                        └▶ share (FileProvider) or save (MediaStore / SAF)
```

## Threading

- Main thread draws the preview bitmap and the drag rect and handles gestures.
- Decode, render, and encode run in coroutines on `Dispatchers.Default`. File copies run on `Dispatchers.IO`.
- A new preview render cancels the previous one. Preview renders are debounced to at most one in flight.
- The session state lives in one `StateFlow` owned by the session view model. No other object holds a mutable copy.

## Errors at boundaries

Validation happens where data enters the app: the URI copy, the image header, the decoded size, and the JSON document on restore. Each boundary converts failures into a `FailureReason` value. Code inside `core` trusts its own types and does not re-check them.

## Logging

All logging goes through a `SafeLog` object in `app` that accepts only enum event codes and numeric fields such as durations and pixel counts. It has no `String` message parameter, so user content cannot be logged by accident. The root Gradle task `checkNoRawLogging`, part of `./gradlew check`, fails on `android.util.Log`, `println`, `System.out`, `System.err`, or `printStackTrace` in any module source outside `SafeLog.kt`. Release builds strip `SafeLog.debug` calls with an R8 `-assumenosideeffects` rule in `app/proguard-rules.pro`.

## Native bridges

There is no TypeScript layer, so there is no JavaScript bridge (see [ADR-0001](adr/0001-technology-stack.md)). The only cross-module contracts are the Kotlin interfaces of `render` and `detect`. In M5, an OCR engine with a C++ core (Tesseract or ONNX Runtime) is wrapped inside `detect`. Only `detect` sees JNI types.

## Repository layout (target after M0)

```text
AGENTS.md            Rules for coding agents
plan.md              Tasks and status (canonical)
domain.md            Domain model (canonical)
README.md
docs/                Explanations, strategies, ADRs
app/                 Android application module
render/              Android library: decode, execute, encode
core/                Kotlin JVM library: domain
ocrbench/            Android library: OCR candidate benchmark, never shipped
tools/               Python tools (uv project), docs checker
fixtures/            Synthetic test images and their generators' outputs
.github/workflows/   CI
```
