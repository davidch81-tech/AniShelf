# 072.003 — Distinct channel and store links

## Context

[002](002-direct-link-corrections.md) matched a JustWatch URL by canonical service when TMDB and JustWatch display names differed. That fallback treated every Prime, Amazon Video, and Amazon Channel offer as interchangeable. Live US JustWatch maps on 2027-01-02 listed `Crunchyroll Amazon Channel` before `Amazon Video` for Frieren and SPY x FAMILY, and listed `Apple TV Amazon Channel` first among Prime offers for For All Mankind. A missed generic Prime name therefore selected the first Channel URL in map order.

## Decision

Keep the exact-name match, then allow only safe aliases. `Apple TV Plus` still resolves to `Apple TV`, and `Apple TV Plus Amazon Channel` resolves to `Apple TV Amazon Channel`. A generic Prime or Amazon Video name may use another generic Prime or Amazon Video URL, preferring the ads variant only when the requested name includes ads. A Channel name matches only the same Channel. Apple TV Store stays separate from Apple TV. If no safe URL remains, the Open sheet keeps the existing search or TMDB fallback.

## Evidence

`StreamingLinksTest` now covers a mixed Prime map that must not return a Channel URL for `Amazon Prime Video`, a Channel miss that must stay unmatched, the Plus Channel alias, Apple TV versus Apple TV Store, and `app.primevideo.com` as an official Prime host. `:app:testDebugUnitTest` passed 269 tests; `:app:lintDebug` reported 0 errors; `:app:assembleDebug` succeeded.

## Refs

- `directProviderLink` in `android/app/src/main/java/dev/davidhua/anishelf/StreamingLinks.kt`
