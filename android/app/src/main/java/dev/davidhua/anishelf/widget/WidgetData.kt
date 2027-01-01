package dev.davidhua.anishelf.widget

import androidx.room.withTransaction
import dev.davidhua.anishelf.AppContainer
import dev.davidhua.anishelf.data.*
import java.time.Instant
import java.time.ZonedDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val noteStyles = listOf("自适应（最多两条）", "只显示一条")

internal enum class Kind(val label: String, val compact: List<String>, val wide: List<String>) {
    Shelf("资料库精选", listOf("经典卡", "票卡", "花瓣卡"), listOf("经典卡", "票卡")),
    Watch("正在观看", listOf("双胶囊", "简洁单卡", "时间叠卡"), listOf("规则列表", "不规则堆叠")),
    Next("即将播出", listOf("软形时间卡", "圆形今日概览", "经典卡"), listOf("不规则堆叠", "规则列表")),
    Stack("多作品展示", listOf("异形横幅", "规则横幅"), listOf("异形横幅", "规则横幅")),
    Notes("笔记本近况", noteStyles, noteStyles);

    val rotatesLibrary get() = this == Shelf || this == Stack

    // Keep the existing numeric IDs for saved styles.
    val defaultCompactStyle get() = if (this == Next) 2 else 0
}

internal data class Bounds(val width: Int, val height: Int, val scale: Float = 1f) {
    // Some launchers allocate over 215 dp for two rows. Exclude narrow portrait strips.
    val compact get() = width < 240 && height < 250 && (height < 195 || height < width * 1.34f)
    val horizontal get() = width >= 240 && width >= height * 1.25f
    fun headingHeight(kind: Kind) = if (!compact && (kind == Kind.Next || kind == Kind.Watch)) 34 else 0

    fun posterCount(): Int = (width / (116f * scale.coerceAtLeast(1f))).toInt().coerceIn(1, 3)

    fun count(kind: Kind): Int {
        if (kind == Kind.Notes) return if (height / 2 >= 72 * scale.coerceIn(1f, 1.45f)) 2 else 1
        if (kind == Kind.Shelf) return 1
        if (kind == Kind.Stack) return ((height + 10) / (100 * scale.coerceAtLeast(1f))).toInt().coerceIn(1, 5)
        if (compact) return 1
        val desired = when {
            height >= 310 -> 5
            height >= 235 && width >= 240 -> 4
            height >= 195 -> 3
            else -> 2
        }
        return ((height - headingHeight(kind)) / maxOf(52, (46 * scale).toInt())).coerceIn(1, desired)
    }
}

internal enum class ShelfScope(val label: String) {
    ALL("全部作品"), FAVORITES("仅收藏"), WATCHING("在看"), PLANNED("想看"), WATCHED("看过");

    fun includes(entry: EntryEntity) = when (this) {
        ALL -> true
        FAVORITES -> entry.favorite
        WATCHING -> entry.watchStatus == WatchStatus.WATCHING.raw
        PLANNED -> entry.watchStatus == WatchStatus.PLANNED.raw
        WATCHED -> entry.watchStatus == WatchStatus.WATCHED.raw
    }
}

internal enum class Rotation(val label: String, val hours: Int) {
    MANUAL("仅手动", 0), HOURLY("每小时", 1), THREE("每 3 小时", 3),
    SIX("每 6 小时", 6), TWELVE("每 12 小时", 12), DAILY("每天", 24);

    // Use local wall-clock slots. Extra refreshes (media, resize, Room) do not advance the index.
    fun slot(now: ZonedDateTime): Long = if (hours == 0) 0 else
        now.toLocalDate().toEpochDay() * (24 / hours) + now.hour / hours
}

internal enum class PosterShape(val label: String) {
    REGULAR("规则圆角"), ARCH("交错拱门"), LEAF("错落叶片"), TICKET("票根");

    companion object {
        fun fromSaved(value: String?) = entries.firstOrNull { it.name == value } ?: ARCH
    }
}

internal data class Options(
    val compactStyle: Int = 0,
    val wideStyle: Int = 0,
    val cover: Boolean = false,
    val offset: Int = 0,
    val images: Boolean? = null,
    val shelfScope: ShelfScope = ShelfScope.ALL,
    val rotation: Rotation = Rotation.SIX,
    val categoryId: Long? = null,
    val posters: Boolean = false,
    val posterShape: PosterShape = PosterShape.ARCH,
    val airingCursor: String? = null
) {
    fun style(bounds: Bounds) = if (bounds.compact) compactStyle else wideStyle

    fun usesPosters(kind: Kind) = posters && kind != Kind.Shelf && kind != Kind.Notes

    fun pagesSchedule(bounds: Bounds) = bounds.compact && !posters && compactStyle in 0..1

    fun acceptsShelfEntry(entry: EntryEntity, members: Set<Long>?): Boolean =
        if (categoryId != null) members?.contains(entry.id) == true else shelfScope.includes(entry)

    fun noteCount(bounds: Bounds) = if (wideStyle == 1) 1 else bounds.count(Kind.Notes)

    fun showImages(kind: Kind, bounds: Bounds): Boolean = when (kind) {
        Kind.Notes -> false
        Kind.Shelf -> images ?: (style(bounds) == 0)
        Kind.Stack -> images ?: true
        Kind.Watch -> images ?: usesPosters(kind)
        Kind.Next -> images ?: (usesPosters(kind) || (bounds.compact && style(bounds) == 2))
    }

    fun normalized(kind: Kind): Options {
        // The first release used style 1 for text-only stack banners.
        if (kind == Kind.Stack && images == null && !posters) return copy(
            compactStyle = 0, wideStyle = 0, images = compactStyle != 1 && wideStyle != 1
        )
        val legacyPetals = kind == Kind.Shelf && wideStyle == 2
        return copy(
            compactStyle = if (legacyPetals && compactStyle == 0) 2 else compactStyle.coerceIn(kind.compact.indices),
            wideStyle = if (legacyPetals) 0 else wideStyle.coerceIn(kind.wide.indices)
        )
    }
}

internal data class Card(
    val entry: EntryEntity,
    val detail: String,
    val time: String = "",
    val season: Int = 0,
    val next: Int? = null,
    val progress: Float? = null,
    val todayCount: Int = 0,
    val fillsGap: Boolean = false,
    val last: Long = 0,
    val episode: Int? = null,
    val episodeName: String? = null,
    val stillPath: String? = null,
    val swapGroup: Boolean = false,
    val page: AiringPage? = null,
    val canSwapWork: Boolean = false,
    val lastUnwatched: Boolean = false,
    val missingAirTime: Boolean = false
)

internal data class AiringPage(val index: Int, val count: Int, val nextCursor: String?)

internal val Card.airingKey get() = scheduleEpisodeKey(entry.id, season, requireNotNull(episode))
internal val Card.scheduleTarget get() = if (episode != null && season > 0) airingKey else null
internal val Card.watchSeasonTarget get() = season.takeIf {
    it >= 0 && entry.mediaType != "movie" && entry.animeType != "movie"
}
internal val Card.watchStepLabel get() = next?.let { nextEpisodeLabel(it, fillsGap) }
private const val PAGE_LIMIT = 4

internal fun Card.displayDay(): String {
    val day = time.substringBefore('\n')
    return if ('/' in day) day.replace("/", "月") + "日" else day
}

// A page identifies an episode, so removal of earlier events cannot shift the selected page.
internal fun List<Card>.airingPage(cursor: String?): Card? {
    if (isEmpty()) return null
    val pages = take(PAGE_LIMIT)
    val index = if (cursor == null) 0 else pages.indexOfFirst { it.airingKey == cursor }.coerceAtLeast(0)
    val page = if (pages.size > 1) AiringPage(index, pages.size, pages.getOrNull(index + 1)?.airingKey) else null
    return pages[index].copy(page = page)
}

internal data class AiringFace(val day: String, val time: String, val title: String, val episode: String)

internal fun Card.airingFace() = AiringFace(
    time.substringBefore('\n'), time.substringAfter('\n', "待定"), entry.title,
    episode?.let { "第${it}集" } ?: detail
)

internal fun Card.episodeLabel(compact: Boolean): String {
    val number = if (compact && episode != null) "第${episode}集" else detail
    return listOfNotNull(number, episodeName?.takeIf(String::isNotBlank)).joinToString(" · ")
}

internal fun Card.synopsis(): String? =
    sequenceOf(entry.overview, entry.tagline).filterNotNull().map { it.trim() }.firstOrNull { it.isNotEmpty() }

private val dateLabel = DateTimeFormatter.ofPattern("M/d")

internal fun watchCard(entry: EntryEntity, marks: List<EpisodeWatch>, zone: ZoneId, clock: DateTimeFormatter): Card {
    val seasons = MetadataCodec.seasons(entry).filter { it.seasonNumber > 0 }
    val numbers = seasons.map { it.seasonNumber } + MetadataCodec.seasonProgress(entry).keys + marks.map { it.season }
    val season = entry.activeWatchSeason(numbers.distinct(), marks)
    val watch = entry.watchFor(season, marks)
    val total = seasons.firstOrNull { it.seasonNumber == season }?.episodeCount
        ?: entry.totalEpisodes?.takeIf { season == (entry.seasonNumber ?: 1) && seasons.isEmpty() }
    val known = total?.takeIf { it > 0 && season > 0 && entry.animeType != "movie" && entry.mediaType != "movie" }
    val count = known?.let(watch::countThrough) ?: watch.count
    val next = known?.let(watch::nextUnwatched)
    val last = marks.filter { it.season == season && it.watched }.maxOfOrNull { it.updatedAt } ?: 0L
    val time = if (last > 0) Instant.ofEpochMilli(last).atZone(zone).format(clock) else "—"
    val seasonName = if (season == 0) "特别篇" else "第${season}季"
    val label = if (entry.mediaType == "movie" || entry.animeType == "movie") "电影"
        else "$seasonName · ${watchedTotalLabel(count, known)}"
    // Exactly next - 1 episodes precede the first missing episode. Any excess is later in this season.
    val fillsGap = next != null && count >= next
    return Card(entry, label, time, season, next, known?.let { count.toFloat() / it },
        last = last, fillsGap = fillsGap, lastUnwatched = next != null && count + 1 == known)
}

internal fun episodeName(raw: String?, number: Int): String? {
    val name = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val compact = name.filterNot { it.isWhitespace() }.lowercase()
    return name.takeUnless { compact in setOf("第${number}集", "第${number}話", "episode$number", "ep$number", "null") }
}

internal fun upcoming(entries: List<EntryEntity>, now: Long, zone: ZoneId, clock: DateTimeFormatter, language: String? = null, distinctWorks: Boolean = false, limit: Int = 5): List<Card> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val events = entries.flatMap { entry ->
        val premieres = entry.premiereSchedule(today)
        if (premieres.isEmpty()) return@flatMap emptyList()
        val episodes = MetadataCodec.episodes(entry).associateBy { it.seasonNumber to it.number }
        premieres.mapNotNull { ep ->
            val local = ep.atMillis?.let { Instant.ofEpochMilli(it).atZone(zone) }
            val date = local?.toLocalDate() ?: ep.date
            if (date < today || (ep.atMillis != null && ep.atMillis < now)) return@mapNotNull null
            val day = when (date) {
                today -> "今天"
                today.plusDays(1) -> "明天"
                else -> date.format(dateLabel)
            }
            val time = local?.format(clock) ?: "待定"
            val sameLanguage = language == null || entry.metadataLang == null || entry.metadataLang == language
            val fromNext = entry.nextAirTitle.takeIf { entry.nextAirSeason == ep.season && entry.nextAirEpisode == ep.number }
            val name = if (sameLanguage) episodeName(ep.title, ep.number) ?: episodeName(fromNext, ep.number) else null
            val card = Card(entry, "第${ep.season}季 · 第${ep.number}集", "$day\n$time",
                season = ep.season, episode = ep.number, episodeName = name,
                missingAirTime = ep.atMillis == null && !date.isAfter(today.plusDays(35)),
                stillPath = episodes[ep.season to ep.number]?.stillPath)
            Triple(date, ep.atMillis ?: Long.MAX_VALUE, card)
        }
    }.sortedWith(compareBy({ it.first }, { it.second }))
    val total = events.filter { it.first == today }.distinctBy { it.third.entry.id }.size
    val visible = if (distinctWorks) events.distinctBy { it.third.entry.id } else events
    return visible.take(limit).map { it.third.copy(todayCount = total) }
}

// Both library widgets filter before paging. The last page wraps inside the selected scope.
internal fun Options.libraryCards(
    entries: List<EntryEntity>, members: Set<Long>?, hideDropped: Boolean, limit: Int, now: ZonedDateTime,
    kind: Kind
): List<Card> {
    require(kind.rotatesLibrary)
    val available = entries.filter {
        (!hideDropped || it.watchStatus != WatchStatus.DROPPED.raw) && acceptsShelfEntry(it, members)
    }
    val count = minOf(if (kind == Kind.Shelf) 1 else limit, available.size)
    if (count == 0) return emptyList()
    // When everything fits, rotate the order instead of returning an identical group.
    val stride = if (count == available.size) 1 else count
    val start = (rotation.slot(now) + offset) * stride
    return List(count) { index ->
        val entry = available[Math.floorMod(start + index, available.size.toLong()).toInt()]
        val status = WatchStatus.from(entry.watchStatus).label
        Card(entry, listOfNotNull(status, entry.year).joinToString(" · "),
            swapGroup = kind == Kind.Stack && rotation == Rotation.MANUAL && index == 0 && available.size > 1,
            canSwapWork = kind == Kind.Shelf && available.size > 1)
    }
}

internal class WidgetData(private val container: AppContainer) {
    private val db = container.db
    private val zone = ZoneId.systemDefault()
    private val now = System.currentTimeMillis()
    private val clock = container.clock.value.time
    private var library: List<EntryEntity>? = null
    private var watching: List<Card>? = null
    private val schedules = mutableMapOf<Boolean, List<Card>>()

    suspend fun cards(kind: Kind, options: Options, bounds: Bounds): List<Card> {
        val entries = library ?: db.entryDao().getAllOnce().also { library = it }
        val posters = options.usesPosters(kind)
        val limit = if (posters) bounds.posterCount() else bounds.count(kind)
        return when (kind) {
            Kind.Notes -> emptyList()
            Kind.Watch -> {
                val records = watching ?: run {
                    val status = WatchStatus.WATCHING.raw
                    val marks = db.episodeWatchDao().forStatus(status).groupBy { it.entryId }
                    entries.filter { it.watchStatus == status }
                        .map { watchCard(it, marks[it.id].orEmpty(), zone, clock) }
                        .sortedByDescending { it.last }.also { watching = it }
                }
                records.take(limit)
            }
            Kind.Next -> {
                val events = schedules.getOrPut(posters) {
                    upcoming(entries, now, zone, clock, container.prefs.resolvedLanguage(),
                        distinctWorks = posters, limit = if (posters) 3 else 5)
                }
                if (options.pagesSchedule(bounds)) listOfNotNull(events.airingPage(options.airingCursor))
                else events.take(limit)
            }
            Kind.Shelf, Kind.Stack -> {
                val members = options.categoryId?.let { db.categoryDao().memberIds(it).toSet() }
                options.libraryCards(entries, members, container.hideDropped.value, limit,
                    Instant.ofEpochMilli(now).atZone(zone), kind)
            }
        }
    }
}

internal fun Card.matchesStep(targetSeason: Int, targetEpisode: Int, confirmedGap: Boolean) =
    season == targetSeason && next == targetEpisode && fillsGap == confirmedGap

internal suspend fun AppContainer.widgetStep(id: Long, season: Int, number: Int, confirmedGap: Boolean): Card? {
    val entry = db.entryDao().getById(id) ?: return null
    if (entry.watchStatus != WatchStatus.WATCHING.raw) return null
    return watchCard(entry, db.episodeWatchDao().records(id), ZoneId.systemDefault(), clock.value.time)
        .takeIf { it.matchesStep(season, number, confirmedGap) }
}

internal enum class WidgetMark { STALE, MARKED, CONFIRM_COMPLETION }

internal suspend fun AppContainer.markFromWidget(
    id: Long, season: Int, number: Int, confirmedGap: Boolean = false, fromActivity: Boolean = false
): WidgetMark = db.withTransaction {
    val step = widgetStep(id, season, number, confirmedGap) ?: return@withTransaction WidgetMark.STALE
    // A previously ordinary broadcast may now target the last missing episode.
    // Refresh its action instead of completing silently from a background receiver.
    if (step.lastUnwatched && !fromActivity) return@withTransaction WidgetMark.STALE
    val batch = repository.markEpisodes(id, season, setOf(number), true)
    if (batch.completed && repository.canConfirmWatchCompletion(id)) WidgetMark.CONFIRM_COMPLETION
    else WidgetMark.MARKED
}
