# 067.002 — Share poster layout and scrolling

The share preview uses a stable sheet height and a fixed header. `SharePreviewScroll` consumes the scroll and fling left over after the content has scrolled. A drag that starts on the Material 3 handle can still dismiss the sheet. This separates the two gesture paths when the content reaches a scroll edge. The device-specific jitter has not been retested.

The caption always starts with a larger, bold work title. Optional viewing fields appear underneath. A gradient follows the caption's selected edge, keeping the artwork visible behind the text. The last rendered bitmap stays visible while a replacement is being prepared. Export becomes available for the current bitmap only.

`EntryShareTest.captionKeepsTitleAboveSelectedViewingFields` checks that the title stays present and that each viewing field remains independent.
