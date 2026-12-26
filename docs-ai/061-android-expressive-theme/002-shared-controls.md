# 061.002 — Shared Android controls

The visual rating uses five stars. The repository accepts nullable scores on a ten-point scale. Expose a single adjustable semantics node with half-star intervals. Let touch, keyboard and accessibility actions reach the same score callback. Treat the low endpoint as clearing the score, and retain the explicit clear button. Render imported values without writing rounded values on entry.

Use measured connected choices for search and existing single-select controls. Preserve independent multi-select filters and the editor's selection, formatting and image handling. Keep asynchronous media at the dimensions selected by each caller. Decorative posters should defer to the adjacent title, while the Cover Flow artwork retains its title.

## Implementation and verification

The record panel now uses StarRating. All 15 connected selection call sites use ChoiceButtons. SharedFields handles the two search fields and three API key fields. TaskProgress groups the seven content loaders, six task bars and three inline spinners. Artwork supplies fixed-size fallbacks to the two poster grids and the other remote media. The logo and local notebook images retain their own rendering paths. Unused helpers in Components were removed after checking all source sets. The dormant ImmersiveMenu implementation has no external call sites and remains for the overlay review.

The Debug assembly and all 39 JVM tests passed, including seven new cases covering rating semantics, touch zones, key direction, wrapping, reminder validation and poster fallbacks. The APK certificate matches the local baseline APK. Gradle lintDebug still fails in Compose and Lifecycle detectors. Comparing standalone SDK Lint 8.9.0 reports shows the same two missing ACCESS_NETWORK_STATE errors in LibraryViewModel.isOnWifi and the same 73 other warnings apart from changing dependency update notices. No permission or service changes in this batch.

## Phone checks pending

Check TalkBack increments, clearing and focus order on the rating. Confirm the slider commits on release, selection groups wrap on narrow screens and busy actions cannot be submitted twice. Check missing and failed artwork, Cover Flow reflections, and the notebook editor. No device was attached to ADB. See the [implementation plan](../../docs/UI_IMPLEMENTATION_PLAN.md).
