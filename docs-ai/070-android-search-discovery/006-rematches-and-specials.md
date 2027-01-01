# 070.006 — Rematched works and specials

Identity rules superseded by [010 — Work identity and data ownership](010-work-identity.md).

## Collection identity

`rematchTmdb` can change a work's TMDb media type while preserving its local tracking format. TV and movie IDs can overlap. Search, Manage and Add therefore use the pair of `mediaType` and `tmdbId`. An unlinked entry keeps its local classification. A movie match has no TV season actions. A local movie rematched to TV retains whole-work management because its tracking format cannot be split safely.

`removeSearchEntries` checks the confirmed records again inside the Room transaction. A changed match or season rolls back the batch. Splitting a series only reads and reuses TV records. Backups preserve the matched media type in the TMDb details URL. Restore uses the URL type when the linked ID agrees with the imported ID. Backups without that evidence fall back to the local type.

## Season zero

The season picker lists regular seasons. A restored progress baseline or cached episode can be the only evidence of specials. Both now contribute to the retained seasons even if the catalog omits season zero. A work note at (0, 0) alone cannot create a specials entry.

## Evidence

Before the fix, adding a TV work returned a rematched movie's row ID and removing the only regular season dropped a restored two-episode specials baseline. `SearchHubTest` covers both cases, a same-title backup round trip, rollback after a rematch, cached specials and work-note retention.
