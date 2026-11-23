# Third-party notices

This file lists third-party material bundled in the Snipmood app, with its license. The full list of library dependencies is completed in SNIP-M0-007, together with an automated license report.

## Fonts

| Asset | File in the app | Copyright | License | Source |
|---|---|---|---|---|
| Atkinson Hyperlegible Bold | `app/src/main/res/font/atkinson_hyperlegible_bold.ttf` | Copyright 2020 Braille Institute of America, Inc. | SIL Open Font License 1.1 ([full text](licenses/OFL-1.1-AtkinsonHyperlegible.txt)) | [google/fonts, `ofl/atkinsonhyperlegible`](https://github.com/google/fonts/tree/main/ofl/atkinsonhyperlegible) |
| Atkinson Hyperlegible Next (variable) | `app/src/main/res/font/atkinson_hyperlegible_next.ttf` | Copyright 2020-2024 The Atkinson Hyperlegible Next Project Authors | SIL Open Font License 1.1 ([full text](licenses/OFL-1.1-AtkinsonHyperlegibleNext.txt)) | [google/fonts, `ofl/atkinsonhyperlegiblenext`](https://github.com/google/fonts/tree/main/ofl/atkinsonhyperlegiblenext) |

Both fonts are used unmodified: the bold face for caption text, the variable face for the interface. The OFL allows bundling and redistribution with software, and it forbids selling the font on its own.

## Libraries

Library dependencies are listed in full in SNIP-M0-007. Entries are added here as libraries ship in the app.

| Library | Version | License | Source |
|---|---|---|---|
| libphonenumber | 9.0.44 | Apache License 2.0 | [google/libphonenumber](https://github.com/google/libphonenumber) |
| ZXing core | 3.5.4 | Apache License 2.0 | [zxing/zxing](https://github.com/zxing/zxing) |
| ONNX Runtime Android | 1.32.0 | MIT | [microsoft/onnxruntime](https://central.sonatype.com/artifact/com.microsoft.onnxruntime/onnxruntime-android/1.32.0) |

## Models

| Model | License | Source |
|---|---|---|
| PP-OCRv5 mobile detection | Apache License 2.0 | [PaddlePaddle](https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/tree/e6f4fa85f00e168c862bc462aebca69eef9b3d3d) |
| YuNet 2023mar face detection | MIT | [OpenCV Zoo](https://huggingface.co/opencv/face_detection_yunet/tree/3cc26e7f1014a5ee5d74a42acee58bafc9d0a310) |
| PP-OCRv5 mobile Latin recognition and dictionary | Apache License 2.0 | [PaddlePaddle](https://huggingface.co/PaddlePaddle/latin_PP-OCRv5_mobile_rec_onnx/tree/89d3a50e2c27e2e7cceeab0e944c25c807d5db4f) |

Android provides no bundled OCR runtime for these models. The build pins each asset by revision and SHA-256 in `detect/models.lock`. See the [dependency network review](docs/research-and-sources.md#dependency-network-review) for the runtime's telemetry handling.
