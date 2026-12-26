# 061.010 — Android delivery verification

The local 0.1.26 Debug APK rebuilt byte-for-byte. Its package and certificate match 0.1.25. Debug and Release assembled, and all 45 JVM tests passed on rerun. Release DEX and manifest exclude the gallery. Gradle Lint still crashes in library detectors. Standalone SDK Lint completed with zero errors and 76 warnings.

The installed Debug app reported 0.1.26 on a physical Android 17 handset. Read-only smoke checks covered Library, Categories, schedule, search, entry and episode views, and the Debug gallery. The maintainer verified the landscape Cover Flow mask fix. A dark gallery override can leave dark system status icons when the outer app remains light. Track that as a Debug preview issue. Single-entry deletion and classification counts still need disposable-data validation. No reinstall, accessibility-service changes, or destructive data scenarios were performed.
