# 069.003 — Watch completion, airing times and widget configuration

A watch mark and the decision to move a work to Watched are separate actions. The launcher sends a direct activity intent for a gap or the last unwatched episode in the active season. This lets the widget ask about a gap before writing and present the app's ViewingCompletionDialog after writing. The repository determines completion across all regular episodes and checks eligibility again on acceptance. Dismissing the second prompt keeps the episode mark. An old ordinary broadcast that now requires a dialog refreshes the widget without advancing progress.

Upcoming can show a known date with an unknown time even if artwork is cached and reminders are disabled. The connected widget job collects missing times for visible titles inside the timetable's 35-day window and uses LibraryRepository.ensureAirTimes with their IDs. Each work and TMDb match has a six-hour cooldown, recorded when the job attempts the lookup. This includes unsuccessful attempts. Previews and offline redraws leave the cooldown untouched. The timetable retains its own refresh behavior.

The editor measures RemoteViews at launcher bounds and scales the result to fit its preview. Measuring at the narrower editor width can truncate a note that fits on the launcher. Keep the preview and save action visible while scrolling choices. Shape thumbnails share the widget geometry and retain the existing style indices. Poster shape choices appear only for the poster layout.

The regression cases in WidgetRegressionTest cover the completion decision, stale taps, the last remaining gap, date-only cards, lookup preferences and retry timing. These additions and the editor changes await validation.
