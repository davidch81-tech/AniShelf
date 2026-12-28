# 067 — Android detail actions

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-28 |

## Goals

Show work-detail menus in bottom sheets. Share the search provider list between detail and library actions. Preview and export a work poster with independently selectable viewing metadata. Center the work-detail rating stars.

## Design

Reuse the app sheet, external URL dispatcher, metadata matching workflow, and notebook image delivery. Generate the image preview in the app and use the same rendered bitmap for saving and sharing. Keep the favorite button as a direct toggle.

## Validation

Build the Android debug APK, run unit tests and Lint, and verify the package version. Check that the image controls cover all five placements and all four independent fields.

## Amendments

- 2026-12-28 [Share poster layout and scrolling](002-share-preview-scroll.md)
- 2026-12-28 [Open destinations and poster controls](003-open-destinations.md)
