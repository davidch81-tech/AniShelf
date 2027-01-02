package dev.davidhua.anishelf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class StreamingTarget(
    val service: String,
    val name: String,
    val webUrl: String,
    val packages: List<String>,
    val requiresPastedTitle: Boolean = false,
    val exactTitle: Boolean = false,
)

internal fun streamingOpenUrl(provider: String, title: String, region: String?, direct: String? = null): String? {
    val name = provider.lowercase(Locale.ROOT)
    val service = when {
        "amazon" in name || name == "prime video" -> "prime"
        name.startsWith("netflix") -> "netflix"
        name.startsWith("disney plus") || name.startsWith("disney+") -> "disney"
        name.startsWith("hulu") -> "hulu"
        name == "fod" || name.startsWith("fod ") -> "fod"
        name.startsWith("crunchyroll") -> "crunchyroll"
        name.startsWith("apple tv") -> "apple"
        else -> return null
    }
    return Uri.Builder().scheme("anishelf-provider").authority("open")
        .appendQueryParameter("service", service)
        .appendQueryParameter("title", title)
        .appendQueryParameter("region", region.orEmpty())
        .apply { direct?.let { appendQueryParameter("direct", it) } }
        .build().toString()
}

internal fun streamingTarget(uri: Uri): StreamingTarget? {
    if (uri.scheme != "anishelf-provider" || uri.host != "open") return null
    val title = uri.getQueryParameter("title").orEmpty()
    val region = uri.getQueryParameter("region").orEmpty().uppercase(Locale.ROOT)
    fun search(base: String, key: String) = Uri.parse(base).buildUpon()
        .appendQueryParameter(key, title).build().toString()
    val target = when (uri.getQueryParameter("service")) {
        "netflix" -> StreamingTarget("netflix", "Netflix",
            search("https://www.netflix.com/search", "q"), listOf("com.netflix.mediaclient"))
        "disney" -> StreamingTarget("disney", "Disney+",
            "https://www.disneyplus.com/", listOf("com.disney.disneyplus"), requiresPastedTitle = true)
        "prime" -> StreamingTarget("prime", "Prime Video",
            search("https://www.primevideo.com/search", "phrase"), listOf("com.amazon.avod.thirdpartyclient"))
        "hulu" -> if (region == "JP") StreamingTarget("hulu", "Hulu",
            search("https://www.hulu.jp/search", "q"), listOf("jp.happyon.android"))
        else StreamingTarget("hulu", "Hulu",
            search("https://www.hulu.com/search", "q"), listOf("com.hulu.plus"))
        "fod" -> StreamingTarget("fod", "FOD",
            "https://fod.fujitv.co.jp/", listOf("air.jp.co.fujitv.fodviewer"), requiresPastedTitle = true)
        "crunchyroll" -> StreamingTarget("crunchyroll", "Crunchyroll",
            search("https://www.crunchyroll.com/search", "q"), listOf("com.crunchyroll.crunchyroid"))
        "apple" -> StreamingTarget("apple", "Apple TV",
            "https://tv.apple.com/",
            listOf("com.apple.atve.androidtv.appletv"), requiresPastedTitle = true)
        else -> return null
    }
    val allowedHosts = when (target.service) {
        "prime" -> listOf("primevideo.com", "amazon.com", "amazon.co.jp", "amazon.co.uk",
            "amazon.de", "amazon.fr", "amazon.it", "amazon.es", "amazon.in", "amazon.com.au",
            "amazon.com.br", "amazon.com.mx", "amazon.ca")
        "hulu" -> listOf(if (region == "JP") "hulu.jp" else "hulu.com")
        else -> listOf(Uri.parse(target.webUrl).host.orEmpty().removePrefix("www."))
    }
    val direct = uri.getQueryParameter("direct")?.toHttpUrlOrNull()?.takeIf { link ->
        link.isHttps && link.username.isEmpty() && link.password.isEmpty() && link.port == 443 &&
            allowedHosts.any { host -> link.host == host || link.host.endsWith(".$host") }
    }
    return if (direct == null) target else target.copy(
        webUrl = direct.toString(), requiresPastedTitle = false, exactTitle = true,
    )
}

internal fun openStreamingProvider(context: Context, uri: Uri): Boolean {
    val target = streamingTarget(uri) ?: return false
    val title = uri.getQueryParameter("title").orEmpty()
    fun copyTitle() {
        if (title.isBlank()) return
        val copied = runCatching {
            checkNotNull(context.getSystemService(ClipboardManager::class.java))
                .setPrimaryClip(ClipData.newPlainText("AniShelf", title))
        }.isSuccess
        if (copied) Toast.makeText(context,
            "已复制「$title」，可在 ${target.name} 中粘贴搜索", Toast.LENGTH_LONG).show()
    }
    fun view() = Intent(Intent.ACTION_VIEW, Uri.parse(target.webUrl))
        .addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    for (packageName in target.packages) {
        if (context.tryOpen(view().setPackage(packageName))) {
            if (target.requiresPastedTitle) copyTitle()
            return true
        }
        if (!target.exactTitle) {
            val launch = context.packageManager.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launch != null && context.tryOpen(launch)) {
                copyTitle()
                return true
            }
        }
    }
    val opened = context.tryOpen(view())
    if (opened && target.requiresPastedTitle) copyTitle()
    return opened
}
