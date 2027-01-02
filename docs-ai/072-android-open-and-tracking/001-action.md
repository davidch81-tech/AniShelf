# 072 — Android opening and tracking refinements: Action Log

## Outcome (2027-01-02)

The Open sheet now puts wide community and official-site rows before a four-column Watch and Search grid. YouTube and bilibili lead regional providers. Common brand assets are bundled; other provider icons use small cached requests and a visible placeholder. JustWatch attribution and the possible TMDB follow-up remain below the grid. The saved country override belongs to Metadata and Images; spoiler protection belongs to Library and Tracking.

TMDB supplies availability and provider names, but its watch-provider response does not include per-provider title URLs. `JustWatchClient` obtains those URLs from the public consumer GraphQL endpoint and requires exactly one result with the expected TMDB ID and MOVIE/SHOW namespace. Results are cached by identity and country; a bounded lookup cannot block a provider indefinitely. Known services accept only official HTTPS hosts, prefer installed apps, and fall back to official title/search/home pages. An exact URL must survive the app-not-installed path rather than degrading to the app's home screen.

VidHub's documented third-party integration describes playback of an existing media URL, not title search. The maintainer completed physical-device testing and accepted copying the title, opening VidHub, and pasting into its top-right search. The ineffective standard search-intent experiment was removed. No accessibility service, screen-recognition permission, or auxiliary-click mechanism is included.

Library cards previously counted only the entry's base season, so a series tracked in season 10 could display zero against the whole-series total. `observeEntries` now uses `activeWatchSeason` and the same bounded seasonal count as detail. The display projection leaves stored legacy prefixes and total episode metadata intact. A concurrent compatible catalog refresh is accepted as success instead of a season identity conflict; actual identity conflicts still fail.

Episode gestures intentionally differ by layout: list panels reveal all actions, still panels reveal only the caption, and numeric tiles have no panel and use long press for watched state. List/still panels now include new/view-note navigation. Watched episode overviews expand by default; unwatched overviews follow the spoiler preference. Active library criteria and Clear remain visible after dismissing the filter sheet. The [behavior baseline](../../android/docs/behavior-baseline.md) records these changes.

## Evidence and regression anchors

- The maintainer confirmed the VidHub clipboard workflow on the physical phone. `VidHubLinksTest` protects exact title copying, installed-app launch, and the absent-app product-page fallback.
- A live JustWatch query for TV TMDB 278196 returned direct Disney+, Netflix, Amazon, Hulu Japan, and FOD URLs. This establishes availability for that observed title and region only. Later live queries also returned Crunchyroll affiliate redirects; [002](002-direct-link-corrections.md) records the unwrap and provider-name corrections. [003](003-distinct-channel-links.md) records the later restriction that a Prime or Apple fallback must not take another channel or store offer. `JustWatchClientTest` protects exact identity, namespace, ambiguity rejection, country-separated caching, and Crunchyroll redirect unwrapping. `StreamingLinksTest` checks official-host validation, Amazon classification, service-name matching, and preserves the title URL when the app is absent.
- `WorkIdentityTest.libraryAndDetailFollowTheSameSeasonIncludingLegacyProgressAndNewMarks` covers season-10 progress without rewriting the 460-episode series total. `pickerAcceptsTheSameCatalogSavedByAConcurrentRefresh` covers the catalog race.
- Earlier validation builds were visually checked for the four-column provider grid, community ordering, numeric/still interactions, notes, active-filter feedback, and the region setting. Native overseas streaming-app launches were simulated in unit tests; no installed overseas app was available for physical-device verification.

## Open issues

- The anonymous JustWatch consumer endpoint is not a supported partner API and may change. Lookup failure keeps the official provider fallback, or the TMDB watch page for unmapped providers. Some providers require manual search and receive the copied title.
- Exact JustWatch matching is at series/movie scope. It does not promise a season- or episode-specific streaming URL, and subscriptions or territorial restrictions still apply.
- Public screenshots in `../anishelf-site` may need a follow-up when these Android interactions are documented there; website edits are outside this PR.
