# 063 — Independent episode tracking on Android

## Timeline

| Date | Change | Ref |
| --- | --- | --- |
| 2026-12-27 | Isolated the Android 0.1.29 source with its lint fix and implemented sparse viewing history. | Base `d8eba63c` |

## Outcome

Room 18 adds `episode_watch`. Historical `currentEpisode` and `seasonProgressJson` values supply a default prefix for each season. An explicit negative row opens a gap inside that prefix. An explicit positive row records a jump. Leaving the defaults intact lets old libraries open without fetching metadata or expanding every historical episode into a row. Season zero belongs to specials.

Use `EntryEntity.watchFor` on the original Room entry when resolving an episode. `observeEntries` projects the primary season count into list models for existing library consumers. Reading that count back as a prefix would invent viewing history. Both detail screens use `observeEntry` with the episode rows.

`markEpisodes` records changed rows in a transaction. The current batch stores before/after pairs. Undo compares the complete after row including its edit timestamp so a newer mark survives. A range requires explicit confirmation and every intervening number must be loaded. Partial metadata can be refreshed without discarding separately loaded specials.

The episode list is a full-screen destination between the work and episode detail routes. The season summary, layout and filters stay above a single scrolling list or grid. Saveable filters and a numeric scroll anchor preserve context when navigating back from episode details. The global layout preference lives in `Prefs`. The debug gallery now shows a read-only progress indicator as well.

## Backup boundaries

JSON includes the original prefixes and timestamped overrides. Android-created mallib archives already have an `AndroidLibrary.json` companion, so Android can recover both layers. Apple database consumers receive the contiguous prefix ending at the first unwatched episode. A round trip through software that discards the companion can lose sparse marks.

## Evidence

`EpisodeWatchTest` checks the legacy fallback, independent marks, undo after a later edit and backup representations. `EpisodeBrowserTest` covers range boundaries, search, filtering, and cached specials. A temporary SQLite fixture created from the generated Room 17 schema retained its original entries, favorites and notes after executing the migration SQL. Table columns, foreign keys and indexes matched the generated Room 18 schema.

## Open issues

The device smoke test covered opening the list, scrolling, opening an episode, and returning through both routes with filter and scroll state retained. Screen reader actions, the undo affordance and preference persistence still need device coverage. The Room upgrade is forward-only.
