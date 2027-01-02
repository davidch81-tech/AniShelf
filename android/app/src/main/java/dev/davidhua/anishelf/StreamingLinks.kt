package dev.davidhua.anishelf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class StreamingTarget(
    val service: String,
    val name: String,
    val webUrl: String,
    val packages: List<String>,
    val requiresPastedTitle: Boolean = false,
    val exactTitle: Boolean = false,
)

internal fun streamingService(provider: String): String? {
    val name = provider.lowercase(Locale.ROOT).trim()
    if (name.isEmpty()) return null
    if ("dvd" in name || "blu-ray" in name || "blu ray" in name || "mx player" in name) return null
    return when {
        name.startsWith("netflix") -> "netflix"
        name.startsWith("disney plus") || name.startsWith("disney+") || name == "disneyplus" -> "disney"
        isPrimeProvider(name) -> "prime"
        name == "hulu" || name.startsWith("hulu ") -> "hulu"
        name == "fod" || name.startsWith("fod ") -> "fod"
        name == "crunchyroll" || name.startsWith("crunchyroll ") -> "crunchyroll"
        name.startsWith("apple tv") -> "apple"
        else -> null
    }
}

private fun isPrimeProvider(name: String): Boolean =
    name == "prime video" || name.startsWith("prime video") ||
        name.startsWith("amazon prime") || name == "amazon video" ||
        name.endsWith("amazon channel") || "amazon channel" in name

internal fun streamingOpenUrl(provider: String, title: String, region: String?, direct: String? = null): String? {
    val service = streamingService(provider) ?: return null
    return Uri.Builder().scheme("anishelf-provider").authority("open")
        .appendQueryParameter("service", service)
        .appendQueryParameter("title", title)
        .appendQueryParameter("region", region.orEmpty())
        .apply { direct?.let { appendQueryParameter("direct", it) } }
        .build().toString()
}

internal fun officialProviderUrl(raw: String): String? {
    val parsed = raw.toHttpUrlOrNull() ?: return null
    val resolved = unwrapAffiliateUrl(parsed) ?: parsed
    return resolved.takeIf {
        it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.port == 443
    }?.toString()
}

internal fun directProviderLink(links: Map<String, String>, provider: String): String? {
    val name = provider.trim().lowercase(Locale.ROOT)
    if (name.isEmpty()) return null
    links[name]?.let { return it }
    val requested = normalizedProviderAlias(name)
    if (requested != name) {
        links[requested]?.let { return it }
        links.entries.firstOrNull { normalizedProviderAlias(it.key) == requested }?.value?.let { return it }
    }
    val service = streamingService(provider) ?: return null
    val candidates = links.entries.filter { streamingService(it.key) == service }
    return when (service) {
        "prime" -> primeFallbackLink(candidates, requested)
        "apple" -> appleFallbackLink(candidates, requested)
        else -> candidates.minByOrNull { if ("store" in it.key) 1 else 0 }?.value
    }
}

private fun normalizedProviderAlias(name: String): String =
    name.replace("apple tv+", "apple tv").replace("apple tv plus", "apple tv")

private fun primeFallbackLink(
    candidates: List<Map.Entry<String, String>>,
    requested: String,
): String? {
    if ("amazon channel" in requested) return null
    val generic = candidates.filter { "amazon channel" !in it.key }
    if (generic.isEmpty()) return null
    val wantsAds = "ads" in requested
    return generic.minByOrNull { entry ->
        val adsPenalty = if (("ads" in entry.key) == wantsAds) 0 else 1
        val kind = when {
            entry.key.startsWith("amazon prime") || entry.key.startsWith("prime video") -> 0
            entry.key == "amazon video" -> 1
            else -> 2
        }
        adsPenalty * 10 + kind
    }?.value
}

private fun appleFallbackLink(
    candidates: List<Map.Entry<String, String>>,
    requested: String,
): String? {
    val wantsStore = "store" in requested
    return candidates.firstOrNull { ("store" in it.key) == wantsStore }?.value
}

private fun unwrapAffiliateUrl(url: HttpUrl): HttpUrl? {
    if (url.host != "pxf.io" && !url.host.endsWith(".pxf.io")) return null
    return url.queryParameter("u")?.toHttpUrlOrNull()
}

private fun hostMatches(host: String, allowed: String): Boolean =
    host == allowed || host.endsWith(".$allowed")

private fun isOfficialPrimeHost(host: String): Boolean {
    val value = host.lowercase(Locale.ROOT)
    if (hostMatches(value, "primevideo.com")) return true
    val labels = value.split('.')
    val amazon = labels.indexOf("amazon")
    if (amazon < 0) return false
    val rest = labels.drop(amazon + 1)
    return rest == listOf("com") ||
        rest.size == 1 && rest[0].length == 2 ||
        rest.size == 2 && rest[0] in setOf("co", "com") && rest[1].length == 2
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
        "hulu" -> listOf(if (region == "JP") "hulu.jp" else "hulu.com")
        "prime" -> emptyList()
        else -> listOf(Uri.parse(target.webUrl).host.orEmpty().removePrefix("www."))
    }
    val direct = uri.getQueryParameter("direct")?.let(::officialProviderUrl)?.toHttpUrlOrNull()?.takeIf { link ->
        if (target.service == "prime") isOfficialPrimeHost(link.host)
        else allowedHosts.any { host -> hostMatches(link.host, host) }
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
