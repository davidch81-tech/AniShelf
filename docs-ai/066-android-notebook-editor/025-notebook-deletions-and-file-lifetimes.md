# 066.025 — Notebook deletions and file lifetimes

An empty row in `episode_notes` keeps the time a user deleted a note. Visible queries filter out these rows. Android JSON and the companion in `.mallib` carry them in `androidDeletedEpisodeNotes`, leaving the Apple episode list free of empty notes. A newer edit can restore the note. A deletion from a backup needs a strictly newer time to replace a dated local note. Undated local notes keep their unknown time on identical imports, for the same reason as [reviews](024-review-merge-and-image-export.md). Deletions that predate this change have no surviving record.

The editor waits for the entry and initial episode note list before enabling editing or saving. An empty loaded list is valid. While the editor saves pages individually, `DraftImages` protects photos used by any draft or undo history. Cleanup runs after edits, deletion, import, draft release and startup. It compares managed files with saved references and active drafts under the same repository lock used for backup and notebook writes.

Only explicitly shared copies enter the FileProvider directory. Each preview belongs to the rendering coroutine and is deleted on replacement or dismissal. Startup removes interrupted previews. Startup and subsequent sharing remove shared copies older than 24 hours, allowing recipients time to read the URI.

## Evidence

Follow-up review found that stale whole-entry writes could erase the saved reference just before cleanup. Standalone score, date, favorite, TMDb match and reminder updates now write only their own columns. The remaining whole-entry writes read the row inside their Room transaction.

Deletion advances past the previous timestamp even if the device clock is behind. At an equal timestamp the deletion wins, so backups already made with the previous rule can still apply it. The SQLite tests exercise the DAO statements, and the merge test checks both import orders for an equal timestamp.

`NotebookDataTest` covers shared references, draft release, deletion round trips and newer edits. `NotebookToolsTest` covers the initial loading gate, coroutine cancellation and the different lifetimes of previews and shared files.
