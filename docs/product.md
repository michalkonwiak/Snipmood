# Product

Snipmood turns screenshots into posts worth sharing and helps people hide what they did not mean to share. This document explains who it is for, what it must achieve, and what it will not do. Requirements with ids are in [requirements.md](requirements.md).

## Positioning

Working line: "Screenshots, but better. Your content, your privacy."

People open a creative tool because the result looks good. Privacy alone rarely makes someone install an app. Snipmood therefore leads with the creative result and makes privacy the default step on the way there. Every export passes through a screen where hiding things is one tap away.

## Personas

These personas are assumptions from the brief, not research results. They need validation with real users before M6 (see [assumptions-and-risks.md](assumptions-and-risks.md)).

| Persona | Age | Typical screenshot | What they want | What worries them |
|---|---|---|---|---|
| Ola, group-chat storyteller | 16 | A funny Messenger or Instagram DM thread | Post it to a Story so it looks good | Friends' names and faces visible, getting someone in trouble |
| Kuba, Discord regular | 19 | Server chat, game lobby, a win screen | Share a moment to another server or TikTok | Server invite links, his handle, private channel names |
| Maja, student and creator | 22 | Notes, tweets, comments to react to | Clean square posts in a consistent style | Notifications and personal details in the status bar |

## Jobs to be done

1. When I see something funny in a chat, I want to post it quickly in a way that looks good, so that my followers enjoy it.
2. When I share a chat, I want to hide names, faces, and numbers, so that I don't expose my friends or myself.
3. When I share a gaming moment, I want to remove links and handles, so that strangers can't find me or join private spaces.

## Differentiation

| Alternative | Gap Snipmood fills |
|---|---|
| Built-in screenshot markup | Drawing tools are not opaque by default, no templates for Story or square, no privacy prompt. |
| General photo editors | Heavy, need accounts or upload, not built around screenshots. |
| Screenshot beautifier apps | Many process images online or carry ad SDKs. Few treat redaction as a security property. |

The comparison is based on general knowledge of the category and has not been checked app by app. Validate before using it in public material.

## MVP success criteria

The MVP is done when all of these are true on the reference device:

1. A new user goes from sharing a screenshot into Snipmood to sharing a styled, redacted image in under 30 seconds, without help (measured in a moderated test with at least 5 people in the target age range, with consent handled as described in [legal-compliance.md](legal-compliance.md#use-by-minors)).
2. Every security claim in [privacy-security.md](privacy-security.md#security-claims) has a passing automated test.
3. The performance targets in [performance.md](performance.md) marked MVP are met.
4. No crash in the end-to-end suite across the device matrix.

Post-release signals (not measurable in-app, because the app has no analytics): store rating, issue reports, and voluntary feedback.

## Non-goals

The first release will not include cloud processing, accounts, social features, feeds, profiles, ads, tracking, analytics, push notifications, automatic posting, chatbots, video redaction, or access to other apps' data beyond Android's user-mediated APIs.

## UX principles

1. **Two taps to the common result.** Share in, pick a template, share out. Everything else is optional.
2. **Opaque means opaque.** A redaction looks like what it is, a solid block. No visual effect pretends to hide content.
3. **The preview is the export.** What the user sees before sharing is the output.
4. **Honest uncertainty.** Smart Hide says what it checked and what it did not.
5. **No dark patterns.** No streaks, no nags, no fake urgency, no forced ratings.
6. **Ask only for what the task needs.** The MVP needs no runtime permissions at all.
