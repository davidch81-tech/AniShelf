# 068 — Android launcher shortcuts implementation

| Date | Change | Ref |
| --- | --- | --- |
| 2026-12-28 | Added the four static shortcuts on top of Android 0.2.22 | Baseline `2014cb4b` |
| 2026-12-28 | Increased shortcut symbol scale after a Pixel Launcher comparison | [Amendment](002-icon-scale.md) |

The shortcuts use their own no-display activity and task affinity. The launcher can clear the dispatch task as required for static shortcuts. MainActivity receives an explicit allowlisted action in its application task and adds the destination to the existing navigation stack. The first-run gate can defer consumption across activity recreation.

On a 2410DPN6CC running Android 17, Pixel Launcher displayed all four actions before the first ordinary open after an in-place upgrade. Android 0.2.24 opened Categories, Schedule, Notebook and Search. An edge Back from a cold shortcut launch reached the library, which still showed 217 entries. Opening Search twice in succession and making one edge Back gesture also reached the library. The existing notebook still displayed saved entries. Opening it from the launcher while Categories was in the background and using the Back gesture returned to Categories.

The 0.2.24 visible symbols span about 24–29 px inside a 60 px circle in the reduced 720-px device capture. The original comparison is in [the icon scale amendment](002-icon-scale.md).

The prior version's pagination, notebook and share logic was covered by the Android unit and SQLite suites. Live detail, episode list, back-to-top animation and the final system-share sheet need a separate device pass.

A fresh Android 17 emulator installation launched with a Search action displayed first-run setup. System and System UI stopped responding during the subsequent steps, so routing after setup and recreation during setup remain unverified.
