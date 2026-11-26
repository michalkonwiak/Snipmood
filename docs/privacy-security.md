# Privacy and security

This document explains what Snipmood protects, from whom, and how each protection is checked. It uses [OWASP MASVS v2.1](https://github.com/OWASP/owasp-masvs) categories as a reference. MASVS-PRIVACY is still being revised by OWASP, so control wording may change.

## What Snipmood protects

1. The unredacted source image.
2. The content of redacted regions in any exported file.
3. The edit document and (Post-MVP) My Identity rules and recognized text.
4. The name and number of the close person.

Snipmood does not protect against everything. It cannot make a screenshot anonymous. Writing style, conversation content, and context can identify people after every name is hidden. The app says so in the first-run screen and in the review UI.

## Trust boundaries

```text
 ┌─────────── untrusted ───────────┐   ┌──────────── app process ─────────────┐   ┌──── leaves the app ────┐
 │ Sending app, picked file,       │──▶│ import copy ─▶ decode ─▶ edit ─▶     │──▶│ export artifact only   │
 │ file bytes, claimed MIME type   │   │ render ─▶ encode                     │   │ (share, save)          │
 └─────────────────────────────────┘   │ app-private, no-backup storage       │   └────────────────────────┘
                                       └──────────────────────────────────────┘
```

- Everything arriving through an intent or picker is untrusted: the URI, the claimed type, the file name, the bytes.
- Inside the process, `core` types are trusted after the boundary checks.
- Only an `ExportArtifact` crosses the outgoing boundary.

## Threat model

Each row names a realistic failure or attack, the mitigation, how it is tested, and what risk remains. Test ids are defined in [testing-strategy.md](testing-strategy.md).

| # | Threat | Mitigation | Test | Residual risk |
|---|---|---|---|---|
| 1 | User shares the original instead of the edit | Share and save accept only `ExportArtifact`. No source URI is kept after import. | T-SEC-SHARE | User shares the original from their gallery outside Snipmood. |
| 2 | Mask coordinates are wrong after zoom, rotation, or crop | All regions stored in source space. Outward rounding. Property tests on every conversion. | T-GEO-*, T-SEC-LEAK | Bugs in EXIF orientation handling on unusual files. Fixtures cover all 8 orientations. |
| 3 | Mask is removed or bypassed in the output | Export is a flattened raster. Masks are pixels, not layers. | T-SEC-LEAK | None known in the file. A stale artifact is blocked by FR-EXP-5. |
| 4 | Blurred or pixelated content is recovered | No blur or pixelation as a redaction method. Solid opaque fill only. | T-SEC-LEAK checks exact color | None for MVP. |
| 5 | Metadata leaks (location, device, original file name) | Re-encode from pixels. Encoder writes no EXIF or text chunks. Random file names. | T-SEC-METADATA | Share targets may add their own metadata. |
| 6 | Temporary files leak or are retained | Fixed directories, lifecycle in [ADR-0004](adr/0004-privacy-and-data-lifecycle.md), startup sweep. | T-SEC-RETENTION | Crash before sweep leaves files until next start. |
| 7 | Backup or device transfer copies sources | `allowBackup="false"`, `dataExtractionRules` exclude all for `cloud-backup` and `device-transfer`, `noBackupFilesDir`. | T-SEC-BACKUP (manifest and rules file check, plus `adb shell bmgr` manual check) | OEM backup tools that ignore the rules. Not verified. |
| 8 | Sensitive data in logs | `SafeLog` accepts only enum codes and numbers. Lint bans `android.util.Log`. | T-SEC-LOGS | Platform or library logs. Reviewed per dependency. |
| 9 | Sensitive data in crash reports | No crash reporting SDK. No network. | T-SEC-MANIFEST | Android's own crash dialog and `logcat` stack traces. Stack traces contain no user content when `SafeLog` is respected. |
| 10 | Clipboard or preview exposure | App never writes the clipboard. "Hide in recent apps" uses `FLAG_SECURE`, default on, on every screen. No notifications. | `HideInRecentsTest`, manual check in SNIP-M6-001 | User turns the setting off. |
| 11 | Another app reads cached images | App-private storage. `FileProvider` with `exported="false"`, `grantUriPermissions="true"`, paths limited to `cache/exports/`. Read-only per-URI grants. | T-SEC-PROVIDER | A share target keeps the exported file. That file is the intended output. |
| 12 | Malicious image file (decoder exploit) | Platform `ImageDecoder` only, which Google patches through system updates. No custom native decoders in MVP. Header check before decode. | T-SEC-MALFORMED fuzz corpus | Unpatched devices. Platform decoder vulnerabilities are outside the app's control. |
| 13 | Resource exhaustion (huge or decompression-bomb images) | `MAX_SOURCE_BYTES` during copy. `MAX_SOURCE_PIXELS` checked from the header before allocation. `OutOfMemoryError` mapped to a failure. | T-SEC-LIMITS | Images just under the limits on low-memory devices. Covered by device matrix. |
| 14 | Third-party SDK telemetry | No `INTERNET` permission. Dependency review before adding any library. | T-SEC-MANIFEST, dependency review in PR template | A library that writes data to shared storage. Reviewed per dependency. |
| 15 | Network communication | No `INTERNET` permission, checked on the merged release manifest. | T-SEC-MANIFEST | None while the permission is absent. |
| 16 | Screenshot contents exposed through debugging | Release builds are not debuggable. `SafeLog.debug` stripped. Debug builds never ship. | T-SEC-MANIFEST checks `debuggable` | A user with root access can read app-private data. |
| 17 | Source retained after cancel | Cancel and close schedule deletion. Startup sweep. | T-SEC-RETENTION | Same as 6. |
| 18 | Disclosure during user support | Bug report template asks for device, Android version, steps, and the app's diagnostic code. It tells users never to attach unredacted screenshots. The app has no "send logs" feature. | Review of issue templates in SNIP-M0-007 | Users attach screenshots anyway. Maintainers delete such attachments. |
| 19 | Intent spoofing into the share entry point | `MainActivity` acts on `ACTION_SEND` only with an `image/*` type, reads only `EXTRA_STREAM`, and accepts only `content://` URIs. A `file://` URI could point at the app's own private files, so it is refused. Any runtime exception from the provider maps to `ReadDenied`. | T-INT-IMPORT | None known. |
| 20 | Supply-chain compromise of a dependency | Gradle dependency verification metadata (`verification-metadata.xml`), pinned versions, Dependabot or Renovate updates reviewed by a human, small dependency list. | CI verifies checksums | A compromised release that is pinned before discovery. |
| 21 | The user believes the screenshot is now anonymous | First-run text, review copy, and store listing avoid absolute claims. See [legal-compliance.md](legal-compliance.md#claims-the-product-may-make). | Copy review in M6 | Users may still over-trust the tool. |

## Platform controls

| Control | Setting |
|---|---|
| Storage access | Photo Picker and `ACTION_SEND` only. No `READ_MEDIA_IMAGES`, no `READ_EXTERNAL_STORAGE`, no `MANAGE_EXTERNAL_STORAGE`. |
| Content URI permissions | The app reads the URI once, during import, and copies it. It does not call `takePersistableUriPermission`. |
| App-private storage | Sessions under `noBackupFilesDir`. Exports under `cacheDir/exports`. |
| Backups | See threat 7 and [ADR-0004](adr/0004-privacy-and-data-lifecycle.md). |
| Sharing | `FileProvider`, single-file URI, `FLAG_GRANT_READ_URI_PERMISSION`, `ClipData` set on the share intent so the grant reaches the chosen target. |
| Bitmaps | One source bitmap and one preview bitmap per session. Recycled references dropped on close. Large bitmaps never passed through `Bundle` or `Intent`. |
| Decoding | `ImageDecoder`, software allocator, header check first. |
| Export | PNG through `Bitmap.compress`. No EXIF writer. |
| Exported components | `MainActivity`, which handles both the launcher and `ACTION_SEND`, and `androidx.profileinstaller.ProfileInstallReceiver`, which requires `android.permission.DUMP` (shell and system only). `tools/manifest_exported_components.txt` is the list the build checks. |

## Controls that tests check automatically

T-SEC-SHARE, T-SEC-LEAK, T-SEC-METADATA, T-SEC-RETENTION, T-SEC-BACKUP (static part), T-SEC-LOGS, T-SEC-MANIFEST, T-SEC-PROVIDER, T-SEC-MALFORMED, and T-SEC-LIMITS run in CI. Threats 10, 12 (device patch level), 18, and 21 need the manual review in SNIP-M6-001 in [plan.md](../plan.md).

## Support and bug reports

The app shows a diagnostic code on failure screens (for example, `E-IMP-TOO-LARGE`). Users can copy the code by hand into a GitHub issue. The app has no feature that sends or bundles logs. `SECURITY.md` describes private vulnerability reporting (created in SNIP-M0-007).

## Security claims

These are the claims Snipmood can make and test. Marketing and UI copy must not go further.

1. The app has no permission to access the internet. (T-SEC-MANIFEST)
2. Images are processed on your device. (follows from 1)
3. Areas you cover are replaced with solid color in the exported image. The original pixels in those areas are not in the exported file. (T-SEC-LEAK)
4. Exported images contain no location or camera metadata from the original. (T-SEC-METADATA)
5. Imported images are deleted when you discard the edit. An edit you leave or keep for later is deleted the first time you open the app more than 24 hours after the import. (T-SEC-RETENTION)
