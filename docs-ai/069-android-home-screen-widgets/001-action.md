# 069 — Android home-screen widgets

The integration starts from Android main after the launcher-shortcut PR. It retains the existing episode catalog retry, season cache and share-caption fixes. The integration uses the application ID and build number of the widget test build so it can be compared with earlier signed test builds.

Widget updates use Room data and cached media. The media job fetches missing artwork and metadata outside the broadcast receiver. Keep tap identity tied to the widget instance and item. Watch actions revalidate the episode in a database transaction before modifying progress.

A long note uses its own native collection with the footer outside the list. The earlier prototype reused weighted static rows inside the collection. At 356 × 172 dp and xhdpi it allocated 13 px of text space for a 41 px line. Rows now measure their full text, including headings, dialogue and timestamped lines. Both collection adapters use the same row resource. The settings preview shows the first page and lets the settings screen own the drag gesture.

The Android 35 host test checks complete first-page text, dragging to the end, returning to the beginning, and independent scrolling between notes. Xiaomi launcher gestures and service binding on older Android versions need device verification.
