# 069.002 — Restore, artwork palettes and empty-state navigation

Android remaps widget IDs during restore and delivers the mappings to each provider separately. The settings key now includes the provider kind. During restore, read both current and legacy numeric keys before applying the remap. A destination key for one provider cannot consume a legacy source for another provider. `restoreKeepsBothLegacySettingsWhenProvidersExchangeIds` covers that collision.

Selecting a cover palette gives the artwork request a separate reason to fetch. A card with imagery hidden can load artwork into the cache for color extraction. The renderer still uses the image-display preference to decide whether to draw it. `coverPaletteFetchesColdArtworkWithoutEnablingImages` covers a cold cache and the system palette.

Empty widgets that open the library now issue the library shortcut action. The warm route pops back to the existing library screen so it retains its state. `emptyWidgetTapReturnsAnOpenAppToTheExistingLibrary` resolves the widget's pending intent and exercises this route from Settings.
