package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.directProviderLink
import dev.davidhua.anishelf.streamingOpenUrl
import dev.davidhua.anishelf.LocalDisplayClock
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenu
import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.Language
import coil.imageLoader
import coil.request.ImageRequest
import coil.compose.AsyncImage
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.data.RegionalWatchProviders
import java.util.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.TmdbSocialLink
import dev.davidhua.anishelf.data.confirmedAlarmPremiere
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.rememberCoroutineScope

@Composable
internal fun EntryOpenPlatforms(
    entry: EntryEntity,
    loadSocialLinks: suspend (EntryEntity) -> List<TmdbSocialLink>,
    loadWatchProviders: suspend (EntryEntity) -> Map<String, RegionalWatchProviders>,
    loadDirectProviderLinks: suspend (EntryEntity, String) -> Map<String, String>,
    loadOfficialHomepage: suspend (EntryEntity) -> String?,
    defaultRegion: String,
    onBack: (() -> Unit)? = null,
    onOpenUrl: (String) -> Unit,
) {
    val searches = remember(entry.displayTitle) {
        val query = Uri.encode(entry.displayTitle)
        listOf(
            OpenDestination("YouTube", "https://www.youtube.com/results?search_query=$query", R.drawable.brand_youtube),
            OpenDestination("哔哩哔哩", "bilibili://search?keyword=$query", R.drawable.brand_bilibili),
            OpenDestination("VidHub", "vidhub://search?keyword=$query", R.drawable.brand_vidhub),
            OpenDestination("Netflix", "https://www.netflix.com/search?q=$query", R.drawable.brand_netflix),
        )
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回作品操作")
                }
            }
            Text("打开", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                entry.displayTitle,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.tmdbId != null) {
            key(entry.tmdbId, entry.mediaType, entry.animeType, entry.seasonNumber) {
                EntryCommunity(entry, loadSocialLinks, loadOfficialHomepage, onOpenUrl)
                HorizontalDivider()
                EntryWatchProviders(entry, loadWatchProviders, loadDirectProviderLinks, defaultRegion, searches, onOpenUrl)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OpenSectionTitle("观看和搜索")
                OpenDestinationGrid(searches) { onOpenUrl(it.url) }
            }
        }
    }
}

private data class OpenDestination(
    val name: String,
    val url: String,
    val icon: Int? = null,
    val logo: String? = null,
    val provider: Boolean = false,
)

@Composable
private fun OpenSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun EntryCommunity(
    entry: EntryEntity,
    loadSocialLinks: suspend (EntryEntity) -> List<TmdbSocialLink>,
    loadOfficialHomepage: suspend (EntryEntity) -> String?,
    onOpenUrl: (String) -> Unit,
) {
    var homepage by remember { mutableStateOf<String?>(null) }
    var links by remember { mutableStateOf<List<TmdbSocialLink>?>(null) }
    var homepageLoaded by remember { mutableStateOf(false) }
    var homepageFailed by remember { mutableStateOf(false) }
    var socialFailed by remember { mutableStateOf(false) }
    var homepageAttempt by remember { mutableIntStateOf(0) }
    var socialAttempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(homepageAttempt) {
        homepageFailed = false
        try {
            homepage = loadOfficialHomepage(entry)
            homepageLoaded = true
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            homepageFailed = true
        }
    }
    LaunchedEffect(socialAttempt) {
        socialFailed = false
        try {
            links = loadSocialLinks(entry)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            socialFailed = true
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OpenSectionTitle("社区")
        homepage?.let { url ->
            CommunityLinkRow("官方网站", Uri.parse(url).host.orEmpty(), null, url, onOpenUrl)
        }
        links.orEmpty().forEach { link ->
            val account = Uri.parse(link.url).lastPathSegment?.takeIf(String::isNotBlank)?.let { "@$it" }
            CommunityLinkRow(link.platform, account.orEmpty(), socialBrandIcon(link.platform), link.url, onOpenUrl)
        }
        if (homepageFailed) RetryNotice("暂时无法加载官网链接") { homepageAttempt++ }
        if (socialFailed) RetryNotice("暂时无法加载社区链接") { socialAttempt++ }
        if (!homepageLoaded && !homepageFailed || links == null && !socialFailed) {
            ContentLoading("正在加载社区链接", Modifier.size(24.dp))
        } else if (homepageLoaded && homepage == null && links?.isEmpty() == true) {
            OpenSectionNote("TMDB 暂未收录社区链接")
        }
    }
}

private fun socialBrandIcon(platform: String): Int? = when (platform) {
    "Facebook" -> R.drawable.brand_facebook
    "Instagram" -> R.drawable.brand_instagram
    "X" -> R.drawable.brand_x
    else -> null
}

@Composable
private fun CommunityLinkRow(
    title: String,
    account: String,
    icon: Int?,
    url: String,
    onOpenUrl: (String) -> Unit,
) {
    androidx.compose.material3.Surface(
        onClick = { onOpenUrl(url) },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon == null) Icon(Icons.Outlined.Language, null, Modifier.size(24.dp))
            else androidx.compose.foundation.Image(
                painterResource(icon), null, Modifier.size(24.dp),
                colorFilter = if (icon == R.drawable.brand_x) ColorFilter.tint(MaterialTheme.colorScheme.onSurface) else null,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                if (account.isNotBlank()) Text(
                    account, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun EntryWatchProviders(
    entry: EntryEntity,
    load: suspend (EntryEntity) -> Map<String, RegionalWatchProviders>,
    loadDirectLinks: suspend (EntryEntity, String) -> Map<String, String>,
    defaultRegion: String,
    searches: List<OpenDestination>,
    onOpenUrl: (String) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val deviceRegion = locale.country.takeIf(String::isNotBlank)
    val preferredRegion = defaultRegion.takeIf(String::isNotBlank) ?: deviceRegion
    var region by rememberSaveable(preferredRegion) { mutableStateOf(preferredRegion) }
    var showRegions by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<Map<String, RegionalWatchProviders>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            results = load(entry)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    fun regionName(code: String) = Locale("", code).getDisplayCountry(locale).ifBlank { code }
    val catalog = results
    val active = catalog?.get(region)
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    val directLinks = remember(entry.id, entry.tmdbId, entry.mediaType, region, active != null) {
        CompletableDeferred<Map<String, String>>()
    }
    LaunchedEffect(directLinks) {
        try {
            val country = region
            val links = if (active != null && country != null) {
                withTimeoutOrNull(6_000) { loadDirectLinks(entry, country) }.orEmpty()
            } else emptyMap()
            directLinks.complete(links)
        } catch (cancel: CancellationException) {
            directLinks.cancel(cancel)
            throw cancel
        } catch (_: Exception) {
            directLinks.complete(emptyMap())
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OpenSectionTitle("观看和搜索", Modifier.weight(1f))
            if (!catalog.isNullOrEmpty()) {
                Box {
                    TextButton(onClick = { showRegions = true }) {
                        Text(region?.let(::regionName) ?: "选择地区")
                        Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
                    }
                    DropdownMenu(showRegions, { showRegions = false }, modifier = Modifier.heightIn(max = 320.dp)) {
                        (catalog.keys + listOfNotNull(preferredRegion)).sortedBy(::regionName).forEach { code ->
                            DropdownMenuItem(text = { Text(regionName(code)) }, onClick = {
                                region = code
                                showRegions = false
                            })
                        }
                    }
                }
            }
        }
        when {
            failed -> RetryNotice("暂时无法加载观看平台") { attempt++ }
            catalog == null -> ContentLoading("正在加载观看平台", Modifier.size(24.dp))
            active == null -> OpenSectionNote(when {
                catalog.isEmpty() -> "TMDB 暂未收录观看平台"
                region == null -> "选择地区查看可用平台"
                else -> "此地区暂无收录，可切换地区"
            })
            else -> Unit
        }
        val providerDestinations = active?.let { available ->
            available.providers.map { provider ->
                OpenDestination(
                    provider.name,
                    streamingOpenUrl(provider.name, entry.seriesTitle, region) ?: available.url,
                    streamingBrandIcon(provider.name),
                    provider.logoPath?.let { "https://image.tmdb.org/t/p/w92$it" },
                    provider = true,
                )
            }
        }.orEmpty()
        val leadingSearches = searches.take(2)
        val remainingSearches = searches.drop(2)
        val destinations = (leadingSearches + providerDestinations + remainingSearches)
            .distinctBy { it.name.lowercase(Locale.ROOT) }
        val context = LocalContext.current
        val logos = destinations.filter { it.icon == null }.mapNotNull { it.logo }.distinct()
        LaunchedEffect(context, logos) {
            logos.forEach { context.imageLoader.enqueue(providerLogoRequest(context, it)) }
        }
        if (opening) OpenSectionNote("正在查找直达链接…")
        OpenDestinationGrid(destinations, enabled = !opening) { destination ->
            if (!destination.provider) {
                onOpenUrl(destination.url)
            } else if (!opening) {
                opening = true
                scope.launch {
                    try {
                        val direct = directProviderLink(directLinks.await(), destination.name)
                        val target = direct?.let {
                            streamingOpenUrl(destination.name, entry.seriesTitle, region, it)
                        } ?: destination.url
                        onOpenUrl(target)
                    } finally {
                        opening = false
                    }
                }
            }
        }
        OpenSectionNote("观看平台资料由 JustWatch 提供")
        OpenSectionNote("可能需要跳转到TMDB专页继续操作。")
    }
}

@Composable
private fun OpenSectionNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun streamingBrandIcon(name: String): Int? {
    val normalized = name.lowercase(Locale.ROOT)
    return when {
        normalized.startsWith("netflix") -> R.drawable.brand_netflix
        normalized.startsWith("amazon prime video") || normalized == "prime video" -> R.drawable.brand_primevideo
        normalized == "amazon video" -> R.drawable.brand_amazon
        normalized in setOf("disney plus", "disney+", "disneyplus") -> R.drawable.brand_disneyplus
        normalized == "hulu" -> R.drawable.brand_hulu
        normalized.startsWith("crunchyroll") -> R.drawable.brand_crunchyroll
        normalized.startsWith("apple tv") -> R.drawable.brand_appletv
        else -> null
    }
}

private fun providerLogoRequest(context: Context, url: String): ImageRequest =
    ImageRequest.Builder(context).data(url).size(96).crossfade(false).build()

@Composable
private fun OpenDestinationGrid(
    items: List<OpenDestination>,
    enabled: Boolean = true,
    onOpen: (OpenDestination) -> Unit,
) {
    val context = LocalContext.current
    val placeholder = rememberVectorPainter(Icons.Outlined.Movie)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(4).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { item ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 88.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(enabled = enabled, role = Role.Button) { onOpen(item) }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    ) {
                        Box(Modifier.size(32.dp).clip(MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                            when {
                                item.icon != null -> androidx.compose.foundation.Image(
                                    painterResource(item.icon), null, Modifier.size(28.dp),
                                    colorFilter = if (item.icon in setOf(R.drawable.brand_x, R.drawable.brand_appletv, R.drawable.brand_disneyplus))
                                        ColorFilter.tint(MaterialTheme.colorScheme.onSurface) else null,
                                )
                                item.logo != null -> AsyncImage(
                                    remember(context, item.logo) { providerLogoRequest(context, item.logo) },
                                    null, Modifier.size(32.dp), placeholder = placeholder, error = placeholder,
                                )
                                else -> Icon(Icons.Outlined.Movie, null, Modifier.size(24.dp))
                            }
                        }
                        Text(
                            item.name, style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center, minLines = 2, maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun DetailMaintenanceSheet(
    refreshing: Boolean,
    onDismiss: () -> Unit,
    onViewMatch: () -> Unit,
    onRefresh: () -> Unit,
    onAddToCategory: () -> Unit,
    onDelete: () -> Unit,
) {
    AppSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            EntrySheetHeading("资料维护")
            Column(Modifier.padding(horizontal = 24.dp)) {
                DropdownMenuItem(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    text = { Text("查看匹配") },
                    leadingIcon = { Icon(Icons.Outlined.Movie, null) },
                    onClick = onViewMatch,
                )
                DropdownMenuItem(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    text = { Text(if (refreshing) "正在刷新…" else "刷新元数据") },
                    leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                    enabled = !refreshing,
                    onClick = onRefresh,
                )
                DropdownMenuItem(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    text = { Text("添加到分类") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
                    onClick = onAddToCategory,
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    text = { Text("从资料库删除", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
internal fun EntryMatchSheet(
    entry: EntryEntity,
    refreshing: Boolean,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRematch: () -> Unit,
) {
    val url = tmdbPageUrl(entry)
    val premiere = remember(entry) {
        entry.confirmedAlarmPremiere(LocalDate.now())?.takeIf { (it.atMillis ?: 0L) >= System.currentTimeMillis() }
    }
    AppSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            EntrySheetHeading("匹配信息", onBack)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PosterImage(entry, Modifier.size(width = 64.dp, height = 96.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.displayTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        entry.tmdbId?.let { "已匹配 TMDb · ID $it" } ?: "尚未匹配 TMDb",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    entry.releaseDate?.takeIf(String::isNotBlank)?.let { Text("首播 ${dateLabel(it)}") }
                }
            }
            premiere?.atMillis?.let { millis ->
                val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
                    .format(LocalDisplayClock.current.full)
                Text(
                    "下次播出 S${premiere.season}E${premiere.number} · $date",
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (url != null) {
                DropdownMenuItem(
                    text = { Text("打开 TMDb 专页") },
                    trailingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                    onClick = { onOpenUrl(url) },
                )
            }
            DropdownMenuItem(
                text = { Text(if (url == null) "匹配 TMDb" else "重新匹配 TMDb") },
                leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                enabled = !refreshing,
                onClick = onRematch,
            )
        }
    }
}

@Composable
private fun EntrySheetHeading(title: String, onBack: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack == null) 24.dp else 12.dp, end = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回作品操作")
            }
        }
        SheetTitle(title)
    }
}
