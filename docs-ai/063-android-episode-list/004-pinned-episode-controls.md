# 063.004 — Pinned episode controls and sheet dismissal

Allow the Material sheet to settle at its hidden anchor. The previous veto caused a downward drag from the partial anchor to snap back. The native dismissal callback clears the episode sheet session after the closing animation.

The season card forwards vertical drags through nested scroll. It has no scroll position of its own, so the Material sheet and the episode viewport handle the motion. Keep the layout choices and filters together in one sticky item in each lazy layout. The season summary, range shortcuts and notices continue to scroll. Episode jumps account for the measured sticky item height so the destination stays visible below the controls.

This supersedes the hidden-anchor veto in [002-sheet-gestures.md](002-sheet-gestures.md). Device gesture checks are outside the current validation scope.

The current [full-screen episode list](001-action.md#outcome) supersedes the sheet behavior described above.
