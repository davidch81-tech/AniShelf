# 050.009 — Widget rendering and layout

## Context

The widget implementation in [008-widgets.md](008-widgets.md) grouped every
non-full-color rendering mode into one branch and replaced the regular layout with
a dark image-backed panel. The maintainer reported white or incorrect rendering
when changing Home Screen icon appearances, with fixes to those appearances then
breaking ordinary light and dark widgets. The supplied medium and large widget
designs call for poster-and-copy layouts rather than the dark panel treatment.

## Change

- Keep the recently airing medium widget: use a full-bleed episode still when the
  image is available; otherwise use a 2:3 poster and airing copy. The recently
  airing large widget remains out of scope.
- Match the supplied random medium layout with a 2:3 poster at left and title,
  metadata, and synopsis at right. Keep the random large layout as a landscape
  image above its text area.
- Keep WidgetKit rendering mode separate from the light/dark palette. Do not
  switch the composition or force white text and a black panel solely because the
  mode is accented or vibrant. Preserve full-color media images in modes where
  WidgetKit supports it; the system can still transform content in vibrant mode.
- Preserve the App Group snapshot, folder and watch-status filters, deep links,
  and omission of TMDb's Animation genre.

The user supplied the design in `中组件.pdf` and `大组件.pdf`. Apple documents
that `accented` applies separate colors to accent and default groups, while
`vibrant` desaturates widget content; `.fullColor` image rendering applies only
to iOS accented rendering. The widget cannot promise pixel-identical appearance
in modes where the host deliberately transforms it.

## Refs

- [Widget rendering implementation](../../../AiringWidgets/AiringWidgets.swift)
- [Widget snapshot publisher](../../../MyAnimeList/Sources/Widgets/AiringWidgetSnapshotPublisher.swift)
- [Widget rendering modes](https://developer.apple.com/documentation/widgetkit/widgetrenderingmode)
- [Optimizing widgets for accented rendering and Liquid Glass](https://developer.apple.com/documentation/widgetkit/optimizing-your-widget-for-accented-rendering-mode-and-liquid-glass)

## Validation

- `swift-format -i` on the three changed Swift files, `swift-format lint`,
  `swiftc -frontend -parse` on the widget source files, and `git diff --check`
  passed.
- The final Xcode Beta build completed with exit code 0 using the repository's
  cached Swift packages and `CODE_SIGNING_ALLOWED=NO`. The app and
  `AiringWidgets.appex` products were present in `.build/widget-rebuild`.
- An initial build failed because signing profiles were unavailable. The first
  unsigned build in a fresh derived-data directory attempted to clone AlertToast
  and failed with a TLS error; the final build reused `.build/sim/SourcePackages`.
  A direct `-target AiringWidgets` retry was rejected because this invocation
  requires a scheme when `-derivedDataPath` is set; the scheme-based build passed.
- `simctl list devices booted` could not connect to CoreSimulatorService. No
  simulator or Home Screen appearance was launched, so glass-mode appearance
  remains unverified at runtime.

## Open questions

- WidgetKit can recolor or desaturate content in accented and vibrant contexts.
  The layout and palette selection are stable in code, but a vibrant host may still
  change pixels; confirm the result on the target iOS release and device.
