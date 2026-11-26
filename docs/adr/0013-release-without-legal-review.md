# ADR-0013: Release without a legal review

- Status: Accepted
- Date: 2026-11-26
- Replaces: SNIP-M6-005

## Context

SNIP-M6-005 asked a lawyer to review six items in [legal-compliance.md](../legal-compliance.md#items-for-a-lawyer-before-public-release) before a public release. On 2026-11-26 the owner decided to release without a lawyer and asked that the app be built so that no legal question stays open. This document is the project's own reading, not legal advice. No design removes the possibility that someone files a claim. The goal is that a claim has nothing to rest on.

## Problem

How can each item be closed by a decision in the product instead of a legal opinion?

## Considered alternatives

| Option | Fit |
|---|---|
| Wait for a lawyer | Delays the release with no date. The owner rejected it. |
| Release and leave the items open | An open item is a risk nobody chose. |
| Close each item with a product decision | Chosen. Each decision removes the situation the question was about. |

## Decision

| Item | Decision |
|---|---|
| 1. Controller roles | The maintainers receive no data. The app has no network, accounts, analytics, or crash reports. The bug template asks for no screenshots, and reports with personal data are deleted. No real-world dataset is collected. |
| 2. Age of digital consent | No user research with people under 18. The workshop test collects no personal data. The store audience is 18 and older, and the app processes no data, so no consent is asked. |
| 3. Privacy policy and Data safety | A short policy that says what the app does: nothing is collected or sent. Data safety: no data collected, no data shared. Both are checked against the release manifest and the dependency list. |
| 4. Claims | Listing and app copy make only the five tested claims and never the forbidden ones. The first run says that hiding a name does not make sharing lawful. |
| 5. Trademarks | No platform names in the listing or its screenshots. Screenshots use made-up chats. |
| 6. Licenses | The project is Apache-2.0. Every bundled library, model, and font is listed with its license, a license report fails the build on a license outside the allowlist, and the app shows the notices. |
| Distribution | The app is free, with no ads, payments, or data sale. The owner declares non-trader status in Play Console under the Digital Services Act. |
| Warranty | The app and code are provided without warranty under Apache-2.0, sections 7 and 8, and the app says so in its legal screen. |

## Rationale

Most legal exposure comes from data a developer receives, claims a product makes, and material it copies. Snipmood receives no data, makes only tested claims, and lists every third-party part.

## Trade-offs

- These are the project's readings. A court or a regulator may read a rule differently.
- A disclaimer cannot exclude every liability. Under Polish law, liability for harm caused on purpose cannot be excluded in advance.
- A user can still misuse the app, for example to cover the context of someone else's message. Any image editor allows this. The app does not invite it and says that sharing still needs consent.

## Consequences

- SNIP-M6-005 will not be done. SNIP-M0-001 records the license.
- If the app ever collects data, earns money, or targets children, this decision no longer holds and the items open again.

## Revisit when

- The app gains a network feature, payments, ads, or an account.
- A lawyer offers a review, for example a university legal clinic.
