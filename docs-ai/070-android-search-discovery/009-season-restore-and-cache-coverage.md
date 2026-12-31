# 070.009 — Season restore and cache coverage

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
