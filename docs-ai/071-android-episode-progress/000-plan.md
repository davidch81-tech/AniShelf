# 071 — Android episode gestures and progress

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2027-01-01 |
| **Related** | [Episode list](../063-android-episode-list/000-plan.md), [Widgets](../069-android-home-screen-widgets/000-plan.md) |

## Design

- Keep a single revealed episode row. Track drag position and settle to a closed or open position. Require a button press to edit the episode.
- Recognize list drag selection at the viewport so the gesture survives row recycling. Add crossed episodes and scroll at the edges while the pointer remains down.
- Use the first gap in chronological viewing order for initial positioning. Label watched totals separately from the next episode, including when earlier episodes are missing.
- Open the active season from the Watching widget and keep work detail on its Back stack.

## Validation

Check gap and completion cases, existing legacy progress, batch edits, Back navigation, and the interaction of horizontal and vertical gestures.

## Amendments

- Updated 2027-01-01: Refined the reveal panels, reverse drag selection, and initial viewing context. See [002-episode-interaction-refinements](002-episode-interaction-refinements.md).
