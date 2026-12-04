# 050.013 — Widget family expansion and full-color surfaces

## Context

The maintainer reported that the medium Recently Airing card showed a black text
block over the still in ordinary light/dark appearance. They requested a large
Recently Airing card modeled on Random large and a small Random card. A follow-up
screenshot showed Random medium's black text panel inset within a gray outer rim in
ordinary appearance, while accented rendering looked correct.

## Change

- Restore Recently Airing medium's full-bleed still and gradient text overlay by
  removing the opaque rectangle behind the caption.
- Add large Recently Airing, using a landscape still with poster fallback above
  episode details.
- Add small Random, using a poster above compact title and metadata.
- In Random medium, place the full-color black/white surface behind the complete
  card and clip the card to rounded corners. Keep the accented-mode surface clear.
- Register the new supported families and describe them in the widget contract.

## Validation

Pending build and installation on the already booted iPhone 18 Pro simulator.

## Refs

- [Widget implementation](../../../AiringWidgets/AiringWidgets.swift)
- [Widget contract](008-widgets.md)
