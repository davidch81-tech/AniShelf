# 066 — Android notebook editor

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-27 |
| **Related** | [064 Android notebook](../064-android-notebook/000-plan.md) |

## Background

Episode notes repeated the episode context above the editor and used separate inputs for dialogue, timestamps, and tags. The visual editor also lost formatting controls.

## Design

Use one scrollable document with a compact episode selector and one formatting toolbar above the system keyboard. Restore heading, bold, italic, and list controls. Make Markdown source available from the editor menu. Recognize dialogue, timestamps, and tags from the document while preserving the author's text and allowing a dialogue interpretation to be cleared. Keep the existing storage and image references so existing notes and backups remain readable.

## Validation

Exercise legacy notes, dialogue and emphasis ambiguity, timestamp boundaries, and cursor offsets. Run the Android unit suite and build a signed debug APK with version name 0.2.1 and version code 35.

## Amendments

- Updated 2026-12-27. Refine the notebook terminology, floating toolbar, and image previews. See [002](002-floating-toolbar-and-images.md).
- Updated 2026-12-27. Share the notebook card and enlarge inline images for 0.2.2. See [003](003-recent-editor-and-0.2.2.md).
- Updated 2026-12-27. Put the work title first on notebook overview cards. See [004](004-notebook-card-hierarchy.md).
- Updated 2026-12-27. Label specials and move the work title into the editor top bar. See [005](005-editor-subtitle-and-specials.md).
- Updated 2026-12-27. Crossfade between detail and its notebook. See [006](006-detail-notebook-crossfade.md).
- Updated 2026-12-27. Move the write action and add note sharing in 0.2.6. See [007](007-write-and-share.md).
- Updated 2026-12-27. Add in-app preview, gallery save, and clipboard actions in 0.2.7. See [008](008-share-preview-and-save.md).
- Updated 2026-12-27. Add optional metadata, branding, and an expressive output theme in 0.2.8. See [009](009-image-export-options.md).
- Updated 2026-12-27. Unify notebook actions and move export to a sheet in 0.2.8.1. See [010](010-notebook-actions-and-export-sheet.md).
- Updated 2026-12-27. Combine poster and logo and move export options below the preview. See [011](011-combined-art-and-export-palette.md).
- Updated 2026-12-27. Fit the poster to the MD3E header and protect logo contrast. See [012](012-poster-crop-and-logo-contrast.md).
- Updated 2026-12-27. Match export logo language and keep a translated title on fallback in 0.2.8.4. See [013](013-export-logo-language.md).
- Updated 2026-12-27. Stabilize export sheet scrolling and enlarge simple artwork. See [014](014-preview-scrolling-and-options.md).
- Updated 2026-12-27. Give export option groups clear labels. See [015](015-group-export-options.md).
- Updated 2026-12-27. Use independent artwork checkboxes and a text-only override. See [016](016-independent-export-elements.md).
- Updated 2026-12-27. Add independent light and dark tones to both export styles. See [017](017-export-light-and-dark.md).
- Updated 2026-12-27. Give the episode title its own line and refine the export controls. See [018](018-episode-title-and-export-controls.md).
- Updated 2026-12-27. Persist the last export options across notes and restarts in 0.2.9. See [019](019-remember-export-options.md).
- Updated 2026-12-27. Simplify the review group header and run the Android regression suite in 0.2.10. See [020](020-review-count-and-regression.md).
- Updated 2026-12-27. Align recap eligibility with the episode progress state. See [021](021-recap-effective-watch-state.md).
- Updated 2026-12-27. Limit inline recap to the most recent three or five episodes. See [022](022-limit-inline-recap.md).
- Updated 2026-12-27. Offer one or three episodes in the inline recap. See [023](023-recap-one-or-three.md).
- Updated 2026-12-28. Protect reviews during merges and limit image access and memory during sharing. See [024](024-review-merge-and-image-export.md).
- Updated 2026-12-28. Preserve episode deletions and manage draft photos and previews. See [025](025-notebook-deletions-and-file-lifetimes.md).
- Updated 2026-12-30. Protect draft pages and their attachments during camera capture. See [026](026-camera-draft-recovery.md).
- Updated 2026-12-31. Preserve clean-page selections and retry failed camera recovery. See [027](027-camera-recovery-retry.md).
- Updated 2026-12-31. Delete camera checkpoints and attachments when clearing the library. See [028](028-library-clear-camera-files.md).
