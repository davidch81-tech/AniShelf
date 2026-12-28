# 067 — Android detail actions

The work-detail share button previously sent the title and optional TMDb URL directly to the Android Sharesheet as `text/plain`. The app registered no preview or local saving step in this flow. The reports of a tap doing nothing could not be reproduced because ADB had no connected device.

`EntryShareSheet` generates the work poster in the app. The same bitmap displayed in the preview is written to PNG for either export action. The preview enables the title by default. The status, viewing dates, and personal score require opt-in. `EntryShareTest.captionOnlyIncludesSelectedViewingFields` verifies independent selection. The export shares the notebook provider's temporary file path and grant logic. Receivers can read the shared copy after the preview is dismissed. Saving to the gallery can complete without launching a chooser.

`EntrySearchPlatforms` supplies the provider list for detail and library long-press actions. The shared URL dispatcher still owns the Bilibili web fallback and the VidHub clipboard handoff. The work-detail favorite stays a tap-to-toggle action.

The match sheet describes the stored TMDb link and can show the next confirmed airing time. It reuses the existing matching policy. `rematchTmdb` looks up a candidate before replacing the current association in a transaction so a failed lookup leaves an existing association available.

## Open issues

Device verification is pending for Android Sharesheet visibility and PNG delivery to a receiving app.
