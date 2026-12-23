package dev.davidhua.anishelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.Today
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.MetadataCodec
import coil.compose.AsyncImage
import dev.davidhua.anishelf.data.AiringCodec
import dev.davidhua.anishelf.data.EntryEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val weekLabels = listOf("日", "一", "二", "三", "四", "五", "六")

private fun EntryEntity.airDateTime(): LocalDateTime? =
    nextAirAtMillis?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime()
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    showBack: Boolean = true,
) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val translations by vm.translations.collectAsStateWithLifecycle()
    val translatingKeys by vm.translating.collectAsStateWithLifecycle()
    val episodeDetails by vm.episodeDetails.collectAsStateWithLifecycle()
    val loadingEpisodes by vm.loadingEpisode.collectAsStateWithLifecycle()
    val translationErrors by vm.translationErrors.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    // 前 7 天 ~ 后 13 天：默认停在“今天前 3 天”可见的位置，左右滑动可看上一周/下一周
    val days = remember(today) { (-7L..13L).map { today.plusDays(it) } }
    val todayIndex = remember(days) { days.indexOf(today) }
    var selectedDay by remember { mutableStateOf<LocalDate?>(today) }
    var selectedEpisode by remember { mutableStateOf<SelectedEpisode?>(null) }
    val stripState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(today) {
        stripState.scrollToItem((todayIndex - 3).coerceAtLeast(0))
    }

    val slots = remember(entries) { entries.flatMap { it.scheduleSlots() } }
    val groups = remember(slots, selectedDay) {
        slots
            .map { slot -> slot to slot.localDate() }
            .filter { (_, date) -> selectedDay == null || date == selectedDay }
            .groupBy { it.second }
            .toSortedMap()
    }

    val empty = groups.isEmpty()
    val nextUpcoming = remember(slots, selectedDay) {
        val byDate = slots.map { it.localDate() }.groupingBy { it }.eachCount()
        byDate.keys
            .filter { selectedDay == null || it > selectedDay }
            .minOrNull()
            ?.let { it to (byDate[it] ?: 0) }
    }
    val goToDay: (LocalDate) -> Unit = { day ->
        selectedDay = day
        val index = days.indexOf(day)
        if (index >= 0) {
            scope.launch { stripState.animateScrollToItem((index - 3).coerceAtLeast(0)) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("最近播出", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            selectedDay = today
                            scope.launch { stripState.animateScrollToItem((todayIndex - 3).coerceAtLeast(0)) }
                        },
                    ) {
                        Icon(Icons.Outlined.Today, contentDescription = "回到今天")
                    }
                    IconButton(onClick = { vm.refresh() }, enabled = !busy) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = "刷新")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            WeekStrip(
                days = days,
                state = stripState,
                selected = selectedDay,
                dots = slots.map { it.localDate() }.toSet(),
                onSelect = { day -> selectedDay = day },
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (empty) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val hasAny = entries.isNotEmpty()
                    Icon(
                        imageVector = if (busy) Icons.Outlined.Refresh else Icons.Outlined.EventBusy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = when {
                            busy -> "正在刷新播出时间…"
                            hasAny && selectedDay == today -> "今天没有播出"
                            hasAny -> "这一天没有播出"
                            else -> "还没有播出时间"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    if (!busy && hasAny && nextUpcoming != null) {
                        val (day, count) = nextUpcoming
                        Surface(
                            onClick = { goToDay(day) },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 0.dp,
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${relativeDayLabel(day, today)}有 $count 部剧集",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                    contentDescription = "查看",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = when {
                                busy -> "正在从 TVmaze 获取下一集的播出时间。"
                                hasAny -> "左右滑动上面的日历，可以查看前几天或下一周的安排。"
                                else -> "把正在追的动画加入资料库后，这里会按天列出下一集。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    groups.forEach { (date, items) ->
                        item(key = "h${date}") {
                            ScheduleDayHeader(
                                date = date,
                                today = today,
                                count = items.size,
                            )
                        }
                        val daySlots = items.map { it.first }
                        daySlots.forEachIndexed { index, slot ->
                            item(key = "e${slot.entry.id}-${slot.season}-${slot.number}") {
                                ScheduleRow(
                                    slot = slot,
                                    shape = groupedItemShape(index, daySlots.size),
                                    onClick = { selectedEpisode = slot.toSelectedEpisode() },
                                )
                            }
                        }
                        item(key = "g${date}") { Spacer(modifier = Modifier.height(10.dp)) }
                    }
                }
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(selectedEpisode) {
        selectedEpisode?.let { vm.loadEpisode(it.entry.id, it.season, it.number) }
    }

    selectedEpisode?.let { selected ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedEpisode = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            EpisodeScheduleDetail(
                selected = selected,
                detail = episodeDetails[selected.key()],
                loadingDetail = selected.key() in loadingEpisodes,
                isFavorite = favorites[selected.key()] == true,
                onToggleFavorite = { vm.toggleFavorite(selected.key()) },
                translation = translations[selected.key()],
                translationError = translationErrors[selected.key()],
                translating = selected.key() in translatingKeys,
                onTranslate = {
                    val resolved = episodeDetails[selected.key()] ?: selected.info
                    vm.translateEpisode(selected.key(), selected.entry.title, resolved?.overview.orEmpty())
                },
                onOpenEntry = {
                    selectedEpisode = null
                    onOpenEntry(selected.entry.id)
                },
            )
        }
    }

    message?.let { text ->
        androidx.compose.material3.Snackbar(
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp),
            action = {
                androidx.compose.material3.TextButton(onClick = { vm.consumeMessage() }) { Text("知道了") }
            },
        ) { Text(text) }
    }
}

@Composable
private fun WeekStrip(
    days: List<LocalDate>,
    state: androidx.compose.foundation.lazy.LazyListState,
    selected: LocalDate?,
    dots: Set<LocalDate>,
    onSelect: (LocalDate) -> Unit,
) {
    LazyRow(
        state = state,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(days.size) { index ->
            val day = days[index]
            val isSelected = selected == day
            val hasDot = day in dots
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(day) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = weekLabels[day.dayOfWeek.value % 7],
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface
                    else Color.Transparent,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(
                        text = day.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(34.dp)
                            .padding(vertical = 4.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasDot) MaterialTheme.colorScheme.primary else Color.Transparent,
                        ),
                )
            }
        }
    }
}

@Composable
private fun ScheduleDayHeader(date: LocalDate, today: LocalDate, count: Int) {
    val diff = ChronoUnit.DAYS.between(today, date)
    val relative = when (diff) {
        0L -> "今天"
        1L -> "明天"
        2L -> "后天"
        -1L -> "昨天"
        else -> "星期${weekLabels[date.dayOfWeek.value % 7]}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$relative ${date.monthValue}月${date.dayOfMonth}日 周${weekLabels[date.dayOfWeek.value % 7]}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "$count 集",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ScheduleRow(
    slot: ScheduleSlot,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val entry = slot.entry
    val dateTime = slot.localDateTime()
    val aired = slot.atMillis < System.currentTimeMillis()
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = dateTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "--:--",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (aired) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(52.dp),
            )
            AsyncImage(
                model = posterUrl(entry.posterPath, 200),
                contentDescription = entry.title,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .width(40.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("第 ${slot.number} 集 · ")
                        append(if (aired) "已播出" else episodeRelative(slot.atMillis))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!aired) {
                Icon(
                    Icons.Outlined.NotificationsActive,
                    contentDescription = "会提前提醒",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun relativeDayLabel(day: LocalDate, today: LocalDate): String {
    return when (ChronoUnit.DAYS.between(today, day)) {
        0L -> "今天"
        1L -> "明天"
        2L -> "后天"
        else -> "${day.monthValue}月${day.dayOfMonth}日（周${weekLabels[day.dayOfWeek.value % 7]}）"
    }
}

private fun episodeRelative(atMillis: Long?): String {
    if (atMillis == null) return ""
    val now = System.currentTimeMillis()
    val minutes = ((atMillis - now) / 60_000).toInt()
    return when {
        minutes <= 0 -> "即将播出"
        minutes < 60 -> "$minutes 分钟后"
        minutes < 24 * 60 -> "${minutes / 60} 小时后"
        else -> "${minutes / (24 * 60)} 天后"
    }
}

private data class ScheduleSlot(
    val entry: EntryEntity,
    val season: Int,
    val number: Int,
    val title: String?,
    val atMillis: Long,
) {
    fun localDateTime(): LocalDateTime =
        Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()

    fun localDate(): LocalDate = localDateTime().toLocalDate()
}

/** 优先使用 TVmaze 排期里的整段未来剧集；老数据退回到“下一集”。 */
private fun EntryEntity.scheduleSlots(): List<ScheduleSlot> {
    val upcoming = AiringCodec.decode(upcomingAirJson)
    if (upcoming.isNotEmpty()) {
        return upcoming.map { ep ->
            ScheduleSlot(
                entry = this,
                season = ep.season ?: nextAirSeason ?: 1,
                number = ep.number ?: nextAirEpisode ?: 1,
                title = ep.name,
                atMillis = ep.startsAtMillis,
            )
        }
    }
    val at = nextAirAtMillis ?: return emptyList()
    return listOf(
        ScheduleSlot(
            entry = this,
            season = nextAirSeason ?: 1,
            number = nextAirEpisode ?: 1,
            title = nextAirTitle,
            atMillis = at,
        ),
    )
}

private data class SelectedEpisode(
    val entry: EntryEntity,
    val season: Int,
    val number: Int,
    val title: String?,
    val atMillis: Long,
    val info: EpisodeInfo?,
) {
    fun key() = ScheduleViewModel.EpisodeKey(entry.id, season, number)
}

private fun ScheduleSlot.toSelectedEpisode(): SelectedEpisode {
    val detail = MetadataCodec.episodes(entry).firstOrNull {
        it.seasonNumber == season && it.number == number
    }
    val info = detail ?: EpisodeInfo(
        number = number,
        seasonNumber = season,
        title = title ?: "第 $number 集",
        airDate = null,
        overview = null,
    )
    return SelectedEpisode(entry, season, number, title, atMillis, info)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpisodeScheduleDetail(
    selected: SelectedEpisode,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    detail: EpisodeInfo?,
    loadingDetail: Boolean,
    translation: String?,
    translationError: String?,
    translating: Boolean,
    onTranslate: () -> Unit,
    onOpenEntry: () -> Unit,
) {
    val entry = selected.entry
    val cached = selected.info
    val info = detail ?: cached
    val aired = selected.atMillis < System.currentTimeMillis()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${entry.title} · 第${selected.season}季第${selected.number}集",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isFavorite) "取消收藏本集" else "收藏本集",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val episodeTitle = info?.title?.trim().orEmpty()
        val genericTitles = setOf("第 ${selected.number} 集", "Episode ${selected.number}", "第${selected.number}集")
        if (episodeTitle.isNotBlank() && episodeTitle !in genericTitles) {
            Text(
                text = episodeTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (loadingDetail && detail == null) {
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
        Text(
            text = buildList {
                add(
                    Instant.ofEpochMilli(selected.atMillis)
                        .atZone(ZoneId.systemDefault())
                        .toLocalDateTime()
                        .format(DateTimeFormatter.ofPattern("M月d日 HH:mm")),
                )
                add(if (aired) "已播出" else episodeRelative(selected.atMillis))
            }.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        detail?.stillPath?.let { still ->
            AsyncImage(
                model = backdropUrl(still),
                contentDescription = "本集剧照",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
        Text("分集简介", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(4.dp))
        val overview = info?.overview.orEmpty()
        val shown = translation ?: overview
        Text(
            text = shown.ifBlank { "这一集还没有简介。" },
            style = MaterialTheme.typography.bodyMedium,
            color = if (shown.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
        if (translation != null) {
            Text(
                text = "AI 翻译 · 已覆盖原文",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        val needsTranslation = overview.isNotBlank() && !isInSystemLanguage(overview)
        if (needsTranslation && translation == null) {
            androidx.compose.material3.OutlinedButton(
                onClick = onTranslate,
                enabled = !translating,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (translating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在翻译…")
                } else {
                    Text("翻译成本地语言")
                }
            }
            translationError?.let { error ->
                Text(
                    text = "翻译失败：$error",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onOpenEntry, modifier = Modifier.fillMaxWidth()) {
            Text("查看完整条目")
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

/** 简介已经是系统语言（尤其是中文）时，不再显示 AI 翻译。 */
private fun isInSystemLanguage(text: String): Boolean {
    if (text.isBlank()) return true
    val lang = java.util.Locale.getDefault().language
    val han = text.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }
    val kana = text.count { it in '\u3040'..'\u30FF' }
    return when (lang) {
        "zh" -> kana == 0 && han > 0 && han >= text.count { !it.isWhitespace() } * 0.2
        "ja" -> (han + kana) > 0 && (han + kana) >= text.count { !it.isWhitespace() } * 0.2
        "ko" -> text.any { it in '\uAC00'..'\uD7AF' }
        "en" -> han == 0 && kana == 0 &&
            text.count { it.isLetter() } >= text.count { !it.isWhitespace() } * 0.6
        else -> false
    }
}
