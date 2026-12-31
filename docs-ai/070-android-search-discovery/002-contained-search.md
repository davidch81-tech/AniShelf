# 070.002 — Contained search and animation eligibility

## Decision

Search suggestions and full results share a request and a single animation filter. TMDb multi-search includes people and live action. Even a TV-only or movie-only endpoint covers many genres. The Android search hub therefore accepts TV and movie hits only when their `genre_ids` contain animation ID `16`. A missing genre list cannot establish eligibility. The same rule applies to English fallback. The language selector controls response localization, so animation from any country can qualify.

Use the dedicated TV and movie endpoints for a selected type. They can omit `media_type`, so the endpoint supplies it. The combined endpoint requires an explicit TV or movie type. To avoid losing a short title behind a full page of unrelated hits, check up to three pages per language, stopping at the first page with eligible results or the final page. This bounds traffic at the cost of incomplete coverage for broad keywords. Existing import reconciliation continues through `searchMulti` so it can resolve previously imported titles.

Library entries carry localized genre names. Filter known genres locally and include unclassified entries during metadata backfill. Hiding these entries would make newly added seasons and offline imports unreachable through search. A TV series and movie may share a numeric ID, so added badges use the pair of media type and TMDb ID.

## Interaction

`SearchHubBar` owns the Material 3 search field and expansion. Source and type controls stay accessible while typing. The language menu appears in TMDb mode, starts from Settings, and applies within this search session. The active query and type survive switching to Library after an error.

`SearchHubViewModel` associates each emission with the normalized input and retry counter. Edits cancel the previous flow and OkHttp call. Suggestions and submitted results reuse that response when the input is unchanged. Query history stores up to ten explicit submissions per source on the device. Typing alone leaves history untouched. Clearing affects the active source.

## Evidence and follow-up

See [Action](001-action.md#verification) for the validation scope. Live coverage for ambiguous titles depends on TMDb search rank and genre tagging. Recently viewed works and weekly discovery remain later slices of the [plan](000-plan.md).
