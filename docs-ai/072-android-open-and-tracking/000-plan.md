# 072 — Android opening and tracking refinements: Plan

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2027-01-02 |
| **Related** | [Detail actions](../067-android-detail-actions/000-plan.md), [Episode progress](../071-android-episode-progress/000-plan.md) |

## Background

The maintainer tested successive Android builds and requested a clearer Open sheet, fewer provider redirects, consistent season progress, and layout-specific episode gestures. This record captures the accepted requirements before integrating the tested working copy into the repository.

## Decisions

- Put community links and the official website above a four-column Watch and Search grid. Pin YouTube and bilibili before regional providers. Keep JustWatch attribution and explain that TMDB may still be needed.
- Prefer an exact provider URL only when the JustWatch result has the same TMDB ID and media type. Bound network work and retain official app/web fallbacks because the public endpoint is not a supported partner contract.
- For VidHub, copy the title, launch the app, and explain how to paste into its top-right search. The maintainer confirmed this workflow and declined screen-reading or auxiliary-click permissions.
- Project library progress from the same active season used by detail. Preserve the stored whole-series episode total.
- Restrict still-card swiping to captions. Numeric tiles use tap for detail and long press for watched state, with no swipe panel. Add note actions to list/still panels.
- Expand watched episode summaries by default; keep a spoiler-protection switch for unwatched episodes. Make active library filters visible and let the provider region follow the system or a saved override.

## Acceptance criteria

Check provider identity/URL handling, unavailable apps, clipboard behavior, concurrent season loading, and active-season progress. Build and lint the integrated Android source, run its unit tests, and update the behavior baseline. Device observations from earlier builds remain separate from mocked native-app tests.

## Amendments

- Updated 2027-01-02: Unwrap Crunchyroll affiliate redirects, stop treating DVD and MX Player as Prime Video, and match direct links by service when provider names differ — see [002-direct-link-corrections.md](002-direct-link-corrections.md)
- Updated 2027-01-02: Keep Amazon Channel and Apple TV Store links distinct when a service-name fallback runs — see [003-distinct-channel-links.md](003-distinct-channel-links.md)
