# 050.012 — Random image memory and upcoming small

## Context

The maintainer clarified that Random cards display their text correctly, while
their images are missing. The simulator's widget cache contained valid JPEG posters
at up to 2000×3000 pixels, served from TMDb's `original` rendition. A square
Recently Airing widget was also requested, styled like the Random cards.

## Change

- Publish Random poster URLs using the existing 500-pixel `posterThumbnail` variant
  instead of the original-size `posterFull` rendition.
- Downsample all widget images to a maximum 1200-pixel edge with ImageIO before
  creating the SwiftUI image, limiting decoded bitmap memory for poster fallbacks.
- Add the `.systemSmall` family to Recently Airing. It places the cached episode
  still (poster fallback) above a solid, readable panel with series, episode code,
  and air time, matching the Random large card's image-then-copy hierarchy.

## Validation

- The simulator snapshot showed four Random poster URLs at `/original/`; all
  matching cache files were valid JPEGs, with dimensions up to 2000×3000.
- Xcode Beta build succeeded and was installed on the iPhone 18 Pro iOS 27.3
  simulator as build 5; both the app and widget extension report version 5.
- The widget gallery showed the Recently Airing small family, and the added small
  widget rendered its still, title, episode code, and air time on the Home Screen.
- The maintainer's supplied screenshots showed the intended medium appearance:
  full-bleed still with a black caption panel in Default, and poster beside copy in
  Transparent mode. The medium implementation retains that rendering-mode split.
- Random image sources now use `/w500/`; the currently selected poster was cached
  at 112 KB rather than the previous 1 MB original. The screenshots supplied for
  this follow-up showed the prior white text panel on Random cards. The corrected
  accent-mode panel is conditional in code, but Device Hub timed out before the
  Random card could be rechecked on build 5.
- `swift-format lint` and `git diff --check` passed. No tests were run.

## Refs

- [Widget rendering implementation](../../../AiringWidgets/AiringWidgets.swift)
- [Widget snapshot publisher](../../../MyAnimeList/Sources/Widgets/AiringWidgetSnapshotPublisher.swift)
- [Widget family and image cache notes](008-widgets.md)
- [Apple image rendering guidance](https://developer.apple.com/documentation/widgetkit/optimizing-your-widget-for-accented-rendering-mode-and-liquid-glass)
