# 073.002 — Library header touch handling

The glass header is drawn as a sibling above the scrolling list or grid. Drawing order alone did not put its empty regions in the pointer hit path, allowing covered posters to receive touches. The measured header column, including status padding, active filters and task progress, now has a pointer handler. It intercepts empty regions without adding a no-op accessibility action. Child buttons retain their own gesture handlers.

The Library title and count expose a content-width button that opens settings/overview. Device checks verified that the title opens Overview while the adjacent empty space keeps Library visible. A Robolectric MotionEvent experiment could not reliably activate the narrow title and was excluded from the source deliverable.

The remaining title-row space is inert while continuing to block covered content. The maintainer confirmed stable operation on the device after the touch-area adjustment.

Version 0.3.8.6 uses version code 130.
