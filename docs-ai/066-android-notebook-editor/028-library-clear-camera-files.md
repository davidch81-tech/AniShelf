# 066.028 — Remove camera files when clearing the library

Routine image pruning protects the attachments listed in camera checkpoints and defers when a checkpoint cannot be read. An explicit library wipe also deletes the checkpoints, so it can remove those files and their attachments directly under the notebook lock. Report database deletion and any remaining file cleanup separately so that reminders are still cancelled after the database transaction commits.

`NotebookCaptureTest.deletingTheLibraryClearsCameraDraftsAndImagesWithoutReadingCheckpoints` covers a pending capture, a malformed checkpoint, a referenced attachment, and an unrelated attachment in the same wipe.
