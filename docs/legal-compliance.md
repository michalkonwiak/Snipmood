# Legal and compliance

This document lists the legal questions Snipmood raises and how the project handles them. It is an engineering summary, not legal advice. The owner decided to release without a lawyer, and [ADR-0013](adr/0013-release-without-legal-review.md) closes each open question with a product decision. Items still labeled for legal review are closed there, and they open again if the app starts to collect data, earn money, or target children.

Each statement carries one label:

- **Fact.** A technical fact about the app, testable in the repo.
- **Obligation (verify).** A legal duty the project believes applies, not yet confirmed by a lawyer.
- **Policy.** A decision the project makes, which may go beyond what law requires.
- **Risk (legal review).** An open question with legal exposure.

## Personal data and GDPR (RODO)

| Label | Statement |
|---|---|
| Fact | The app has no `INTERNET` permission. Screenshots, documents, and exports never leave the device through the app. |
| Fact | The app has no accounts, analytics, or crash reporting. The maintainers receive no data from the app. |
| Obligation (verify) | Screenshots often contain personal data of the user and of third parties. Processing happens on the user's device. Whether the maintainers are a controller for any processing the app performs locally, given that they never receive the data, needs legal review. The project does not assume that local processing removes every GDPR question. |
| Obligation (verify) | A user sharing a screenshot for private purposes may fall under the household exemption in Article 2(2)(c) GDPR. Public posting on social media may fall outside it according to CJEU case law (Lindqvist, C-101/01, and later cases). This affects the user, not the app, but it shapes what the app may promise. |
| Policy | Privacy by design and by default (Article 25 GDPR) is applied as an engineering rule, whether or not the maintainers are a controller: no network, minimum retention, no backups, no metadata. |
| Risk (legal review) | Bug reports on GitHub may contain personal data if users attach screenshots. The maintainers become a controller for data they receive that way. A short privacy notice for the issue tracker and a deletion practice are needed. |
| Risk (legal review) | The consented real-world dataset (Post-MVP) is processing by the maintainers. It needs a legal basis, consent forms, a retention period, and a data protection impact assessment check. |

## Use by minors

| Label | Statement |
|---|---|
| Fact | The app collects no data, so it asks for no age and needs no consent to process data in the app. |
| Obligation (verify) | Under Article 8 GDPR, member states set the age of digital consent between 13 and 16. The value for Poland must be confirmed. It matters for user research and dataset donation, not for in-app use. |
| Policy | User research with people under 18 requires a parent or guardian's written consent and the participant's own agreement. No screenshots from under-18 participants enter any dataset. |
| Obligation (verify) | Google Play's Families policy and target-audience settings apply if the store listing targets under-13 users. The project targets 18 and older, so no question about minors arises. The target audience setting in Play Console must reflect that. |

## Rights of the people in the screenshot

| Label | Statement |
|---|---|
| Risk (legal review) | Publishing a private conversation can violate the other person's personal rights (dobra osobiste, Articles 23 and 24 of the Polish Civil Code, which include the secrecy of correspondence) and the constitutional protection of communication (Article 49 of the Polish Constitution). Hiding names does not remove this risk when the person is still identifiable from context. |
| Risk (legal review) | Publishing a person's image requires their consent in many cases under Article 81 of the Polish Copyright Act. Faces and avatars in screenshots are covered. |
| Policy | The app never says or implies that redaction makes publication lawful. First-run text says "Hiding a name doesn't always make a chat OK to share. Ask first." |

## Third-party platform terms

| Label | Statement |
|---|---|
| Policy | No platform logos, trademarks, or UI assets ship in the app. There are no templates. |
| Risk (legal review) | Store listing text that names Instagram, TikTok, Discord, or Messenger may need to follow those companies' trademark guidelines. Use generic descriptions unless reviewed. |
| Fact | The app reads only content the user explicitly shares or picks through Android system APIs. It does not access other apps' data. |

## Open-source, model, and asset licenses

See [open-source.md](open-source.md) for the license choice. Every dependency, model, font, and image asset is recorded in `THIRD_PARTY_NOTICES.md` with its license and source. Model weights get the same review as code. A model with "research only" or non-commercial terms is not bundled.

## Google Play requirements

| Label | Statement |
|---|---|
| Obligation (verify) | The Data safety form must be filled in. With no network permission and no SDKs that collect data, the expected answer is "no data collected, no data shared". Each SDK's own disclosure must be checked before submission. ML Kit, if adopted, publishes a data disclosure listing performance metrics and device information. |
| Obligation (verify) | A privacy policy URL is required for apps on Play, including apps that collect nothing. The policy must match the app's behavior. |
| Fact | New apps and updates on Play must target API 36 from 31 August 2026 (checked 2026-11-21). The app targets 36 ([ADR-0001](adr/0001-technology-stack.md)). |

## Consumer-facing claims

Misleading privacy or AI claims can breach EU consumer protection law (Unfair Commercial Practices Directive 2005/29/EC and its Polish implementation). The project therefore restricts claims.

### Claims the product may make

The five claims in [privacy-security.md](privacy-security.md#security-claims), each tied to a test.

### Claims the product must not make

- "100% anonymous", "anonymous", or "untraceable".
- "Guaranteed private" or "completely private".
- "Impossible to recover" (the export is unrecoverable in the covered areas, but the original still exists in the user's gallery).
- "Detects every sensitive detail", "AI keeps you safe", or "safe to post".

## Datasets and test data

| Label | Statement |
|---|---|
| Policy | The public repo contains only synthetic fixtures. |
| Risk (legal review) | Any real-world dataset needs consent forms reviewed by a lawyer, a de-identification procedure, storage outside the public repo, and a deletion date. |

## Items for a lawyer before public release

These were the questions for SNIP-M6-005. Each one is now closed by a decision in [ADR-0013](adr/0013-release-without-legal-review.md#decision).

1. Controller and processor roles, if any, for local processing, the issue tracker, and datasets.
2. Polish age of digital consent and its effect on user research.
3. Wording of the privacy policy and Play Data safety answers.
4. Wording of the first-run text and store listing with respect to personal rights and consumer protection.
5. Trademark use in the store listing.
6. License compatibility of the final dependency and model set.

## The close person

| Label | Statement |
|---|---|
| Fact | The user types one name and number. They are encrypted on the device, excluded from backups, and never sent by the app. |
| Policy | The app does not call or send anything itself. It opens the dialer or the messaging app with the number filled in, and the user acts there. The text of the request is fixed and holds no data. |
