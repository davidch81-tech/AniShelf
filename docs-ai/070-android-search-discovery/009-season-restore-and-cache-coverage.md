# 070.009 — Season restore and cache coverage

Identity rules superseded by [010 — Work identity and data ownership](010-work-identity.md).

## Decisions

Library management has a single local record when the work lacks a TMDb link. After validating the confirmed row inside the transaction, move other seasons' user records before deleting it. Create independent local rows because title equality alone cannot establish a shared edition. A season present only in preloaded metadata does not qualify.

During restore, compare the saved and incoming copies of the same season. Disagreeing season IDs or years more than one year apart indicate a conflict. Check the cached season ID when the saved row lacks one. Preserve an established link and store the other edition independently with its own season ID. Use that ID during repeat imports. Parent-series matching still allows a later season premiere.

When TMDb omits a season, fill its placeholder from the cached directory. Keep a known episode premiere date when combining dated and undated copies of the same episode. Validate the TVmaze time against the combined data before replacing reminders. Replace a recognizable series or sibling poster with the selected season's poster and preserve independent artwork.

## Review checklist

Run SearchIntegrityTest and SearchHubTest together, followed by the complete Android unit suite. For each change to removal, restore or refresh, trace both the Library and TMDb actions through the transaction and inspect the resulting records.

| Path | Cases to check | Expected result |
| --- | --- | --- |
| Remove one season | Linked, unlinked, whole series, existing sibling, same-title remake, specials and preload-only metadata | Other seasons retain their own edits. No edits move to an unrelated work. |
| Restore | One file, separate files, repeated and reversed imports, conflicting years, differing season IDs with the same year, ID known only from the directory | Distinct editions retain separate progress and notes. Repeat restore preserves row count. |
| Refresh and split | Partial directory before and after a forced refresh, missing episode list, existing and new season rows | Count, poster, release date and ID survive placeholders. A season never inherits the series episode total. |
| Alarm replacement | Standalone cache lacks the date, whole cache supplies it, no next-air fallback, muted entry, valid and mismatched network times | Only confirmed times are scheduled under retained IDs with their lead times. |
| Artwork | New addition, parent fallback, sibling fallback, independent poster | Display the target season artwork when replacing a fallback. Keep independent choices. |

Robolectric covers the database and scheduled alarm state. Verify notification delivery and live TMDb behavior separately on a device.

## Combined operations added in 0.3.4.14

Use the following sequences when reviewing the same paths. Inspect the database after each step and the exported records at the end.

| Sequence | Expected result |
| --- | --- |
| Restore two undated local seasons with the same title, export, reverse the records and restore twice | Each input uses a separate destination. Check row count, progress, episode notes and bookmarks, including a pair that differs only by episode edits. |
| Restore a season with an incorrect remake link, refresh the directory and details, then import the remake | Preserve the older year and avoid adopting the other edition's season ID. Check that a known parent premiere can still advance to the real season date. |
| Edit S2 and S3 from S1, remove S2 and then S1 | S2 stays removed. S3 keeps its edits. Removing specials keeps the work note at (0, 0). |
| Split a series into a saved season with a conflicting season ID | Abort the transaction, keep all records and explain the conflict. Repeat with a compatible placeholder and verify count, ID, date and poster on export. |
| Replace the sibling artwork and load the target poster in one refresh | Recognize a fallback from the previous directory and preserve independent selections. |
| Split with an expired and a future time for the same premiere | Only the future time reaches AlarmManager with the configured lead. Removing entry 1201 leaves the daily fallback scheduled. |

Legacy exports can lack stable identifiers. When multiple candidates remain, compare the saved episode data, date, review and progress. Use row order as the final tie-breaker. Identical legacy rows have no evidence to establish original ownership after independent edits.
