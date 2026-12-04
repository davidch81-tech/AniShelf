# 050.010 — Widget contrast and image loading

## Context

The supplied iPhone recording shows the Recently Airing card's white text losing
contrast when WidgetKit applies a clear/vibrant glass appearance to its full-bleed
still. The supplied Home Screen screenshot also shows a widget placeholder, while
the Random widget's remote image had loaded. Both providers waited on sequential
network image requests before returning their timeline entries, so slow image
servers could leave cards in the placeholder state for an extended time.

## Change

- Keep the full-bleed still presentation for Recently Airing in `.fullColor` mode.
  In accented and vibrant modes, show the poster-and-copy layout and use adaptive
  foreground styles so WidgetKit does not wash white text over a pale still.
- Cache downloaded widget images in the App Group container with stable URL hashes
  and a bounded 48-image limit. The app prewarms the current upcoming images and
  current random selection when it publishes a snapshot, then requests a timeline
  reload after those bytes are cached.
- The Recently Airing provider reads the disk cache and returns immediately. Random
  widget providers resolve only the selected item's image URLs concurrently, using
  cache hits first and a short network timeout for misses, so WidgetKit can archive
  the image with the text instead of capturing a placeholder before a view task ends.
- An asynchronous view fallback remains for image misses, and widget text stays
  visible while an image is unavailable.

## Validation

- `swift-format -i` and `swift-format lint` passed for both changed widget Swift
  files; `swiftc -frontend -parse` and `git diff --check` passed.
- The Xcode Beta Debug build succeeded for the booted iPhone 18 Pro simulator.
- Installed and launched `com.samuelhe.MyAnimeList` with `simctl`; the main
  library opened successfully and displayed its poster image.
- Device Hub showed the previously installed Home Screen card, but WidgetKit logs
  still served a timeline archive from the prior day after reinstall. The later
  follow-up in `011-widget-refresh-regression.md` records the verified developer
  mode state and version 3 install; the new composition remained visually
  unconfirmed because the same old archive stayed on the Home Screen.
- Rebuilt and installed with `CURRENT_PROJECT_VERSION=2`; both the app and widget
  extension report build version 2. This does not alter the project build setting.

## References

- [Widget rendering implementation](../../../AiringWidgets/AiringWidgets.swift)
- [Random widget configuration and provider](../../../AiringWidgets/AiringRandomWidgetConfiguration.swift)
- [Widget rendering and layout](009-widget-rendering-and-layout.md)
- [Apple WidgetKit timeline providers](https://developer.apple.com/documentation/widgetkit/timelineprovider/)
- [Apple AsyncImage](https://developer.apple.com/documentation/swiftui/asyncimage)
