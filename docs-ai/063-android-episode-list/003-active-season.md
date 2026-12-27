# 063.003 — Active season and episode navigation

The artwork theme now always provides a Material theme around the same content. An asynchronously loaded accent updates the color scheme without replacing the open sheet or lazy list. The episode route resolves the work’s back stack entry by ID so the artwork accent survives nested navigation.

The progress tile resolves the latest numbered season with a nonzero watched count using the timestamps on episode records. For older progress without timestamps it falls back to the highest numbered season with progress. The prominent read-only progress indicator is shown while Watching, as in the iOS tracking controls. A new completion prompt checks the known numbered seasons, excludes specials, and requires every episode inside each known limit before offering Watched. Closing the prompt leaves the chosen status intact.

The range dialog offers exact episode navigation and highlights the active range. The sheet keeps a stable lazy content structure and permits explicit dismissal through Close and Back. The runtime gesture and crash reports still need a device reproduction. No crash stack was available.
