# Snipmood domain model

This file is the canonical source of truth for the Snipmood domain. Code, tests, and other documents use the names defined here. If code and this file disagree, one of them has a bug. Fix the code or change this file in the same change, and record the reason in the [plan decision log](plan.md#decision-log).

Status of every concept is marked **MVP** or **Post-MVP**. Post-MVP concepts are defined now so that MVP types leave room for them without carrying them.

## The three images

Snipmood handles three different images. Most privacy bugs come from confusing them, so every module names which one it holds.

| Image | What it is | Where it lives | Who may see it |
|---|---|---|---|
| **Source image** | The decoded pixels the user imported, unmodified. Contains everything the user wants to hide. | App-private, no-backup session directory, and in memory while editing. | Only the editor. Never shared, never exported, never logged. |
| **Preview** | A downscaled render of the edit document, drawn on screen. | Memory only. | The user, on their own screen. |
| **Export artifact** | The flattened PNG produced by the renderer at output resolution, with redactions burned into the pixels. | App-private cache `exports/` directory until shared or saved. | Anyone the user shares it with. |

The share and save paths accept only an `ExportArtifact`. They have no parameter that can hold a source image. See [ADR-0003](docs/adr/0003-image-processing-pipeline.md).

## Coordinate spaces

All edit data is stored in **source space**. Other spaces exist only inside a function that converts into or out of source space.

| Space | Origin and units | Used by |
|---|---|---|
| Encoded space | Pixels as stored in the file, before EXIF orientation. | Decoder input only. |
| **Source space** | Pixels of the source image after EXIF orientation is applied. Integer pixels, origin top left, x right, y down. | `RedactionRegion`, `CropRect`, `DetectionFinding`. The only space that is persisted. |
| Preview space | Pixels of the downscaled preview bitmap. `preview = source * previewScale`. | Preview rendering. |
| Content space | The cropped and rotated image, in source-pixel units. | `ViewTransform` fitting and zoom. |
| Viewport space | Screen pixels in the editor, after pan and zoom. | Touch input and on-screen drawing. |
| Output space | Pixels of the export canvas defined by the `TransformationPreset`. | Template composition and export. |

The decoder applies EXIF orientation once, so encoded space never leaks past the decoder. Rotation chosen by the user (`QuarterTurn`) and the crop are document transforms applied after redaction, so a redaction never has to be recomputed when the user rotates or crops.

### Conversion rules

- `ViewTransform` holds `scale` and an offset and maps viewport space to content space and back. Content space is the cropped, rotated image measured in source pixels (`contentSize(source, crop, rotation)`). `EditorProjection` composes `ViewTransform` with `contentMapping(source, crop, rotation)`, so every gesture converts viewport points straight to source space. Covers therefore stay in source space at any crop and rotation. Both are pure values in `core`.
- `editorFrame(document, template)` gives the frame the editor fits and the `ContentMapping` from source space into it. In template view the frame is the export canvas and the mapping places the content into `layout(document).placement`, so gestures on the template still land in source space. In crop mode the frame is the bare content.
- In crop mode the editor shows the whole image with the current rotation. The crop rect is edited as a pseudo-region (`asCropEditing`, `CROP_REGION_ID`) with the same move and resize rules, and `asCropCommand` turns the result into `SetCrop`.
- A rect converted from source space into any smaller or equal raster space rounds **outward**: floor for left and top, ceil for right and bottom. Outward rounding guarantees that every source pixel inside a redaction is covered in the target raster.
- A rect converted from viewport space into source space (user input) rounds to the nearest pixel and is then clamped to the image bounds.

The functions in `core/Geometry.kt` implement these rules. `PixelRect.scaledOutward(scale, target)` maps source space into a raster at scale 1 or below. `ViewTransform.toSourceRect(a, b)` turns two viewport points from a gesture into a source rect. `ContentMapping(crop, rotation, placement)` maps source space through crop and quarter-turn rotation into a placement rect in output space and back, and `FloatRect.outwardPixels(bounds)` turns a mapped rect into covering output pixels.

## Core types

Types are written in Kotlin-like notation. `core` is a pure Kotlin JVM module, so every type below is testable without Android unless marked otherwise.

### Identifiers and primitives

| Type | Definition | Invariant |
|---|---|---|
| `SessionId` | Value class around a random UUID. | Generated on import. Never derived from file names or content. |
| `RegionId` | Value class around a UUID. | Unique within one `EditDocument`. |
| `ImageSize` | `width: Int`, `height: Int`. | Both greater than 0. Product of the two is at most `MAX_SOURCE_PIXELS`. |
| `PixelRect` | `left`, `top`, `right`, `bottom: Int`, right and bottom exclusive. | `left < right`, `top < bottom`. Constructed only through `PixelRect.within(size, ...)`, which clamps to `0..width` and `0..height` and rejects empty results. |
| `OpaqueColor` | ARGB `Int`. | Alpha is exactly 255. Constructor rejects any other alpha. |
| `QuarterTurn` | Enum `R0`, `R90`, `R180`, `R270`. | Free-angle rotation is out of MVP scope. |

`MAX_SOURCE_PIXELS` is a proposed 25,000,000 (about 100 MB as ARGB_8888). [docs/performance.md](docs/performance.md#memory-budget) owns the number and how it was chosen.

### SourceImage (MVP)

Responsibility. Describes the imported image and where its private copy lives. It does not hold pixels.

| Field | Type | Notes |
|---|---|---|
| `sessionId` | `SessionId` | Owning session. |
| `size` | `ImageSize` | Source space, after orientation. |
| `format` | `SourceFormat` enum: `PNG`, `JPEG`, `WEBP`, `HEIF` | Detected from the file header, not from the MIME type the sender claims. |
| `byteLength` | `Long` | At most `MAX_SOURCE_BYTES`, proposed 50 MB. |

The private copy is always at `noBackupFilesDir/sessions/<sessionId>/source`. The session store in `app` derives the path from `sessionId`, so `SourceImage` carries no file reference and `core` stays free of Android types.

Ownership. The session store creates it on import and deletes the private file when the session ends.

Lifetime. From a successful import until the session is discarded, exported and closed, or removed by the stale-session sweep.

Invalid states. A `SourceImage` without a readable private file is not representable after import. If the file disappears (for example, the user clears app data), the session moves to `Failed(SourceLost, resume = null)`.

Security. The original content URI is not stored. The copy exists so that editing survives process death after the share grant expires. See [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md).

### ImageMetadata (MVP, intentionally small)

Snipmood reads only the metadata it needs to decode correctly: pixel dimensions and EXIF orientation. It does not read, keep, or copy location, device, author, or timestamp metadata. The export artifact carries no metadata from the source. The export encoder writes no EXIF and no text chunks, and the security tests in [docs/testing-strategy.md](docs/testing-strategy.md#render-and-security-regression-tests) check the PNG chunk list.

### RedactionRegion (MVP)

Responsibility. One area of the source image that the export must replace.

| Field | Type | Notes |
|---|---|---|
| `id` | `RegionId` | |
| `rect` | `PixelRect` | Source space. Rectangles only in MVP. |
| `method` | `RedactionMethod` | |
| `origin` | `RegionOrigin` | `Manual` or `FromFinding(findingId)` (Post-MVP). |

Invariants.

- `rect` lies inside `SourceImage.size`. `PixelRect.within` enforces this at construction.
- A region covers the same source pixels regardless of crop, rotation, preset, or zoom.
- In the export artifact, every output pixel whose pre-image lies inside `rect` has the color that `method` defines. No output pixel derives from an original source pixel inside `rect`.

### RedactionMethod (MVP: one variant)

```kotlin
sealed interface RedactionMethod {
	data class SolidFill(val color: OpaqueColor) : RedactionMethod
}
```

MVP ships `SolidFill` only. Blur and pixelation are not redaction methods. Both keep information that can be recovered for text and faces, so they would break the "reliable redaction" principle. A future decorative blur would be a style effect, never a `RedactionMethod`, and the UI must not present it as hiding content. Adding a variant requires an ADR that shows the new method destroys the original pixels.

### CropRect (MVP)

A `PixelRect` in source space, or `null` for the full image. Crop is applied after redaction. A crop smaller than 16 by 16 source pixels is rejected.

### TransformationPreset and Style (MVP)

Responsibility. Describe how the edited screenshot is placed on an output canvas.

```kotlin
enum class PresetId { STORY_9_16, SQUARE_1_1, CHAT_CARD }

data class TransformationPreset(
	val id: PresetId,
	val canvas: CanvasRule,       // Fixed(1080, 1920), Fixed(1080, 1080), or FitWidth(1080, maxHeight = 2400)
)

data class Style(
	val background: Background,   // Solid(OpaqueColor) or LinearGradient(start, end, angleDegrees)
	val paddingFraction: Float,   // 0.0..0.2 of canvas width
	val cornerRadiusFraction: Float, // 0.0..0.1 of the placed image width
	val shadow: Boolean,
	val caption: Caption?,        // Optional user text, max 120 characters
)
```

`layout(document)` in `core/Presets.kt` returns a `Layout(canvas, placement, cornerRadius)`. The placement is the cropped and rotated content scaled to fit inside the padding, with its aspect ratio kept and centered. Padding is a fraction of the canvas width, and the corner radius is a fraction of the placed width. A per-preset default style is not modeled yet, because nothing reads it. The style stays the same when the user switches presets.

Presets are a registry in `core` (one list, one place). The UI lists presets by reading the registry, and tests iterate the same registry. Adding a preset means adding one entry.

`CHAT_CARD` has a fixed output width and derives its height from the cropped image aspect ratio, capped at `maxHeight`. If the content is taller than the cap, the image is scaled down to fit. It is never cropped silently.

A caption reserves a band of `CAPTION_BAND_FRACTION` (16%) of the canvas width below the image, inside the padding. The image fits in the space that remains, and a chat card grows by the band. The executor draws the caption centered, at 4.5% of the canvas width, wrapped to at most 3 lines and ellipsized, in the bundled Atkinson Hyperlegible Bold. The text is dark or white depending on the background's luminance.

Caption text is user-authored and may itself be personal. It is treated with the same rules as the edit document. It is never logged.

### EditDocument (MVP)

Responsibility. The complete, serializable description of the user's edit. Everything the renderer needs, apart from source pixels.

| Field | Type |
|---|---|
| `schemaVersion` | `Int`, starts at 1 |
| `source` | `ImageSize` and `SourceFormat` of the source |
| `redactions` | `List<RedactionRegion>`, draw order |
| `crop` | `CropRect?` |
| `rotation` | `QuarterTurn` |
| `preset` | `PresetId` |
| `style` | `Style` |
| `revision` | `Long`, increases by one on every applied command |

Invariants.

- Every region is valid for `source`.
- `revision` never decreases within a session, including across undo. Undo creates a new revision whose content equals an earlier one.
- The document is immutable. Changes go through `EditCommand`.

Serialization. JSON through `kotlinx.serialization`, written to the session directory after each committed command for process-death recovery. The write goes to `document.json.tmp` and is renamed over `document.json`, on one process-wide single-threaded queue (`SessionWrites`) that also runs session deletes. Leaving the screen therefore cannot cancel a pending write, and a write cannot race a delete. Unknown `schemaVersion` values fail decoding with a typed error, and the session moves to `Failed(DocumentUnreadable, resume = null)`. The document is never written to logs, crash reports, the clipboard, or shared files.

### EditCommand and EditHistory (MVP)

All edits are commands applied by one pure reducer:

```kotlin
sealed interface EditCommand {
	data class AddRegion(val id: RegionId, val rect: PixelRect, val method: RedactionMethod) : EditCommand
	data class UpdateRegion(val id: RegionId, val rect: PixelRect) : EditCommand
	data class SetMethod(val id: RegionId, val method: RedactionMethod) : EditCommand
	data class RemoveRegion(val id: RegionId) : EditCommand
	data class SetCrop(val crop: PixelRect?) : EditCommand
	data class Rotate(val turn: QuarterTurn) : EditCommand // relative: adds `turn` to the current rotation
	data class SelectPreset(val preset: PresetId) : EditCommand
	data class SetStyle(val style: Style) : EditCommand
}

sealed interface EditOutcome {
	data class Applied(val document: EditDocument) : EditOutcome
	data class Rejected(val error: EditError) : EditOutcome
}

fun EditDocument.apply(command: EditCommand): EditOutcome
```

The caller creates the `RegionId` for `AddRegion`, so the reducer stays pure and deterministic. `EditError` is `RectOutsideSource`, `DuplicateRegion`, `RegionNotFound`, `CropTooSmall`, or `NoChange`. A command that would not change the document is rejected with `NoChange`, so the revision and the undo history only move on real edits. `Style`, `Caption`, and `Background.LinearGradient` check their ranges in their constructors, so an invalid style cannot exist.

Gestures become commands in `core/EditorGesture.kt`, which keeps the rules testable without Android. `beginGesture` hit-tests in viewport pixels. A handle of the selected region resizes it, any region under the finger moves, and anywhere else the gesture draws ([ADR-0009](docs/adr/0009-live-covers-in-the-editor.md)). `finish` returns one `GestureResult`: `Command` (exactly one `AddRegion`, `UpdateRegion`, or `RemoveRegion`, with the region to select), `Select` (a tap, or a grab that changed nothing), or `Nothing`. A gesture shorter than the tap slop is a tap. A second finger on the same region turns the gesture into `Scale`. A second finger anywhere else cancels it and becomes pan and zoom.

`EditHistory.commit(command)` returns `HistoryOutcome.Changed(history)` or `Unchanged(error)`. `undo()` and `redo()` return `null` when there is nothing to move to. `DocumentCodec` encodes the document as JSON through private surrogate classes and decodes to `Decoded`, `UnknownSchemaVersion`, or `Malformed`. Decoding rebuilds every value through the domain constructors, so a tampered file cannot produce a document that breaks an invariant.

`EditHistory` keeps past and future document snapshots. Documents are small (a few kilobytes), so snapshots are simpler and safer than inverse commands. History is bounded at 100 entries, oldest dropped first. A drag gesture produces one command when the finger lifts, not one per frame. During the drag, the UI shows a transient rect that is not part of the document.

### RenderPlan (MVP)

Responsibility. A pure, device-independent description of how to produce output pixels from a source bitmap and an `EditDocument` at a given scale. `core` computes it. The `render` module executes it on `android.graphics.Canvas`.

```kotlin
data class RenderPlan(
	val outputSize: ImageSize,
	val redactions: List<Redaction>, // Redaction(rect, color), in the raster space of the bitmap being drawn on
	val crop: PixelRect,
	val rotation: QuarterTurn,
	val placement: Placement,        // destination rect in output space, corner radius
	val background: Background,
	val shadow: Boolean,
	val caption: CaptionLayout?,
)

fun planRender(document: EditDocument, target: RenderTarget): RenderPlan
// RenderTarget.Preview(size) or RenderTarget.Export
```

`RenderPlan` holds `inputSize`, `redactions`, `crop`, `rotation`, and an optional `Composition(canvas, placement, cornerRadius, background, shadow)` from `layout(document)`. The output size is the composition canvas, or the rotated crop when there is no composition. An export always has a composition. A preview target is `Preview(size, template)`. The editor uses `template = false`, because its gesture mapping works on content. A template preview scales the canvas down to the preview resolution. `previewSize(source, maxSide)` in `core` is the one function that computes the preview raster size, and the decoder uses it. The executor copies the working raster before filling, so the decoded base preview stays reusable after each edit.

Preview and export use the same `planRender` and the same executor. Only the scale differs. The editor preview leaves the covers out, and the editor canvas draws them from the document in source space ([ADR-0009](docs/adr/0009-live-covers-in-the-editor.md)). The export always burns them in, rounded outward, so it never covers less than the editor showed.

Order of operations inside the executor, which the security invariants depend on:

1. Fill every redaction rect on the mutable working bitmap (source or preview raster) with anti-aliasing off.
2. Apply crop and rotation.
3. Draw the background (solid or linear gradient), the shadow, and the cropped, rotated content scaled into the placement and clipped to a rounded rect, onto the output canvas. The caption comes in SNIP-M3-004.
4. Encode.

Step 1 runs before any scaling, so filtering in later steps can only blend redaction color with non-secret neighbors.

### ExportConfiguration (MVP)

| Field | Type | Notes |
|---|---|---|
| `format` | `ExportFormat` enum with one value, `PNG` | JPEG and WebP are Post-MVP and need a metadata review. |
| `outputSize` | `ImageSize` | Derived from the preset. Not user-editable in MVP. |

Metadata policy is not a field. The encoder always writes none. A field would suggest that a "keep metadata" option exists.

### ExportArtifact (MVP)

| Field | Type | Notes |
|---|---|---|
| `sessionId` | `SessionId` | |
| `documentRevision` | `Long` | The `EditDocument.revision` it was rendered from. |
| `size` | `ImageSize` | Output space. |
| `sha256` | `String` | Hash of the encoded file, used by tests and to detect tampering between render and share. |
| `fileName` | `String` | Random name of the file in `cacheDir/exports/<sessionId>/`. The session store in `app` resolves the full path. |

Invariants.

- Share and save accept only `ExportArtifact`.
- An artifact is **current** only while `documentRevision == document.revision`. Any edit makes it stale, and the share and save actions are disabled until a new export completes.
- The file name is random. It contains no part of the source file name, user text, or timestamp.

Lifetime. Created by a successful export. Shared through `FileProvider` with a read-only URI grant. Deleted when the session closes, or by the startup sweep if the process died. A share target may still be reading the file when the user closes the session, so deletion on close waits until the app goes to the background or the next startup. See [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md).

## Session lifecycle

`EditSession` is a state machine. Its state is one sealed type, not a set of booleans.

```kotlin
sealed interface SessionState {
	data class Importing(val sessionId: SessionId) : SessionState
	data class Editing(val source: SourceImage, val history: EditHistory) : SessionState
	data class Exporting(val editing: Editing) : SessionState
	data class Exported(val editing: Editing, val artifact: ExportArtifact) : SessionState
	data class Failed(val reason: FailureReason, val resume: Editing?) : SessionState
	data object Closed : SessionState
}

fun SessionState.on(event: SessionEvent): Transition // Moved(next) or Rejected(from, event)
```

`Exporting`, `Exported`, and `Failed` hold the `Editing` state they came from, so returning to the editor keeps the full history. `Failed.resume` is `null` only when there is nothing to return to (import failures). Events are `ImportSucceeded`, `ImportFailed`, `EditApplied`, `ExportRequested`, `ExportSucceeded`, `ExportFailed`, `ExportCancelled`, `Dismiss`, and `Close`. `EditApplied` is accepted only if the new history is for the same source and has a higher revision. `ExportSucceeded` is accepted only for the same session and the revision being exported.

```text
             import ok                 export requested
Importing ─────────────▶ Editing ───────────────────────▶ Exporting
    │                     ▲   ▲                              │   │
    │ import/decode fail  │   │ edit (artifact now stale)    │   │ render or write fail
    ▼                     │   │                              │   ▼
  Failed ◀────────────────┼───┼──────────────────────────────┼─ Failed (source kept,
    │                     │   │                              │   user returns to Editing)
    │ dismiss             │   └──────────── Exported ◀───────┘ export ok
    ▼                     │                  │
  Closed ◀────────────────┴──────────────────┘ close or discard
```

| From | Event | To | Side effects |
|---|---|---|---|
| `Importing` | Copy, header check, and decode succeed | `Editing` | Source copied to the session directory. Empty document at revision 0. |
| `Importing` | Any import failure | `Failed(reason, resume = null)` | Partial copy deleted. |
| `Editing` | Command applied | `Editing` | Document saved. Revision increases. |
| `Editing` | Export requested | `Exporting` | Render runs off the main thread. |
| `Exporting` | Render and encode succeed | `Exported` | Artifact file written and hashed. |
| `Exporting` | Failure, including low memory | `Failed(reason, resume = editing)` | Partial output deleted. `Dismiss` returns to `Editing`. |
| `Failed` | Dismiss | `resume`, or `Closed` if `resume` is `null` | |
| `Exporting` | User cancels | `Editing` | Render job cancelled. Partial output deleted. |
| `Exported` | Command applied | `Editing` | Artifact marked stale and scheduled for deletion. |
| `Exported` | Share or save | `Exported` | Uses `artifact` only. |
| Any | Close or discard | `Closed` | Session directory deleted at once. No other app reads it, so there is no reason to wait. Only export files wait (see `ExportArtifact`). Starting a new import closes the open session, so at most one session exists. |
| Any | Process death | Restored on next start | See recovery below. |

`FailureReason` is a closed enum: `UnsupportedFormat`, `TooLarge`, `CorruptImage`, `ReadDenied`, `OutOfMemory`, `StorageFull`, `SourceLost`, `DocumentUnreadable`, `RenderFailed`. Each value maps to one user-facing message in [docs/ux-flows.md](docs/ux-flows.md#failure-states).

There is no separate `Review` state in MVP. The export preview is part of `Editing`. When Smart Hide arrives, detection review is a sub-state of `Editing` (see below), because the user keeps editing during review.

### Recovery after process death

1. On start, the session store lists `noBackupFilesDir/sessions/`.
2. The newest session with a non-empty `source` file younger than 24 hours is offered as "Continue editing", with a thumbnail rendered through `planRender`, so it shows the covers and never the raw source. It is restored as `Editing` with the saved `document.json` at its saved revision. A session that was `Exporting` is restored as `Editing`, because a half-written export is never trusted. Undo history is not saved, so a restored session starts with an empty history. A document that fails to decode, or that describes a different source size or format, ends the session with `DocumentUnreadable`.
3. Every other entry in `sessions/` is deleted, including `source.partial` leftovers, and all of `cacheDir/exports/` is deleted. No export can still be in use at startup, because no session is open. `SessionStore.sweep` implements steps 1 to 3 and is idempotent.

### Backgrounding and memory pressure

- When the app goes to the background, the session keeps its state. The source bitmap may be released and decoded again on return.
- On `onTrimMemory` at `TRIM_MEMORY_BACKGROUND` or higher, the editor releases the full-resolution bitmap and keeps only the preview.
- An `OutOfMemoryError` during export moves to `Failed(OutOfMemory, resume = editing)` with a retry option. It never falls back to a lower resolution silently.

## Smart Hide concepts (Post-MVP)

These types live in `core` once M5 starts. The MVP types above do not reference them, except `RegionOrigin.FromFinding`, which is added in M5.

### DetectionFinding

| Field | Type | Notes |
|---|---|---|
| `id` | `FindingId` | |
| `category` | `SensitiveCategory` | `ONE_TIME_CODE`, `ACCOUNT_NUMBER`, `CARD_NUMBER`, `EMAIL`, `PHONE`, `URL`, `INVITE_LINK`, `QR_CODE`, `BARCODE` (Aztec, PDF417, Data Matrix), `FACE`, `AVATAR`, `HANDLE`, `MY_IDENTITY_MATCH` |
| `rect` | `PixelRect` | Source space. |
| `confidence` | `DetectionConfidence` | |
| `detector` | `DetectorRef` | Detector id and version, for regression tracking. |
| `decision` | `UserDecision` | `Pending`, `Accepted(regionId)`, `Rejected`. |

Recognized text stays local to detection. Suggestions and their decisions live in memory during review. An accepted redaction persists its source rectangle and the random finding ID in `RegionOrigin.FromFinding`. Manual redactions and older documents omit that ID.

### Text matchers

`TextMatchers.findAll(lines, bounds)` in `core` finds `EMAIL`, `INVITE_LINK`, `URL`, `ACCOUNT_NUMBER`, `CARD_NUMBER`, `ONE_TIME_CODE`, `PHONE`, and `HANDLE` matches in `RecognizedLine`s (OCR words with boxes). The box of a match is the union of the boxes of the words its characters touch, so a partly matched word is covered whole. Matches never share characters. Earlier categories in this order win an overlap: email, invite link, URL with a scheme, bare URL, account number, card number, one-time code, phone, handle. Account numbers are checked with ISO 13616 and cards with Luhn. A Polish account number or a grouped card number that fails its check is still proposed as `MEDIUM`, because OCR may have misread a digit. A one-time code is 4 to 8 digits near a cue word such as `kod`, `BLIK`, or `code`, and is `HIGH` within 25 characters of it. Codes next to their cue on the line above or below, and account and card numbers wrapped onto a second line, are found too. Codes and passwords with letters, home addresses, names, and PESEL numbers are not. Phone numbers use `libphonenumber` with `Leniency.POSSIBLE` in the caller's ordered region list, which defaults to PL. If readings from different regions overlap, the longest span wins, with the region order breaking ties. A valid number is `HIGH`, and a number that is only possible is `MEDIUM`, because a missed number costs more than an extra box.

### DetectionConfidence

`High`, `Medium`, or `Low`, derived from a detector score by thresholds that each detector version defines. Thresholds are calibrated per category in [docs/ai-ml-strategy.md](docs/ai-ml-strategy.md#threshold-calibration). Deterministic validators, such as an email pattern that also passes structural validation, produce `High`.

### DetectionRun and coverage

```kotlin
sealed interface DetectionRun {
	data object NotRun : DetectionRun
	data class Running(val started: Instant) : DetectionRun
	data class Completed(val findings: List<DetectionFinding>, val coverage: Coverage) : DetectionRun
	data class Failed(val reason: DetectionFailure) : DetectionRun
}

data class Coverage(
	val evaluated: Set<SensitiveCategory>,
	val failed: Set<SensitiveCategory>,
	val notEvaluated: Set<SensitiveCategory>,
)
```

Invariants.

- A category is failed when any detector for it fails. Results from detectors that finish are retained. If no detector finishes, the run is `Failed`.
- `NotRun`, `Failed`, and any category in `failed` or `notEvaluated` are never shown as "nothing found". The UI shows three distinct messages, defined in [docs/ux-flows.md](docs/ux-flows.md#smart-hide-review-post-mvp).
- Accepting a finding issues an ordinary `AddRegion` command with `origin = FromFinding(id)`. Findings never write pixels themselves, so a finding the user does not accept never changes the export.
- Detection never runs on the export artifact as a "safety check" that implies the output is safe.

### PrivacyRule (My Identity)

| Field | Type | Notes |
|---|---|---|
| `id` | `RuleId` | |
| `kind` | `RuleKind` | `ExactText` (case-insensitive), `Handle` (matches with or without a leading `@`). |
| `value` | `String` | The user's own identifiers. Highly sensitive. |

Rules are encrypted at rest in app-private, no-backup storage with an Android Keystore key. A handle is stored without its optional leading `@`. Matches are case-insensitive and use one OCR line at a time. The matcher returns source rectangles without rule text. Rules are never synced, exported, or logged. [ADR-0006](docs/adr/0006-my-identity-storage.md)

## Neutral rebuild

Rebuild mode turns a chat screenshot into a neutral image ([ADR-0007](docs/adr/0007-neutral-rebuild.md)). These types live in `core`.

```kotlin
enum class Side { THEM, ME }

sealed interface TranscriptItem {
	data class Message(val side: Side, val text: String, val speaker: Int = 0) : TranscriptItem
	data class Separator(val text: String) : TranscriptItem
}

data class Transcript(val items: List<TranscriptItem>)

data class ChatLine(val text: String, val box: PixelRect, val background: OpaqueColor, val ground: LineGround = LineGround.Unknown)
sealed interface LineGround { Unknown; Page; Bubble(rect) } // known only over a wallpaper
```

`ChatReader.read(lines, size)` turns OCR lines into a `Transcript`:

- Lines in the top and bottom bands of the screen are app chrome (status bar, header, input field) and are dropped.
- A short line centered on the screen is a `Separator`, such as a date.
- A line whose center lies left of the middle is `THEM`, right of it is `ME`.
- Consecutive lines on the same side, with the same background color and a small vertical gap, form one `Message`. Their texts are joined with a space.
- In a group chat, a short incoming line on another background right above an incoming bubble is a speaker's name. It is not kept: it only numbers the speakers in order of appearance, and the following incoming messages carry that `speaker` index until the next name.

Rebuild reads the screenshot with its crop, rotation, and covers applied, so covered content never reaches a reading. Layout is judged with covers filled in the page color.

Before any reading is chosen, `ScreenClassifier.scores(lines, size, page, media, avatars)` scores the screenshot as `CHAT`, `POST`, `HOME`, or `TEXT` ([ADR-0008](docs/adr/0008-screen-kinds.md)). Any screenshot also reads as text: `DocumentReader.read(lines, size)` returns `TextBlock(text, heading)` values in reading order, with the status and navigation bands left out, lines of one size reflowed into paragraphs, and a change of size kept on its own line.

A feed post screenshot reads into a `FeedPost(media: PixelRect, caption: String)`. `MediaLocator.find(pixels, width, height)` finds the media region from pixels alone: the tallest band of rows that nearly all differ from the page color. `FeedReader.read(lines, media, size)` keeps the lines below the media that are not counters, comment links, times, or icon noise, joins them, and removes a leading word that also appears in the post header, which is the author's name.

Invariants.

- The reader never changes the recognized text. It only groups and orders it.
- A rebuilt chat is drawn from a `Transcript` the user has reviewed, and no pixel of the original reaches it. A rebuilt post keeps only the media crop the user saw in the review.
- Speakers are shown as "Me", "Person A", "Person B", and so on unless the user renames them. Names are never taken from the screenshot automatically.

## Critical invariants

Each invariant names where it is enforced and which test proves it. Test ids refer to [docs/testing-strategy.md](docs/testing-strategy.md).

| Id | Invariant | Enforced by | Tested by |
|---|---|---|---|
| INV-1 | Export does not start until the document is complete and valid. Share and save accept only a current `ExportArtifact`. | `SessionState` transitions. Share API signature. | T-STATE-*, T-SEC-SHARE |
| INV-2 | Every redaction maps to the same source pixels in every space. Conversion into a raster space rounds outward. | `PixelRect.within`, `ViewTransform`, `planRender` | T-GEO-* property tests |
| INV-3 | No output pixel whose pre-image lies in an approved redaction derives from an original source pixel. | Executor order: redaction first, anti-aliasing off. | T-SEC-LEAK |
| INV-4 | A failed or skipped detector never reads as "safe". | `DetectionRun`, `Coverage` | T-DET-COVERAGE (Post-MVP) |
| INV-5 | Share uses the export artifact, never the source. | Share function takes `ExportArtifact` only. | T-SEC-SHARE |
| INV-6 | Source and export files follow the lifecycle above. Nothing outlives its session longer than the next startup sweep. | Session store, startup sweep | T-SEC-RETENTION |
| INV-7 | Identical source bytes, document, and target produce identical pixels on the same device and OS build. Redaction pixels are identical on every device. | Pure `planRender`, fixed render settings, anti-aliasing off for redaction | T-RENDER-DETERMINISM |
| INV-8 | The export file contains no metadata from the source and no text chunks. | PNG encoder settings | T-SEC-METADATA |
| INV-9 | No source pixels, document content, caption text, finding text, or identity rule appears in logs or crash data. | `SafeLog` wrapper, lint rule | T-SEC-LOGS |
| INV-10 | The release build declares no `INTERNET` permission. | Merged-manifest check in CI | T-SEC-MANIFEST |
