# UX flows

This document describes the screens, flows, and states of the MVP. Visual design (colors, type, motion) is decided during M3 and is not specified here. A sketch in this file is not a validated requirement. [requirements.md](requirements.md) is.

## Screens

| Screen | Purpose |
|---|---|
| Home | Shows "Pick a screenshot" and, if one exists, "Continue editing". Settings icon. |
| First run | One screen, four statements, one button. |
| Editor | Image canvas with redaction tool, template bar, style panel, export button. |
| Export preview | Full-size render of the output, with Save and Share. |
| Failure | Message, diagnostic code, one recovery action. |
| Settings | Language (the phone's language, English, or Polski), "Hide in recent apps", licenses, version. Opened from "Settings" at the bottom of Home. |

## Primary flow

```text
Other app ─Share─▶ Snipmood Editor (template preselected: last used, default Story)
   1. Drag over a name         ─▶ black block appears
   2. Tap "Square"             ─▶ canvas re-lays out, block stays on the name
   3. Tap "Export"             ─▶ Export preview
   4. Tap "Share"              ─▶ Android Sharesheet with the exported PNG
```

Steps 1 and 2 are optional. A user who only wants a styled post does 3 and 4.

## What sits where

| One or two taps | Advanced (style panel or long press) |
|---|---|
| Draw a redaction | Redaction color |
| Undo, redo | Move or resize a redaction precisely with handles |
| Pick a template | Padding, corner radius, shadow |
| Pick a background | Caption |
| Export, then share or save | Crop, rotate |

## First run

Shown once, before the first editor. If the app opened from a share, the shared image opens right after.

Text (draft, under 60 words, to be reviewed for tone with target users):

1. Your screenshots stay on your phone. Snipmood has no internet access.
2. Cover anything you don't want to share. Covered areas become solid color in the saved image.
3. Check before you post. Snipmood can miss things.
4. Hiding a name doesn't always make a chat OK to share. Ask first.

One button, "Got it".

## Editor interactions

- **Draw.** With the redaction tool active (default), a one-finger drag on empty space draws a rect. Lifting the finger commits it as one `AddRegion` command and selects the new cover.
- **Pan and zoom.** Two fingers pan and pinch, up to 8 times. A double tap zooms to 2.5 times on the tapped point, and a double tap while zoomed in fits the whole image again, both animated. While zoomed in, a "Fit to screen" button in the top corner of the canvas does the same. One-finger drag never pans while the redaction tool is active, so drawing is predictable.
- **Move.** Drag any cover to move it. It follows the finger and becomes selected. No tap is needed first.
- **Select and resize.** Tap a cover to select it. Eight handles appear: four corners and four edge midpoints. A handle can be grabbed up to 24 dp outside the cover. Inside the cover a handle only reaches a quarter of the shorter side, so the middle of a small cover always moves it. A resize stops at 16 dp on screen. The Delete button appears on the selection.
- **Two fingers on a cover** scale and move it. The point between the fingers stays between them. Both fingers must land on the cover or within 24 dp of it. Anywhere else, two fingers zoom the image.
- **Color.** Picking a color recolors the selected cover and sets the color of the next one. The ring shows the color of the selected cover.
- **Edge scrolling.** While zoomed in, a cover or handle held within 40 dp of an edge scrolls the view toward it.
- **Delete by dragging.** While a cover is dragged, a round trash appears at the bottom middle of the canvas. With the finger over it, the trash grows and turns light, the cover disappears, and the phone gives a tick. Letting go deletes the cover. Undo brings it back. A cover picked up inside the trash area only moves. The Delete button deletes the selected cover.
- **Undo and redo.** Always visible in the top bar.
- **Minimum size.** A drag shorter than 8 dp in both directions is treated as a tap, not a redaction.

## Export preview

Opens automatically when an export finishes. It shows the exported PNG itself, decoded back at screen size, so it is the artifact and not a separate render. Back returns to the editor, where "View export" reopens it while the export is current. During export, the editor shows progress and a Cancel button. If the user goes back and edits, Save and Share stay disabled until a new export finishes (FR-EXP-5). A small note under the image says "Covered areas are solid color in this image."

## Loading states

| Operation | Expected time ([performance.md](performance.md)) | UI |
|---|---|---|
| Import and decode | Under 800 ms | Editor opens with the preview fading in. No spinner unless over 300 ms. |
| Preview re-render after a style change | Under 100 ms | No indicator. |
| Export | Under 1.5 s | Export button shows progress. Cancel available. |

## Empty states

- Home with no session shows one large "Pick a screenshot" button and a line: "Or share a screenshot to Snipmood from any app."
- Editor with no redactions shows a short hint on first use only: "Drag to cover something."

## Failure states

Each `FailureReason` from [domain.md](../domain.md#session-lifecycle) has one message and one action.

| Reason | Message | Action | Code |
|---|---|---|---|
| `UnsupportedFormat` | "Snipmood can open PNG, JPG, WebP, and HEIF images." | Pick another | `E-IMP-FORMAT` |
| `TooLarge` | "This image is too big to edit on this phone." | Pick another | `E-IMP-TOO-LARGE` |
| `CorruptImage` | "This image couldn't be opened. It may be damaged." | Pick another | `E-IMP-CORRUPT` |
| `ReadDenied` | "The app that shared this image didn't allow Snipmood to read it." | Pick another | `E-IMP-DENIED` |
| `OutOfMemory` | "Your phone ran low on memory. Close other apps and try again." | Retry | `E-MEM` |
| `StorageFull` | "Your phone is out of storage." | Retry | `E-STORAGE` |
| `SourceLost` | "The image for this edit is no longer available." | Start over | `E-SRC-LOST` |
| `DocumentUnreadable` | "This edit couldn't be restored." | Start over | `E-DOC` |
| `RenderFailed` | "The image couldn't be created." | Retry | `E-RENDER` |

## Recovery from interruption

- If the process dies during editing, Home shows "Continue editing" with a thumbnail rendered from the document (redactions applied) for up to 24 hours.
- If it dies during export, the session restores into the editor and the user exports again.
- If the user leaves during export, export continues while the app is visible and is cancelled when it goes to the background. No background work is scheduled.

## Smart Hide review (Post-MVP)

Choose **Smart Hide** in the editor to check the screenshot on the device. The review shows outlined findings on the current crop and identifies the focused one by category. Use **Previous** and **Next** to move between findings. Accept a finding to add a solid cover in the selected cover color. Reject it to remove the suggestion. **Accept all high-confidence** adds the remaining high-confidence covers in one undo step.

The review shows the counts of checked, failed, and unchecked categories. The panel also lists the categories in each group. If the whole check fails or times out, it reports the failure and offers a retry. **Finish review** returns to editing and discards unresolved suggestions. Only accepted covers can affect the export. The UI never describes the screenshot as safe or clean.

## Rebuild

The editor's tools row offers Rebuild next to Smart Hide ([ADR-0007](adr/0007-neutral-rebuild.md)).

1. Snipmood reads the chat on the device and shows "Reading the chat…".
2. The review screen shows a live preview of the rebuilt image and the transcript: each message with a Them or Me button to swap its side, its text to correct, and Remove. Dates are listed but hidden in the image unless "Show dates and times" is on. The other person is "Person A" unless the user types another name. Names from the screenshot are never filled in.
3. Use this image draws the transcript and opens it as a new screenshot in the editor. The original screenshot's session is deleted, as when another screenshot is imported. Cancel or Back returns to the original unchanged.
4. If no chat can be read, the screen says so and offers Retry.
5. Rebuild picks the kind of screen on its own ([ADR-0008](adr/0008-screen-kinds.md)) and offers Chat, Post (when there is media), and Text as buttons, so a wrong guess is one tap to fix. Text shows each block with a Heading or Paragraph button, its text, and Remove, for home screens, settings, articles, notifications, and anything else.
6. A screenshot with a large media region opens as a Post: a preview of the neutral card, the caption to edit, an optional name with its switch, and a dark option. Chat and Post buttons switch between the two readings, because a chat with a large shared photo can look like a post.

## My Identity

Open **My Identity** from Home or from Smart Hide review. Add an exact phrase or handle, then edit or delete it from the list. Rules stay encrypted on the device. After changing a rule, start Smart Hide again to see suggestions from the new list. The review labels these suggestions **My Identity match**.

## Visual hierarchy

The appearance button switches directly between **Light** and **Dark** from Home, the editor, Smart Hide, and the export preview. Snipmood remembers the choice on the device. Both themes use grayscale for the interface. Color swatches retain the colors they apply to the image.

Home gives import or resume the strongest contrast. In the editor, the image stays separate from the tools, and **Cover** and **Style** remain visible while their options scroll. When Style has options below the visible area, **More style options** scrolls to them. Smart Hide and Export stay in the header.

## Accessibility

- Touch targets at least 48 by 48 dp. Redaction handles have a 48 dp hit area even when drawn smaller.
- Every icon button has a content description.
- Text contrast meets WCAG 2.2 AA. Redaction outlines in the editor meet 3:1 against both light and dark images (use a two-tone outline).
- TalkBack. A redaction can be added without a drag gesture. The editor canvas has custom accessibility actions: "Add cover" places a centered cover (a third of the visible width, a twelfth of its height) and selects it. With a cover selected, "Move cover up", "Move cover down", "Move cover left", "Move cover right", "Make cover bigger", and "Make cover smaller" adjust it by 1/40 of the shorter visible side. Directions follow the screen at any rotation. The canvas announces the zoom level and the number of covers.
- Font scaling up to 200% does not clip controls. Tool rows wrap, and the tool and export panels scroll when their contents exceed the available height.
- Content stays inside the safe area for display cutouts, system bars, and the keyboard. The editor and export preview place controls beside the image at 720 dp of available width, or from 560 dp in a short window. In narrower windows, controls sit below the image.
- Motion respects the system "Remove animations" setting.
- The interface is in English and Polish. It follows the phone's language unless the user picks one in Settings. Each language is named in itself in the list, so people can find their own in any current language. On Android 13 and later the choice is the system per-app language, so it also shows in the phone's settings.

## Permissions

The MVP asks for no runtime permission. Saving to the gallery on API 29 and later uses `MediaStore` without permission. On API 28, saving uses `ACTION_CREATE_DOCUMENT`, so no storage permission is needed there either.
