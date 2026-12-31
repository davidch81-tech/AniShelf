package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.SearchHit
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.data.WeeklyAnimation
import java.text.DateFormat
import java.util.Date

@Composable
internal fun WeeklyAnimationShelves(
    shelves: List<WeeklyAnimation>?,
    addStateFor: (SearchHit) -> SearchHubViewModel.AddState,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
    onSelect: (SearchHit) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp)) {
        Text(
            "本周热门动画",
            modifier = Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        if (shelves == null) {
            ContentState("正在加载本周热门", Modifier.fillMaxWidth(), loading = true)
            return
        }
        shelves.forEach { shelf ->
            Text(
                shelf.type.label,
                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleSmall,
            )
            val hits = shelf.snapshot?.hits.orEmpty()
            if (hits.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(hits, key = { it.tmdbId }) { hit ->
                        WeeklyPoster(hit, addStateFor(hit)) { onSelect(hit) }
                    }
                }
            }
            when (shelf.issue) {
                WeeklyAnimation.Issue.MISSING_KEY -> WeeklyStatus(
                    "请先填写 TMDb API Key", shelf, "打开设置", onSettings,
                )
                WeeklyAnimation.Issue.NETWORK -> WeeklyStatus(
                    if (hits.isEmpty()) "本周热门加载失败" else "本周热门未能完整刷新",
                    shelf, "重试", onRetry,
                )
                null -> when {
                    shelf.loading && hits.isEmpty() ->
                        ContentState("正在加载", Modifier.fillMaxWidth(), loading = true)
                    shelf.loading -> WeeklyStatus("正在更新", shelf)
                    hits.isEmpty() -> WeeklyStatus("本周暂无动画上榜", shelf)
                }
            }
        }
    }
}

@Composable
private fun WeeklyStatus(
    message: String,
    shelf: WeeklyAnimation,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Text(message, style = MaterialTheme.typography.bodySmall)
        if (shelf.issue != null || shelf.loading) {
            shelf.snapshot?.let {
                val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it.fetchedAt))
                Text("上次更新 $time", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

internal fun weeklyPosterStatus(hit: SearchHit, state: SearchHubViewModel.AddState): String {
    val whole = state.wholeEntry
    return when {
        whole != null -> WatchStatus.from(whole.watchStatus).label
        state.entries.isNotEmpty() -> "已加入部分"
        else -> hit.year?.toString().orEmpty()
    }
}

@Composable
private fun WeeklyPoster(hit: SearchHit, state: SearchHubViewModel.AddState, onClick: () -> Unit) {
    val status = weeklyPosterStatus(hit, state)
    Card(onClick = onClick, modifier = Modifier.width(116.dp), shape = RoundedCornerShape(14.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            PosterImage(hit.title, hit.posterPath, width = 342)
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(hit.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.labelSmall)
        }
    }
}
