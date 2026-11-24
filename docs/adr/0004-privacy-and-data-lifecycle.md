# ADR-0004: Local data lifecycle and persistence

- Status: Accepted (open decisions listed below)
- Date: 2026-11-21

## Context

Snipmood holds the most sensitive data it will ever touch, the unredacted source, for as long as the user edits. Android can kill the app process at any time while it is in the background. A share grant from `ACTION_SEND` lasts only while the receiving activity is alive, so the app cannot rely on reopening the original URI later.

## Problem

Where does each piece of data live, for how long, and how does the app guarantee that it is removed?

## Considered alternatives

1. **Keep the source in memory only.** Smallest retention. Process death loses the edit, and on Android that happens often during a share or app switch.
2. **Copy the source to app-private, no-backup storage for the length of the session (chosen).**
3. **Persist a library of past projects.** A gallery of edits is a feature some users would like. It keeps unredacted sources indefinitely, which contradicts the product's purpose.

## Decision

| Data | Location | Created | Deleted |
|---|---|---|---|
| Source copy | `noBackupFilesDir/sessions/<sessionId>/source` | Import | Session close, or startup sweep if older than 24 hours or orphaned |
| Edit document | `noBackupFilesDir/sessions/<sessionId>/document.json` | First command | With the source |
| Export artifact | `cacheDir/exports/<sessionId>/<random>.png` | Export | Next background transition after session close, or startup sweep |
| Saved output | User's chosen location through `MediaStore` or the document picker | Save | Owned by the user |
| App settings (first-run flag, last preset) | `SharedPreferences` file `snipmood_settings`, read off the main thread | First run | App uninstall |
| My Identity rules (Post-MVP) | `noBackupFilesDir` | User adds a rule | User deletes it, or uninstall |

Rules that apply to all of them:

- `android:allowBackup="false"`. `android:dataExtractionRules` excludes all domains for both `cloud-backup` and `device-transfer`. On Android 12 and later, `allowBackup="false"` alone does not stop device-to-device transfer, so the explicit `device-transfer` exclusion is required (checked 2026-11-21). `android:fullBackupContent` excludes everything for Android 11 and earlier.
- No file name contains user content, source file names, or timestamps.
- No source data in `SharedPreferences`, `DataStore`, the clipboard, or notifications.
- Recent-apps thumbnails. The whole activity sets `FLAG_SECURE` while the "Hide in recent apps" setting is on, which is the default. It covers Home too, because Home shows the last edit, and setting it once before the first frame leaves no moment without it. `FLAG_SECURE` also blocks the user's own screenshots of the app and screen sharing, so it is a setting, not a fixed rule. Revisit after user testing.
- A session sweep runs at every app start before any UI is shown. It is idempotent. Running it twice, or after a crash in the middle of a previous sweep, ends in the same state.

## Rationale

Option 2 keeps the edit alive across process death, which users expect, while bounding retention to one session and at most 24 hours after a crash. `noBackupFilesDir` is app-private and excluded from Auto Backup by the platform, and the backup rules exclude everything else as a second layer.

## Trade-offs

- A crash leaves the source on disk until the next app start. If the user never opens the app again, the file stays until uninstall. The OS still protects it as app-private data.
- No project history. Users who want to re-edit must import again.

## Consequences

- The session store is the only module that creates or deletes session files. Other modules ask it.
- Tests run the sweep against fixtures of partial state (half-written source, missing document, stale export) and check the final directory listing (T-SEC-RETENTION).

## Open decisions

| Decision | Options | Default until decided | Decide by |
|---|---|---|---|
| Encrypt the source copy at rest | Plain file in app-private storage, or `EncryptedFile` style encryption with a Keystore key | Plain file. App-private storage already blocks other apps. Encryption protects against rooted devices and forensic extraction, at a cost in complexity and speed. | Before M6 public beta, after threat model review |
| Encrypt My Identity rules | Same options | Encrypt, because the rules are long-lived and name the user | Start of M5 |
| `FLAG_SECURE` default | On or off | On | After M6 usability test |

## Revisit when

- Users ask for project history. That needs a new ADR, explicit opt-in, and encryption.
- Android changes the backup or transfer model.
