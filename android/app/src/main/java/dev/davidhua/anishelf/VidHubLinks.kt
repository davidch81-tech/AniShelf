package dev.davidhua.anishelf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

internal fun openVidHub(context: Context, uri: Uri): Boolean {
    val keyword = uri.getQueryParameter("keyword").orEmpty()
    val copied = keyword.isNotBlank() && runCatching {
        checkNotNull(context.getSystemService(ClipboardManager::class.java))
            .setPrimaryClip(ClipData.newPlainText("AniShelf", keyword))
    }.isSuccess
    val launch = context.packageManager.getLaunchIntentForPackage("com.oumi.utility.media.hub")
        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (launch == null || !context.tryOpen(launch)) {
        return context.tryOpen(Intent(Intent.ACTION_VIEW, Uri.parse("https://okaapps.com/product/1659622164"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val message = when {
        copied -> "已复制「$keyword」，点击 VidHub 右上角搜索后粘贴"
        keyword.isNotBlank() -> "点击 VidHub 右上角搜索，输入「$keyword」"
        else -> "已打开 VidHub"
    }
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    return true
}
