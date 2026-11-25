# Requirements

This is the reference list of what Snipmood must do. Each requirement has a stable id. Tasks in [plan.md](../plan.md) cite these ids in their acceptance criteria. Domain terms are defined in [domain.md](../domain.md).

Priority uses `MUST` for MVP release blockers, `SHOULD` for MVP if time allows, and `LATER` for Post-MVP.

## Functional requirements

### Import

| Id | Priority | Requirement |
|---|---|---|
| FR-IMP-1 | MUST | The app opens one image picked through the Android Photo Picker (`PickVisualMedia`, images only). On devices without the picker, the AndroidX fallback to `ACTION_OPEN_DOCUMENT` is used. |
| FR-IMP-2 | MUST | The app receives one image from another app through `ACTION_SEND` with an `image/*` type. |
| FR-IMP-3 | MUST | The app requests no storage or media permission to import. |
| FR-IMP-4 | MUST | Supported formats are PNG, JPEG, WebP (static), and HEIF. The app detects the format from the file header. |
| FR-IMP-5 | MUST | Import rejects files over `MAX_SOURCE_BYTES` and images over `MAX_SOURCE_PIXELS` with a specific message, before allocating a full bitmap. |
| FR-IMP-6 | MUST | Cancelling an import, or leaving the editor without exporting, deletes the session copy as defined in [ADR-0004](adr/0004-privacy-and-data-lifecycle.md). |
| FR-IMP-7 | SHOULD | `ACTION_SEND_MULTIPLE` opens the first image and tells the user that only one image is supported. |

### Manual masking

| Id | Priority | Requirement |
|---|---|---|
| FR-MASK-1 | MUST | The user draws a rectangular redaction with one drag gesture. |
| FR-MASK-2 | MUST | The user moves, resizes, and deletes an existing redaction. |
| FR-MASK-3 | MUST | Redactions use `SolidFill` with an opaque color. Default is black. The user can pick from at least 6 preset colors. |
| FR-MASK-4 | MUST | Undo and redo cover every `EditCommand`, with at least 100 steps. |
| FR-MASK-5 | MUST | Redactions keep their position on the image through zoom, pan, rotation, and crop. |
| FR-MASK-6 | MUST | The user can pinch to zoom up to 8x to place a redaction precisely. |
| FR-MASK-7 | MUST | Masking works with no detection feature present. |

### Creative transformation

| Id | Priority | Requirement |
|---|---|---|
| FR-TPL-1 | REMOVED | Removed by [ADR-0011](adr/0011-no-drawn-conversations.md) (SNIP-M12-003). |
| FR-TPL-2 | REMOVED | Removed by [ADR-0011](adr/0011-no-drawn-conversations.md) (SNIP-M12-003). |
| FR-TPL-3 | REMOVED | Removed by [ADR-0011](adr/0011-no-drawn-conversations.md) (SNIP-M12-003). |
| FR-TPL-4 | REMOVED | Removed by [ADR-0011](adr/0011-no-drawn-conversations.md) (SNIP-M12-003). |
| FR-TPL-5 | MUST | The user crops the screenshot and rotates it by quarter turns. |
| FR-TPL-6 | MUST | Bundled assets (fonts) have licenses that allow redistribution, recorded in `THIRD_PARTY_NOTICES.md`. No platform logos. |

### Export and share

| Id | Priority | Requirement |
|---|---|---|
| FR-EXP-1 | MUST | The user sees an export preview rendered by the same pipeline as the export. |
| FR-EXP-2 | MUST | Export produces a flattened PNG of the cropped and rotated screenshot at its own resolution, with a label under it that says it is a copy and whether parts were hidden. |
| FR-EXP-3 | MUST | The user saves the export to the device gallery (`MediaStore`) or to a chosen location (`ACTION_CREATE_DOCUMENT`). |
| FR-EXP-4 | MUST | The user shares the export through the Android Sharesheet. Only the export artifact is shared. |
| FR-EXP-5 | MUST | Editing after export disables share and save until a new export completes. |

### First run

| Id | Priority | Requirement |
|---|---|---|
| FR-FR-1 | MUST | On first launch, the introduction ends with one page, also reached by Skip, that states the four points in [ux-flows.md](ux-flows.md#first-run) in under 60 words. |
| FR-FR-2 | MUST | The first-run screen can be reopened from settings. |
| FR-FR-3 | MUST | First run never blocks a shared image. If the app was opened by `ACTION_SEND`, the first-run screen is shown and then the shared image opens directly. |

### Smart Hide and My Identity (LATER)

| Id | Priority | Requirement |
|---|---|---|
| FR-SH-1 | LATER | The app proposes findings for the categories in [domain.md](../domain.md#detectionfinding). |
| FR-SH-2 | LATER | Each finding needs an explicit accept or reject. Nothing is applied automatically. |
| FR-SH-3 | LATER | The UI states which categories were checked, which failed, and which were not checked. |
| FR-SH-4 | LATER | The user stores My Identity rules locally and deletes them at any time. |

## Non-functional requirements

| Id | Requirement | Source of detail |
|---|---|---|
| NFR-PRIV-1 | No network permission in any build. | [ADR-0002](adr/0002-offline-first-architecture.md) |
| NFR-PRIV-2 | No source pixels, document content, or user text in logs, crash output, clipboard, or notifications. | [privacy-security.md](privacy-security.md) |
| NFR-PRIV-3 | App data is excluded from cloud backup and device transfer. | [ADR-0004](adr/0004-privacy-and-data-lifecycle.md) |
| NFR-SEC-1 | Exported pixels inside approved redactions equal the redaction color exactly. | INV-3 in [domain.md](../domain.md#critical-invariants) |
| NFR-SEC-2 | Exported PNG contains only `IHDR`, `PLTE` (if used), `IDAT`, `IEND`, and optionally `sRGB`, `gAMA`, `cHRM`, `iCCP`, `pHYs`, or `sBIT` chunks. Skia writes `sBIT`, which holds only per-channel bit depths. | T-SEC-METADATA |
| NFR-PERF-1 | Targets in [performance.md](performance.md) are met on the reference device. | [performance.md](performance.md) |
| NFR-A11Y-1 | Every control has a content description, touch targets are at least 48 dp, and text meets WCAG 2.2 AA contrast. | [ux-flows.md](ux-flows.md#accessibility) |
| NFR-COMPAT-1 | Runs on Android 9 (API 28) through the current release. | [ADR-0001](adr/0001-technology-stack.md) |
| NFR-OSS-1 | Every dependency, model, font, and asset has a license compatible with the project license. | [open-source.md](open-source.md) |
