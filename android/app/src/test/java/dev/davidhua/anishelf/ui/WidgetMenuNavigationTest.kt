package dev.davidhua.anishelf.ui

import android.os.Looper
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetMenuNavigationTest {
    @Test fun libraryMenuStaysClosedDuringWidgetBackPreviewAndPop() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        lateinit var nav: NavHostController
        lateinit var open: () -> Unit
        var showing = false
        var libraryVisible = false
        fun frames(count: Int = 50) {
            repeat(count) {
                Snapshot.sendApplyNotifications()
                shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS)
            }
        }
        activity.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = "library") {
                composable("library") {
                    var id by rememberLibraryMenu()
                    SideEffect { open = { id = 7L } }
                    DisposableEffect(Unit) {
                        libraryVisible = true
                        onDispose { libraryVisible = false }
                    }
                    Text("Library")
                    if (id != null) AppSheet(onDismiss = { id = null }) {
                        DisposableEffect(Unit) {
                            showing = true
                            onDispose { showing = false }
                        }
                        Text("Actions")
                    }
                }
                composable("entry/{id}") { Text("Another work") }
            }
        }
        frames()
        val root = nav.currentBackStackEntry
        open()
        frames()
        assertTrue(showing)
        controller.pause().stop()
        controller.restart().start().resume()
        frames()
        assertFalse(showing)
        // A warm route can also arrive while the activity is already resumed.
        open()
        frames()
        assertTrue(showing)
        nav.navigate("entry/9") { popUpTo("library") }
        frames()
        assertSame(root, nav.previousBackStackEntry)
        assertFalse(showing)
        val back = activity.onBackPressedDispatcher
        repeat(2) { attempt ->
            back.dispatchOnBackStarted(BackEventCompat(1f, 400f, 0f, 0))
            frames(2)
            back.dispatchOnBackProgressed(BackEventCompat(200f, 400f, .6f, 0))
            frames(20)
            assertTrue(libraryVisible)
            assertFalse(showing)
            assertEquals("entry/{id}", nav.currentDestination?.route)
            if (attempt == 0) back.dispatchOnBackCancelled() else back.onBackPressed()
            frames()
            assertFalse(showing)
        }
        assertSame(root, nav.currentBackStackEntry)
        controller.pause().stop().destroy()
    }
}
