# ADR-0005: On-device detection for Smart Hide

- Status: Proposed
- Date: 2026-11-21

## Context

Smart Hide (M5) proposes regions that may be sensitive. It must run on the device, work without network access ([ADR-0002](0002-offline-first-architecture.md)), and never imply that an image is safe. The MVP ships without it. This ADR sets the direction and the evidence needed before a library is chosen.

## Problem

Which detection approach and runtime should Smart Hide use, given strict offline and licensing requirements?

## Considered alternatives

| Option | Offline | Network behavior | License | Fit |
|---|---|---|---|---|
| Google ML Kit Text Recognition v2, bundled model | Yes, processing is on device | Sends usage and performance metrics to Google when it can (ML Kit terms, checked 2026-11-21) | Proprietary SDK under Google APIs terms | Good accuracy expected. Blocks F-Droid inclusion. Behavior without `INTERNET` untested. |
| Tesseract through Tesseract4Android | Yes | None known | Apache-2.0 code. Language data terms need checking. | Mature, weaker on UI screenshots with small text and dark themes (unmeasured). |
| PaddleOCR PP-OCR mobile models on ONNX Runtime or LiteRT | Yes | Runtimes have no telemetry known to this project (needs verification) | Apache-2.0 for PaddleOCR. Converted weights must be traced to upstream. | Designed for mobile. Needs model conversion and integration work. |
| Remote OCR or LLM APIs | No | Uploads screenshots | Varies | Rejected by product principle 3.1. |

Non-OCR detectors, all of which run on recognized text or pixels on the device:

- Email, URL, invite link, and handle patterns. Deterministic code in `core`.
- Phone numbers. `libphonenumber` (Apache-2.0) for validation.
- QR codes. ZXing (Apache-2.0).
- Faces and avatars. Candidates are ML Kit face detection and MediaPipe face detection. Both need the same network and license review as OCR.

## Decision (proposed)

1. Split Smart Hide into two parts with different quality rules. Deterministic matchers run on OCR text and are unit tested like any other code. Probabilistic detectors (OCR, faces) are evaluated against datasets with the metrics in [ai-ml-strategy.md](../ai-ml-strategy.md).
2. Build an evaluation harness first (SNIP-M5-001). Run Tesseract, PaddleOCR mobile, and ML Kit bundled against the same synthetic screenshot dataset on the reference device. ML Kit is included as an accuracy baseline even if it is not shipped.
3. Prefer an open-source detector with no network code. Choose ML Kit only if the open options miss the recall targets in [ai-ml-strategy.md](../ai-ml-strategy.md#targets-by-risk) by a margin the owner accepts trading for F-Droid exclusion and the metrics disclosure.
4. Bundle every model in the APK. No model downloads.
5. Detection only proposes `DetectionFinding` values. It never writes pixels and never changes the export without a user decision.

No LLM runs in the app. Contextual identification (indirect identifiers in conversation text) stays research until there is evidence it works.

## Rationale

The offline guarantee and the open-source goal favor an open model on an open runtime. Accuracy on real screenshots is unknown for every option, so the choice must come from measurement on this project's data rather than from reputation.

## Trade-offs

- Open OCR may need more integration work and a larger APK than ML Kit.
- The evaluation harness costs time before any user-visible Smart Hide feature appears.

## Consequences

- `detect` module, Python `tools/eval`, and a synthetic dataset generator are prerequisites for M5 features.
- APK size grows with bundled models. [performance.md](../performance.md#apk-size) sets the ceiling.

## Revisit when

- The evaluation in SNIP-M5-002 produces numbers. Change the status to Accepted with the chosen runtime, or record why none is acceptable.
- An open on-device model for text plus layout appears that clearly beats the candidates on the dataset.
