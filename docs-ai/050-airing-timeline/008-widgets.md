# Recently Airing widgets

Two WidgetKit widgets share the Recently Airing data with the app through an App
Group snapshot.

## Widgets

- **Recently Airing** (`AiringUpcomingWidget`)
  - Medium: the next episode's still fills the widget as a dimmed background,
    with air time, episode code, source, episode title beside the series title,
    and a short synopsis overlaid. When no still is available, it shows the 2:3
    library poster instead.
  - Small: a square image-and-copy card, with a still (or poster fallback) above
    the series title, episode code, and air time.
  - Large: a landscape still (or poster fallback) above episode title, source,
    time, and synopsis; the episode title sits beside the series title.
- **Random from Library** (`AiringRandomWidget`)
  - Small: a square poster-and-copy card with title and year/type.
  - Medium: a 2:3 poster on the left with title, year/type, and synopsis.
  - Large: a single card whose 16:9 still/backdrop is flush with the card's left,
    top, and right edges (`width * 9 / 16`, no image padding); the title,
    year/type, and synopsis use the padded text area underneath.
  - Long-press the widget and choose Edit Widget to pick a library folder and a
    watch-status/favorites filter.
  - Tapping the random widget opens the selected title's entry detail, not the
    timeline.

Both widgets use adaptive light/dark styling. Full-color cards use a solid surface
behind text; accented cards keep text backgrounds clear so WidgetKit can apply its
glass or tinted treatment. The upcoming widget opens the selected episode; the
random widget opens the selected library entry.

## Data flow

`AiringWidgetShared.swift` is compiled into both the app and the widget extension.
It defines the Codable snapshot and the App Group file store
(`group.com.samuelhe.MyAnimeList`).

- Random content is published on library revision changes from `LibraryView`, so
  the random widget has data after launch. The snapshot carries all non-deleted
  entries, category memberships, and watch status so the random widget can apply
  its configured filters without the app.
- Upcoming content is published on app launch/background by
  `AiringTimelineRefreshService`, throttled to once every 15 minutes, and also
  when the Recently Airing timeline loads or refreshes. The service stores the
  timeline in `AiringTimelineCache`; the timeline panel adopts a fresh cache
  instead of issuing another network request. The publisher reloads all widget
  timelines.
- The widget provider reads the snapshot every 30 minutes and picks a rotating
  random library item.

## Entitlements and target

- `MyAnimeList/MyAnimeList.entitlements` includes the App Group.
- `AiringWidgets/AiringWidgets.entitlements` includes the same group.
- `AiringWidgets` is an iOS WidgetKit app extension (no Mac target) embedded in
  the AniShelf app.
- The widget target has no SPM dependencies; it only compiles
  `AiringWidgetShared.swift` and the widget source.

## Current limitations

- Upcoming episodes require the app to open/refresh the Recently Airing timeline
  at least once; the widget then keeps the last snapshot until the next refresh.
- The app prewarms the current upcoming images and current random selection into a
  bounded App Group image cache before asking WidgetKit to reload. Random timeline
  providers read cache hits first and fetch selected misses concurrently with a
  short timeout. Image bytes are downsampled before display to keep the extension's
  decoded image memory bounded. Medium random widgets request a thumbnail poster;
  large widgets request a backdrop and thumbnail poster fallback.
- The light/dark palette follows the widget's color scheme independently of its
  rendering mode. Media images request full-color rendering in accented mode;
  WidgetKit may still desaturate the widget in vibrant contexts.
- Folder and watch-status filtering is configured with the widget's AppIntent
  editor. If no snapshot has been published yet, the folder picker is empty.

## Entry links and metadata

The random snapshot stores each entry's library identity. Its widget URL uses
`anishelf://entry?id=<identity>`; the library resolves that identity and opens the
entry detail.

Each upcoming row is a `Link` to
`anishelf://airing-episode?entry=…&season=…&episode=…&date=…`. The library resolves
the entry and presents the timeline episode detail for that exact episode, rather
than just opening the timeline root. When available, the route reuses the full item
from the in-memory timeline cache; otherwise it refreshes through the same timeline
model and selects the requested item. A direct episode-content fallback fills missing
title or synopsis fields from the entry's original language.

TMDb's Animation genre (ID 16) is omitted from widget metadata because the whole
app is an anime library.

The episode title prefers the device-language TMDb value, then the original-language
value. Generic provider labels are treated as missing; if neither language has a
specific title, the widget displays a localized “Episode N” label. Missing episode
stills fall back to the library poster. If both are unavailable, the image view shows
its neutral photo placeholder. An absent episode synopsis falls back to the entry's
overview; if both are unavailable, the synopsis row is omitted.

## Refresh behavior

iOS WidgetKit does not expose custom actions in the system long-press menu; a
widget can only offer the system Edit Widget / Remove options. Automatic refresh
therefore happens from the app rather than a custom widget menu:

- app launch,
- app entering the background,
- Recently Airing refreshes.

Manual refresh can still be triggered by opening the app. The in-app timeline
reuses the refresh cache when it is less than 15 minutes old.

## Rendering modes

Random small widgets use a square poster above compact metadata; medium widgets
use a 2:3 poster next to title, metadata, and synopsis; large widgets use a
landscape image above those fields. Recently Airing uses a square image-and-copy
card in the small family, a full-bleed still with a gradient in full-color medium
mode, a 2:3 poster beside episode details in accented or vibrant medium modes,
and a landscape still above episode details in the large family. See
[009 — Widget rendering and layout](009-widget-rendering-and-layout.md),
[010 — Widget contrast and image cache](010-widget-contrast-and-image-cache.md), and
[012 — Random image memory and upcoming small](012-random-image-memory-and-upcoming-small.md),
[013 — Widget family expansion and full-color surfaces](013-widget-family-expansion-and-full-color-surfaces.md),
[014 — Widget episode detail route](014-widget-episode-detail-route.md).
