# 066.027 — Retry camera recovery and preserve cursor placement

The [camera checkpoint](026-camera-draft-recovery.md) originally covered only dirty pages. Moving the cursor in a saved note leaves its body unchanged, so a recreated editor inserted the photo after the first paragraph. A `CameraDraftPage` with a null body now carries the active page and selection alone. An empty string still represents an unsaved deletion. This keeps a cancelled capture from making an unchanged note appear dirty.

A failed checkpoint read used to reach the same cleanup as a successful restore. The editor now retains the pending result and offers retry or explicit discard. Image pruning defers when the checkpoint directory cannot be read. The existing 24-hour expiry still applies to abandoned files.

`NotebookCaptureTest.retryRestoresCursorOnUnchangedPageWithoutCreatingADraft` temporarily moves a checkpoint out of reach, then retries with a new editor. It checks the insertion paragraph and preserves a pending deletion on another page.
