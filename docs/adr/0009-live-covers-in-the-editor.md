# ADR-0009: Draw covers live in the editor

- Status: Accepted
- Date: 2026-11-22
- Supersedes: the editor preview part of [ADR-0003](0003-image-processing-pipeline.md) decision 5 and its threading note

## Context

[ADR-0003](0003-image-processing-pipeline.md) renders the editor preview with the same plan and executor as the export, covers included. Every cover edit therefore waits for a new preview render. While a finger moves a cover, the old cover stays burned into the preview at its old place, and only an outline follows the finger. The owner tested the app on a phone and found covers hard to move and resize. A cover also had to be tapped before it could be dragged, and a drag on an unselected cover drew a new one.

## Problem

How can covers follow the finger in real time without weakening the guarantee that the export contains what the user saw?

## Considered alternatives

| Option | Fit |
|---|---|
| Keep burning covers into the preview, and re-render on every move event | A render takes tens of milliseconds on large screenshots, so the cover lags behind the finger and the main thread competes with renders. |
| Re-render without the grabbed cover when a drag starts | The old cover is visible until the render arrives, and the logic adds a second preview state. |
| Render the preview without covers, and draw the covers on the canvas from the document | Covers move at display rate. The export still burns them into pixels with the same plan as before. |

## Decision

1. The editor preview is rendered from the document without its covers. Template, crop, rotation, and caption still come from `planRender` and the executor.
2. The editor canvas draws every cover from the document, in source space, through `EditorProjection`. A cover being moved or resized is drawn at its live position with its own fill.
3. Exports are unchanged: `planRender(document, Export)` burns every cover into the pixels, rounded outward. The export preview screen shows the exported file itself, so the last check before sharing is the real output.
4. The resume thumbnail on Home keeps burning covers, because it is a bitmap shown outside the editor.
5. Gestures, from `core`: a drag on any cover moves it and selects it. A selected cover has eight handles, at its corners and edge midpoints. A handle is reachable within 24 dp outside the cover, and inside the cover only within a quarter of the cover's shorter side, so the middle of a small cover always moves it. A resize stops at a minimum size of 16 dp on screen. A drag on empty space draws a new cover, which is selected when the finger lifts.

## Rationale

The cover must sit exactly under the finger. That needs drawing on the canvas, not rendering. The privacy property of ADR-0003, that covered pixels never reach the export, is a property of the export path, and that path does not change. On-screen covers are drawn from the same rects in source space as the export, and the export rounds outward, so the export never covers less than the editor showed.

## Trade-offs

- The editor draws covers in two places in the code: the canvas draws them live, and the executor burns them into the export. Both read the same source rects, and `T-SEC-LEAK` checks the export.
- A cover drawn on screen is not anti-aliased the same way as the burned export. The difference is under one preview pixel at the edges.

## Consequences

- Positive: moving and resizing covers is immediate, and a cover edit no longer triggers a preview render.
- Negative: the editor no longer shows a burned render of the covers. The export preview remains the place to check the final pixels.
- Tests: `EditorGestureTest` covers moves, the eight handles, and the minimum size. `T-SEC-LEAK` still checks the export path.

## Revisit when

A new cover method (for example blur) needs pixels from the source. Such a method cannot be drawn from the document alone, and would need its own live preview.
