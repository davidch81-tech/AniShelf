# 065 — Android recap

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-27 |
| **Related** | [Independent tracking](../063-android-episode-list/000-plan.md), [Android notebook](../064-android-notebook/000-plan.md) |

## Background

A viewing break makes it difficult to remember the story and the next episode. Older progress counters cannot distinguish individual watched episodes from a jump.

## Approach

Place the primary entry in the expanded watch status tile and a collapsed secondary entry in episode details. Compose the recap from cached TMDb episode summaries and personal episode notes. Use explicit watched rows within the regular season and before the target episode. Offer the nearest three or five eligible episodes and the entire eligible season. Keep the current episode synopsis separately collapsed.

## Acceptance

For target episode 8 with explicit marks on 1, 2, 5 and 7, the full scope shows 1, 2, 5 and 7, while the default shows 2, 5 and 7. Undo and episode changes must update eligibility, and legacy progress alone must produce an empty recap. Verify that opening a recap or note leaves viewing records intact.
