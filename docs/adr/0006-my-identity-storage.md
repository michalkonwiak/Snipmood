# ADR-0006: Encrypt My Identity rules with Android Keystore

- Status: Accepted
- Date: 2026-11-22
- Resolves: My Identity encryption in [ADR-0004](0004-privacy-and-data-lifecycle.md#open-decisions)

## Context

My Identity keeps names and handles across editing sessions. These rules remain sensitive after the source screenshot has been deleted.

## Problem

How can Snipmood keep the rules on the device without leaving their text in a plaintext file?

## Considered alternatives

- App-private plaintext would preserve the Android access controls but expose rule text to anyone who can read the app's files.
- Android Keystore and AES-GCM protect the rule file without a new dependency or password.

## Decision

Store My Identity rules in one file under `noBackupFilesDir`. Encrypt the file with AES-256-GCM and a key generated in Android Keystore. The cipher generates a fresh random IV for each write. The file begins with a format byte and the IV, followed by authenticated ciphertext. Replace the file atomically when saving or deleting rules. Remove it when the last rule is deleted.

## Rationale

Android Keystore gives us a non-exportable key through the platform API on every supported Android version. The key is scoped to the app installation. [Android Keystore API](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec)

## Trade-offs

Loss of the Keystore key makes saved rules unreadable. The app keeps no recovery copy.

## Consequences

If the file cannot be read or authenticated, report the error and preserve it. Smart Hide can still run its general text checks and reports My Identity as failed. Rule values are never synced or added to logs, edit documents, or exports. Review keeps only the category and source rectangle.

## Revisit when

Device migration or rule recovery becomes a product requirement.
