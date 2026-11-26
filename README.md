<p align="center">
  <img src="docs/images/icon.png" alt="Snipmood icon: a speech bubble with one line covered by a black bar" width="112">
</p>

<h1 align="center">Snipmood</h1>

<p align="center">
  <strong>Cover it before you send it.</strong><br>
  Hide a code, an account number, or an address in a screenshot before you ask someone about it.<br>
  Everything happens on your phone. The app has no permission to access the internet.
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/license-Apache%202.0-1B1B2F"></a>
  <img alt="Android 9 and later" src="https://img.shields.io/badge/Android-9%2B-1B1B2F">
  <img alt="No internet permission" src="https://img.shields.io/badge/internet%20permission-none-1B1B2F">
  <img alt="English and Polish" src="https://img.shields.io/badge/languages-EN%20%7C%20PL-1B1B2F">
</p>

<p align="center">
  <a href="#who-it-is-for">Who it is for</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#get-snipmood">Get it</a> ·
  <a href="#under-the-hood">Under the hood</a> ·
  <a href="#project-status">Status</a>
</p>

<p align="center">
  <img src="docs/images/before-after.png" alt="A made-up chat before and after Snipmood. On the right, the code, the account number, the address, the phone number, and the profile picture are covered with black bars, and a strip at the bottom says it is a copy with hidden parts." width="720">
</p>
<p align="center"><sub>A made-up chat, before and after. The right image is the exact file Snipmood exported, unretouched.</sub></p>

## Who it is for

Helen gets a text from "her bank". Then a man calls and tells her to move her savings to a safe account. She does the right thing and asks her grandson. To show him, she sends a screenshot, and with it her one-time code, her account number, and her home address.

Asking someone you trust is one of the best defenses against a scam. Snipmood helps you ask without sending more than you meant to:

- **Cover what should stay private.** Drag a finger over it, or let Smart Hide find it. The covered area becomes solid black in the file you send. The original pixels are not in it.
- **Ask before you act.** Save one person you trust. Snipmood puts **Call** and **Ask them to call me** on its first screen, so the question is one tap away, with or without a screenshot.
- **Made for people who do not like apps.** Large, legible type in Atkinson Hyperlegible. A button and a plain name for every action. No account, no ads, no settings to get wrong.

Snipmood never draws or rewrites a conversation. It only covers parts of a real screenshot, and every exported copy carries a label that says so ([ADR-0011](docs/adr/0011-no-drawn-conversations.md)).

## How it works

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/editor.png" alt="The editor with the made-up chat open" width="240"></td>
    <td align="center" width="33%"><img src="docs/images/smart-hide.png" alt="Smart Hide pointing at a one-time code, with Accept and Reject buttons" width="240"></td>
    <td align="center" width="33%"><img src="docs/images/export.png" alt="The Check and share screen showing the exact exported file with Share and Save" width="240"></td>
  </tr>
  <tr>
    <td valign="top"><strong>1. Open a screenshot.</strong><br><sub>From the photo picker, or share it to Snipmood from any app.</sub></td>
    <td valign="top"><strong>2. Cover the private parts.</strong><br><sub>Drag over them, or tap Smart Hide and answer each suggestion.</sub></td>
    <td valign="top"><strong>3. Check and share.</strong><br><sub>You see the exact file before it leaves the app.</sub></td>
  </tr>
</table>

### Smart Hide

One tap reads the screenshot on the phone and suggests what to cover. It names each suggestion and where it is, and you accept or reject it. The likelier ones can be covered together, after Snipmood shows which ones.

<table>
  <tr>
    <td align="center" width="50%"><img src="docs/images/smart-hide-batch.png" alt="Smart Hide asking whether to cover four likely spots, listed by kind and place" width="260"></td>
    <td align="center" width="50%"><img src="docs/images/covered.png" alt="The editor after Smart Hide, with five black covers on the chat" width="260"></td>
  </tr>
</table>

| What it looks for | How |
|---|---|
| One-time codes, passwords, and codes with letters | Words such as "code", "BLIK", "hasło", or "password" next to the value. |
| Account numbers, card numbers, PESEL numbers | Their checksums (ISO 13616, Luhn, the PESEL check digit and birth date), so a misread digit is still proposed with lower confidence. |
| Phone numbers, emails, links, invite links, handles | Phone numbers through [libphonenumber](https://github.com/google/libphonenumber). Common date formats are not taken for phone numbers. |
| Home addresses | A street word with a house number, or a Polish postal code with a town. |
| Faces and profile pictures | The [YuNet](https://huggingface.co/opencv/face_detection_yunet) face detector and a locator for round avatars. A face in an avatar is asked about once. |
| QR codes and ticket barcodes | ZXing, with extra passes for styled, inverted, and dotted codes. |
| My Identity | Names and handles you add yourself, encrypted on the phone. |

Every review says how many of the 16 kinds were checked and which ones failed. **Smart Hide can miss things, and it says so.** Look at the whole picture before you share it.

### A close person

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/home.png" alt="The home screen with a card for Anna, a saved close person, and Call and Ask them to call me buttons" width="240"></td>
    <td align="center" width="33%"><img src="docs/images/close-person.png" alt="The Close person screen with fields for a name and a phone number" width="240"></td>
    <td align="center" width="33%"><img src="docs/images/home-pl.png" alt="The same home screen in Polish" width="240"></td>
  </tr>
  <tr>
    <td valign="top"><sub>The person you trust, on the first screen.</sub></td>
    <td valign="top"><sub>Typed by you. The form asks for a number you have known for a long time, not one from the call.</sub></td>
    <td valign="top"><sub>In English and Polish, following the phone.</sub></td>
  </tr>
</table>

**Call** opens the phone app with the number filled in. **Ask them to call me** opens the messaging app with a short, fixed request. Snipmood calls and sends nothing by itself, and needs no permission for either ([ADR-0010](docs/adr/0010-asking-for-help.md)).

## Privacy

Snipmood makes five privacy claims. Each one has an automated test that runs on every change, and the app makes no claim beyond them.

| # | Claim | How it is tested |
|---|---|---|
| 1 | The app has no permission to access the internet. | `T-SEC-MANIFEST`: the build fails if the release manifest asks for a network permission. |
| 2 | Images are processed on your device. | Follows from claim 1. |
| 3 | Covered areas are solid color in the exported image. The original pixels in those areas are not in the file. | `T-SEC-LEAK`: every source pixel has a unique color, so a single pixel leaking through a cover is caught. |
| 4 | Exported images contain no location or camera metadata from the original. | `T-SEC-METADATA`: the PNG's chunks are checked against an allowlist, with sources that carry EXIF GPS data. |
| 5 | Imported images are deleted when you discard the edit. An edit you leave or keep for later is deleted the first time you open the app more than 24 hours after the import. | `T-SEC-RETENTION` |

And around them:

- **No data reaches the developers.** No accounts, analytics, ads, or crash reports. ONNX Runtime telemetry is switched off. The [privacy policy](docs/play/privacy-policy.md) is short because the app collects nothing.
- **Nothing leaks out of the app's screens.** Snipmood hides its screens from the recent apps list and from screenshots by default. App data is excluded from cloud backup and device transfer.
- **Secrets at rest are encrypted.** My Identity and the close person use AES-256-GCM with a key in Android Keystore that cannot be exported ([ADR-0006](docs/adr/0006-my-identity-storage.md)).
- **Logs hold no content.** Only enum events and numbers go to the log. A build check rejects raw logging, and a device test scans the log for screenshot text.

**What Snipmood cannot do.** It cannot make a screenshot anonymous: people can be recognized by what they wrote. Smart Hide reads Latin script only and can miss text. Your original screenshot stays in your gallery. Covering a name does not always make a conversation OK to share, so ask the people in it.

The full threat model is in [docs/privacy-security.md](docs/privacy-security.md).

## Get Snipmood

Snipmood is not on Google Play yet. You can build it and install it on a phone with Android 9 or later.

```sh
git clone https://github.com/michalkonwiak/Snipmood.git
cd Snipmood
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You need JDK 21 and an Android SDK with platform `android-37.1` (set `ANDROID_HOME`, or `sdk.dir` in `local.properties`). The first build downloads the OCR and face models listed in [`detect/models.lock`](detect/models.lock) and checks their SHA-256 hashes. That download runs on your computer, not in the app.

## Under the hood

### Architecture

```mermaid
flowchart LR
  subgraph app [app: Compose UI]
    UI[Screens and view model] --> Store[Session store<br/>noBackupFilesDir]
  end
  subgraph detect [detect: Smart Hide]
    OCR[PP-OCRv5 on ONNX Runtime]
    Face[YuNet]
    Codes[ZXing]
    Avatar[Avatar locator]
  end
  subgraph core [core: pure Kotlin]
    Doc[EditDocument<br/>commands in source space]
    Plan[RenderPlan]
    Rules[Text matchers<br/>checksums, cues]
  end
  subgraph render [render]
    Exec[Render executor<br/>burns covers in]
    PNG[PNG encoder<br/>no metadata]
  end
  UI --> Doc --> Plan --> Exec --> PNG --> Artifact[ExportArtifact]
  UI --> detect
  OCR --> Rules
  detect -->|suggestions| UI
  Artifact -->|share or save| Out[Another app, chosen by the user]
```

| Module | Responsibility | Rule |
|---|---|---|
| [`core`](core/) | Domain: edit documents and their command history, geometry, render plans, text matchers, avatar locators. | A Kotlin JVM module. The build rejects any Android dependency. |
| [`render`](render/) | Bounded decoding, the executor that burns covers into pixels, PNG export without metadata. | Depends on `core` only. Explicit API mode keeps everything else internal. |
| [`detect`](detect/) | Detectors for Smart Hide, each with a time limit and its own failure state. | Models are bundled and pinned by SHA-256. |
| [`app`](app/) | Compose UI, the view model, the session store, import, share, and save. | Only the session store creates or deletes session files. |
| [`tools`](tools/) | Python: synthetic data generators, detector evaluation, the docs checker, the license report. | Not shipped. |

### Decisions that carry the design

- **Covers live in source space, and preview and export share one render plan.** An edit is a list of commands in the coordinates of the original image. The screen and the file are rendered from the same `RenderPlan`, so what you checked is what you send, and two renders of one document give identical bytes ([ADR-0003](docs/adr/0003-image-processing-pipeline.md)).
- **Covers are burned in before anything is scaled.** Rectangles are expanded outward to whole pixels, filled opaque with dithering and anti-aliasing off, and only then cropped and labeled. The leak test checks this pixel by pixel.
- **Share and save take one type.** `ExportArtifact` is the only thing that can leave the app, so a source bitmap or file cannot be passed to a share intent by mistake.
- **Detection suggests, it never edits.** A finding becomes a cover only through an ordinary command the user accepts. A detector that fails or times out marks its kinds as failed, and the review shows that, so a partial check never looks like a full one.
- **Rules before models.** Codes, accounts, cards, PESEL numbers, passwords, and addresses are found with deterministic, checksum-backed rules in `core` that unit tests cover in Polish and English. Models do only what rules cannot: reading text and finding faces ([ADR-0005](docs/adr/0005-local-ai-strategy.md)).
- **Offline by construction.** There is no `INTERNET` permission to misuse. Model weights ship in the app, pinned by revision and SHA-256 ([ADR-0002](docs/adr/0002-offline-first-architecture.md)).

### Quality gates

| Gate | What it covers |
|---|---|
| 266 JVM tests | `core` 125, `app` 102, `detect` 20, `render` 19, including property tests for geometry and random-text tests for the matchers. |
| 61 golden images | Screens in light and dark, in Polish, with large text, and on wide layouts, compared pixel by pixel with Roborazzi. |
| 58 device tests | End-to-end flows on an emulator: import, covers by real touch, Smart Hide with the real OCR and models, export, recovery after process death, the close person, hiding from recent apps. |
| Device matrix | Android 9, 12, 14, and 16 in portrait and landscape ([SNIP-M6-001](plan.md#snip-m6-001-device-matrix-run)). |
| Supply chain | Gradle verifies every dependency hash. `license-report` fails the build on any license outside Apache-2.0, MIT, BSD, and OFL, and every bundled notice ships in the app. |
| Privacy | Release manifest check, raw-logging scan, log scan on the device, leak, metadata, and retention tests. |

Snipmood is tested only on synthetic data: chats, faces, and documents that never existed, generated with their ground truth by [`tools/`](tools/). No real screenshot is in this repository.

```sh
./gradlew check verifyRoborazziDebug          # unit tests, lint, privacy checks, golden images
./gradlew :app:api36DebugAndroidTest          # device tests on a managed emulator
uv run --project tools license-report --check # every bundled license is allowed and listed
```

The decisions behind the design are in [docs/adr/](docs/adr/), and the domain model is in [domain.md](domain.md).

## Project status

Snipmood works end to end and is preparing for its first public release. [plan.md](plan.md) is the single source of truth: every task lists its scope, its acceptance criteria, and the evidence that it is done.

Before the release:

- A test with older people and the people who teach them, using the [workshop kit](docs/kit/README.md).
- Tests on physical phones, an accessibility audit, and performance benchmarks.
- The Google Play listing, signing, and an internal testing track ([docs/play/](docs/play/store-listing.md)).

Waiting for the workshop result: checking a message for the known signs of a scam ([ADR-0010](docs/adr/0010-asking-for-help.md)).

## Contributing

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [AGENTS.md](AGENTS.md). Their rules apply to people and coding agents alike: one task per change, evidence for every "done", and privacy rules that the build enforces. **Never attach a real screenshot to an issue.** Report security problems privately, as [SECURITY.md](SECURITY.md) describes.

## Documentation

| Document | What it covers |
|---|---|
| [plan.md](plan.md) | Milestones, tasks, status, evidence, and the decision log |
| [domain.md](domain.md) | Domain model and invariants |
| [docs/product.md](docs/product.md) | Users, positioning, non-goals |
| [docs/ux-flows.md](docs/ux-flows.md) | Screens, flows, states, accessibility |
| [docs/architecture.md](docs/architecture.md) | Modules, dependency rules, runtime flow |
| [docs/privacy-security.md](docs/privacy-security.md) | Threat model and security claims |
| [docs/testing-strategy.md](docs/testing-strategy.md) | Test catalog, tools, device matrix |
| [docs/ai-ml-strategy.md](docs/ai-ml-strategy.md) | Smart Hide evaluation |
| [docs/legal-compliance.md](docs/legal-compliance.md) | Legal questions and allowed claims |
| [docs/play/](docs/play/privacy-policy.md) | Privacy policy, Play forms, store listing |
| [docs/kit/](docs/kit/README.md) | Workshop test kit, in Polish |
| [docs/research-and-sources.md](docs/research-and-sources.md) | Sources, including the research behind the icon |

## Acknowledgements

Snipmood is built on open work:
[PP-OCRv5](https://github.com/PaddlePaddle/PaddleOCR) by PaddlePaddle,
[YuNet](https://github.com/opencv/opencv_zoo) from OpenCV Zoo,
[ONNX Runtime](https://onnxruntime.ai/),
[ZXing](https://github.com/zxing/zxing),
[libphonenumber](https://github.com/google/libphonenumber), and
[Atkinson Hyperlegible](https://brailleinstitute.org/freefont) by the Braille Institute.
Every bundled part and its license is listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and in the app under Settings, Licenses and legal.

## License

Snipmood is licensed under the [Apache License 2.0](LICENSE). It is provided "as is", without warranty of any kind, as sections 7 and 8 of the license say.
