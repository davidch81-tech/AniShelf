# 073 — Android viewing overview and attribution

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2027-01-03 |
| **Related** | [Episode progress](../071-android-episode-progress/000-plan.md) |

## Goals

Show the difference between collection size, viewing status, recorded progress and preferences. Give the Android port a verifiable identity with offline licensing and a themed icon shared with About.

## Design

Read the original Room progress alongside sparse marks. Keep favorites independent and count distinct works with notes. Use dated records for trends and disclose missing coverage. Preserve existing colored launcher assets. Reuse the monochrome vector for About and the existing settings groups and theme for both screens.

## Validation

Exercise gaps, overrides, multiple seasons, missing metadata and empty history. Check both build variants, packaged licenses, icon masks and small sizes. Verify the signed debug build against the previous APK and inspect on a connected device when available.

## Amendments

- 2027-01-03 — [Library header touch handling](002-header-touch.md)
