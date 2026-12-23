package dev.davidhua.anishelf.ui

import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import java.time.ZoneId
import java.time.LocalDate
import java.time.Instant
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.WatchStatus

/** TMDb 海报地址。path 形如 "/abc123.jpg"。 */
fun posterUrl(path: String?, width: Int = 342): String? =
    path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w$width$it" }

fun backdropUrl(path: String?): String? =
    path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" }

fun tmdbPageUrl(entry: EntryEntity): String? {
    val id = entry.tmdbId ?: return null
    return when (entry.animeType) {
        "movie" -> "https://www.themoviedb.org/movie/$id"
        "season" -> "https://www.themoviedb.org/tv/$id/season/${entry.seasonNumber ?: 1}"
        else -> "https://www.themoviedb.org/tv/$id"
    }
}

fun WatchStatus.chipLabel(): String = label

/** 5 分制展示（数据库里仍是 0–10）。 */
fun scoreText5(score: Double?): String = when {
    score == null -> "未评分"
    else -> {
        val value = score / 2.0
        if (value % 1.0 == 0.0) "★ ${value.toInt()}" else "★ $value"
    }
}

fun scoreText(score: Double?): String = when {
    score == null -> "未评分"
    score % 1.0 == 0.0 -> "★ ${score.toInt()}"
    else -> "★ $score"
}

fun progressText(entry: EntryEntity): String {
    if (entry.animeType == "movie") {
        // 电影不按集数记录，只显示状态
        return WatchStatus.from(entry.watchStatus).label
    }
    val total = entry.totalEpisodes
    val current = entry.currentEpisode ?: 0
    return when {
        total != null && total > 0 -> "第 $current / $total 集"
        current > 0 -> "第 $current 集"
        else -> WatchStatus.from(entry.watchStatus).label
    }
}

@Composable
fun PosterImage(
    entry: EntryEntity,
    modifier: Modifier = Modifier,
    width: Int = 342,
) {
    val url = posterUrl(entry.posterPath, width)
    if (url == null) {
        PlaceholderPoster(entry.title, modifier)
    } else {
        AsyncImage(
            model = url,
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    }
}

@Composable
fun PlaceholderPoster(title: String, modifier: Modifier = Modifier) {
    val palette = listOf(
        Color(0xFF3E5C4B), Color(0xFF5B4A6B), Color(0xFF6B4A3E),
        Color(0xFF3E4A6B), Color(0xFF4A6B5B),
    )
    val color = palette[(title.hashCode() and 0x7FFFFFFF) % palette.size]
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.65f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title.take(1),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
        )
    }
}


/**
 * 五星制评分：满分 5 分，点星星左半边给半星（0.5），右半边给整星。
 * 数据库里仍按 0–10 存（和 iOS 导出兼容），界面只换算成 5 分制。
 */
@Composable
fun StarRating(
    score: Double?,
    onScore: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val value = (score ?: 0.0) / 2.0
    val haptics = rememberHaptics()
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        for (index in 1..5) {
            val full = value + 0.01 >= index
            val half = !full && value + 0.01 >= index - 0.5
            val icon = when {
                full -> Icons.Filled.Star
                half -> Icons.AutoMirrored.Filled.StarHalf
                else -> Icons.Filled.StarBorder
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .pointerInput(index) {
                        detectTapGestures { offset ->
                            val leftHalf = offset.x < size.width / 2f
                            val picked = index - if (leftHalf) 0.5 else 0.0
                            haptics.select()
                            onScore(picked * 2.0)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = "$index 星",
                    tint = if (value + 0.01 >= index - 0.5) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    modifier = Modifier.size(38.dp),
                )
            }
        }
    }
}

@Composable
fun EpisodeProgressSlider(
    current: Int,
    total: Int,
    onProgressChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (total <= 0) return
    val haptics = rememberHaptics()
    var preview by remember(current, total) { mutableIntStateOf(current.coerceIn(0, total)) }
    androidx.compose.material3.Slider(
        value = preview.toFloat(),
        onValueChange = { value ->
            val next = value.roundToInt()
            if (next != preview) haptics.tick()
            preview = next
        },
        valueRange = 0f..total.toFloat(),
        steps = if (total <= 24) total - 1 else 0,
        onValueChangeFinished = {
            haptics.select()
            onProgressChange(preview)
        },
        modifier = modifier.fillMaxWidth().semantics {
            contentDescription = "观看进度"
            stateDescription = "已看 $preview 集，共 $total 集"
        },
    )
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
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (title != null) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
            }
            content()
        }
    }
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
        if (profilePath != null) {
            AsyncImage(
                model = "https://image.tmdb.org/t/p/w185$profilePath",
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = name.take(1), style = MaterialTheme.typography.titleMedium)
            }
        }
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

@Composable
fun HorizontalPeopleRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
    }
}
