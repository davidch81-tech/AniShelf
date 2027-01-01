# 070.008 — Season data and conflicting identities

Identity rules superseded by [010 — Work identity and data ownership](010-work-identity.md).

## Removing one season

The episode browser can change seasons while retaining the original entry ID. An S2 note written from S1 therefore belongs to S1 in Room. Deleting S1 used to erase that note along with its watch records and favorites. `retainOtherSeasons` moves records by their actual season before deleting the source in the same transaction. An existing target keeps its explicit progress. Episode edits use their timestamps to resolve collisions.

A whole-series split retains the catalog. Removing an individual season retains other seasons backed by user records, including specials, without collecting unrelated seasons from background preloads. The removed season's own review stays out of the transfer.

## Offline navigation and reminders

A stale, nonempty directory could make the episode browser default to an earlier season. The split saves the merged directory and `episodeSeasons` includes the entry's own number even with a stale cache.

An alarm requires a TMDb premiere date and a matching cached TVmaze time. The split filters the cache by season and derives the next confirmed time. After commit, `ReminderScheduler.replaceEntries` cancels the old IDs and schedules affected entries with their lead times and mute preferences. It avoids a network refresh.

## Metadata and ambiguous matches

Managing another season starts with the series identity. TV details supply the parent poster and premiere year. The selected season's poster and air date take priority when present.

The automatic matcher used to accept an exact title even decades apart. Whole-work candidates must now fall within one year when both years are known. Season entries can match older parent shows. The write transaction checks whether another entry already owns the target identity.

Restore checks years before treating a shared TMDb identity as conclusive. For conflicting years in a backup, an existing link with the matching year can stay. With no established match, both editions remain separate and unlinked until they can be matched safely. This cannot recover records already lost in an earlier deletion or merged backup.

## Evidence

`SearchIntegrityTest` reproduced six failures before the fix. It exercises cross-season records, stale catalogs, alarm replacement with Robolectric, target metadata, automatic matching and repeated imports in opposite orders. Device alarm delivery and live TMDb responses require separate verification.
