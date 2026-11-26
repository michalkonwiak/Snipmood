# Security policy

## Reporting a vulnerability

Report a vulnerability privately through [GitHub Security Advisories](https://github.com/michalkonwiak/Snipmood/security/advisories/new). Do not open a public issue for it.

The maintainers acknowledge a report within 7 days and say what they will do next. A fix is released before the details are made public.

Never attach a real screenshot, a face, a phone number, or any other personal data to a report. Use a made-up example that shows the problem.

## Scope

In scope:

- Covered pixels that can be recovered from an exported image.
- Metadata from the original image in an export.
- Data that leaves the device, appears in logs, or reaches another app without the user sharing an export.
- Source images, documents, exports, My Identity rules, or the close person that stay on the device longer than [ADR-0004](docs/adr/0004-privacy-and-data-lifecycle.md) allows, or that reach backups.
- A build that asks for a network permission.

Out of scope:

- Smart Hide missing a detail. It can miss things, and the app says so. Report it as an ordinary issue with a made-up example.
- Attacks that need a rooted or compromised device.
- Someone who already holds the unlocked phone.

## Supported versions

Only the latest release gets fixes.
