# AniShelf Android behavior baseline

The interaction baseline is the 0.2.51 build (version code 95), with the compact season selector correction in the 0.2.52 validation build. See the [change and validation record](0.2.52-change-record.md) for the implementation history and test results. The Open sheet and tracking refinements are recorded in [072](../../docs-ai/072-android-open-and-tracking/000-plan.md). This document describes behavior to preserve across refactors, fixes, and new features.

## Work detail

- Keep the main viewing status, Notebook, and Episode List tiles in the body of the work detail page. Keep its existing opening, sharing, work favorites, ratings, cast, reminders, and synopsis actions available where applicable.
- Library cards and work detail use the same active-season watched count and denominator; keep the stored whole-series total intact. The Episode List tile prioritizes total seasons for a whole series, and the selected season number for an independent season, followed by episode count. Viewing progress labels identify the cumulative watched count. The progress panel shows the next episode and identifies a gap when later episodes are already watched.
- The Notebook tile opens the current work's notebook. The Episode List tile opens the current work's season browser. Preserve the work and season context when opening an individual episode, a recap, or a note.
- Keep the top-right notebook shortcut out of work detail, the episode list, and episode detail. The work Notebook tile and episode-note section are the intended entry points.

## Episode list

- A standalone season exposes only its own season in the browser and picker, including when caches, deep links or the full TMDb directory mention another season. A whole series retains its full catalog. Keep historical notes for other seasons readable.

- Preserve list, stills, and episode-number layouts. Search by episode number or title in the active season. Viewing status, favorites, and note filters remain independent of each other and work together. Preserve the selected layout and restore the relevant list position when returning from an episode.
- The season progress card uses the compact height from batch-edit mode in both modes. Keep the season name and progress left aligned and allow the card to grow for large text. In browse mode, a dropdown and previous/next arrows complement the horizontal swipe. Boundaries disable the corresponding arrow. Batch selection locks season changes.
- A swipe tracks the finger and commits the adjacent season when the pager settles. The list shows the new season from the top, with adjacent seasons preloaded where possible. Loading cached data or showing a floating back-to-top button must not briefly move the rows. An uncached or unavailable season needs a clear loading, retry, or empty state. The toolbar dropdown also changes seasons when the full card is hidden by a small viewport or the keyboard.
- On first entry, position the active season just before its first unwatched episode, with two earlier episodes when available. A completed season opens near the end. Return from an episode to the previous list position.
- In browse mode, a short tap opens episode detail. Numeric tiles are compact squares with no swipe panel; long press toggles watched state. In list and stills layouts, swiping left reveals favorite, watched, and new/view-note actions on the right. A still card reveals actions only within its caption; its image stays in place. The row follows the pointer and settles after release. The actions are equally wide, full-height panels with fixed colors and a straight divider. A button press applies the edit. A reverse swipe or opening another row collapses it. In list layout, watched episodes have a circular check vertically centered at the trailing edge.
- In list and stills layouts, a long press starts batch selection. Holding and dragging includes the episodes crossed, with scrolling at the upper and lower edges. Release keeps the selection. Starting a new long press on a selected episode removes it and any selected episodes crossed during that drag. Subsequent taps also add or remove episodes. Row swipes are disabled in selection mode. Select All uses the filtered results. Starting a selection drag from search keeps the search field and list position in place. Watched badges keep their layout space when hidden in selection mode. Confirm batch changes, including set and clear favorite actions. Preserve undo for batch watch edits. Show selection through fill, border, and accessibility state.

## Episode detail and episode picker

- Keep the current work, season, and episode identifiable throughout navigation. Preserve horizontal episode paging, previous/next controls, favorites, and the explicit watched/unwatched action.
- The episode-position control opens the picker. Keep season selection, number-based jumps, and paging for long seasons. Selecting an episode in another season opens the right work, season, and number and keeps Back connected to the originating screen.
- Watched episode summaries expand by default. Unwatched summaries respect the spoiler-protection preference in Library and Tracking, which defaults on. A valid compatible cached season directory remains usable if a concurrent refresh has already updated it; do not label that success as a TMDb configuration failure.
- Keep recap and the in-page Episode Note section available where applicable. Recap, favorites, watching status, and notes must use the episode currently displayed, including after a swipe or picker jump.

## Open sheet and preferences

- Keep the work name prominent. Show community and the official website above Watch and Search; social rows can show account handles. Do not add a duplicate TMDb page or watch-method button.
- Watch and Search uses four equal-width columns across the content area. YouTube and bilibili precede regional providers. Keep JustWatch attribution and the note that TMDb may still be needed.
- Default to the system country, with a saved override under Metadata and Images. Changing the sheet's region does not change that saved default.
- Accept direct title links only for an unambiguous matching TMDb ID and media type. Unwrap a known affiliate redirect only when it lands on an official provider host. Known providers use their official URL hosts and prefer installed apps, with web/search fallbacks. Match a direct link by service when TMDb and JustWatch display names differ, but keep each Amazon Channel offer distinct from Prime Video and from other channels, and keep Apple TV Store distinct from Apple TV. Prime Video includes Amazon Channel offers; DVD, Blu-ray, and MX Player stay unmapped. Unmapped providers keep the TMDb watch-page fallback. Bound lookup time and cache results; failure must not prevent opening a provider. Official homepages must use HTTPS.
- VidHub copies the title, opens the installed app, and prompts pasting into its top-right search. If absent, open the official product page. Do not request accessibility, screen capture, or auxiliary-click permissions for this workflow.
- Active library filters show their criteria and a visible clear action outside the filter sheet.

## Notebook and attachments

- Preserve the Library Notebook entry, the launcher Notebook shortcut, the work Notebook tile, and the in-page Episode Note entry. The library notebook keeps search, per-work grouping, and recent edits. Preserve viewing and editing for work-level and season/episode notes.
- Both Insert Image controls open the same chooser with Take Photo and Import from Photos. The photo picker and system camera feed the existing attachment pipeline and insert into the active draft. A cancelled or failed external action leaves the text and existing images intact and reports failures without clearing the draft.
- Keep camera output temporary. Apply EXIF orientation before storing the imported attachment. Saved attachments remain readable after temporary files are deleted and survive export and restore. Preserve references while any saved note or draft uses an attachment.
- If Android reclaims the app process while the camera is open, restore all dirty pages and their images on success or cancellation. Preserve the insertion point even when only the cursor moved. If recovery fails, keep the checkpoint and camera output available for retry until recovery succeeds, the user discards them, or the temporary files expire.
- Preserve read, edit, save, discard, and Back behavior. Do not silently discard a dirty draft when an external shortcut brings the app to the foreground. Saved notes must reopen under the same work and episode association.

## Launch and data invariants

- Resolve widget text insets at host density. Keep clock, date, title and status within their own bounds on preview, save, resize and subsequent background refreshes.
- Apple JSON can carry optional per-season watched prefixes. When repairing an existing library from Apple data, require a unique same-viewing match, preserve all explicit Android watch overrides and never infer episodes from viewing status. A title discrepancy needs separate confirmation. Allow undo until another edit affects the repaired rows.
- Reapplying an Apple archive after importing an older Apple JSON preserves the verified original row even after the progress preview becomes empty. Skip ambiguous legacy matches with an import summary and continue with unrelated entries.

- Library long-press actions close on pause and stay closed during predictive Back, including a cancelled gesture after a widget deep link. Preserve pending document picker results.
- Standalone seasons display and search by series and season name. Preserve the raw title for export. On the single favorite widget, lay out the title, viewing status and synopsis vertically even with multiline text or large fonts.
- Settings can recover missing standalone seasons from the original Apple archive or iOS JSON. Require a preview, explicit selection and a matching legacy collision. Never overwrite current user content. Offer a contaminated progress prefix separately, preserving dated overrides. Reject stale plans and refuse undo after intervening edits to affected records.

- Category, Schedule, Notebook, and Search launcher shortcuts open their destinations on cold and warm starts. Back returns to the existing Library. The Library tab must not restore the destination it just left. A series card in the Watching widget opens its active season browser with work detail on Back. Keep the +1 action and the empty-widget Library fallback.
- A viewing mark changes only the addressed work, season, and episode. Preserve nonsequential marks, specials, separate favorites, and existing note associations. Keep Android backup compatibility, legacy progress restoration, completion confirmation, and undo semantics.
- Preserve portrait and compact layouts, light and dark themes, larger text, and accessibility actions for gesture-only interactions.

## Search and collection management

- If a season premiere was stored one day early, offer explicit correction only when the series, season number and season ID agree and the corrected group passes full verification. Recheck in the write transaction.

- Keep same-title editions separate. Match by media type, positive TMDb ID and whole-work or season scope. A conflicting match, release date or season identity must leave existing user data intact. A missing ID cannot authorize a title-based restore.
- Before removing a linked work in Search, verify the full remote premiere or release date and the relevant TMDb season records. Picker placeholders cannot authorize removal. Whole-work removal requires a complete TMDb season directory for every whole-TV identity, including a legacy movie-typed row linked to a TV series. In the transaction, match the entire current group by media type, TMDb ID, row IDs and identities against the confirmation.
- Keep the largest saved progress prefix for each retained season when splitting. Dated per-episode edits still take precedence. Replaying an older backup must preserve progress, notes and favorites.

- TMDb search accepts a nonblank title, including single-character queries. It shows only animated series and films. The Library source searches saved works and opens their details directly. The result-card Manage action opens collection management.
- When enabled, weekly animated trends appear in the collapsed, blank TMDb view. The expanded view shows search history and suggestions. Tapping a TMDb result, suggestion, or trend poster opens a preview.
- Manage lists individual seasons and the whole-work option. Adding an unsaved season updates the list. Removing a saved season requires confirmation. If it belonged to a whole-series entry, split the remaining seasons into independent entries in the same transaction and retain their episode marks, notes, favorites, and categories.
- Removing a standalone season preserves edits made for other seasons through its episode browser. A retained season opens at its own number offline and keeps confirmed reminders under its saved ID. Use the selected season's artwork and premiere date when available.
- Removing a linked season clears its edits under sibling entries, including legacy progress. Preserve work-level notes when removing specials. Conflicting season IDs cancel the entire split.
- Each row in one restore must have its own destination. Reject a conflicting metadata refresh before it overwrites a saved season's identity.
- Keep the daily alarm distinct from entry reminders. For same-day rescheduling, choose a future time before replacing an alarm.
- For a season without a TMDb link, keep other seasons' edits in independent local entries. A same-title work alone cannot establish ownership.
- Fill incomplete season summaries and missing episode dates from compatible caches. Replace recognizable parent artwork with season artwork during refresh.
- Automatic matching and backup restore must keep conflicting same-title editions separate. Check season IDs and years even across separate imports. A later season may legitimately have a different year from its parent series.
- The preview handle drags the sheet from any scroll position. A swipe beginning in scrolled content stops at the top. A fresh downward swipe from the top can move the sheet.

## Change review and manual regression checks

Describe intentional behavior changes in the PR, explain the reason, and update this baseline alongside the implementation. If a change affects shared navigation, gestures, watching state, or note storage, verify the neighboring screens that use the same behavior. Add focused automated coverage when an existing test does not protect a specific regression. Record what was actually exercised and what remains unverified.

Use a disposable test library with a multi-season work, a season with specials, a single-season work, and both cached and uncached metadata. Include watched and unwatched episodes, a favorite, a work note, and an episode note with an attachment.

| Area | Manual scenario and expected result |
| --- | --- |
| Launcher and Library | Open each shortcut from a cold start and from another screen. Press Back once to reach Library. On top-level destinations, tap the Library tab. Repeat with an open dirty note and verify that the draft remains. |
| Work detail | Open the work notebook and episode list from their tiles, then return. Confirm the top bar has no duplicate notebook action and the work's other controls remain present. |
| Seasons and layout | Use arrows, the dropdown, and swipes in both directions. Check the first and last seasons, specials, and a rapidly repeated switch. Repeat in number mode with cached and uncached data. Watch for row jumps and compare card height entering and leaving batch selection. Repeat with the compact toolbar and the keyboard open. |
| Season refresh | Manually refresh a cached season on a slow connection. Verify progress overlays the rows until the request finishes. Start with a single cached season and let the season list load. Newly available neighbors should preload while the current list stays idle. |
| Episode input | Short-tap to open episode detail. In list and stills layouts swipe left below and beyond the reveal threshold. Confirm still images stay fixed and note actions retain episode context. In numeric layout confirm compact square tiles, no swipe actions, and long-press watched toggling. Tap each shortcut, reverse the swipe, and open a different row. Check that a right swipe from the closed position leaves the row closed and that vertical scrolling still works. |
| Batch and filters | In list and stills layouts, long-press and drag in both directions, holding at each edge until the list scrolls. Release, then start a second drag from a selected episode to remove the crossed episodes. With search open and the keyboard visible, long-press a result and verify that the rows stay under the pointer. Toggle individual selections and try swiping a selected row. Check filter-aware Select All, both favorite actions, and watch undo. |
| Viewing progress and widget | Mark episodes 1–14 in a 23-episode season and open the list with episodes 13 and 14 before 15. Repeat with only episodes 1–5 cached. The first jump should wait until the loaded data is visible. If the next episode is still unavailable after loading, the list should start near the closest available episode. Unmark episode 3 and mark episode 18, then check that the count still reads 14 and the list includes episodes 1 and 2 before 3. Mark episode 30 manually and confirm the list, detail, and widget still show the same count for the 23-episode season, including when only the standalone season's legacy total is available. Open the same season from the widget and press Back to work detail. Repeat with a completed season and from a cold start. |
| Episode detail and picker | Page through episodes and use the picker to jump within and across seasons. Verify watch and favorite actions, the episode-note card, recap context, and Back navigation after a cross-season jump. |
| Notes and images | Open an existing work note and episode note. From each Insert Image entry, import from Photos or take a portrait photo. Cancel once and verify the draft is intact. Save and reopen the note, then check export/import against a disposable library. |
| Update | Install over a same-signature build with a lower version code and confirm that the Library, preferences, watch history, favorites, notes, attachments, and widgets are still present. |
