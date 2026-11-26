# Research and sources

This document records which external facts the other documents rely on, where each came from, and which still need checking. "Checked" means a web search on the date shown returned this information from the listed source. The summaries were read through search results, not by reading each page in full, so re-read the page before relying on exact wording.

## Checked on 2026-11-21

| Claim | Source | Used in |
|---|---|---|
| The Photo Picker is backported through Google Play services to Android 4.4 and later. AndroidX `PickVisualMedia` falls back to `ACTION_OPEN_DOCUMENT` when the picker is unavailable. `isPhotoPickerAvailable()` reports availability. | [Android Developers, Photo picker](https://developer.android.com/training/data-storage/shared/photo-picker), [Android Developers Blog, Photo picker everywhere (2023)](https://android-developers.googleblog.com/2023/04/photo-picker-everywhere.html) | FR-IMP-1, A-7 |
| New apps and updates on Google Play (phone) must target API 36 from 31 August 2026. | [Play Console Help, target API level](https://support.google.com/googleplay/android-developer/answer/11926878), [Android Developers, target SDK](https://developer.android.com/google/play/requirements/target-sdk) | ADR-0001, legal-compliance |
| Capacitor 8 is the active major version, released 8 December 2025. Capacitor 7 support ends 8 December 2026. | [Capacitor support policy](https://capacitorjs.com/docs/main/reference/support-policy) | ADR-0001 (alternative A) |
| Apps targeting API 31 or later use `android:dataExtractionRules` with separate `cloud-backup` and `device-transfer` sections. On Android 12 and later, `allowBackup="false"` does not stop device-to-device transfer. A `fullBackupContent` file is still needed for Android 11 and earlier. | [Android Developers, Auto Backup](https://developer.android.com/identity/data/autobackup), [Android Developers, backup best practices](https://developer.android.com/privacy-and-security/risks/backup-best-practices) | ADR-0004, privacy-security threat 7 |
| OWASP MASVS v2.1 has eight control groups, including MASVS-STORAGE and MASVS-PRIVACY. MASVS-PRIVACY is being reworked. | [OWASP MASVS releases](https://github.com/OWASP/owasp-masvs/releases), [OWASP Developer Guide, MAS requirements](https://devguide.owasp.org/03-requirements/06-mas) | privacy-security |
| ML Kit processes image input on the device and does not send inputs or outputs to Google. ML Kit sends usage and performance metrics, device information, API configuration, and error codes to Google. Developers must disclose this in the Play Data safety form. | [ML Kit Terms and Privacy](https://developers.google.com/ml-kit/terms), [ML Kit Android data disclosure](https://developers.google.com/ml-kit/android-data-disclosure) | ADR-0002, ADR-0005 |
| ML Kit Text Recognition v2 offers bundled and unbundled installation paths. | [ML Kit Text Recognition v2](https://developers.google.com/ml-kit/vision/text-recognition/v2), [ML Kit installation paths](https://developers.google.com/ml-kit/tips/installation-paths) | ADR-0005 |
| Tesseract and Tess4J are Apache-2.0. Tesseract4Android is reported as Apache-2.0. PaddleOCR is Apache-2.0. | [Tess4J](https://tess4j.sourceforge.net/), [Tesseract4Android](https://github.com/Akylas/Tesseract4Android), [PP-OCRv5 mobile rec ONNX model card](https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_rec_onnx) | ADR-0005, open-source |

## Not found or inconclusive

| Question | Result | Next step |
|---|---|---|
| Can a Capacitor 8 production build run without the `INTERNET` permission? | No official answer found. Forum reports suggest yes for bundled assets. | Moot after ADR-0001. Re-check only if the stack decision is revisited. |
| Capacitor 8 `minSdk` | Third-party source says 24. Not confirmed officially. | Same as above. |
| Size of ML Kit bundled text recognition model | Search summary was unclear. | Measure with `bundletool` in SNIP-M5-002 if ML Kit is evaluated. |

## Claims from prior knowledge that need checking

These were written from general knowledge, not from a source checked during this pass. Each one is used somewhere in the docs. Verify it in the task that first depends on it.

| Claim | Verify in |
|---|---|
| `ImageDecoder` supports HEIF and reports `isAnimated` for animated images. Header listener, target size, software allocation, mutable output, and EXIF orientation were verified in SNIP-M1-003 under Robolectric native graphics. HEIF and animation were not, because no fixture encoder exists for them on the JVM. | SNIP-M6-001 |
| An `ACTION_SEND` URI grant lasts while the receiving activity is alive, which is why the source must be copied. The grant itself works: in SNIP-M1-005, sharing an export through the system Sharesheet back into Snipmood imported a byte-identical copy. The lifetime after the receiving activity finishes is still not verified. The design copies during import, so it does not depend on the answer. | SNIP-M4-005 |
| `Bitmap.compress(PNG)` writes no EXIF and no text chunks. | SNIP-M1-005 (T-SEC-METADATA proves it) |
| Saving to `MediaStore` on API 29 and later needs no permission. Verified on API 36 in SNIP-M4-003 (`SaveTest`, with no permission in the manifest). API 29 to 35 are not run yet. | SNIP-M6-001 |
| Robolectric `@GraphicsMode(NATIVE)` supports `Bitmap`, `Canvas`, `ImageDecoder`, and `Bitmap.compress` on Linux CI. | SNIP-M0-006 |
| Roborazzi and Kotest property testing are Apache-2.0 and work with the chosen AGP and Kotlin versions. | SNIP-M0-006 |
| ZXing and libphonenumber are Apache-2.0. Checked 2026-11-21 through the GitHub license API for `zxing/zxing` and `google/libphonenumber`: both Apache-2.0. | Done (SNIP-M5-003) |
| MediaPipe face detection runs offline with Apache-2.0 code and models. | SNIP-M5-002 |
| Poland's age of digital consent under Article 8 GDPR. | SNIP-M6-005 (legal review) |
| Article 81 of the Polish Copyright Act, Articles 23 and 24 of the Civil Code, and Article 49 of the Constitution apply as described in [legal-compliance.md](legal-compliance.md). | SNIP-M6-005 (legal review) |
| Google Play requires a privacy policy URL for every app. | SNIP-M6-006 |

## Dependency network review

Record every dependency that contains network code or merges a network permission into the manifest, and how the app handles it.

| Dependency | Version | Network behavior | Handling | Checked |
|---|---|---|---|---|
| `com.googlecode.libphonenumber:libphonenumber` | 9.0.44 | None. A pure Java library with bundled metadata, and it makes no network calls. | Used in `core` by `TextMatchers`. | 2026-11-21 |
| `com.google.zxing:core` | 3.5.4 | None. No class in the JAR references `java.net`. | Used in `detect` by `QrDetector` and `BarcodeDetector`. The decoded payload is dropped and never stored or logged. | 2026-11-22 |
| `com.microsoft.onnxruntime:onnxruntime-android` | 1.32.0 | Microsoft 1DS telemetry to `https://mobile.events.data.microsoft.com/OneCollector/1.0`. The AAR merges `INTERNET`, `ACCESS_NETWORK_STATE`, and the `ai.onnxruntime.TelemetryInitializer` provider, which starts the Java HTTP client at process start. | The `:detect` library removes the provider and both permissions with `tools:node="remove"` and calls `OrtEnvironment.setTelemetry(false)` ([ADR-0005](adr/0005-local-ai-strategy.md)). Verified: with the provider removed, the native library logs that telemetry is unavailable, and inference works. | 2026-11-21 |
| `com.google.mlkit:text-recognition` | 16.0.1 | Usage and performance metrics to Google through `com.google.android.datatransport` (`transport-backend-cct` 2.3.3, `transport-runtime` 2.2.6), which merge `INTERNET`, `ACCESS_NETWORK_STATE`, two services, and a receiver. | Benchmark baseline only, never shipped. With the components removed it logs "Transport backend 'cct' is not registered" about every 30 seconds and still recognizes text. | 2026-11-21 |
| PP-OCRv5 models (`PP-OCRv5_mobile_det`, `latin_PP-OCRv5_mobile_rec`, `PP-OCRv5_mobile_rec`) | Hugging Face commits pinned in `ocrbench/models.lock` | None. ONNX files are data. | The benchmark fetches all three. The production build verifies and bundles the detector, Latin recognizer, and its dictionary from `detect/models.lock`. | 2026-11-21 |
| YuNet 2023mar and UltraFace RFB-320 face models | Pinned in `ocrbench/models.lock` | None. ONNX files are data. | UltraFace is benchmark only. YuNet ships in `detect` as `FaceDetector` (SNIP-M5-009), pinned in `detect/models.lock`. | 2026-11-22 |
| `com.google.mlkit:face-detection` | 16.1.7 | No permission or component of its own. Brings the same `datatransport` metrics as ML Kit text recognition. | Benchmark baseline only, never shipped. Detects faces with the `datatransport` components removed. | 2026-11-22 |
| SFHQ sample grid (synthetic faces, MIT) | Commit `4c898bc` | None. An image file. | Downloaded by `snipmood-faces` and checked by SHA-256. Not committed. | 2026-11-22 |

## App icon for older users

Checked on 2026-11-26 for SNIP-M12-009. Search summaries and abstracts, not full papers, unless noted.

| Finding | Source | Use in the icon |
|---|---|---|
| Older adults had more trouble with existing mobile icons. Icons whose object is close in meaning to the function, and labels, helped first use. | [Leung, McGrenere, Graf 2011](https://www.cs.ubc.ca/labs/edapt/papers/leung2011.pdf) | A message with a covered line, the thing the app works on, instead of an abstract mark. The launcher shows the name under it. |
| Concrete icons did better than abstract ones on first use. The same effects of concreteness appeared in younger and older adults. | [McDougall, summarized](https://cs.ubc.ca/wiki/core/pub/Imager/InteractionDesignReadingGroupCHI2008PaperSubmissionPage/IconUsability_Aug28IDRG.pdf), [Springer 2008](https://rd.springer.com/chapter/10.1007/978-3-540-70540-6_12) | Same. |
| Color and color similarity change how fast people find an icon among others. | [Trapp and Wienrich 2018](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC6191407/) | A yellow background, which the phone, message, and most banking apps do not use. |
| Color discrimination declines with age, most often reported on the blue-yellow axis, though studies disagree. | [PMC7721812](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC7721812/), [Scientific Reports 2023](https://www.nature.com/articles/s41598-023-48513-7.pdf) | The drawing relies on lightness: a white bubble, a dark outline, and a black cover. It reads in grayscale. |
| Android 13 and later tint icons that have a monochrome layer, and Android 16 QPR2 tints the others automatically. | [Adaptive icons](https://developer.android.com/develop/ui/views/launch/icon_design_adaptive), [9to5Google](https://9to5google.com/2025/09/16/android-16-auto-themed-icons-apps-cant-opt-out/) | A monochrome layer with the outline and the cover. |
| Google Play wants a 512 by 512 PNG without text or badges, and adds the mask and shadow itself. | [Play icon specifications](https://developer.android.com/google-play/resources/icon-design-specifications) | `docs/play/icon-512.png` from `docs/play/icon.svg`. |

Not found: a study of icons for privacy or anti-fraud apps for older people. A shield or a lock was rejected anyway, because it promises safety the app does not claim, and a phone handset, because it can be taken for the dialer.
