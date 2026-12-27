# 065 — Android recap

## Timeline

| Date | Change | Ref |
| --- | --- | --- |
| 2026-12-27 | Integrated the recap into Android 0.2.0 development. | Base `91f89509` |

## Outcome

`RecapPanel` powers the watch status tile and episode detail entry. `recapItems` selects explicit positive watch rows for the work and regular season before joining summaries, stills and notes. Applying the scope after eligibility filtering supports skipped episodes and cancellations. The default scope takes the three eligible episodes nearest the target in story order. Opening the recap, an episode or a note uses navigation without editing the viewing record.

The tile uses the latest positive mark timestamp and labels it as the time the episode was marked watched. Continue seeks the next unwatched episode after that mark or the contiguous watched prefix, whichever is later. If no continuation target is available, the tile can show the eligible season recap.

## Evidence

`RecapTest` covers sparse records, cancellation, legacy prefixes, same-number episodes from other seasons, missing cached metadata and continuation. An eligible episode without cached metadata can still display its associated note.

## Open issues

The initial scope is within one regular season. Recall quality depends on cached TMDb summaries and existing episode notes. Filtering restricts the episode sources, but source text can still mention later events. The feature has no AI-generated synopsis or configurable return reminder. Both navigation flows still need device coverage.
