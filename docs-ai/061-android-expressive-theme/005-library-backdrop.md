# 061.005 — Library backdrop blur

The Library toolbar reserves its measured height as scrolling content padding. Posters and rows can pass behind the toolbar while the first item remains reachable. Share a recording of Library content with the toolbar and the three floating controls. Keep foreground labels, icons and taps outside the blurred layer. Android 12 and later can blur a small crop of that recording. Use a solid theme surface when the backdrop is unavailable. Check Cover Flow transitions and rendering performance on a phone.

`LibraryBackdrop` records the Library content before chrome is drawn. Each consumer records only its own crop with edge bleed and clips it to the visible surface. The toolbar reserves its measured height as list padding. Cover Flow keeps the same top inset around its stage. Tint uses the active Material color scheme.

## Open issues

Accept on a physical device before extending the effect to other routes. Check frame pacing during fast scrolling, Cover Flow theme transitions, text contrast and touch handling where content passes beneath the toolbar. Verify the opaque fallback on Android 11.
