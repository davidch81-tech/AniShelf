package dev.davidhua.anishelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment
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

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35])
class ShortcutNavigationTest {
    private fun controller() = NavHostController(RuntimeEnvironment.getApplication()).apply {
        navigatorProvider.addNavigator(ComposeNavigator())
        graph = createGraph(startDestination = "library") {
            LauncherShortcut.entries.forEach { composable(it.route) {} }
            composable("settings") {}
        }
    }

    @Test fun shortcutsReturnToTheOriginalLibraryOnColdAndWarmLaunch() {
        val nav = controller()
        val root = nav.currentBackStackEntry
        for (shortcut in LauncherShortcut.entries.filterNot { it == LauncherShortcut.Library }) {
            repeat(2) { launch ->
                if (launch == 1) nav.navigate("settings")
                nav.navigateToShortcut(shortcut)
                nav.navigateToShortcut(shortcut)
                assertEquals(shortcut.route, nav.currentDestination?.route)
                assertSame(root, nav.previousBackStackEntry)
                assertTrue(nav.popBackStack())
                assertSame(root, nav.currentBackStackEntry)
            }
        }
    }

    @Test fun libraryTabDoesNotRestoreTheShortcutJustPopped() {
        val nav = controller()
        val root = nav.currentBackStackEntry
        nav.navigateToShortcut(LauncherShortcut.Categories)
        nav.selectTab("schedule")
        nav.selectTab("library")
        assertSame(root, nav.currentBackStackEntry)
        nav.selectTab("categories")
        assertEquals("categories", nav.currentDestination?.route)
        nav.selectTab("library")
        assertSame(root, nav.currentBackStackEntry)
        assertNull(nav.previousBackStackEntry)
    }
}
