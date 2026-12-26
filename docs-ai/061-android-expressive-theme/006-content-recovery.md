# 061.006 — Content states and recovery

Treat the first local database emission as the boundary between loading and a known missing record. Keep successful empty results separate from remote failures. A retry targets the current query, season, episode or schedule refresh. Use connectivity state to explain confirmed loss of the active network and keep cached content visible. Pin the episode toolbar outside the pager so vertical scrolling cannot move its actions off screen.

The maintainer verified the Library backdrop scrolling and Cover Flow color transition on a phone before starting this batch.

## Behavior

- Library, categories, schedule and remote search have an explicit first-load state. Category, entry and notebook destinations can distinguish a deleted record from the initial read.
- TMDb search distinguishes missing credentials, successful empty responses and failures. Retries keep the query and a switch to local search cancels the current remote flow. Episode and schedule errors expose in-place retry and retain cached data.
- Foreground requests opt into reporting season and airing errors through the existing data calls. Other callers keep the prior tolerant defaults. TVmaze lookup 404 represents an unavailable catalog match. The manifest declares the normal network-state permission for offline messages and the existing Wi-Fi-only preload check.
- The permanent episode toolbar follows the currently visible episode for the favorite action. Vertical content scrolls below it and horizontal paging retains the existing playback controls.
- Settings distinguishes the user's reminder preference from system notification access. The schedule icon describes subscription and makes no delivery promise.

## Phone acceptance

Verify initial load in an empty and a populated library, deleted destinations, missing TMDb credentials, offline search followed by retry, a cached schedule under request failure, and a failed season request followed by retry. Swipe vertically and horizontally in the episode page and verify both the fixed toolbar and the episode targeted by the favorite action. Deny notifications, open system settings and return to verify the reminder notice.

## Categories loading regression

The 0.1.21 Categories tab mounts the shared loading state inside a lazy-list item. A lazy item has unbounded height on its scrolling axis, so an inner vertical scroll container can throw during the first composition. In 0.1.22, `ContentState` enables its own scroll only with a bounded height. Test first entry to Categories and switching back to it before its data arrives.
