# AniShelf Android behavior baseline

The interaction baseline is the 0.2.51 build (version code 95), with the compact season selector correction in the 0.2.52 validation build. See the [change and validation record](0.2.52-change-record.md) for the implementation history and test results. This document describes behavior to preserve across refactors, fixes, and new features.

## Work detail

- Keep the main viewing status, Notebook, and Episode List tiles in the body of the work detail page. Keep its existing opening, sharing, work favorites, ratings, cast, reminders, and synopsis actions available where applicable.
- The Notebook tile opens the current work's notebook. The Episode List tile opens the current work's season browser. Preserve the work and season context when opening an individual episode, a recap, or a note.
- Keep the top-right notebook shortcut out of work detail, the episode list, and episode detail. The work Notebook tile and episode-note section are the intended entry points.

## Episode list

- Preserve list, stills, and episode-number layouts. Search by episode number or title in the active season. Viewing status, favorites, and note filters remain independent of each other and work together. Preserve the selected layout and restore the relevant list position when returning from an episode.
- The season progress card uses the compact height from batch-edit mode in both modes. Keep the season name and progress left aligned and allow the card to grow for large text. In browse mode, a dropdown and previous/next arrows complement the horizontal swipe. Boundaries disable the corresponding arrow. Batch selection locks season changes.
- A swipe tracks the finger and commits the adjacent season when the pager settles. The list shows the new season from the top, with adjacent seasons preloaded where possible. Loading cached data or showing a floating back-to-top button must not briefly move the rows. An uncached or unavailable season needs a clear loading, retry, or empty state. The toolbar dropdown also changes seasons when the full card is hidden by a small viewport or the keyboard.
- In browse mode, a short tap opens the episode. In number layout, a long press toggles that episode's watched state and transitions the tile between rounded rectangle and circle. Watch and favorite edits target a single episode in the active season.
- Physical swipe directions are fixed. Left toggles watched state, with green for marking watched and red for marking unwatched. Right toggles favorite with red feedback for both states. Each action has an icon and, where space allows, a label. In list layout, watched episodes have a circular check vertically centered at the trailing edge. Unwatched episodes have no placeholder ring.
- Batch selection is available from the overflow menu in all layouts and from a long press in list and stills layouts. Tapping in this mode changes selection. Use fill and border to distinguish selection, with an accessibility selected state and no checkbox overlay. Select All applies to the currently visible results. Confirm batch changes and preserve undo behavior. Leaving selection clears the selection without editing watch records.

## Episode detail and episode picker

- Keep the current work, season, and episode identifiable throughout navigation. Preserve horizontal episode paging, previous/next controls, favorites, and the explicit watched/unwatched action.
- The episode-position control opens the picker. Keep season selection, number-based jumps, and paging for long seasons. Selecting an episode in another season opens the right work, season, and number and keeps Back connected to the originating screen.
- Keep recap and the in-page Episode Note section available where applicable. Recap, favorites, watching status, and notes must use the episode currently displayed, including after a swipe or picker jump.

## Notebook and attachments

- Preserve the Library Notebook entry, the launcher Notebook shortcut, the work Notebook tile, and the in-page Episode Note entry. The library notebook keeps search, per-work grouping, and recent edits. Preserve viewing and editing for work-level and season/episode notes.
- Both Insert Image controls open the same chooser with Take Photo and Import from Photos. The photo picker and system camera feed the existing attachment pipeline and insert into the active draft. A cancelled or failed external action leaves the text and existing images intact and reports failures without clearing the draft.
- Keep camera output temporary. Apply EXIF orientation before storing the imported attachment. Saved attachments remain readable after temporary files are deleted and survive export and restore. Preserve references while any saved note or draft uses an attachment.
- If Android reclaims the app process while the camera is open, restore all dirty pages and their images on success or cancellation. Preserve the insertion point even when only the cursor moved. If recovery fails, keep the checkpoint and camera output available for retry until recovery succeeds, the user discards them, or the temporary files expire.
- Preserve read, edit, save, discard, and Back behavior. Do not silently discard a dirty draft when an external shortcut brings the app to the foreground. Saved notes must reopen under the same work and episode association.

## Launch and data invariants

- Category, Schedule, Notebook, and Search launcher shortcuts open their destinations on cold and warm starts. Back returns to the existing Library. The Library tab must not restore the destination it just left. Preserve the widget deep links and empty-widget Library fallback.
- A viewing mark changes only the addressed work, season, and episode. Preserve nonsequential marks, specials, separate favorites, and existing note associations. Keep Android backup compatibility, legacy progress restoration, completion confirmation, and undo semantics.
- Preserve portrait and compact layouts, light and dark themes, larger text, and accessibility actions for gesture-only interactions.

## Search and collection management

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
| Episode input | In number mode, short-tap an episode to open detail. Long-press to mark watched, then long-press again to clear it. Verify the shape transition. In list mode check the centered circular badge. In each layout swipe left twice and right twice, checking the color, label, and resulting state. |
| Batch and filters | Combine search and filters, open Batch Select, confirm no checkbox overlays, and check that Select All selects only shown results. Apply and undo a batch mark, then reopen the episode list and check the selected season and viewing counts. |
| Episode detail and picker | Page through episodes and use the picker to jump within and across seasons. Verify watch and favorite actions, the episode-note card, recap context, and Back navigation after a cross-season jump. |
| Notes and images | Open an existing work note and episode note. From each Insert Image entry, import from Photos or take a portrait photo. Cancel once and verify the draft is intact. Save and reopen the note, then check export/import against a disposable library. |
| Update | Install over a same-signature build with a lower version code and confirm that the Library, preferences, watch history, favorites, notes, attachments, and widgets are still present. |
