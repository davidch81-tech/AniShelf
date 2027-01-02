# 072.002 — Direct provider link corrections

## Context

A private review of the opening-sheet work found that live JustWatch offers do not always match the host and name assumptions in the first implementation. Crunchyroll title links arrived as `crunchyroll.pxf.io` redirects, so the official-host check discarded them. Any provider name containing `amazon` was treated as Prime Video, including DVD and MX Player offers. Direct links were also looked up by exact display name, so TMDB and JustWatch labels such as `Apple TV` and `Apple TV Store` could miss each other.

## Decision

Unwrap a known affiliate redirect only when its destination is an official HTTPS provider URL, then apply the existing host check. Map Prime Video from Prime, Amazon Video, and Amazon Channel names, and leave physical media and MX Player unmapped. Resolve a direct link by canonical service when the display names differ. [003](003-distinct-channel-links.md) later kept Amazon Channel offers and Apple TV Store distinct inside that fallback. Unmapped providers keep the TMDB watch-page fallback instead of opening an unchecked JustWatch URL. Official homepages must be HTTPS. Episode detail observes the spoiler-protection preference so a settings change applies when the page is still alive.

## Evidence

Live JustWatch queries on 2027-01-02 returned Crunchyroll offers on `crunchyroll.pxf.io` with the official watch URL in `u`, Amazon playback on `watch.amazon.com` and `watch.amazon.co.jp`, and separate `Apple TV` / `Apple TV Store` names. `StreamingLinksTest` covers affiliate unwrap, rejected off-host redirects, Amazon Channel versus DVD/MX Player names, regional Prime hosts, and service-name matching. `JustWatchClientTest` keeps the unwrapped Crunchyroll watch URL. `:app:testDebugUnitTest` passed 269 tests; `:app:lintDebug` reported 0 errors.

## Open issues

- JustWatch matching remains series- or movie-scoped. When one provider returns several title URLs, the first accepted official URL is kept.
