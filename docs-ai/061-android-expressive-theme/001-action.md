# 061 — Android Expressive theme

## Outcome

`AniShelfTheme` now provides the Compose Expressive defaults for the entire navigation tree and first-run setup. `ArtworkColorTheme` overrides the scheme for artwork when available and inherits typography, shapes, and motion. The theme still interpolates when entering or leaving the Cover Flow dark presentation. The reduced-animation preference selects the standard component motion scheme and disables theme interpolation.

`schemeForAccent` builds matching opaque background and foreground roles for custom and artwork colors. It adjusts the accent until primary text has sufficient contrast on the strongest neutral container. Filled controls and tinted containers receive their own legible foregrounds. Shared panel and row dimensions come from `ui/theme/Layout.kt`. Cover Flow uses the same near-black background and dark control color across its canvas and floating controls.

## Evidence

The original 30 JVM tests passed. The theme revision builds a Debug APK and passes 32 JVM tests. `AccentColorSchemeTest` covers the six custom colors and five extreme artwork colors in both light and dark schemes. The test checks resolved color roles, including primary text against the neutral surface layers.

Full `lintDebug` crashes on both revisions with a Kotlin analysis API incompatibility in library detectors. Treat the build and JVM test results independently of Lint. Material 3 stays at 1.5.0-alpha01 pending the separate dependency compatibility check.

## Open issues

Physical-device visual acceptance is outstanding. Check the interpolated transition, dynamic colors, artwork, system bar contrast, and font scaling on a phone. The theme tests exercise endpoint color schemes. The remaining component, overlay, navigation, state and Gallery work is tracked in the [implementation plan](../../docs/UI_IMPLEMENTATION_PLAN.md).
