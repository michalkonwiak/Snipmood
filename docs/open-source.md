# Open source

This document covers how Snipmood is licensed, organized, and maintained in public. The license is **not selected yet**. The recommendation below needs the project owner's decision in SNIP-M0-001.

## License

| License | Effect for Snipmood | Compatibility |
|---|---|---|
| MIT | Anyone can fork, close the source, and ship it with trackers added. No patent grant. | Compatible with Apache-2.0 dependencies. |
| Apache-2.0 | Same freedom as MIT plus an explicit patent grant and patent retaliation clause. | Compatible with the likely dependency set (AndroidX, Kotlin, Tesseract, PaddleOCR, ZXing, libphonenumber, all Apache-2.0). Can be combined with proprietary SDKs such as ML Kit. |
| GPL-3.0 | Forks must stay open under the GPL, which prevents a closed fork that adds tracking. | Apache-2.0 code can be included in GPL-3.0 code. Linking proprietary SDKs such as ML Kit is a license conflict. Google Play distribution of GPL apps is allowed. |
| AGPL-3.0 | Adds a network-use clause. The app has no network service, so this adds nothing over GPL-3.0. | Same as GPL-3.0. |

Recommendation: **Apache-2.0**, unless the owner wants copyleft enough to commit to never using a proprietary SDK. In that case choose GPL-3.0, which also fits F-Droid well. The deciding question is whether ML Kit (proprietary) stays an option for M5. If it does, GPL-3.0 is not workable.

Until the owner decides, the repo has no `LICENSE` file, which legally means "all rights reserved". Contributions should wait until a license is in place.

## Repository files to add in M0

| File | Content |
|---|---|
| `LICENSE` | Chosen license text, verbatim from the official source. |
| `CONTRIBUTING.md` | Setup, how to pick a task from [plan.md](../plan.md), branch and commit conventions, the dependency rule below. |
| `CODE_OF_CONDUCT.md` | Contributor Covenant 2.1, verbatim, with a contact address. |
| `SECURITY.md` | Private reporting through GitHub Security Advisories, expected response time (proposed: acknowledge within 7 days), scope. |
| `THIRD_PARTY_NOTICES.md` | Every dependency, model, font, and asset with its license and source URL. |
| `.github/ISSUE_TEMPLATE/` | Bug report (with the "never attach unredacted screenshots" warning), feature request. |
| `.github/pull_request_template.md` | Task id, evidence, dependency checklist, privacy checklist. |

## Dependency rule

A pull request that adds a dependency must state:

1. Why existing code or the platform cannot do the job.
2. The license, and that it is compatible.
3. Whether the library contains network code, analytics, or merges permissions into the manifest. The merged-manifest check in CI catches permissions, but not code paths that would run if the permission existed.
4. Its size impact on the APK.

The PR template carries this checklist. A machine-readable license report (Gradle license plugin, chosen in SNIP-M0-007) runs in CI and fails on licenses outside an allowlist.

## Models and assets

Model weights, fonts, gradients, and decorative images follow the dependency rule. Model weights must be traced to the upstream publisher's license, not to a third-party mirror. Fonts must allow embedding and redistribution (for example, SIL Open Font License).

## Test fixture policy

- Only synthetic images and text in the repo.
- Generators live in `tools/src/snipmood_tools` (`snipmood-synth`, `coordinate-fixture`), so fixtures can be rebuilt and reviewed.
- Fake identifiers only. Use `example.com`, `example.org`, and reserved or clearly invalid phone ranges.
- No real faces unless generated and licensed for redistribution.
- A pull request that adds a fixture states how it was generated.

## Reproducible builds

- Gradle wrapper with checksum verification. Pinned plugin and dependency versions in `gradle/libs.versions.toml`.
- Gradle dependency verification (`gradle/verification-metadata.xml`).
- `uv.lock` for Python tools.
- Release builds from CI only, with the signing key held outside the repo.
- Reproducible APKs (byte-identical from the same commit) are a goal for F-Droid. Check after M4 and record the result.

## CI quality gates

Listed in [testing-strategy.md](testing-strategy.md#ci-gates). A pull request merges only with all gates green and one maintainer review.

## Issue and pull request conventions

- One task id per pull request (for example, `SNIP-M2-003`).
- Conventional commit prefixes: `feat`, `fix`, `test`, `docs`, `build`, `refactor`, `chore`.
- PR description gives the task id, what changed for the user, the evidence (commands and results), and any plan updates.

## Release versioning

Semantic versioning on the app's `versionName`, starting at `0.1.0` for the first internal build. `versionCode` increases by one per release build. Each release has a changelog entry that names user-visible changes and any change to security claims.
