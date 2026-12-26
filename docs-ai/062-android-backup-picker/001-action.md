# 062 — Android backup picker outcome

Both import entries in `SettingsScreen` pass the selected URI to
`LibraryViewModel.importLibrary`. The main picker requests openable files
with a wildcard MIME type and omits the extra MIME-type list. The fallback
uses a GET_CONTENT chooser so compatible installed file managers can return
a backup directly. Android grants access to the selected URI.

The Android debug build and JVM tests passed. The APK uses the 0.1.27
application ID and signing certificate with a higher version code.
The phone was locked during verification, so file listing and import from
the reported transfer location still need a device check.
