package dev.davidhua.anishelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LauncherShortcutTest {
    @Test
    fun launcherActionsOpenExistingDestinations() {
        val expectedRoutes = mapOf(
            "dev.davidhua.anishelf.shortcut.library" to "library",
            "dev.davidhua.anishelf.shortcut.categories" to "categories",
            "dev.davidhua.anishelf.shortcut.schedule" to "schedule",
            "dev.davidhua.anishelf.shortcut.notebook" to "library-notebook",
            "dev.davidhua.anishelf.shortcut.search" to "search",
        )

        assertEquals(expectedRoutes, LauncherShortcut.entries.associate { it.action to it.route })
        expectedRoutes.forEach { (action, route) ->
            assertEquals(route, LauncherShortcut.fromAction(action)?.route)
        }
    }

    @Test
    fun ordinaryLaunchesAndUnknownActionsDoNotNavigate() {
        assertNull(LauncherShortcut.fromAction(null))
        assertNull(LauncherShortcut.fromAction("android.intent.action.MAIN"))
        assertNull(LauncherShortcut.fromAction("dev.davidhua.anishelf.shortcut.entry/123"))
    }
}
