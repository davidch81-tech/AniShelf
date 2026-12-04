# 050.014 — Widget episode detail route

## Context

The maintainer reported that tapping a Recently Airing widget opened an episode
card with only the next-episode label and schedule, while opening the same episode
from the in-app timeline showed its still, full synopsis, translation, and reminder
controls. The large Recently Airing card also lacked the orange section label shown
on the medium card.

## Change

- Add the orange “Recently Airing Episode” kicker above the large card's title.
- Cache timeline items when the timeline panel finishes loading. Widget deep links
  first reuse the matching item so the same episode content and TVMaze show metadata
  feed the detail sheet.
- When no matching cache item exists, the route refreshes the timeline through the
  same model used by the in-app schedule and selects the matching episode. If that
  refresh cannot resolve it, the direct fallback fetches localized episode data and
  fills missing title, synopsis, or still fields from the entry's original language.

## Validation

- `swift-format` completed for the three changed Swift files. Lint returned only two
  pre-existing documentation-comment warnings elsewhere in `AiringTimelinePanel.swift`.
- Xcode Beta build succeeded for the booted iPhone 18 Pro iOS 27.3 simulator as
  build 8; the app and widget extension both report version 8 and the app launched.
- Opened the simulator's current upcoming episode deep link. The resulting sheet
  displayed the episode title, date/time, synopsis, translation control, and reminder
  action, confirming the route selects the full timeline item.
- `git diff --check` passed for the changed implementation and documentation files.
- No tests were run.

## Refs

- [Widget implementation](../../../AiringWidgets/AiringWidgets.swift)
- [Library route](../../../MyAnimeList/Sources/Views/Library/LibraryView.swift)
- [Timeline cache population](../../../MyAnimeList/Sources/Views/Library/AiringTimeline/AiringTimelinePanel.swift)
- [Widget contract](008-widgets.md)
