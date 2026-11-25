# Product

Snipmood helps people hide what they did not mean to share in a screenshot, and share the rest in a clean form. This document explains who it is for, what it must achieve, and what it will not do. Requirements with ids are in [requirements.md](requirements.md).

## Positioning

Working line: "Cover it before you send it."

Snipmood leads with protection. It is for people who may not notice what a screenshot gives away: older people, children and their parents, and anyone in a hurry. There are no templates or captions: a copy made to ask for advice should look like one ([ADR-0011](adr/0011-no-drawn-conversations.md)). Every export passes through a screen where hiding things is one tap away. Examples in the app, tests, and public material show these people. They never show someone asking for photos or secrets.

## Personas

These personas are assumptions from the owner, not research results. They need validation with real users before M6 (see [assumptions-and-risks.md](assumptions-and-risks.md)).

| Persona | Age | Typical screenshot | What they want | What worries them |
|---|---|---|---|---|
| Helena, grandmother | 71 | A message from her bank or a clinic | Ask family what it means | Codes, account numbers, and her address reach the wrong person |
| Marta, parent in a class chat | 38 | The class chat, a school app | Pass on plans to another parent | Her child's name, face, and whereabouts |
| Kuba, pupil | 13 | A chat or a game screen | Show something to friends | Strangers learning his handle, school, or face |
| Tomek, in a hurry | 29 | A delivery, a booking, a work chat | Share it in seconds | Something private he did not notice |

Use by minors is covered in [legal-compliance.md](legal-compliance.md#use-by-minors).

## Jobs to be done

1. When I ask someone for help with a message, I want to cover codes and personal details, so that asking does not expose me.
2. When I share something about a child, I want to hide names, faces, and places, so that strangers cannot find them.
3. When I share in a hurry, I want the app to point out what is private, so that I do not miss it.
4. When I show a conversation to someone I trust, I want to cover the people who have nothing to do with it.

## Differentiation

| Alternative | Gap Snipmood fills |
|---|---|
| Built-in screenshot markup | Drawing tools are not opaque by default, no privacy prompt. |
| General photo editors | Heavy, need accounts or upload, not built around screenshots. |
| Screenshot beautifier apps | Many process images online or carry ad SDKs. Few treat redaction as a security property. |

The comparison is based on general knowledge of the category and has not been checked app by app. Validate before using it in public material.

## MVP success criteria

The MVP is done when all of these are true on the reference device:

1. A new user goes from sharing a screenshot into Snipmood to sharing a styled, redacted image in under 30 seconds, without help (measured in a moderated test with at least 5 people, of them at least 2 over 60, with consent handled as described in [legal-compliance.md](legal-compliance.md#use-by-minors)).
2. Every security claim in [privacy-security.md](privacy-security.md#security-claims) has a passing automated test.
3. The performance targets in [performance.md](performance.md) marked MVP are met.
4. No crash in the end-to-end suite across the device matrix.

Post-release signals (not measurable in-app, because the app has no analytics): store rating, issue reports, and voluntary feedback.

## Non-goals

The first release will not include cloud processing, accounts, social features, feeds, profiles, ads, tracking, analytics, push notifications, automatic posting, chatbots, drawn or edited conversations ([ADR-0011](adr/0011-no-drawn-conversations.md)), video redaction, or access to other apps' data beyond Android's user-mediated APIs.

## UX principles

1. **Two taps to the common result.** Share in, cover, share out. Everything else is optional.
2. **Opaque means opaque.** A redaction looks like what it is, a solid block. No visual effect pretends to hide content.
3. **The preview is the export.** What the user sees before sharing is the output.
4. **Honest uncertainty.** Smart Hide says what it checked and what it did not.
5. **No dark patterns.** No streaks, no nags, no fake urgency, no forced ratings.
6. **Ask only for what the task needs.** The MVP needs no runtime permissions at all.
