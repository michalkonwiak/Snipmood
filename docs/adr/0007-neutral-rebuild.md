# ADR-0007: Rebuild screenshots as neutral layouts

- Status: Superseded by [ADR-0011](0011-no-drawn-conversations.md)
- Date: 2026-11-22

## Context

Redaction hides details, but a screenshot still shows where it came from. Each chat app and social feed has its own fonts, colors, bubble shapes, and icons, so a viewer can tell the source at a glance, and the source often narrows down who took part. The owner asked for a mode that keeps only the content and presents it in a layout that does not reveal the platform.

## Problem

How should Snipmood turn a chat or feed screenshot into a neutral image, on the device, without implying content that was not there?

## Considered alternatives

| Option | Fit |
|---|---|
| Classify the platform, then repaint its known elements | Needs a model or rules per app version. Breaks when an app changes its design. Anything not recognized leaks through. |
| Blur or recolor the platform chrome in place | The layout, bubble shapes, and spacing still identify the app. Conflicts with "opaque means opaque". |
| Read the content into a structured transcript and draw it again from scratch | Nothing from the original pixels reaches the output except what the user approves. Works for apps Snipmood has never seen. |
| Generate the image with a remote model | Uploads the screenshot. Rejected by [ADR-0002](0002-offline-first-architecture.md). |

## Decision

1. Rebuild, not repaint. Snipmood reads a chat screenshot into a `Transcript`: ordered messages, each with a side (`ME` or `THEM`) and its text, plus separators such as dates. It then draws the transcript in a Snipmood template. No pixel of the original reaches the rebuilt image.
2. The reader works on OCR lines from [ADR-0005](0005-local-ai-strategy.md), with each line's position and the color behind it. It needs no knowledge of the source app, so the platform is never classified.
3. The user reviews the transcript before the image is drawn: fix recognition errors, swap sides, or remove items. The reviewed transcript is the only input to the renderer.
4. People are anonymized by default. Speakers become "Person A" and "Me", avatars become plain initials, and times are off unless the user turns them on.
5. The rebuilt image becomes the session's new source, so styling, Smart Hide, redaction, and export work on it unchanged.
6. Feed posts follow the same pattern later: the media region and caption are cut out and placed in a neutral card.

7. (Added with SNIP-M10-006.) The reader sees the screenshot as edited. Covers and crop are applied before anything is read, because reading the untouched source brought covered text back.

## Rationale

A rebuild removes everything the reader does not understand, which is the safe failure: a missed element is absent from the output, not leaked. It also avoids maintaining look-alikes of other apps, which would be fragile and could look like impersonation.

## Trade-offs

- OCR errors become content errors. The review step exists for this, and the reader keeps OCR text unchanged so the user sees exactly what was read.
- Images inside chats (photos, stickers) are not carried over in the first version. A rebuilt chat shows text only.
- Group chats with several speakers are reduced to two sides in the first version.

## Consequences

- New `core` types `Transcript`, `TranscriptItem`, and `Side`, and a pure `ChatReader` that turns lines into a transcript. See domain.md at the time.
- `render` gains a transcript renderer. `detect` gains a scanner that returns lines with their background colors.
- `snipmood-synth` records the true messages of each synthetic chat, so the reader is measured against ground truth.

## Revisit when

- Users need group chats with named speakers or images inside messages.
- The reader's accuracy on real screenshots falls well below its accuracy on synthetic ones.
