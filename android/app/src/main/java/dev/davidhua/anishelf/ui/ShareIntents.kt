package dev.davidhua.anishelf.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Log
import android.widget.Toast
import dev.davidhua.anishelf.data.EntryEntity

internal fun openShareChooser(context: Context, intent: Intent, title: String? = null) {
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>().firstOrNull()
    val chooser = Intent.createChooser(intent, title)
    if (activity == null) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    (activity ?: context).startActivity(chooser)
}

internal fun shareTitle(context: Context, item: EntryEntity) {
    val text = listOfNotNull(item.displayTitle, tmdbPageUrl(item)).joinToString("\n")
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        openShareChooser(context, intent)
    } catch (error: ActivityNotFoundException) {
        Log.w("AniShelfShare", "System share sheet unavailable", error)
        Toast.makeText(context, "系统分享面板不可用", Toast.LENGTH_SHORT).show()
    } catch (error: SecurityException) {
        Log.w("AniShelfShare", "System blocked the share sheet", error)
        Toast.makeText(context, "系统限制了分享操作", Toast.LENGTH_SHORT).show()
    }
}
