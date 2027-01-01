# 071 — Android episode gestures and progress

## Outcome

- The viewport owns the long-press drag. Keeping pointer handling at this level lets selection continue as lazy items leave composition. Selection adds every result between consecutive hits. The selected set survives release and supports individual toggles. All layouts use the same long-press entry point.
- Rows have one physical left reveal direction. The open row is tracked by episode number within the active season and filter. Watch and favorite writes run from button taps. Number tiles reserve room for two touch targets.
- Initial episode positioning uses the first gap from `SeasonWatch` and runs once per browser entry. A completed season uses its last available episode. Adjacent-season browsing and return from an individual episode retain their existing scroll rules.
- The Watching widget opens the active season with work detail on Back. The dedicated widget mark action still uses its existing gap and completion checks. The watched total includes nonconsecutive marks. The next episode is calculated independently.

## Validation

The debug APK built successfully and all 230 unit tests passed.

`EpisodeBrowserTest` covers sequential progress, skipped episodes, completion, partial caches, and a linked season whose metadata has yet to load. `WidgetDataTest` and `WidgetRegressionTest` cover the count and gap labels, the active season, and intent identity. No Android device or emulator was connected for manual gesture and launcher validation.
