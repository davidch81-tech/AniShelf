# 061.003 — Local 0.1.15 baseline and Android overlays

The local 0.1.15 APK matches the APK in its build directory byte for byte. Its version code is 16. Integrate the theme and shared controls into that source, preserving the immersive hero, four quick actions, inline panels, and artwork accent in the notebook. Build the next Debug APK as 0.1.16 (17) with the matching certificate.

Use bounded, scrollable content for season selection. Keep errors and retries inside the active modal. Protect category and entry deletion with distinct descriptions of the repository's existing effects. Dismissal must never write. Keep draft saving, category assignment and long-press platform navigation distinct. Use Material surface defaults and accessible controls across all callers.

## Outcome

The source audit found five input dialogs, six anchored menu sites, seven shared sheet sites and eight page Snackbar hosts. The detail action panel stays inline. Confirmation callbacks are single-use. The notebook keeps separate save, discard and continue-editing actions. The entry detail and settings screens confirm reminder removal. The search, schedule and detail presentation models expose submission and error status for modal feedback. The repository, database, backup format and permissions are unchanged.

Debug assembly and 43 JVM tests passed, including 30-season metadata, unique keys, cancellation and fast repeat confirmation. The local 0.1.15 and new 0.1.16 APKs share application ID and signing certificate. Full Gradle lintDebug encountered the existing Kotlin analysis API crash. Standalone SDK Lint 8.9.0 found two existing missing network-state permission errors and 76 warnings, six fewer warnings than B2.

Physical-device acceptance remains open. Check season 30 with a large font and the keyboard, back navigation, focus, category save failure, and cancellation. Single-entry deletion does not explicitly remove entry_categories rows. Verify category counts with disposable data before any change to deletion logic. See the [audit](../../docs/UI_AUDIT.md) for scope.
