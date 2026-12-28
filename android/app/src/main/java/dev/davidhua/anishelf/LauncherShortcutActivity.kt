package dev.davidhua.anishelf

import android.app.Activity
import android.content.Intent
import android.os.Bundle

internal enum class LauncherShortcut(id: String, val route: String) {
    Categories("categories", "categories"),
    Schedule("schedule", "schedule"),
    Notebook("notebook", "library-notebook"),
    Search("search", "search");

    val action = "dev.davidhua.anishelf.shortcut.$id"

    companion object {
        fun fromAction(action: String?): LauncherShortcut? = entries.firstOrNull { it.action == action }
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
