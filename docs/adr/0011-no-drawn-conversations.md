# ADR-0011: Snipmood does not draw conversations

- Status: Accepted
- Date: 2026-11-24
- Supersedes: [ADR-0007](0007-neutral-rebuild.md) and [ADR-0008](0008-screen-kinds.md)

## Context

Rebuild let the user rewrite messages and dates, add and remove messages, and change who said them. The drawn image carried no mark. The owner asked for an app that helps at the level of a public service and is not used for wrong purposes. Two independent analyses (Claude and GPT-6.2-sol) both put the need for the app at 3 of 10 and the risk of misuse at 8 of 10, and named Rebuild as the largest risk. These are opinions, not measurements. The owner accepted the changes below on 2026-11-24.

## Problem

How can Snipmood help people ask for advice without making it easy to fabricate conversations?

## Considered alternatives

| Option | Fit |
|---|---|
| Keep Rebuild and add a visible mark | The mark can be cropped away outside the app, and the image can still be invented. |
| Keep Rebuild without editing or adding messages | Removing messages and reading errors still change what was said, and errors could no longer be fixed. |
| Remove Rebuild | Chosen. The app covers parts of a real screenshot and draws nothing that was not in it. |

## Decision

1. Rebuild is removed from the code, not hidden behind a setting: the readers, the renderers, the screens, and their generators.
2. Snipmood never draws a conversation. Test code may draw made-up chats for goldens.
3. Avatars over a wallpaper are still found (`RimLocator`), because Smart Hide needs them.
4. Covers stay. Captions, Story frames, and decorative backgrounds go in SNIP-M12-003, and the exported copy gets a label.
5. No new consumer features are built until the test of SNIP-M12-002 has a result. A close person and message checks (SNIP-M11-004 to SNIP-M11-006, [ADR-0010](0010-asking-for-help.md)) wait for it.

## Rationale

The easiest misuse disappears together with its feature. The value of the app is in the person someone asks, and that person needs the real message, with the private parts covered.

## Trade-offs

- People lose a way to show a chat without names and avatars. They can cover them.
- Any image editor can still fabricate a chat, and a cover can still hide context or a culprit. This removes an easy tool, not the possibility.
- Work on M7 to M9 is dropped. It stays in the git history.

## Consequences

- SNIP-M8-002 and SNIP-M9-002 will not be done.
- Text in the app and in public never claims that an image is evidence, complete, or true to the original.

## Revisit when

- Never for drawing or editing messages.
- The test of SNIP-M12-002 has a result, for the paused tasks.
