# 066.026 — Camera draft recovery

Android can reclaim the editor process while the system camera is open. The restored camera result can outrun the initial Room queries. Startup image cleanup can also run before the editor has recreated its in-memory attachment owner.

Before launching the camera, checkpoint each dirty page, including its selection, in private storage outside Android backup and the shared camera directory. Keep the capture filename as the lookup key in saved state so large notes stay out of the activity bundle. Include checkpoint references in image cleanup until the editor has reclaimed them, including on cancellation. Preserve the explicit Save and Discard choices.

`LibraryRepository` serializes checkpoint access with attachment cleanup. After a restart, `restoreCameraDraft` registers image references with the new editor owner before cleanup can remove the checkpoint. The editor waits for the work and episode notes before inserting the photo. Abandoned checkpoints expire during cleanup after 24 hours, matching the camera output lifetime.

`NotebookCaptureTest.cameraDraftSurvivesStartupCleanupAndReturnsToTheEditor` runs cleanup without a live attachment owner, recreates the editor, then checks the restored selection, insertion position and image lifetime after checkpoint removal.
