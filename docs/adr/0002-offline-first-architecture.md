# ADR-0002: No network access in the app

- Status: Accepted
- Date: 2026-11-21

## Context

Snipmood promises that screenshots are processed on the device. A promise that "we don't send your data" is weak if the app can open network connections. A promise that "the app has no permission to use the network" is checkable by anyone who reads the manifest, and Android enforces it.

## Problem

Can the app omit the `INTERNET` permission, and what does that rule out?

## Considered alternatives

1. **Declare no `INTERNET` permission (chosen).** Android blocks socket creation for the app process. Any dependency that tries to reach the network fails.
2. **Declare `INTERNET` and promise not to use it.** Allows future features such as model downloads. The promise can only be checked by auditing every dependency on every release.
3. **Declare `INTERNET` and add a runtime kill switch.** More code, and a bug in the switch breaks the promise.

## Decision

The release build declares no `INTERNET` permission and no `ACCESS_NETWORK_STATE` permission. The permission allowlist for the release manifest holds one entry at MVP, `<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. `androidx.core` declares this signature permission for the app itself and merges it into every AndroidX app. It grants nothing to other apps and has no network effect. Photo Picker, `ACTION_SEND`, `ACTION_OPEN_DOCUMENT`, and `FileProvider` sharing need no runtime permission.

Enforcement:

- CI builds the release variant and parses the merged manifest. The build fails if any `uses-permission` is present that the allowlist in `tools/manifest_permissions_allowlist.txt` does not contain (SNIP-M0-005).
- If a library merges `INTERNET` into the manifest, the app removes it with `tools:node="remove"` and records the library in [research-and-sources.md](../research-and-sources.md#dependency-network-review). A library that needs the network to work is rejected.
- Debug builds follow the same rule, so that a test never passes only because of a debug-only permission.

Not in the app: analytics, crash reporting SDKs, remote config, ads, update checks, font downloads, and model downloads. Models are bundled in the APK or not used (see [ADR-0005](0005-local-ai-strategy.md)).

## Rationale

Option 1 turns a policy into a platform-enforced fact. It also removes a whole class of threats from the [threat model](../privacy-security.md): telemetry from third-party SDKs, accidental uploads, and network-based exfiltration through a compromised dependency.

## Trade-offs

- No crash reports. Bugs arrive through user reports only. [docs/privacy-security.md](../privacy-security.md#support-and-bug-reports) defines how users can report bugs without sending screenshots.
- Models cannot be updated without an app update.
- Google ML Kit sends usage and performance metrics to Google when it can (per its terms, checked 2026-11-21). Without `INTERNET` that traffic cannot happen. Whether ML Kit degrades or misbehaves without network access must be tested before it is adopted (see [ADR-0005](0005-local-ai-strategy.md)).

## Consequences

- The Google Play Data safety form can state that the app collects and shares no data, subject to review of every bundled SDK.
- Any future feature that needs the network (for example, optional model download) requires a new ADR, a privacy review, and a change to the public privacy statement.

## Revisit when

- A feature with clear user value cannot work offline, and the owner accepts weakening the guarantee.
- A required platform API starts depending on the app's own network permission.
