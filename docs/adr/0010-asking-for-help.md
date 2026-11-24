# ADR-0010: Help people pause and ask about a suspicious message

- Status: Accepted
- Date: 2026-11-24

## Context

The owner wants Snipmood to help people, older people above all, who are pushed into scams. The first idea was a Senior mode: when the app detects a threat, it opens the messaging app with the screenshot addressed to a trusted person. Two independent analyses (Claude and GPT-6.2-sol) rated that idea 5 and 3 out of 10, and the direction below 7.5 and 7. The owner accepted the direction on 2026-11-24. The ratings are opinions, not user research.

## Problem

How can an offline screenshot app help someone under pressure without watching the phone, claiming to know what is safe, or sending private content?

## Considered alternatives

| Option | Fit |
|---|---|
| Watch the screen, messages, or notifications | Rejected. It needs broad access to other apps' data, which [product.md](../product.md#non-goals) excludes. |
| Open a message with the screenshot as soon as a threat is detected | Rejected. It can expose private content by accident, depends on uncertain detection, and takes the person out of what they were doing. |
| An on-device language model | Rejected for now. It adds size and invented explanations and sees the same partial screenshot. [ADR-0005](0005-local-ai-strategy.md) excludes it. |
| Covering first, then asking a close person, then explained warning signs | Chosen. The first two are useful even when detection finds nothing. |

## Decision

1. Covering stays the core. Checking a message is optional and starts only from a screenshot the person picks or shares.
2. Help never depends on detection. Calling a saved close person (`ACTION_DIAL`) and asking them to call back (`ACTION_SENDTO` with `smsto:` and fixed text) work without a screenshot. Neither needs a permission, and neither sends by itself.
3. The close person's name and number are typed by the user, encrypted on the device like My Identity rules ([ADR-0006](0006-my-identity-storage.md)), and shown before each handoff. They can be changed or removed at any time. They cannot be added from the result of a check, when the person may be under pressure.
4. The check uses deterministic rules in Polish and English on the OCR text. The first signs are a request for a code, moving money to a "safe account", remote access, and a surcharge through a link.
5. A check ends in one of three results: warning signs found, with the reasons; no listed signs found, with a note that the check can miss scams; or could not assess. There is no score, no percentage, and no sign of approval. Help is offered after each.
6. A screenshot leaves the app only as an `ExportArtifact` that the user reviewed and sends from another app. Sending it to the close person comes after the user test, with the ordinary Sharesheet as the fallback.
7. There is no Senior mode at first. One simple flow serves everyone. A simple home screen is considered after the user test.

## Rationale

The person has to interrupt the scam themselves, so the shortest useful action is a call to someone they trust. Screenshots cannot show a phone call or who really sent a message, so an all-clear would be false comfort. Plain SMS needs no image, operator image support, or cover review.

## Trade-offs

- The app cannot help someone who never opens it, and phone scams leave nothing to check.
- Rules miss new wording, and legitimate messages can match them.
- The close person may be the abuser, or a scammer may coach the user into adding a number. Visible handoffs and no silent sending limit this. They do not remove it.

## Consequences

- Non-negotiable 2 in [plan.md](../../plan.md#global-non-negotiable-requirements) now names the one exception it always relied on: a flattened export the user shares or saves themselves.
- Fraud detection accuracy is unknown until it is measured, and synthetic data cannot measure it in real life.
- The work stops before screenshot sending if most test participants bypass the app, or if an empty result makes them more willing to pay.

## Revisit when

- The user test of SNIP-M11-006 is done.
- Android offers offline message checks in Polish to apps without access to messages.
