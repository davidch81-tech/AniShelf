package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.LocalDisplayClock
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.TmdbSocialLink
import dev.davidhua.anishelf.data.confirmedAlarmPremiere
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException

@Composable
internal fun EntryOpenPlatforms(
    entry: EntryEntity,
    loadSocialLinks: suspend (EntryEntity) -> List<TmdbSocialLink>,
    onBack: (() -> Unit)? = null,
    onOpenUrl: (String) -> Unit,
) {
    val searches = remember(entry.displayTitle) {
        val query = Uri.encode(entry.displayTitle)
        listOf(
            "VidHub" to "vidhub://search?keyword=$query",
            "哔哩哔哩" to "bilibili://search?keyword=$query",
            "YouTube" to "https://www.youtube.com/results?search_query=$query",
            "Netflix" to "https://www.netflix.com/search?q=$query",
        )
    }
    EntrySheetHeading("打开", onBack)
    Text(
        entry.displayTitle,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    tmdbPageUrl(entry)?.let { url ->
        EntryOpenRow("TMDb 专页", url, onOpenUrl)
        key(entry.tmdbId, entry.mediaType, entry.animeType) {
            EntrySocialLinks(entry, loadSocialLinks, onOpenUrl)
        }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
    }
    Text(
        "按剧名搜索",
        modifier = Modifier.padding(horizontal = 24.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    searches.forEach { (name, url) -> EntryOpenRow(name, url, onOpenUrl) }
}

@Composable
private fun EntrySocialLinks(
    entry: EntryEntity,
    loadSocialLinks: suspend (EntryEntity) -> List<TmdbSocialLink>,
    onOpenUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var links by remember { mutableStateOf<List<TmdbSocialLink>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(attempt) {
        error = null
        try {
            links = loadSocialLinks(entry)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = context.networkFailure("无法加载 TMDb 社群链接，请检查网络或 TMDb 设置")
        }
    }
    val result = links
    when {
        error != null -> Column(Modifier.padding(horizontal = 24.dp)) {
            SheetError(error.orEmpty())
            TextButton(onClick = { attempt++ }) { Text("重试") }
        }
        result == null -> ContentLoading("正在加载 TMDb 社群链接", Modifier.padding(horizontal = 24.dp).size(24.dp))
        result.isEmpty() -> Text(
            "TMDb 未收录社群链接",
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        else -> result.forEach { EntryOpenRow(it.platform, it.url, onOpenUrl) }
    }
}

@Composable
private fun EntryOpenRow(name: String, url: String, onOpenUrl: (String) -> Unit) {
    DropdownMenuItem(
        text = { Text(name) },
        trailingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
        onClick = { onOpenUrl(url) },
    )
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
            DropdownMenuItem(
                text = { Text("查看匹配") },
                leadingIcon = { Icon(Icons.Outlined.Movie, null) },
                onClick = onViewMatch,
            )
            DropdownMenuItem(
                text = { Text(if (refreshing) "正在刷新…" else "刷新元数据") },
                leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                enabled = !refreshing,
                onClick = onRefresh,
            )
            DropdownMenuItem(
                text = { Text("添加到分类") },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
                onClick = onAddToCategory,
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                text = { Text("从资料库删除", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = onDelete,
            )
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
