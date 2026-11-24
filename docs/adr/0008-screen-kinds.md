# ADR-0008: Recognize the kind of screen before rebuilding it

- Status: Superseded by [ADR-0011](0011-no-drawn-conversations.md)
- Date: 2026-11-22

## Context

Rebuild mode ([ADR-0007](0007-neutral-rebuild.md)) read every screenshot as a chat or a feed post. The owner tried a screenshot of the Android home screen and got a "conversation" made of app names. People share many other kinds of screens: home screens, settings, articles, notes, notifications, receipts.

## Problem

How should Rebuild choose what to draw for a screenshot it has never seen, without knowing the source app and without sending anything off the device?

## Considered alternatives

| Option | Fit |
|---|---|
| Ask the user to pick a type every time | Reliable, but an extra step on every use, against "two taps to the common result". |
| Classify the source app, then use a template per app | Breaks when apps change their design, and covers only apps someone wrote a template for. |
| A trained on-device image classifier | Needs a labeled dataset of real screenshots, which this project does not collect. |
| Score the layout from the readings already made (text lines, bubbles, media, round and square shapes) and pick the best kind, with a text reading as the fallback | Works on unseen apps, explainable, testable on synthetic screens, and the user can override it. |

## Decision

1. Rebuild scores a screenshot for each `ScreenKind`: `CHAT`, `POST`, `HOME`, and `TEXT`. Scores come from layout features: the share of text lines inside bubbles that differ from the page, the size of the largest media region, and the number of icons with a short label below them in a grid.
2. The highest score wins. `TEXT` always has a reading and wins when nothing else is clear, so every screenshot rebuilds into something sensible.
3. The review offers every kind that has a reading, so the user can correct the choice in one tap.
4. `TEXT` reads lines into blocks in reading order: headings by size, paragraphs by alignment and spacing. The status bar and the navigation bar are left out.
5. `HOME` reads the clock, the date, and the app labels. App icons are drawn as neutral tiles with an initial, never copied, because they are other companies' marks.
6. A screen whose sides do not show one color has a wallpaper, and the page color says nothing about it. There each line is measured on its own: it is on a bubble when one even color around it ends at straight edges on both sides, in the lane other bubbles stand in. Avatars are found as circles of edges where chats put them. Such a screen is a chat when its bubbles vary in width and stand on two sides, or on one side with an avatar or a name. The reader takes a line straight on the wallpaper for a name, a date, or a reply note, and leaves out the quote under a reply note.

## Rationale

Every kind rebuilds from what Snipmood already reads on the device, so no new model or network is needed, and a wrong guess is cheap because the review shows the result and the alternatives.

## Trade-offs

- Rules tuned on synthetic screens can misjudge unusual real ones. The override in the review and the text fallback limit the damage.
- Icons, images inside documents, and charts are not carried over in the first version.

## Consequences

- New `core` types `ScreenKind`, `TextBlock`, `HomeScreen`, a `ScreenClassifier`, a `DocumentReader`, and an `IconLocator`.
- New renderers for text cards and home screens.
- Synthetic generators for home screens and text screens, so the classifier is measured on every kind.

## Revisit when

- Real screenshots are misjudged often enough that users switch kinds in the review on a large share of uses.
- A new kind of screen is shared often enough to deserve its own reading, such as maps, receipts, or calendars.
