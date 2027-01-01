# 070.011 — Confirmed removals and split progress

This amends the removal and progress rules in [010](010-work-identity.md). The Room schema and backup format remain unchanged.

## Evidence for removal

Search and Trending carry the full premiere or release date into new whole entries. A season keeps its own air date. For linked entries, management fetches the parent details and checks the full date against the available local evidence. Two dates in the same year can identify different editions. A missing or invalid remote date blocks removal. A single explicitly selected unlinked row still works offline.

The season picker may fill gaps for display. Only the directory returned by TMDb can authorize a removal. Check each saved standalone season against a real season ID or full air date. Require overlapping evidence when the library already knows an ID or date. A regular season cannot predate its parent. Specials can. Catalog completeness follows the whole-TV identity scope, including a legacy row whose local type is still movie after a rematch. Both whole-work actions then require a nonempty directory, contiguous regular seasons consistent with the reported count, and coverage of cached regular seasons. Splitting into seasons remains limited to series and season rows.

The sheet and the Room transaction call `WorkIdentity.acceptsCollection`. Inside the transaction, `confirmedRemovalGroup` reads every row for the media type and TMDb ID again. Compare local IDs and identities with the confirmation before touching sibling records. If any row changed identity, appeared or disappeared, cancel the operation. Progress-only edits still come from the current rows.

## Retained progress

An existing standalone season may hold a smaller progress prefix than its parent. Keep the largest prefix across both records, including their season maps. Update the retained map when it would mask the new value. Keep unrelated seasons intact and resolve explicit watched and unwatched records by timestamp.

## Regression checklist

Run `SearchIntegrityTest`, `SearchHubTest` and `WorkIdentityTest` alongside the [identity checklist](010-work-identity.md#regression-checklist).

| Scenario | Expected result |
| --- | --- |
| Same TMDb ID, January and October premieres in the same year | Reject whole removal and splitting. Preserve notes, progress and favorites. Reject mismatched movie dates too. |
| Count only, missing season, or picker placeholder | Block destructive actions without changing stored rows. A complete matching directory permits a retry. |
| Add a sibling or change a row identity after confirmation | Abort before writing even if the new identity agrees with TMDb. Ignore other media types with the same number. |
| Remove season two with nine episodes watched on the series and two on season one | Keep nine, retain a higher standalone prefix on another season and honor newer explicit episode edits in both directions. |
