<h1 align="center">Snipmood</h1>

<p align="center">
  <strong>Cover it before you send it.</strong><br>
  An Android app that helps people hide what they did not mean to share in a screenshot: a bank code, a child's face, a home address.<br>
  Every pixel is processed on your phone. The app has no permission to access the internet.
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#build-from-source">Build</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#project-status">Status</a> ·
  <a href="#contributing">Contributing</a>
</p>

<table align="center">
  <tr>
    <td align="center" width="25%"><img src="app/src/test/snapshots/RebuildChatLight.png" alt="A chat rebuilt as a neutral image, with the other person shown as Person A" width="220"></td>
    <td align="center" width="25%"><img src="app/src/test/snapshots/RebuildPostLight.png" alt="A feed post rebuilt as a neutral card with a photo and caption" width="220"></td>
    <td align="center" width="25%"><img src="app/src/test/snapshots/TemplateStoryCaption.png" alt="A screenshot on a Story template with a gradient, a caption, and one area covered in black" width="160"></td>
    <td align="center" width="25%"><img src="app/src/test/snapshots/SmartHideReview.png" alt="The Smart Hide review screen with suggestions to accept or reject" width="160"></td>
  </tr>
  <tr>
    <td align="center"><sub>Rebuild: a chat</sub></td>
    <td align="center"><sub>Rebuild: a feed post</sub></td>
    <td align="center"><sub>Story template with a caption</sub></td>
    <td align="center"><sub>Smart Hide review</sub></td>
  </tr>
</table>

<p align="center"><sub>All images above are the app's screenshot-test goldens, drawn from synthetic data.</sub></p>

## Why Snipmood

A grandmother sends a screenshot of a message from her bank to ask what it means, and the code is in it. A parent forwards the class chat with a child's name and address. Somebody in a hurry shares a clinic appointment and does not notice the email under it. Built-in markup tools draw semi-transparent strokes. Many editors upload the image to a server.

Snipmood is built for that moment, and for people who do not think of themselves as technical:

- **Covers are opaque.** A covered area becomes solid color in the exported file. The original pixels under it are not in the file.
- **Detection runs on the device.** OCR, face detection, and code readers run locally. Nothing is uploaded, because the app cannot upload anything.
- **Rebuild removes the app's look.** Snipmood can read a chat or a post and draw only its content again in a neutral layout, so the result no longer shows which app it came from.
- **It is simple to use.** Every action has a button and a plain name, the text is large and legible, and the result can be a clean card, square, or Story.

## Features

### Cover

Drag on the image to cover an area with a solid block in black, white, gray, red, blue, or yellow. Move, resize, delete, undo, and redo. Every cover action also has a button, so it works with TalkBack and without precise gestures. You can crop and rotate the screenshot too.

### Smart Hide

One tap checks the screenshot and suggests areas to cover. You go through the suggestions one by one, accept or reject each, or accept all high-confidence ones at once.

| Category | How it is found |
|---|---|
| Email, phone number, link, invite link, handle | On-device OCR ([PP-OCRv5](https://huggingface.co/PaddlePaddle/latin_PP-OCRv5_mobile_rec_onnx), Latin script) with pattern matchers. Phone numbers are validated with libphonenumber. |
| One-time code, account number, card number | Pattern matchers on the OCR text. A code needs a word such as "code" or "BLIK" next to it. Account and card numbers are checked with their checksums. |
| QR codes | ZXing, with extra passes for styled, inverted, and dotted codes. |
| Boarding pass and ticket barcodes | Aztec, PDF417, and Data Matrix readers. |
| Faces | [YuNet](https://huggingface.co/opencv/face_detection_yunet) face detector. |
| Profile pictures | A shape-based locator for round avatars, including avatars without a face. |
| My Identity | Your own names and handles, stored only on the device, matched in the OCR text. |

Smart Hide shows its coverage on every run: which categories it checked, which failed, and which it did not check. It can miss things, and it says so. Treat its suggestions as a starting point, not a guarantee.

### Rebuild

Rebuild reads a screenshot and draws its content again in Snipmood's own neutral style. No pixel of the original screenshot reaches the rebuilt image.

- **Chats.** Messages are read into a transcript with sides and speakers. In group chats each speaker gets an anonymous name such as "Person A" or "Person B", avatars become initials, and timestamps are off unless you turn them on. Read receipts, reactions, and the message input field are left out.
- **Feed posts.** The photo and caption are placed in a plain card. The app around them, the account name, and the like counters are left out.

You review the transcript before anything is drawn. You can fix recognition errors, swap sides, rename the other person, or remove messages. The rebuilt image then works like any other screenshot: you can style it, run Smart Hide on it, cover parts of it, and export it.

### Style and export

- Templates: **Story** (9:16), **Square**, and **Chat card**, with padding, rounded corners, shadow, and twelve backgrounds and gradients.
- A caption in [Atkinson Hyperlegible](https://www.brailleinstitute.org/freefont/), a typeface designed for legibility.
- Export to PNG, preview it, then share it, save it to `Pictures/Snipmood`, or save it as a file.
- Open screenshots from the photo picker or from any app's Share menu. PNG, JPG, WebP, and HEIF are supported.
- Light and dark themes, and a layout that adapts to tablets and foldables.

## Privacy

Snipmood makes five privacy claims. Each one is backed by an automated test that runs on every change. The app makes no claim beyond these five.

| # | Claim | Test |
|---|---|---|
| 1 | The app has no permission to access the internet. | `T-SEC-MANIFEST`: the build fails if the release manifest asks for a network permission. |
| 2 | Images are processed on your device. | Follows from claim 1. |
| 3 | Covered areas are solid color in the exported image. The original pixels in those areas are not in the file. | `T-SEC-LEAK`: every source pixel has a unique color, so any pixel that leaks through a cover is detected. |
| 4 | Exported images contain no location or camera metadata from the original. | `T-SEC-METADATA`: the exported PNG's chunks are checked against an allowlist, using sources with EXIF GPS data. |
| 5 | Imported images are deleted when you finish or cancel, or at the latest the next time you open the app. | `T-SEC-RETENTION` |

Other rules apply to the code:

- Logs contain only enum events and numbers. A build check rejects raw logging calls, and an instrumented test scans the device log for screenshot text.
- The app has no analytics, ads, crash reporting, or accounts. The ONNX Runtime telemetry is turned off.
- Every model is pinned by revision and SHA-256 in [`detect/models.lock`](detect/models.lock).
- Test data in this repository is synthetic. It contains no real screenshots, faces, names, phone numbers, or emails.

**What Snipmood cannot do.** It cannot make a screenshot anonymous. A rebuilt chat can still identify people through what they wrote. Smart Hide can miss text it cannot read, including scripts other than Latin. Your original screenshot stays in your gallery. Check the image before you post it, and ask the people in it first.

The threat model is in [docs/privacy-security.md](docs/privacy-security.md).

## Build from source

There is no release build yet. To try Snipmood, build it and install it on a phone with Android 9 or later.

**You need:**

- JDK 21.
- An Android SDK with platform `android-37.1`. Set `ANDROID_HOME`, or put `sdk.dir` in `local.properties`.
- [`uv`](https://docs.astral.sh/uv/), only for the Python development tools.

**Build and install:**

```sh
git clone https://github.com/michalkonwiak/Snipmood.git
cd Snipmood
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The first build downloads the OCR and face models listed in `detect/models.lock` and checks their SHA-256 hashes. This is the only network access involved, and it happens on your computer, not in the app. Gradle also verifies every dependency against [`gradle/verification-metadata.xml`](gradle/verification-metadata.xml).

## Development

| Command | What it does |
|---|---|
| `./gradlew :core:test` | Domain unit tests. Fast, pure JVM. |
| `./gradlew check` | Unit tests, lint, the raw-logging scan, and the release manifest check. |
| `./gradlew verifyRoborazziDebug` | Compares screens with the golden images in `app/src/test/snapshots/`. |
| `./gradlew :app:api36DebugAndroidTest` | Instrumented tests on a Gradle-managed emulator. |
| `uv run --project tools check-docs` | Checks that the docs and the plan are consistent. |
| `cd tools && uv run pytest` | Tests for the Python tools. |

### Project layout

| Module | Contents |
|---|---|
| [`core`](core/) | Pure Kotlin domain: sessions, edit commands, geometry, render plans, text matchers, the chat and feed readers. No Android imports, enforced by the build. |
| [`render`](render/) | Decoding with size limits, the render executor that burns covers into pixels, PNG export, and the Rebuild renderers. |
| [`detect`](detect/) | Smart Hide detectors: OCR, faces, avatars, QR codes, and barcodes. |
| [`app`](app/) | Jetpack Compose UI, view models, the session store, import, share, and save. |
| [`ocrbench`](ocrbench/) | Benchmark for OCR candidates. No module depends on it, so its dependencies never reach the app. |
| [`tools`](tools/) | Python tools: generators for synthetic chats, feed posts, and faces, the detector evaluation harness, and the docs checker. |

Module rules are in [docs/architecture.md](docs/architecture.md#rules).

### Synthetic data

Snipmood is tested on screenshots that never existed. The generators in [`tools/`](tools/) draw chats, group chats, feed posts, and faces from made-up names, words, and layouts, together with the ground truth for each one. The detectors are measured against these fixtures, and the measured recall and precision are recorded in [plan.md](plan.md).

```sh
cd tools
uv run snipmood-synth out/chats --count 50       # chat screenshots with ground-truth labels
uv run snipmood-feedsynth out/posts --count 20   # feed posts with true media and caption
uv run snipmood-eval --help                      # score detector findings against those labels
```

## How it works

```text
Share or photo picker
  └▶ import: copy into a private session folder, size limit
       └▶ decode: header check, pixel limit, preview
            └▶ edit: covers, crop, template, caption  ◀── Smart Hide suggestions
                 │                                     ◀── Rebuild: read ▶ review ▶ draw a new source
                 └▶ export: render plan ▶ burn covers ▶ PNG without metadata
                      └▶ share, or save to Pictures/Snipmood
```

Edits are stored as a list of commands in source-image coordinates. The preview and the export come from the same render plan, so the exported file matches what you saw. Decisions behind the design are in [docs/adr/](docs/adr/):

| ADR | Decision |
|---|---|
| [0001](docs/adr/0001-technology-stack.md) | Kotlin, Jetpack Compose, and a pure Kotlin domain module |
| [0002](docs/adr/0002-offline-first-architecture.md) | Offline only, with no internet permission |
| [0003](docs/adr/0003-image-processing-pipeline.md) | Image pipeline and render plans |
| [0004](docs/adr/0004-privacy-and-data-lifecycle.md) | Privacy and the data lifecycle |
| [0005](docs/adr/0005-local-ai-strategy.md) | On-device OCR and detection |
| [0006](docs/adr/0006-my-identity-storage.md) | Storage for My Identity rules |
| [0007](docs/adr/0007-neutral-rebuild.md) | Rebuild screenshots as neutral layouts |

## Project status

Snipmood is in active development before its first public release. The editor, covers, templates, export, Smart Hide, and Rebuild for chats and posts work, and they are covered by unit, screenshot, and instrumented tests.

[plan.md](plan.md) is the single source of truth for status. Each task lists its scope, acceptance criteria, and the evidence that it is done. Coming next:

- Rebuild recognizes the kind of screen: a chat, a post, a home screen, or a page of text. Each kind gets its own neutral layout.
- One conversation rebuilt from several screenshots.
- A device matrix run, performance benchmarks, an accessibility audit, a usability test, and a legal review before the public beta.

## Contributing

The license is not chosen yet ([SNIP-M0-001](plan.md#snip-m0-001-owner-decisions-for-license-and-application-id)). Until a `LICENSE` file exists, the code is "all rights reserved", and pull requests cannot be accepted. Issues and ideas are welcome.

When the project opens for contributions, it will follow these rules:

- Read [AGENTS.md](AGENTS.md). Its rules apply to people and coding agents alike: one task per change, evidence for every "done", and privacy rules that the build enforces.
- Never attach a real screenshot to an issue. Cover or rebuild it first, or describe the layout.
- A new dependency needs the checklist in [docs/open-source.md](docs/open-source.md#dependency-rule): license, maintenance, network behavior, and size.

## Documentation

| Document | What it covers |
|---|---|
| [AGENTS.md](AGENTS.md) | Rules for anyone, human or agent, who changes the code |
| [plan.md](plan.md) | Milestones, tasks, status, evidence, and the decision log |
| [domain.md](domain.md) | Domain model and invariants |
| [docs/product.md](docs/product.md) | Users, positioning, success criteria, non-goals |
| [docs/requirements.md](docs/requirements.md) | Functional and non-functional requirements |
| [docs/ux-flows.md](docs/ux-flows.md) | Screens, flows, states, accessibility |
| [docs/architecture.md](docs/architecture.md) | Modules, dependency rules, runtime flow |
| [docs/privacy-security.md](docs/privacy-security.md) | Threat model and security claims |
| [docs/testing-strategy.md](docs/testing-strategy.md) | Test catalog, tools, device matrix |
| [docs/performance.md](docs/performance.md) | Performance targets and measurement |
| [docs/ai-ml-strategy.md](docs/ai-ml-strategy.md) | Smart Hide evaluation |
| [docs/legal-compliance.md](docs/legal-compliance.md) | Legal questions and allowed claims |
| [docs/open-source.md](docs/open-source.md) | License options, contribution and release process |
| [docs/assumptions-and-risks.md](docs/assumptions-and-risks.md) | Risk register |
| [docs/research-and-sources.md](docs/research-and-sources.md) | Sources and claims that still need checking |

## Acknowledgements

Snipmood is built on open models and libraries:
[PP-OCRv5](https://github.com/PaddlePaddle/PaddleOCR) by PaddlePaddle,
[YuNet](https://github.com/opencv/opencv_zoo) from OpenCV Zoo,
[ONNX Runtime](https://github.com/microsoft/onnxruntime),
[ZXing](https://github.com/zxing/zxing),
[libphonenumber](https://github.com/google/libphonenumber), and
[Atkinson Hyperlegible](https://github.com/google/fonts/tree/main/ofl/atkinsonhyperlegible) by the Braille Institute.
Their licenses are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## License

Not selected yet. See [docs/open-source.md](docs/open-source.md#license) for the options under consideration.
