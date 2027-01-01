# 070 — Android search and discovery: Action log

**Status** — In progress. The current Android validation build is 0.3.4.18 (version code 119).

## Timeline

| Date | Change | Ref |
| --- | --- | --- |
| 2026-12-31 | Inspected Android search at the merged baseline and wrote the [plan](000-plan.md). | `f146d5b2` |
| 2026-12-31 | Removed both two-character gates and added a Library action on TMDb failure. | Local search branch |
| 2026-12-31 | Integrated the search bar, compact controls, suggestions, query history and animation filtering. | [Decision record](002-contained-search.md) |

## Outcome

The Android Search route and launcher shortcut now open the same contained Material 3 search field. Expanding it shows the source, type and applicable language controls alongside suggestions. The back arrow collapses suggestions while editing and returns to the previous screen when collapsed. Submit from the keyboard, search icon or full-results action to see grouped results. The movie add action and the whole-series or season picker remain available.

- The source defaults to Settings. The type menu offers all animation, TV animation and animated movies. Chinese, Japanese and English localize TMDb results. The language choice is scoped to the current search session.
- Matching history appears immediately. Each source retains ten distinct submitted terms and displays up to three matches. The clear action removes that source's history. Local suggestions open existing entries. Remote suggestions submit the selected title. The suggestion list shows up to six works.
- A trimmed nonempty query such as `K` or `86` triggers local matching or a debounced TMDb request. The 350 ms delay, HTTP cancellation and request identity check prevent obsolete results from replacing the current list. A failed search can retry or reuse the same query and type in Library.
- TMDb suggestions and results accept only animation genre ID 16 on TV and movie records, across locales and English fallback. A dedicated endpoint supplies the media type when omitted. A mixed first page with zero eligible titles can advance up to page three. The first eligible page supplies the list.
- Library search filters known genre labels and keeps unclassified imports or seasons searchable until metadata arrives. TV and movie badges use separate ID namespaces. Query history and that identity correction moved forward from slice three because suggestions and type switching depend on them.

## Verification

- JDK 17 and Android SDK 35 built a signed Debug APK with application ID `dev.davidhua.anishelf`. The certificate matches Android 0.3.0. The version code increased from 97 to 98.
- All 161 JVM and Robolectric tests passed. Debug lint reported 0 errors and 32 warnings, matching the 0.3.0 warning count. The six cases in `SearchHubTest` cover mixed and typed TMDb fixtures, short queries, page and language fallback, cancellation, local genre matching, and history limits. HTTP tests use intercepted responses.
- A separate Robolectric rendering check at 360 dp showed the collapsed search field and recent queries, expanded missing-key state, Library suggestions for `K`, and grouped results after submission.

## Android 0.3.2

The source tabs stay above the search field. Search results show available overviews and use smaller list posters. Collected works expose a library management action with explicit confirmation for whole-work or saved-season removal. See [search collection management](003-search-collection-management.md) for the removal and artwork contracts.

Clean Debug assembly and all 162 tests passed. Lint reported 0 errors and 32 warnings. The search test covers selected-season deletion and preservation of an unrelated movie with the same numeric TMDb ID. The APK uses version code 99 and the same signing certificate as 0.3.0. Device interaction and live image-load timings were not measured.

## Android 0.3.3

A series saved as individual seasons shows a primary Continue Adding action that opens the season picker directly. The picker marks already saved seasons and offers the remaining seasons and whole-series entry. The secondary Manage action opens the removal options. The poster check indicates a saved whole work.

The signed 0.3.3 debug APK uses version code 100. Clean assembly and all 162 automated tests passed.

## Android 0.3.4

The blank TMDb search page now shows [weekly animation shelves](004-weekly-animation.md) with an on-by-default Settings switch. The result lists reuse the language and type filters and cache each shelf independently.

Signed Debug assembly and all 164 JVM and Robolectric tests passed. Lint reported 0 errors and 32 warnings. Tests exercised fixture-based ranking, animation eligibility, locale parameters, cache reuse and offline retention. The live weekly feed and device rendering remain unverified.

## Android 0.3.4.1

The expanded search field shows history and suggestions. The collapsed blank TMDb view still shows the weekly shelves. Recent Search and Weekly Trending Animation use the same heading style, with a divider when both sections are visible.

Continue Adding and Manage open the same sheet in their respective modes. The add mode preserves single-season and whole-series actions. The management mode allows selecting multiple separately saved seasons and confirming their deletion together. Whole-work removal remains a separate confirmed action. A library entry with no TMDb identity still opens the local management view.

Clean signed Debug assembly, version code 102, and all 164 automated tests passed. Lint reported 0 errors and 32 warnings. The updated interactions remain unverified on a physical device.

## Android 0.3.4.2

A single Manage action opens [the season list](005-season-management-and-preview.md). Add and confirmed removal happen from the season rows. The same preview opens from weekly posters and keyword results, with artwork and production credits.

Signed Debug assembly and all 166 tests passed. Lint reported 0 errors and 32 warnings. Regression tests covered retained season data during splitting and the localized TMDb preview response. Live TMDb data and the updated interactions remain unverified on a physical device.

## Android 0.3.4.3

The preview artwork reaches the sheet edges and the drag handle overlays the top center. Production information follows the title. The synopsis initially shows three lines, with expansion available for longer text. Original work, writing, and direction have separate labels and credited portraits. Cast cards pair the actor with the credited role. Preview credit selection preserves each priority role before applying per-role limits.

The signed APK uses version code 104 and passed all 167 automated tests. Lint reported 0 errors and 32 warnings. A 360 dp Robolectric rendering check with fixture artwork verified the header, handle overlay, and collapsed synopsis. Physical-device presentation and live artwork remain unverified.

## Android 0.3.4.4

The search preview removes the trailing TMDb voice marker from displayed character names and places Manage on the right. The centered handle remains a fixed drag target when the contents are scrolled. Content gestures scroll the list until a downward finger drag reaches the top. Remaining movement then travels to the sheet in the same gesture. A simulated touch sequence verified content scrolling, direct handle dragging, and the continuous handoff.

The signed Debug APK uses version code 105. All 169 automated tests passed. Lint reported 0 errors and 32 warnings. Physical-device gesture feel remains unverified.

## Android 0.3.4.5

A preview gesture that begins while the content is scrolled can only bring the content back to its top. A new downward gesture starting there pulls the sheet. The handle target still moves the sheet directly. Library search rows without a synopsis align their title and progress as a vertically centered, start-aligned group.

Clean signed Debug assembly and all 169 automated tests passed. Simulated touch verification covered the first swipe reaching the top, the second swipe moving the sheet, and direct handle dragging. Physical-device gesture feel remains unverified.

## Android 0.3.4.6

Library search results and suggestions open the existing entry detail screen on tap. The separate Manage action on result cards still opens collection management. TMDb results and weekly posters use the shared preview.

Clean signed Debug assembly and all 169 automated tests passed. The APK uses version code 107. Physical-device navigation remains unverified.

## Android 0.3.4.7

The work preview places the primary collection action to the right of the title and places cast and voice credits before production staff.

Clean signed Debug assembly and all 169 automated tests passed. The APK uses version code 108. Physical-device layout remains unverified.

## Android 0.3.4.8

The work preview includes the localized genre names under the title and omits the generic Animation genre. Cached genre names can appear while online details load. Format labels read Series or Movie. A full-width link-styled button with a trailing arrow opens the existing in-app Library detail.

Clean signed Debug assembly and all 169 automated tests passed. The APK uses version code 109. A fixture checks that animation is filtered while comedy and action survive. Physical-device layout remains unverified.

## Android 0.3.4.9

Weekly TV and movie charts now use bounded pagination, preserving ranked order and deduplicating repeated titles. Each shelf can show up to twelve animated works. The previous one-page cache remains visible while refreshing. A later-page failure keeps available titles and allows retry.

Clean signed Debug assembly and all 171 automated tests passed. The APK uses version code 110. Fixture coverage checked pagination, ranking across duplicates, and later-page failure. Live pagination remains unverified.

### PR review

A repeated response page is treated as an incomplete refresh, so the previous cache remains useful and retry stays available. Collection writes and backup restore prefer TMDb identity over title equality. Same-title versions remain separate, including when the remaining seasons are materialized from a whole work. An existing season's recorded progress stays authoritative during the split.

The reviewed revision passed a clean Debug build, 173 automated tests, and Debug Lint with 0 errors and 32 warnings. Live TMDb pagination and device regressions remain unverified.

## Android 0.3.4.10

Search and collection management use the matched TMDb media type and ID across rematches and backup restore. Whole-work removal checks the confirmed entries inside the transaction. Splitting a series keeps specials backed only by restored progress or cached episodes. See [Rematched works and specials](006-rematches-and-specials.md).

Two regression tests reproduced the previous failures. The clean Debug build passed all 176 tests. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.9. An upgrade on a physical device remains unverified.

## Android 0.3.4.11

Backup restore keeps a same-title remake separate from an older unlinked work. The season picker passes the full catalog to removal, including specials known only to TMDb. Suggestions and weekly posters respect the matched type and whole-work status. See [Backup editions and season catalogs](007-backup-editions-and-season-catalogs.md).

Four regression cases reproduced the original failures. Coverage also includes both import orders, separate batches, repeat imports and undated legacy records. The clean Debug build passed 181 tests with no skips. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.10. Live TMDb and physical-device checks remain open.

## Android 0.3.4.12

Removing one season now transfers other seasons' user records before deletion. Retained seasons open at the correct season offline, and confirmed reminders move to their retained IDs. Adding a sibling season uses its own artwork and premiere date. Matching and restore protect conflicting editions. See [Season data and conflicting identities](008-season-data-and-conflicting-identities.md).

All six new regression tests failed before the fixes and passed afterward. The clean Debug build passed 187 tests with no skips. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.11. Robolectric verified alarm replacement and lead time. Physical-device delivery and live TMDb checks remain open.

## Android 0.3.4.13

Removing a local-only season now preserves other seasons' edits under independent IDs. Restore checks years and season IDs across separate imports. Splits and refreshes fill missing season metadata and episode dates from compatible caches. Refresh replaces a recognizable parent poster and avoids copying the series episode total into a season. See the [review checklist](009-season-restore-and-cache-coverage.md).

Five regression tests reproduced the five reported failures on 0.3.4.12. An additional test covers a season ID available only in the cached directory. The clean Debug build passed 193 tests with no skips. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.12. Live TMDb data and physical-device alarm delivery still require verification.

## Android 0.3.4.14

Restore assigns each backup row a separate destination and uses episode data to distinguish otherwise ambiguous local records. A conflicting refresh preserves the saved season identity. Removing one season clears sibling edits for that season and keeps work notes when removing specials. A conflicting split rolls back. A compatible split fills missing season fields on existing entries. Artwork refresh checks the prior directory, and alarm replacement handles same-day schedule changes and the daily fallback independently.

Eight tests reproduced the reported defects on 0.3.4.13. Three further tests cover reversing a backup distinguished by episode edits, removing specials and replacing a parent premiere year. The [combined-operation checklist](009-season-restore-and-cache-coverage.md#combined-operations-added-in-03414) records these scenarios.

The clean Debug build passed 204 tests with no skips. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.13. Robolectric checked the scheduled trigger and daily fallback. Device delivery and live TMDb remain open.

## Android 0.3.4.15

Before removing a linked season, validate the selected season's identity against the saved rows inside the removal transaction. A saved original with a remake's TMDb link stays intact when the available season or parent year conflicts. The regression tests check that the original row, its notes and favorites, and sibling watch records survive the rejected removal. A compatible season with a parent-year fallback remains removable.

The removal regression reproduced on 0.3.4.14. The 0.3.4.15 clean Debug build passed all 206 tests. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.14. Verification used fixture data and did not include a device or live TMDb.

## Android 0.3.4.16

Use the same version validation before direct removal and before splitting a whole series. Compare whole-work premiere years, or compare the selected season's identity and date when the saved row represents a season. Split validation includes sibling records whose cross-season data might be removed. The regression exercises both actions with an old whole-series backup linked to a remake and checks that notes, bookmarks, watch marks and progress survive. A matching whole-series premiere remains removable.

The clean Debug build passed 208 tests. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.15. Verification used fixtures without live TMDb or a physical device.

## Android 0.3.4.17

[Work identity and data ownership](010-work-identity.md) replaces title-based restore and independent year checks with a shared typed identity. Match, add, refresh, restore and split validate the scope and available dates and season IDs. TV management waits for a verified parent year before changing saved entries. A new undated title can still be added. Removal rechecks the confirmed rows before changing user data.

Five targeted scenarios failed against the previous logic. The updated tests include a release-date-only original, an occupied rematch target, stale confirmation, repeated legacy restores, and splitting and restoring a remake alongside the original. A clean Debug build passed all 219 tests with no skips. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.16. Live TMDb and device testing remain open.

Resolved in [010](010-work-identity.md) — repeating the same undated import no longer selects a namesake or creates another copy, and rematching cannot reuse the previous season ID with a different parent. Changed unlinked snapshots can intentionally remain separate.

## Android 0.3.4.18

[Confirmed removals and split progress](011-confirmed-removals.md) addresses four P1 regressions. Whole removal and season splitting share the same identity checks in the sheet and the write transaction.

- Search retains the full premiere or release date. A same-year date conflict blocks both actions. Linked movie removal also needs a verified release date.
- The season picker can display placeholders. Removal requires real TMDb evidence for each affected season. An incomplete directory cannot authorize replacing or deleting a whole series.
- The transaction rereads the complete typed TMDb group. Adding a sibling or changing an identity after confirmation requires a fresh confirmation.
- Splitting keeps the larger progress prefix from the whole and standalone season, preserving newer watched and unwatched edits.

All four regression cases failed on 0.3.4.17. The clean offline Debug build passed 224 tests with no skips, including a movie date round trip. Debug Lint reported 0 errors and 32 warnings. The APK signature matches 0.3.4.17. Verification used local TMDb fixtures. Live and device checks remain open.

### PR review

A legacy row stored as a movie but linked to a TMDb TV series occupies the whole-TV scope and shows whole-work removal. Catalog completeness now follows that scope, so an empty directory cannot delete the row even when the first air date matches. Splitting remains unavailable for movie-typed rows. The regression failed on 0.3.4.18. Debug unit tests passed 226 cases with no skips. Debug Lint reported 0 errors.

## Known issues

- **P2** · Loading episodes on demand can still cache a remake's episode list on a mislinked original even after metadata enrichment rejects the conflicting edition.
- **P2** · Season rematching can reject multiple same-title candidates before checking whether the saved season ID or air date would disambiguate them.
- **P2** · Splitting a series can restore an older reminder time if both times for the same episode are on the same day and still in the future.

## Open work

The remaining [plan](000-plan.md#implementation-order-and-acceptance) covers recently viewed works, richer watch-state badges on keyword results. Live TMDb results, physical-device keyboard and back behavior, large fonts and an in-place device upgrade still need verification.
