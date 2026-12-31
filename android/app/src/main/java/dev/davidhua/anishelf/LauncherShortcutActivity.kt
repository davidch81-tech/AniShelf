package dev.davidhua.anishelf

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.navigation.NavHostController

internal enum class LauncherShortcut(id: String, val route: String) {
    Library("library", "library"),
    Categories("categories", "categories"),
    Schedule("schedule", "schedule"),
    Notebook("notebook", "library-notebook"),
    Search("search", "search");

    val action = "dev.davidhua.anishelf.shortcut.$id"

    companion object {
        fun fromAction(action: String?): LauncherShortcut? = entries.firstOrNull { it.action == action }
    }
}

internal fun NavHostController.navigateToShortcut(shortcut: LauncherShortcut) {
    if (shortcut == LauncherShortcut.Library) {
        popBackStack(shortcut.route, inclusive = false)
    } else {
        if (currentDestination?.route == shortcut.route &&
            previousBackStackEntry?.destination?.route == LauncherShortcut.Library.route
        ) return
        navigate(shortcut.route) { popUpTo(LauncherShortcut.Library.route) }
    }
}

internal fun NavHostController.selectTab(target: String) {
    if (currentDestination?.route == target) return
    val library = LauncherShortcut.Library.route
    // Restoring the root can replay the stack we just saved above it.
    if (target == library) {
        popBackStack(library, inclusive = false, saveState = true)
    } else {
        navigate(target) {
            popUpTo(library) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
}

class LauncherShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LauncherShortcut.fromAction(intent.action)?.let { shortcut ->
            // Static shortcuts clear the dispatcher's task. Keep AniShelf's own task intact.
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(shortcut.action)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    ),
            )
        }
        finish()
    }
}
