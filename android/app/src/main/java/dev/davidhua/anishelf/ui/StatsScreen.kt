package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Surface
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: LibraryViewModel, onBack: () -> Unit) = ExpressivePage {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val colors = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("概况", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
                scrollBehavior = behavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                MetricCard(
                    count = stats.total,
                    label = "总动画数",
                    icon = Icons.Outlined.VideoLibrary,
                    background = colors.primaryContainer,
                    foreground = colors.onPrimaryContainer,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    featured = true,
                )
            }
            item {
                Row(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricCard(stats.watched, "看完", Icons.Outlined.CheckCircle,
                        colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f))
                    MetricCard(stats.watching, "在看", Icons.Outlined.PlayArrow,
                        colors.tertiaryContainer, colors.onTertiaryContainer, Modifier.weight(1f))
                }
            }
            item {
                Row(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricCard(stats.favorite, "收藏", Icons.Outlined.Favorite,
                        colors.tertiaryContainer, colors.onTertiaryContainer, Modifier.weight(1f))
                    MetricCard(stats.planned, "想看", Icons.Outlined.BookmarkBorder,
                        colors.secondaryContainer, colors.onSecondaryContainer, Modifier.weight(1f))
                }
            }

            item { DetailCard(stats) }

            item {
                Text(
                    text = "统计只根据本机数据计算；“时长”是按 TMDb 单集时长估算的，" +
                        "没有 TMDb 资料的条目不计入。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MetricCard(
    count: Int,
    label: String,
    icon: ImageVector,
    background: Color,
    foreground: Color,
    modifier: Modifier,
    featured: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(if (featured) 32.dp else 24.dp),
        color = background,
        contentColor = foreground,
    ) {
        Column(
            modifier = Modifier.padding(if (featured) 22.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(if (featured) 16.dp else 12.dp),
                color = foreground.copy(alpha = 0.10f),
                contentColor = foreground,
            ) {
                Box(
                    modifier = Modifier.size(if (featured) 44.dp else 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, Modifier.size(if (featured) 24.dp else 20.dp))
                }
            }
            Text(
                text = count.toString(),
                style = if (featured) MaterialTheme.typography.displayLarge else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun DetailCard(stats: LibraryStats) {
    Card(modifier = Modifier.padding(top = 8.dp).widthIn(max = 640.dp).fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "资料库详情", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            DetailRow("电影", stats.movies.toString())
            DetailRow("动画系列", stats.series.toString())
            DetailRow("季", stats.seasons.toString())
            DetailRow("含笔记", stats.withNotes.toString())
            DetailRow("分集笔记", stats.withEpisodeNotes.toString())
            DetailRow("总集数", stats.episodeCount.toString())
            DetailRow("已看时长", formatMinutes(stats.watchedMinutes))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
}

private fun formatMinutes(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "—"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
        hours > 0 -> "${hours}h"
        else -> "${minutes}m"
    }
}
