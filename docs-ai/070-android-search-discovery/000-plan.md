# 070 — Android search and discovery

| | |
| --- | --- |
| **Status** | In progress ([action record](001-action.md)) |
| **Anchor date** | 2026-12-31 |
| **Baseline** | Android main at `f146d5b2` |
| **Related** | [Android Expressive theme](../061-android-expressive-theme/000-plan.md), [launcher shortcuts](../068-android-launcher-shortcuts/000-plan.md) |

## Scope

Turn Android Search into a useful destination before and after typing. Use a Material 3 Expressive contained search field as the top app bar, with compact TMDb and Library controls. Add title type and TMDb display language controls. The search redesign excludes manual work creation, personalized recommendations, and changes to iOS.

The existing Android hub already groups remote TV and movies, displays posters and release years, supports local search, and adds whole titles or individual seasons. Settings already define the default source and search language. Reuse those behaviors and settings as starting points.

## Screen states

| State | Content and action |
| --- | --- |
| Blank | Recent submitted searches and recently opened works. In TMDb mode, show weekly animation trends. |
| Editing | Show matching history immediately and debounced title suggestions from the selected source. Accept trimmed one-character titles such as `K` and two-character titles such as `86`. |
| Loading | Show progress for the requested source without presenting stale hits as current. |
| Results | Group by TV and movie where relevant. Show poster, title, year, type, collection status and an existing add action. |
| No results | Offer a query adjustment, type reset, and a TMDb language change where applicable. |
| Missing key | Open existing TMDb configuration. Library search and local history remain available. |
| Network failure | Retry the same remote request or switch to Library with the current query. A cached trend shelf can remain available with its last update time. |

## Search and library contracts

- Use a request key consisting of the trimmed query, source, type and display language. Debounce edits and cancel superseded work. Submission, selecting a recent query or choosing a suggestion are explicit actions. Late responses must never replace a newer request.
- Keep recent searches and recent works local, bounded and deduplicated. Record submitted queries and works explicitly opened by the user. Keep query-history clearing separate from recent works. Use existing preferences infrastructure without a library schema migration.
- Reuse `SearchHit`, `PosterImage`, `SearchHubViewModel` and the existing movie/season add flow. An existing collected entry opens its native detail screen. For an uncollected work, reuse the search add flow and provide a lightweight preview if the existing route cannot render it.
- Match TMDb collection membership by media type and ID so overlapping TV and movie IDs remain distinct. Show real watch state for a whole work and preserve partial-season state and the add action for remaining seasons. Derive both from live library data. Imported entries lacking a TMDb identity need a separate, conservative compatibility rule.
- Home-screen shortcuts and the normal Search entry point share the same route. Preserve keyboard/back behavior, focus, large-text layouts, and touch targets.
- Apply the [animation eligibility rules](002-contained-search.md) to search suggestions and results. Cover multi-search, dedicated endpoints, localized results, and fallback.

## Discovery data

- Start with global **Weekly Trending Animation**. Fetch `/trending/tv/week` and `/trending/movie/week`. Filter each response to entries whose `genre_ids` include `16`, preserve each endpoint's order, and display the two groups under All. TV and movie filters show the corresponding group. The result is the animation subset of the returned TMDb charts. Display however many matches TMDb supplies.
- Search language localizes TMDb responses. It is independent of original language. A Japanese-animation filter can later apply `original_language == "ja"` to the trend subset without changing its date window.
- Cache per media type, time window and display language for six hours. Retain the last successful data per key on refresh failure, show its update time, and keep fresh, stale, empty and failed states distinct. A TV failure must leave available movie data visible.
- A future **Popular Japanese Animation** shelf may use `/discover/tv?with_genres=16&with_original_language=ja&sort_by=popularity.desc`. TMDb Discover orders by overall popularity. Seasonal shelves need their own explicit air-date bounds. Daily trends, additional shelves and a larger browse destination can follow the weekly MVP.

## Implementation order and acceptance

1. Fix short-query eligibility and preserve the existing search flow. Verify blank and whitespace-only queries, `K`, `86`, cancellation and local search.
2. Integrate the contained search bar, source/type/language state and suggestions. Verify request changes, keyboard and back behavior, missing key, no results and retry.
3. Add recents and typed library membership. Verify clearing, process restart, movie/TV ID collisions, part-season collections and library updates while the search screen is visible.
4. Add weekly trends and cache. Verify genre filtering and endpoint order, partial failures, a missing API key, fresh/stale transitions, offline restart and returning from add or detail.
5. Run affected Android unit tests, lint and assemble. Verify phone, large text and keyboard behavior on an emulator or device when available.

Sources: [TMDb popularity and trending](https://developer.themoviedb.org/docs/popularity-and-trending), [Trending TV](https://developer.themoviedb.org/reference/trending-tv), [Trending Movies](https://developer.themoviedb.org/reference/trending-movies), [Discover TV](https://developer.themoviedb.org/reference/discover-tv).

## Amendments

- 2026-12-31 — [Contained search and animation eligibility](002-contained-search.md) records the Android 0.3.1 search rules, request cancellation, and local history.

- 2026-12-31 — [Search collection management](003-search-collection-management.md) records removal scopes, poster sizing, and overview display.

- 2026-12-31 — [Weekly animation shelves](004-weekly-animation.md) records weekly trends, cache behavior, and the Settings switch.

- 2026-12-31 — [Season management and search preview](005-season-management-and-preview.md) replaces the separate management modes and documents season splitting.

- 2027-01-01 — [Rematched works and specials](006-rematches-and-specials.md) defines collection identity after a rematch and how a split recognizes season zero.

- 2027-01-01 — [Backup editions and season catalogs](007-backup-editions-and-season-catalogs.md) covers incomplete identifiers, remote-only specials and consistent search labels.

- 2027-01-01 — [Season data and conflicting identities](008-season-data-and-conflicting-identities.md) covers cross-season edits, offline navigation, alarms, artwork and ambiguous TMDb matches.

- 2027-01-01 — [Season restore and cache coverage](009-season-restore-and-cache-coverage.md) records local removal, repeated imports and the regression checklist.

- 2027-01-01 — [Work identity and data ownership](010-work-identity.md) unifies rematch, refresh, backup and season operations.

- 2027-01-01 — [Confirmed removals and split progress](011-confirmed-removals.md) uses the same evidence for whole-work removal and season splitting.
