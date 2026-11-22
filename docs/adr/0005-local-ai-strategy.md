# ADR-0005: On-device detection for Smart Hide

- Status: Accepted
- Date: 2026-11-21

## Context

Smart Hide (M5) proposes regions that may be sensitive. It must run on the device, work without network access ([ADR-0002](0002-offline-first-architecture.md)), and never imply that an image is safe. The MVP ships without it. This ADR sets the direction and the evidence needed before a library is chosen.

## Problem

Which detection approach and runtime should Smart Hide use, given strict offline and licensing requirements?

## Considered alternatives

| Option | Offline | Network behavior | License | Fit |
|---|---|---|---|---|
| Google ML Kit Text Recognition v2, bundled model | Yes, processing is on device | Sends usage and performance metrics to Google when it can (ML Kit terms, checked 2026-11-21) | Proprietary SDK under Google APIs terms | Measured: CER 0.014 on Polish lines, invite link recall 0.896. Works without `INTERNET` once its `datatransport` components are removed. Blocks F-Droid inclusion. |
| Tesseract through Tesseract4Android | Yes | None known | Apache-2.0 code. Language data terms need checking. | Not measured: published only on JitPack, which dependency verification does not trust. |
| PaddleOCR PP-OCR mobile models on ONNX Runtime or LiteRT | Yes | ONNX Runtime Android 1.32.0 contains Microsoft 1DS telemetry, started by a manifest provider. Removable, see the decision. | Apache-2.0 models from the official PaddlePaddle ONNX repositories, MIT runtime. | Measured: the Latin recognizer reaches CER 0.003 on Polish lines and recall 1.000 on identifiers. Chosen. |
| Remote OCR or LLM APIs | No | Uploads screenshots | Varies | Rejected by product principle 3.1. |

Non-OCR detectors, all of which run on recognized text or pixels on the device:

- Email, URL, invite link, and handle patterns. Deterministic code in `core`.
- Phone numbers. `libphonenumber` (Apache-2.0) for validation.
- QR codes. ZXing (Apache-2.0).
- Faces and avatars. Measured candidates: YuNet and UltraFace on ONNX Runtime, and ML Kit face detection as a baseline. MediaPipe was not measured because it needs LiteRT, a second runtime.

## Decision

Accepted 2026-11-21 after the SNIP-M5-002 evaluation ([report](../evaluations/ocr-2026-11-21.md)).

1. Text recognition uses PaddleOCR `PP-OCRv5_mobile_det` with `latin_PP-OCRv5_mobile_rec`, run on ONNX Runtime Android. Both models are Apache-2.0 and come from the official PaddlePaddle Hugging Face repositories, pinned by commit and SHA-256. ML Kit stays a measurement baseline and does not ship.
2. ONNX Runtime ships with its telemetry removed, in three layers. The manifest removes `ai.onnxruntime.TelemetryInitializer`, `INTERNET`, and `ACCESS_NETWORK_STATE` with `tools:node="remove"`. The engine calls `OrtEnvironment.setTelemetry(false)` before it creates a session. `verifyReleaseManifest` already fails the build on any network permission, and SNIP-M5-004 adds the provider to the checked component list.
3. Smart Hide has two parts with different quality rules. Deterministic matchers run on OCR text and are unit tested like any other code. Probabilistic detectors (OCR, faces) are evaluated against datasets with the metrics in [ai-ml-strategy.md](../ai-ml-strategy.md).
4. Every model is bundled in the APK. No model downloads.
5. Detection only proposes `DetectionFinding` values. It never writes pixels and never changes the export without a user decision.
6. Word boxes from the CTC decoder extend half a character past the first and last character peaks, so a box never cuts a glyph edge.

7. Faces and avatars use YuNet 2023mar (OpenCV Zoo, MIT, 0.23 MB) on the same ONNX Runtime, run in overlapping tiles on the screenshot scaled to 640 pixels wide. Each box grows 1.6 times into a square before it is proposed, so the cover hides hair and the rim of a round avatar. Measured in SNIP-M5-007 ([report](../evaluations/faces-2026-11-22.md)): face recall 1.000, avatar recall 0.980, no false positives, 283 ms median on the emulator. UltraFace had 0.165 false positives per image from tile-edge boxes, and ML Kit missed 22 of 200 avatars.

No LLM runs in the app. Contextual identification (indirect identifiers in conversation text) stays research until there is evidence it works.

## Rationale

The offline guarantee and the open-source goal favor an open model on an open runtime, and the measurement agrees. On 200 synthetic chats, the Latin PP-OCRv5 pair reached recall 1.000 for email, URL, invite link, and handle, and a character error rate of 0.003 on lines with Polish letters. ML Kit reached 0.896 to 1.000 and 0.014. It read `/` as `l`, which broke invite links. The general PP-OCRv5 recognizer matched on identifiers but had a 0.062 error rate on Polish letters, because its dictionary lacks most of them. The Latin pair was also the fastest on the emulator (480 ms median) and fits the 40 MB APK target at about 28 MB compressed for one arm64 split.

Phone recall is limited by the matcher, not OCR. All three engines read UK national numbers correctly, and all missed them because the matcher defaults to region PL.

## Trade-offs

- The ONNX Runtime library is 36 MB raw for arm64, because the stock AAR includes execution providers the app does not use. A reduced build from source would shrink it, at the cost of owning that build.
- ONNX Runtime contains telemetry code. It cannot run without the network permission, and the app removes its initializer, but a version update must be checked again for new network paths.
- The synthetic data uses one font and one chat layout. Real screenshots may score lower, and this evaluation cannot show by how much.
- The evaluation harness costs time before any user-visible Smart Hide feature appears.

## Consequences

- `detect` module, Python `tools/eval`, and a synthetic dataset generator are prerequisites for M5 features.
- APK size grows with bundled models. [performance.md](../performance.md#apk-size) sets the ceiling.

## Revisit when

- Latency or memory on the reference device misses the targets in [performance.md](../performance.md).
- An open on-device model for text plus layout appears that clearly beats the candidates on the dataset.
