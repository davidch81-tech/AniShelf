# 061 — Android Expressive theme

| | |
| --- | --- |
| Status | Implemented ([action](001-action.md)) |
| Anchor date | 2026-12-26 |
| Related | [060 Android port](../060-android-port/000-plan.md) |

`AniShelfTheme` owns the Compose Material 3 Expressive defaults. The previous page wrappers adjusted accent colors independently. Shared controls could have different contrast and motion depending on their caller.

Resolve custom and artwork accents into opaque role pairs before handing them to components. The same primary is used as text on surfaces and as a filled control background. Verify both uses. Artwork can supply a color scheme to the detail route while inheriting shape, motion, and type from the app.

Keep the current Compose dependencies for baseline comparison. Follow the component and interaction rules in [the Android design system](../../docs/DESIGN_SYSTEM.md). Check custom colors and exceptional artwork tones with JVM tests. Verify the theme on a physical phone before making a visual acceptance claim.

## Amendments

- 2026-12-26 — [Shared Android controls](002-shared-controls.md)
- 2026-12-26 — [Local 0.1.15 baseline and Android overlays](003-overlays.md)
- 2026-12-26 — [Phone navigation and page chrome](004-navigation.md)
- 2026-12-26 — [Library backdrop blur](005-library-backdrop.md)
- 2026-12-26 — [Content states and recovery](006-content-recovery.md)
- 2026-12-26 — [Debug component gallery](007-debug-gallery.md)
- 2026-12-26 — [Cover Flow detail transition and floating actions](008-coverflow-chrome-transition.md)
- 2026-12-26 — [Cover Flow follows app appearance](009-coverflow-theme.md)
- 2026-12-26 — [Android delivery verification](010-final-verification.md)
- 2026-12-26 — [Floating tab glass and Cover Flow focus exit](011-floating-tabs-and-focus-exit.md)
