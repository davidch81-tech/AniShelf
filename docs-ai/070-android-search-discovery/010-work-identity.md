# 070.010 — Work identity and data ownership

## Decision

A title helps find candidates. It cannot decide which Room row receives edits. The old restore code could select a single same-title record, while refresh and removal checked different subsets of dates and IDs. An old series linked to a remake could acquire the remake's year during refresh. Managing from an individual season could also skip the parent year when the catalog failed to load.

`WorkIdentity` compares a positive TMDb ID within its media type. A whole work, season zero and each numbered season have separate scopes. `resolveOwner` distinguishes a vacant scope, one compatible owner and a conflict. Check the complete group, including the stored directory, before applying a change. A season ID cannot describe two season numbers. Conflicting years or full dates for the same scope block the operation. A season may premiere later than its parent. Legacy rows that copied the parent's year without a season date can adopt the verified season premiere.

## Boundaries

- Rematching a linked entry must preserve its ID and namespace. An unlinked entry needs a unique exact normalized title candidate with matching year, or a validated season with a matching season ID or premiere year. Recheck the row and competing ownership after the network request. A rejected match leaves metadata and user records intact.
- Management waits for the TV catalog and the remote parent year before changing a linked collection. A new undated work can still be added. Only a specifically selected unlinked row can be removed locally without a remote match. A split compares the confirmed IDs and identities against the complete transaction-time group before touching sibling records.
- During a split, preserve existing season progress and copy the whole work's favorite flag to retained seasons. Work notes, dated episode edits and episode bookmarks keep their original associations. Older backup prefixes cannot reduce existing progress. Dated per-episode changes can still undo individual marks.
- Restore compares both the explicit ID and the details URL. Keep incompatible rows separately without attaching a disputed parent ID. A complete serialized source record and its import semantics identify an exact replay. An unchanged re-export can also match the complete current snapshot. Each replay consumes at most one destination per batch and authorizes no edits. A changed unlinked backup may produce another independent row. This is preferable to guessing which record to overwrite.

This supersedes the rematch, title fallback, year tolerance and row-order tie-breaking rules in [006](006-rematches-and-specials.md), [007](007-backup-editions-and-season-catalogs.md), [008](008-season-data-and-conflicting-identities.md) and [009](009-season-restore-and-cache-coverage.md). The Room schema and backup format are unchanged.

## Regression checklist

Run `WorkIdentityTest`, `SearchIntegrityTest` and `SearchHubTest` together. Keep the [combined checks](009-season-restore-and-cache-coverage.md#combined-operations-added-in-03414) and include these cases.

| Sequence | Required result |
| --- | --- |
| Add an original and remake, split the remake into an existing season, export and restore in both orders | Verify work and episode notes, watched marks, progress, work favorites and episode bookmarks by ID and season. |
| Import a release-date-only original linked to a remake, refresh, then try both removal routes | Keep the old date and all saved rows. A missing parent year cannot authorize grouped removal. |
| Rematch against a different namespace, occupied ID, ambiguous hits or conflicting season directory | Preserve the original row unchanged. Verify a unique later season can still match. |
| Restore conflicting URLs, dates and season IDs, then repeat an undated import after editing the local copy | Keep separate rows and preserve subsequent edits. Replay an older linked baseline without erasing progress. |
| Add a sibling or change an identity after opening confirmation | Reject stale operations before changing any sibling records. |

## Limits

The app cannot reconstruct data already deleted or merged by an earlier build. Conflicting links may require manual resolution outside this flow. Real TMDb metadata and on-device upgrade behavior still need verification.
