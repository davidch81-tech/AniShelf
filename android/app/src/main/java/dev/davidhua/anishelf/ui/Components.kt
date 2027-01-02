package dev.davidhua.anishelf.ui

import java.time.ZoneId
import java.time.LocalDate
import java.time.Instant
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.data.isTmdbMovie

/** TMDb 海报地址。path 形如 "/abc123.jpg"。 */
fun posterUrl(path: String?, width: Int = 342): String? =
    path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w$width$it" }

fun backdropUrl(path: String?): String? =
    path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" }

fun tmdbPageUrl(entry: EntryEntity): String? {
    val id = entry.tmdbId ?: return null
    return when {
        entry.isTmdbMovie -> "https://www.themoviedb.org/movie/$id"
        entry.animeType == "season" -> "https://www.themoviedb.org/tv/$id/season/${entry.seasonNumber ?: 1}"
        else -> "https://www.themoviedb.org/tv/$id"
    }
}

/** 5 分制展示（数据库里仍是 0–10）。 */
fun scoreText5(score: Double?): String = when {
    score == null -> "未评分"
    else -> {
        val value = score / 2.0
        if (value % 1.0 == 0.0) "★ ${value.toInt()}" else "★ $value"
    }
}

fun progressText(entry: EntryEntity): String {
    if (entry.animeType == "movie") {
        // 电影不按集数记录，只显示状态
        return WatchStatus.from(entry.watchStatus).label
    }
    val total = if (entry.progressSeason != null) entry.progressTotal else entry.totalEpisodes
    val current = entry.currentEpisode ?: 0
    return when {
        total != null && total > 0 -> "已看 $current / $total 集"
        current > 0 -> "已看 $current 集"
        else -> WatchStatus.from(entry.watchStatus).label
    }
}

/** yyyy-MM-dd；导入的 ISO8601 时间会截成日期。 */
fun dateLabel(raw: String?): String {
    if (raw.isNullOrBlank()) return "未设置"
    return parseDate(raw)?.toString() ?: raw
}

fun parseDate(raw: String?): LocalDate? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()
        ?: runCatching { LocalDate.parse(raw.take(10)) }.getOrNull()
}

@Composable
fun PersonCard(
    name: String,
    subtitle: String,
    profilePath: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .width(86.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(
            url = posterUrl(profilePath, 185),
            modifier = Modifier.size(70.dp).clip(CircleShape),
            title = name,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
