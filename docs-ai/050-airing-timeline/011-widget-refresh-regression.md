# 050.011 — Widget refresh and image readiness

## Context

The maintainer reported that the glass-mode Recently Airing text remained hard to
read and Random widgets often displayed slowly or without images after installing
the previous build. The previous validation installed build 2 but did not confirm
the new composition on the Home Screen.

## Change

- Use a fully opaque black caption panel for the full-bleed Recently Airing card.
- Give Random medium and large text regions solid adaptive surfaces so system glass
  blending cannot wash out semantic foreground styles.
- Resolve the selected Random widget image URLs concurrently in the async timeline
  provider. Cache hits return immediately; missing images receive a three-second
  network timeout. This avoids depending on a view task completing before WidgetKit
  archives the entry.
- The runtime follow-up in `012-random-image-memory-and-upcoming-small.md` replaces
  original-size poster URLs with widget-sized thumbnails and downsamples all decoded
  widget images to control extension memory use.
- Keep the view-level image fallback so card text renders even when a download
  fails.

## Current state

The changes build and are installed as app and widget extension build 3 on the
iPhone 18 Pro iOS 27.3 simulator. The main app launched. The Home Screen still shows
the previous pale Recently Airing archive after installation and launch. Device Hub
confirmed WidgetKit Developer Mode was already enabled, so foreground reload-budget
throttling does not explain the stale composition. The code change is not considered
visually verified until WidgetKit creates a fresh archive.

## Validation

- `swift-format -i` and `swift-format lint` passed for the three changed Swift files.
- Xcode Beta `xcodebuild ... build` succeeded for the booted iPhone 18 Pro simulator.
- `simctl install` and `simctl launch` succeeded; the app and widget extension both
  report `CFBundleVersion` 3.
- Device Hub screenshot after install still showed the old pale Recently Airing
  card. No visual claim is made for the new rendering or Random widget image speed.
- `git diff --check` passed for changed widget sources.

## Open questions

- Why does WidgetKit keep showing the old Home Screen archive after build 3 is
  installed, the app publishes a new snapshot, and WidgetKit Developer Mode is on?

## Refs

- [Widget rendering implementation](../../../AiringWidgets/AiringWidgets.swift)
- [Random widget configuration and provider](../../../AiringWidgets/AiringRandomWidgetConfiguration.swift)
- [Shared image cache](../../../MyAnimeList/Sources/Widgets/AiringWidgetShared.swift)
- [Prior contrast and cache record](010-widget-contrast-and-image-cache.md)
