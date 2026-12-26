# 061.004 — Phone navigation and page chrome

Use the local 0.1.16 working tree as the baseline. Keep the three floating destinations and a separate Search button. Separate side controls vertically on narrow screens. Share the reserved bottom clearance across scrollable content and page messages. The existing accessibility touch-exploration setting keeps destinations visible during scrolling.

Give the central Cover Flow item a single accessibility node with adjacent navigation and existing open and long-press actions. Cancel outstanding snap animations before starting another drag or selection. The detail hero and inline quick actions retain their existing layout. Standard secondary app bars share their back action. Use separate episode navigation and watched actions.

Debug upgrade version is 0.1.17 (18). Phone acceptance covers navigation gestures, long labels, keyboard, modal return, the Cover Flow settings and the existing detail routes.

Debug assembly and 45 JVM tests passed, including two new adaptive layout checks. The 0.1.17 APK signed with the 0.1.16 certificate has the same package ID and permissions. SDK Lint findings are unchanged from B3. Gradle Lint still fails in library detectors. No physical device was attached to ADB.
