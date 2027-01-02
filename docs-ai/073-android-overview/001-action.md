# 073 — Android viewing overview and attribution

## Outcome on 2027-01-03

The overview observes raw Room entries, episode overrides and notebook rows. Library cards project one active season into currentEpisode, so reusing that stream here would double count some overrides and lose the original prefix. A work marked complete contributes to the completion rate even when episode progress is unknown. The trend counts dated completions through today. Edit timestamps would move past viewings into the month of a correction or import. Episode estimates prefer cached individual runtimes, then the work runtime. Completed films add runtime only. Historical replays are not reconstructed.

About reuses the launcher's Android 13 monochrome vector, scaled from the 108 dp canvas to the 72 dp viewport. The legacy PNGs and adaptive color layers retain the original art. The only external service logo on this page is the [official TMDB short SVG](https://www.themoviedb.org/about/logos-attribution). Release omits the component gallery. The variant runtime graph determines the third-party list, including the parent POM license for listenablefuture. Builds require the repository LICENSE one level above android and access to the POMs on first resolution.

## Evidence

LibraryStatsTest exercises sparse overrides, bounds, missing dates, preference overlap and leap day. LauncherMonochromeTest renders both API 35 adaptive resources at 4x and checks every nontransparent pixel against the circular safe zone. The same drawable was inspected using Android Studio's circle, squircle, rounded and square masks and at 48, 32 and 24 px. A Pixel Launcher on Android 17 showed the themed mark alongside Play Store and Chrome and retained the color artwork in Recents. Light and dark Compose captures use fixture data. The final overview was checked again on the device after the chart contrast and joined corners adjustments.

## Limits

The trend represents one completion date per currently completed entry. It does not count replays or time spent per day. Theme colors and masks depend on the launcher.
