# ADR-0003: One render pipeline with redaction applied first

- Status: Accepted
- Date: 2026-11-21

## Context

The export must contain redactions as replaced pixels. The preview must show the user what the export will contain. The source must never reach a share target. Screenshots range from about 1080 by 2400 pixels to long scrolling captures over 20 megapixels, and the app runs on phones with limited memory.

## Problem

How do decoding, editing, rendering, and export fit together so that the privacy invariants in [domain.md](../../domain.md#critical-invariants) hold by construction?

## Considered alternatives

1. **Overlay masks in the UI, flatten at export with a separate code path.** Simple at first. Two code paths can disagree, and an overlay is exactly the "visual cover over intact pixels" the product must avoid in output.
2. **Capture the editor view as the export.** Output resolution tied to screen size, UI chrome risk, and no control over what the view hierarchy contains. Rejected by the brief.
3. **Pure data render plan executed by one renderer at different scales (chosen).**
4. **Own pixel loop in Kotlin without `Canvas`.** Full control, but slow for gradients, rounded corners, shadows, and text, and more code to audit.

## Decision

1. **Import.** Copy the shared or picked content URI into the session directory (see [ADR-0004](0004-privacy-and-data-lifecycle.md)) while counting bytes. Stop and fail at `MAX_SOURCE_BYTES`.
2. **Inspect before decoding.** Use `ImageDecoder` with an `OnHeaderDecodedListener` to read the format and dimensions. Reject formats outside `PNG`, `JPEG`, `WEBP`, and `HEIF`. Reject animated images. If width times height is above `MAX_SOURCE_PIXELS`, fail with `TooLarge` in MVP. Downsampled import is a possible later option and would need a visible warning.
3. **Decode once into source space.** Software allocator, `ARGB_8888`, EXIF orientation applied by the decoder. Decode a separate preview bitmap with a target size bounded by the screen.
4. **Edit.** The UI changes only the `EditDocument` through `EditCommand`. Pixels are never changed during editing.
5. **Render.** `core.planRender(document, target)` returns a `RenderPlan`. `render.execute(plan, bitmap)` follows the fixed order in [domain.md](../../domain.md#renderplan-mvp): redactions on a mutable copy of the working bitmap with anti-aliasing off, then crop and rotation, then template composition, then encode. Preview and export call the same two functions. The editor preview leaves the covers out and draws them live on the canvas ([ADR-0009](0009-live-covers-in-the-editor.md)).
6. **Encode.** `Bitmap.compress(PNG)` to a new file with a random name in `cacheDir/exports/<sessionId>/`. No EXIF, no text chunks.
7. **Verify, then share.** Hash the file into `ExportArtifact.sha256`. Share through `FileProvider` with `FLAG_GRANT_READ_URI_PERMISSION` and a URI for that file only. Save through `MediaStore` (`IS_PENDING` while writing) or `ACTION_CREATE_DOCUMENT`.

Threading. Decode, render, and encode run on `Dispatchers.Default` with cancellation checks between plan steps. The main thread only draws the preview bitmap and the covers on top of it ([ADR-0009](0009-live-covers-in-the-editor.md)).

Redaction method. `SolidFill` only, as defined in [domain.md](../../domain.md#redactionmethod-mvp-one-variant).

## Rationale

Option 3 gives one place where the security-critical order lives, and one function to test. `RenderPlan` is pure data, so the geometry that decides which pixels are covered is testable in `core` with property tests, without Android. `Canvas` handles the creative parts (gradients, rounded corners, text) well, and the security-critical part (filling integer rects with an opaque color and no anti-aliasing) is the simplest operation `Canvas` has.

## Trade-offs

- Export memory peaks at the source bitmap plus its mutable copy plus the output bitmap. For a 25 MP source and a 1080 by 1920 output that is about 210 MB. The memory budget in [performance.md](../performance.md#memory-budget) must confirm this fits on the reference device, or the executor must redact in place on the source bitmap and decode again for further edits.
- `Canvas` text and gradient rendering may differ slightly between Android versions, so whole-image golden tests compare per device class. Redaction pixels are compared exactly on every device.

## Consequences

- No API takes a source `Bitmap` and returns a shareable URI. The type system makes the wrong share impossible to write.
- `render` has no knowledge of presets, sessions, or UI. It executes plans.
- Security regression tests decode the exported file and check every pixel inside every redaction rect (see [testing strategy](../testing-strategy.md#render-and-security-regression-tests)).

## Revisit when

- Memory measurements show export cannot fit on the reference device.
- Video (GhostClips) or non-rectangular masks are added. Both need changes to `RenderPlan`.
