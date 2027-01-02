package dev.davidhua.anishelf.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.LibraryStats
import dev.davidhua.anishelf.data.Period
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.data.completionTrend
import dev.davidhua.anishelf.ui.theme.PagePadding
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun StatsScreen(vm: LibraryViewModel, onBack: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    ViewingOverview(stats, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ViewingOverview(stats: LibraryStats?, onBack: () -> Unit) {
    val context = LocalContext.current
    val completed = stats?.statuses?.get(WatchStatus.WATCHED.raw) ?: 0
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("观影概况") },
            navigationIcon = { PageBackButton(onBack) },
            actions = {
                if (stats != null && stats.total > 0) IconButton(onClick = {
                    val message = "我的 AniShelf 资料库共 ${stats.total} 部作品，已看完 $completed 部，" +
                        "累计记录已看 ${stats.seenEpisodes} 集，收藏 ${stats.favorites} 部。"
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
                    context.startActivity(Intent.createChooser(send, "分享观影概况"))
                }) { Icon(Icons.Outlined.Share, "分享观影概况") }
            },
        )
    }) { padding ->
        if (stats == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                contentPadding = PaddingValues(start = PagePadding, end = PagePadding, top = 6.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { Summary(stats, completed) }
                if (stats.total == 0) {
                    item { Caption("将作品添加到资料库后，这里会显示观看进度、完看趋势和个人偏好。") }
                    return@LazyColumn
                }
                item {
                    Section("个人收藏与记录") {
                        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Metric(0, Icons.Outlined.FavoriteBorder, stats.favorites, "收藏作品")
                            Metric(1, Icons.Outlined.EditNote, stats.annotated, "含笔记的作品")
                        }
                    }
                }
                item {
                    Section("观看进度") {
                        Panel {
                            ValueRow("累计已看", "${stats.seenEpisodes} 集")
                            ValueRow("估算观看时长", formatMinutes(stats.minutes))
                            Caption("按各季进度和分集标记计数。时长含已看电影，分集优先使用单集片长，其次用剧集平均片长。无片长的部分不计入。")
                        }
                    }
                }
                item { ActivityChart(stats, completed) }
                item {
                    Section("资料库构成") {
                        Panel {
                            Distribution(listOf("动画系列" to (stats.types["series"] ?: 0),
                                "电影" to (stats.types["movie"] ?: 0), "独立季" to (stats.types["season"] ?: 0)))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ValueRow("收录总集数", "${stats.catalogEpisodes} 集")
                            ValueRow("分集笔记", "${stats.episodeNotes} 条")
                        }
                    }
                }
                if (stats.scores.sum() > 0) item {
                    Section("个人评分分布") {
                        Panel {
                            Bars(stats.scores.mapIndexed { i, count -> "${i + 1} 星" to count })
                            Caption("共 ${stats.scores.sum()} 部已评分作品，半星向上归档，例如 3.5 星计入 4 星。")
                        }
                    }
                }
                if (stats.genres.isNotEmpty()) item {
                    Section("资料库题材") {
                        Panel {
                            stats.genres.forEach { (name, count) ->
                                ValueRow(name, "$count 部")
                                LinearProgressIndicator(
                                    progress = { count.toFloat() / stats.genres.first().second },
                                    modifier = Modifier.fillMaxWidth().height(8.dp),
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    drawStopIndicator = {},
                                )
                            }
                            Caption("按资料库作品的题材标签计数，同一作品可有多个标签。")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = groupedItemShape(0, 1), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ValueRow(label: String, value: String, dot: Color? = null) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) Box(Modifier.size(9.dp).background(dot, CircleShape))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun RowScope.Metric(index: Int, icon: ImageVector, value: Int, label: String) {
    val colors = MaterialTheme.colorScheme
    val outer = 24.dp
    val inner = 6.dp
    val shape = if (index == 0) RoundedCornerShape(outer, inner, inner, outer)
        else RoundedCornerShape(inner, outer, outer, inner)
    Surface(Modifier.weight(1f).fillMaxHeight(), shape, colors.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = colors.primary)
            Text("$value", style = MaterialTheme.typography.headlineLarge)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun palette(): List<Color> {
    val c = MaterialTheme.colorScheme
    // A custom accent can assign identical primary, secondary and tertiary colors.
    return listOf(
        c.primary,
        c.tertiary.copy(alpha = .72f).compositeOver(c.surfaceContainer),
        c.secondary.copy(alpha = .46f).compositeOver(c.surfaceContainer),
        c.onSurface.copy(alpha = .20f).compositeOver(c.surfaceContainer),
        c.onSurface,
    )
}

@Composable
private fun Summary(stats: LibraryStats, completed: Int) {
    val counts = stats.statuses
    val status = listOf(WatchStatus.WATCHED, WatchStatus.WATCHING, WatchStatus.PLANNED, WatchStatus.DROPPED)
    val groups = status.map { (if (it == WatchStatus.WATCHED) "看完" else it.label) to (counts[it.raw] ?: 0) }
    val other = stats.total - groups.sumOf { it.second }
    val colors = MaterialTheme.colorScheme
    val ratio = if (stats.total == 0) 0f else completed.toFloat() / stats.total
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("资料库作品", style = MaterialTheme.typography.titleMedium)
                Text("${stats.total}", style = MaterialTheme.typography.displayMedium, color = colors.primary)
                Caption("已看完 $completed 部")
            }
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                    val stroke = Stroke(10.dp.toPx())
                    drawCircle(colors.surfaceContainerHighest, style = stroke)
                    drawArc(colors.primary, -90f, 360f * ratio, false, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (stats.total == 0) "—" else "${(100 * ratio).roundToInt()}%",
                        style = MaterialTheme.typography.titleLarge)
                    Caption("完看率")
                }
            }
        }
        if (stats.total > 0) Distribution(if (other > 0) groups + ("其他" to other) else groups)
    }
}

@Composable
private fun Distribution(groups: List<Pair<String, Int>>) {
    val colors = palette()
    Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        groups.forEachIndexed { index, (_, count) ->
            if (count > 0) Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(colors[index], CircleShape))
        }
    }
    val columns = if (groups.size == 4 && LocalDensity.current.fontScale < 1.35f) 2 else 1
    groups.chunked(columns).forEachIndexed { row, values ->
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            values.forEachIndexed { col, (label, count) ->
                Box(Modifier.weight(1f)) { ValueRow(label, "$count", colors[row * columns + col]) }
            }
        }
    }
}

@Composable
private fun ActivityChart(stats: LibraryStats, completed: Int) {
    var period by rememberSaveable { mutableStateOf(Period.All) }
    val today = LocalDate.now()
    val points = remember(stats.completions, period, today) { completionTrend(stats.completions, period, today) }
    val missing = completed - stats.completions.count { it <= today }
    Section("观影活动") {
        ChoiceButtons(Period.entries.map { it to it.title }, period, { period = it })
        Panel {
            val sum = points.sumOf { it.second }
            val unit = when (period) {
                Period.Month -> "${today.monthValue} 月 · 按日分组"
                Period.Year -> "${today.year} 年 · 按月分组"
                Period.All -> "按年分组"
            }
            ValueRow("完看趋势", "$sum 部")
            if (sum > 0) {
                Bars(points)
                Caption(unit)
            } else Caption("此时段暂无完看日期记录。")
            if (missing > 0) Caption("有 $missing 部已看完作品缺少有效的完看日期，未计入趋势。")
        }
    }
}

@Composable
private fun Bars(points: List<Pair<String, Int>>) {
    val max = points.maxOf { it.second }.coerceAtLeast(1)
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        points.forEach { (label, value) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.heightIn(min = 120.dp), verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$value", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.widthIn(max = 46.dp).fillMaxWidth(.86f).height(86.dp * (value.toFloat() / max))
                        .background(if (value == max) colors.primary else lerp(colors.primary, colors.surface, .36f),
                            RoundedCornerShape(8.dp)))
                }
                Text(label, Modifier.padding(top = 6.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

private fun formatMinutes(total: Long): String = when {
    total <= 0 -> "暂无片长数据"
    total < 60 -> "$total 分钟"
    total % 60 == 0L -> "${total / 60} 小时"
    else -> "${total / 60} 小时 ${total % 60} 分钟"
}
