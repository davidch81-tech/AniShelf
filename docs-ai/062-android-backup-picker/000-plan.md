# 062 — Android backup picker

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-27 |

The Android document picker reportedly shows an empty folder for transferred
`.mallib` and `.json` backups. Both formats already have import parsers.
The device-side reason for the empty listing remains unverified.

Use a plain wildcard document request and offer a second request that lets
the user choose an installed file manager. Pass both results to the same
content-based importer. Keep access scoped to the selected file.

Build and verify the debug APK and its upgrade signature. Device acceptance
requires opening both backup formats from their transfer location.

## Amendments

- 2026-12-27 — [Direct sharing when the system picker shows an empty folder](002-direct-share.md)
