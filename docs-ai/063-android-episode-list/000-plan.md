# 063 — Independent episode tracking on Android

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-27 |
| **Related** | [Android port](../060-android-port/000-plan.md), [Expressive theme](../061-android-expressive-theme/000-plan.md) |

## Background

A watched-through integer turns a jump to episode 80 into 80 watched episodes. Both the recording tile and the episode route can write that integer.

## Approach

Keep historical prefixes as defaults and store explicit per-episode exceptions in Room. Share the resolved state between episode details, the full-screen episode list and the read-only season summary. Require confirmation for continuous ranges and restore the previous values on undo. Keep JSON lossless and export a compatible prefix to mallib.

## Acceptance

Check sparse records, legacy data, specials, filtering and long seasons. Preserve navigation context across the detail route and persist layout preference. Validate Android builds and inspect the database and backup paths.

## Amendments

- 2026-12-27 — [Sheet gesture handling, compact controls and artwork color](002-sheet-gestures.md)
- 2026-12-27 · [Active season and episode navigation](003-active-season.md)
- 2026-12-27 · [Pinned episode controls and sheet dismissal](004-pinned-episode-controls.md)
- 2026-12-27 · [Episode progress compatibility](005-progress-compatibility.md)
