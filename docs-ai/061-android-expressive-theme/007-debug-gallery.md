# 061.007 — Debug component gallery

Expose a local gallery from Settings → About. Register its destination and About entry in the Debug source set with inert Release counterparts. Keep samples, credentials, and theme overrides local to the gallery. Reuse production widgets and a fixture Cover Flow stage. Compare static and dynamic palettes, legibility during palette interpolation, and the reduced-animation option. Provide a way to return to the actual Library for end-to-end checks. Inspect Release bytecode and manifest for gallery isolation.

## Transition review

Direct interpolation of a foreground and its background can converge toward the same color. Intermediate frames now choose readable foreground roles against their current layer. Theme endpoints keep their original roles. The Library animates its near-black stage color when entering and leaving Cover Flow, and the stage itself draws through to that background. In-app system bar appearance follows the current palette surface and background.

The Cover Flow sample uses real cover geometry, backdrop glass, tab chrome and theme animation with a local fixture. It does not set global immersive state. Use the real Library link to verify system bars and return behavior on-device.

## Verification

Debug and unsigned Release assembled from the same source. The Debug DEX contains the gallery class, route and fixtures. None of those markers appear in Release DEX. Neither manifest registers a gallery component or deep link. All 46 JVM tests passed. The transition test samples 19 intermediate frames across all six custom accents and verifies exact theme endpoints.

Phone checks remain open for wallpaper-derived colors, physical frame pacing and status icons on the real route.
