# 070.007 — Backup editions and season catalogs

Identity rules superseded by [010 — Work identity and data ownership](010-work-identity.md).

## Restoring same-title works

Search can add a remake alongside an older entry that lacks a TMDb ID. Restore previously matched either entry to the other's normalized title key whenever one ID was missing. In a clean library this collapsed two rows into one and could mix progress, ratings and notes.

Restore first looks for an exact TMDb identity. When a backup contains several editions under one title key, a linked work cannot claim an unlinked record by title. Unlinked records can use a separate key suffix. Later imports inspect the base key and its suffixes so reversing the order or repeating the import preserves both editions. For single-entry imports the legacy title fallback still works when a candidate is unambiguous and the known years agree.

## Preserving the full season catalog

`SearchSeasons.choices` contains the regular seasons offered for addition. `SearchSeasons.catalog` also retains TMDb's specials. The split transaction needs that information before the user has ever opened the work detail screen. Local progress and cached episodes remain independent evidence of season zero as described in [006](006-rematches-and-specials.md).

## Search labels

Library suggestions use `searchMediaType`. Weekly posters use `AddState.wholeEntry` for watch status. Both respect the current TMDb match even when the original local record tracked a single season.

## Limits

The fix cannot reconstruct two records already merged by an earlier restore. Separate backups with no distinguishing IDs or years may still describe the same work. The legacy fallback preserves a unique compatible match in that case.
