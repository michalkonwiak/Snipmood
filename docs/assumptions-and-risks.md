# Assumptions and risks

This is the risk register for Snipmood. [plan.md](../plan.md#risks-and-blockers) links here. Update a row when evidence changes it, and record the date.

## Assumptions

| Id | Assumption | How to check | Status |
|---|---|---|---|
| A-1 | Target users share screenshots often enough to install a dedicated app. | Interviews and a moderated test with 5 or more people aged 15 to 24 (M6). | Unverified |
| A-2 | The creative templates are the main reason users would install the app, and privacy is the reason they keep using it. | Same study. Ask which feature they would miss. | Unverified |
| A-3 | Mid-range phones can hold a 25 MP source plus copies in memory during export. | SNIP-M4-004 memory measurement. | Unverified |
| A-4 | Robolectric native graphics can run `ImageDecoder` and `Bitmap.compress` for JVM render tests. | SNIP-M0-006 spike. | Verified 2026-11-21 on Linux with Robolectric 4.18.1, SDK 36 |
| A-5 | An open-source OCR model reaches the recall targets on screenshot text. | SNIP-M5-002 evaluation. | Holds on synthetic screenshots: the Latin PP-OCRv5 pair scores recall 1.000 on emails, URLs, invite links, and handles ([report](evaluations/ocr-2026-11-21.md)). Unverified on real screenshots. |
| A-6 | Users understand that solid blocks hide content, and do not ask for blur. | M6 usability test. | Unverified |
| A-7 | The Photo Picker backport is present on most API 28 to 29 devices with Google Play services. AndroidX falls back to `ACTION_OPEN_DOCUMENT` otherwise. | Device matrix row E1. | Partly verified (documented behavior, checked 2026-11-21) |
| A-8 | Android 9 and later covers enough active devices in the target group. | Check current distribution data before M6. | Unverified |

## Risks

Likelihood and impact are rated Low, Medium, or High.

| Id | Risk | Likelihood | Impact | Mitigation | Owner task |
|---|---|---|---|---|---|
| R-1 | A coordinate bug leaves part of a redacted area visible in exports. | Medium | High | Source-space storage, outward rounding, property tests, T-SEC-LEAK on every PR. | SNIP-M2-002, SNIP-M4-002 |
| R-2 | Users over-trust Smart Hide and post screenshots with missed details. | High | High | Coverage messages, no "safe" wording, opt-in accept per finding. | SNIP-M5-005 |
| R-3 | Publication of private conversations harms third parties, and the app is blamed. | Medium | High | First-run text, no claims of lawfulness, legal review. | SNIP-M6-005 |
| R-4 | A dependency adds network code or the `INTERNET` permission. | Medium | High | Merged-manifest check, dependency rule in PR template. | SNIP-M0-005 |
| R-5 | Out-of-memory crashes on low-end devices with long scrolling captures. | Medium | Medium | Size limits, measured memory budget, typed failure. | SNIP-M4-004 |
| R-6 | Open-source OCR is too weak, forcing a choice between ML Kit (proprietary, metrics traffic if network were available) and no Smart Hide. | Medium | Medium | Evaluate first. Smart Hide is Post-MVP, so the MVP ships either way. | SNIP-M5-002 |
| R-7 | Compose performance for mask dragging is poor on low-end devices. | Low | Medium | Transient drag rect, no re-render during drag, frame timing benchmark. | SNIP-M2-004, SNIP-M6-002 |
| R-8 | License choice delayed, blocking outside contributions. | Medium | Low | Recommendation in [open-source.md](open-source.md). Owner decides in SNIP-M0-001. | SNIP-M0-001 |
| R-9 | A share target receives the URI after the export file is deleted. | Low | Medium | Delete exports only after the app goes to background following session close, or at next start. | SNIP-M4-003 |
| R-10 | OEM backup tools ignore Android backup rules and copy app-private data. | Low | High | Sources live in `noBackupFilesDir` and are short-lived. Test on a Samsung device (row P3). | SNIP-M6-001 |
| R-11 | Template look does not appeal to the target group, so the app fails regardless of privacy features. | Medium | High | Design review with target users during M3, not after. | SNIP-M3-005 |
| R-12 | `FLAG_SECURE` default on frustrates users who want to screenshot the editor. | Medium | Low | Setting in settings screen. Re-evaluate after usability test. | SNIP-M6-004 |

## Blockers

None currently block M0. SNIP-M0-001 needs two owner decisions (license and application id). Engineering work can start on SNIP-M0-002 in parallel, because neither decision changes the build setup.
