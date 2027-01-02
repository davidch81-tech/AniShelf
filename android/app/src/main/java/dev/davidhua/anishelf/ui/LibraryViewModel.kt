package dev.davidhua.anishelf.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.AniShelfExport
import dev.davidhua.anishelf.data.SeasonRepairPlan
import dev.davidhua.anishelf.data.CategoryEntity
import dev.davidhua.anishelf.data.EntryCategoryCrossRef
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.LibraryExportFormat
import dev.davidhua.anishelf.data.LibraryFileExport
import dev.davidhua.anishelf.data.MallibBackup
import dev.davidhua.anishelf.data.MallibWriter
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.reminder.ReminderNotifier
import dev.davidhua.anishelf.reminder.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class LibraryFilter(val label: String) {
    ALL("全部"),
    WATCHING("在看"),
    WATCHED("看过"),
    PLANNED("想看"),
    DROPPED("搁置"),
    FAVORITE("收藏"),
}

enum class LibrarySort(val key: String, val label: String) {
    TITLE("title", "标题"),
    DATE_ADDED("date_added", "添加时间"),
    SCORE("score", "评分"),
    WATCHED("watched", "最近观看");

    companion object {
        fun from(key: String?): LibrarySort = entries.firstOrNull { it.key == key } ?: TITLE

        fun comparator(sort: LibrarySort): Comparator<EntryEntity> = when (sort) {
            TITLE -> compareBy { it.displayTitle.lowercase() }
            DATE_ADDED -> compareByDescending { it.dateSaved ?: "" }
            SCORE -> compareByDescending { it.score ?: -1.0 }
            WATCHED -> compareByDescending { it.dateFinished ?: it.dateStarted ?: it.dateSaved ?: "" }
        }
    }
}

data class LibraryStats(
    val total: Int = 0,
    val movies: Int = 0,
    val series: Int = 0,
    val seasons: Int = 0,
    val watched: Int = 0,
    val watching: Int = 0,
    val planned: Int = 0,
    val dropped: Int = 0,
    val favorite: Int = 0,
    val withNotes: Int = 0,
    val withEpisodeNotes: Int = 0,
    val watchedMinutes: Int = 0,
    val episodeCount: Int = 0,
)

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as AniShelfApp).container
    private val repository = container.repository
    private val prefs = container.prefs

    internal val defaultWatchRegion: String get() = container.prefs.watchRegion
    internal suspend fun officialHomepage(entry: EntryEntity) = repository.officialHomepage(entry)
    internal suspend fun directProviderLinks(entry: EntryEntity, region: String) =
        repository.directProviderLinks(entry, region)
    internal suspend fun watchProviders(entry: EntryEntity) = repository.watchProviders(entry)
    internal suspend fun socialLinks(entry: EntryEntity) = repository.socialLinks(entry)

    val entries: StateFlow<List<EntryEntity>> = repository.observeEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private fun defaultStatusFilters(value: String): Set<LibraryFilter> =
        LibraryFilter.entries.firstOrNull { it.name == value && it != LibraryFilter.ALL }?.let(::setOf).orEmpty()

    val watchRegion = MutableStateFlow(prefs.watchRegion)
    fun setWatchRegion(value: String) {
        prefs.watchRegion = value
        watchRegion.value = value
    }

    val episodeSpoilerProtection = container.episodeSpoilerProtection.asStateFlow()

    fun setEpisodeSpoilerProtection(enabled: Boolean) {
        prefs.episodeSpoilerProtection = enabled
        container.episodeSpoilerProtection.value = enabled
    }

    val defaultNewStatus = MutableStateFlow(prefs.defaultNewStatus)
    val defaultLibraryFilter = container.defaultLibraryFilter.asStateFlow()
    val airingTimeLookup = MutableStateFlow(prefs.airingTimeLookup)

    fun setDefaultNewStatus(status: WatchStatus) {
        prefs.defaultNewStatus = status
        defaultNewStatus.value = status
    }

    fun setDefaultLibraryFilter(filter: String) {
        prefs.defaultLibraryFilter = filter
        container.defaultLibraryFilter.value = filter
    }

    private val _statusFilters = MutableStateFlow(defaultStatusFilters(prefs.defaultLibraryFilter))
    init {
        viewModelScope.launch {
            var previous = prefs.defaultLibraryFilter
            container.defaultLibraryFilter.collect { current ->
                if (current != previous) _statusFilters.value = defaultStatusFilters(current)
                previous = current
            }
        }
    }
    val statusFilters: StateFlow<Set<LibraryFilter>> = _statusFilters.asStateFlow()

    private val _typeFilters = MutableStateFlow<Set<String>>(emptySet())
    val typeFilters: StateFlow<Set<String>> = _typeFilters.asStateFlow()

    private val _sort = MutableStateFlow(LibrarySort.from(prefs.sort))
    val sort: StateFlow<LibrarySort> = _sort.asStateFlow()

    /** CoverFlow 的浮点位置，从详情页返回时恢复。 */
    var coverFlowPosition: Float = prefs.coverFlowPosition
        set(value) {
            field = value
            prefs.coverFlowPosition = value
        }

    fun setViewMode(mode: String) {
        _viewMode.value = mode
        prefs.viewMode = mode
    }

    private val _viewMode = MutableStateFlow(prefs.viewMode)
    val viewMode: StateFlow<String> = _viewMode.asStateFlow()

    private val _hideDropped = container.hideDropped
    val hideDropped: StateFlow<Boolean> = _hideDropped.asStateFlow()

    internal val categorySnapshot = repository.observeCategories()
        .map<List<CategoryEntity>, List<CategoryEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val categories = categorySnapshot.map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 每个分类里最多 4 张海报，用于分类卡右侧的拼贴。 */
    val categoryPosters: kotlinx.coroutines.flow.StateFlow<Map<Long, List<String>>> =
        kotlinx.coroutines.flow.combine(
            repository.observeEntries(),
            repository.observeCategoryRefs(),
        ) { entries, refs ->
            val byId = entries.associateBy { it.id }
            refs.groupBy { it.categoryId }.mapValues { (_, list) ->
                list.mapNotNull { byId[it.entryId]?.posterPath }.take(4)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val categoryCounts: StateFlow<Map<Long, Int>> = repository.observeCategoryRefs()
        .map { refs -> refs.groupingBy { it.categoryId }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _selectedCategory = MutableStateFlow<Long?>(null)
    val selectedCategory: StateFlow<Long?> = _selectedCategory.asStateFlow()

    private val categoryRefs: StateFlow<Map<Long, Set<Long>>> = repository.observeCategoryRefs()
        .map { refs -> refs.groupBy({ it.entryId }, { it.categoryId }).mapValues { it.value.toSet() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val entriesWithCategories = combine(repository.observeEntries(), categoryRefs) { list, refs -> list to refs }

    private val filterSets = combine(_statusFilters, _typeFilters) { statuses, types ->
        statuses to types
    }

    private val filtered = combine(
        entriesWithCategories,
        _query,
        filterSets,
        _hideDropped,
        _selectedCategory,
    ) { (list, refs), query, filters, hideDropped, categoryId ->
        val (statuses, types) = filters
        val keyword = query.trim()
        list.filter { entry ->
            val inCategory = categoryId == null || refs[entry.id]?.contains(categoryId) == true
            val notDropped = !hideDropped || LibraryFilter.DROPPED in statuses || entry.watchStatus != WatchStatus.DROPPED.raw
            val byStatus = statuses.isEmpty() || statuses.any { filter ->
                when (filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.WATCHING -> entry.watchStatus == WatchStatus.WATCHING.raw
                    LibraryFilter.WATCHED -> entry.watchStatus == WatchStatus.WATCHED.raw
                    LibraryFilter.PLANNED -> entry.watchStatus == WatchStatus.PLANNED.raw
                    LibraryFilter.DROPPED -> entry.watchStatus == WatchStatus.DROPPED.raw
                    LibraryFilter.FAVORITE -> entry.favorite
                }
            }
            val byType = types.isEmpty() || types.contains(entry.animeType)
            val byQuery = keyword.isEmpty() ||
                entry.title.contains(keyword, ignoreCase = true) || entry.displayTitle.contains(keyword, ignoreCase = true) ||
                (entry.parentTitle?.contains(keyword, ignoreCase = true) == true)
            inCategory && notDropped && byStatus && byType && byQuery
        }
    }

    val visibleEntries: StateFlow<List<EntryEntity>?> =
        combine(filtered, _sort) { list, sort -> list.sortedWith(LibrarySort.comparator(sort)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val stats: StateFlow<LibraryStats> = combine(entries, repository.observeEntriesWithEpisodeNotes()) { list, notesCount ->
        var watchedMinutes = 0
        var episodeCount = 0
        list.forEach { entry ->
            val runtime = entry.runtimeMinutes ?: 0
            val seenEpisodes = when (entry.watchStatus) {
                WatchStatus.WATCHED.raw -> entry.totalEpisodes ?: if (entry.animeType == "movie") 1 else 0
                WatchStatus.WATCHING.raw -> entry.currentEpisode ?: 0
                else -> 0
            }
            watchedMinutes += runtime * seenEpisodes
            if (entry.animeType != "movie") {
                episodeCount += entry.totalEpisodes ?: 0
            }
        }
        LibraryStats(
            total = list.size,
            movies = list.count { it.animeType == "movie" },
            series = list.count { it.animeType == "series" },
            seasons = list.count { it.animeType == "season" },
            watched = list.count { it.watchStatus == WatchStatus.WATCHED.raw },
            watching = list.count { it.watchStatus == WatchStatus.WATCHING.raw },
            planned = list.count { it.watchStatus == WatchStatus.PLANNED.raw },
            dropped = list.count { it.watchStatus == WatchStatus.DROPPED.raw },
            favorite = list.count { it.favorite },
            withNotes = list.count { it.notes.isNotBlank() },
            withEpisodeNotes = notesCount,
            watchedMinutes = watchedMinutes,
            episodeCount = episodeCount,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryStats())

    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _importResult = MutableStateFlow<String?>(null)
    internal val importResult = _importResult.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    val apiKey = MutableStateFlow(prefs.tmdbKey)
    val remindersEnabled = MutableStateFlow(prefs.remindersEnabled)
    val themeMode = MutableStateFlow(prefs.themeMode)
    val accentIndex = MutableStateFlow(prefs.accentIndex)

    val hideLandscapeStatusBar = container.hideLandscapeStatusBar


    val coverFlowReflection = container.coverFlowReflection
    val reflectionFraction = container.reflectionFraction
    val focusOverviewLines = container.focusOverviewLines
    val focusShowRating = container.focusShowRating
    val reduceAnimations = container.reduceAnimations
    val showDetailLogo = container.showDetailLogo
    val searchDefaultTab = MutableStateFlow(prefs.searchDefaultTab)
    val searchLanguage = MutableStateFlow(prefs.searchLanguage)
    val showWeeklyAnimation = MutableStateFlow(prefs.showWeeklyAnimation)
    val posterLanguageState = MutableStateFlow(prefs.posterLanguage)
    val metadataRefreshDaysState = MutableStateFlow(prefs.metadataRefreshDays)
    val imageCacheLimitMbState = MutableStateFlow(prefs.imageCacheLimitMb)
    val preloadWifiOnlyState = MutableStateFlow(prefs.preloadWifiOnly)

    fun setCoverFlowReflection(value: Boolean) {
        prefs.showCoverFlowReflection = value
        coverFlowReflection.value = value
    }

    fun setReflectionFraction(value: Float) {
        prefs.reflectionFraction = value
        reflectionFraction.value = value
    }

    fun setFocusOverviewLines(value: Int) {
        prefs.focusOverviewLines = value
        focusOverviewLines.value = value
    }

    fun setFocusShowRating(value: Boolean) {
        prefs.focusShowRating = value
        focusShowRating.value = value
    }

    fun setReduceAnimations(value: Boolean) {
        prefs.reduceAnimations = value
        reduceAnimations.value = value
    }

    fun setDetailLogo(value: Boolean) {
        prefs.showDetailLogo = value
        showDetailLogo.value = value
    }

    fun setSearchDefaultTab(value: String) {
        prefs.searchDefaultTab = value
        searchDefaultTab.value = value
    }

    fun setShowWeeklyAnimation(value: Boolean) {
        prefs.showWeeklyAnimation = value
        showWeeklyAnimation.value = value
    }

    fun setSearchLanguage(value: String) {
        prefs.searchLanguage = value
        searchLanguage.value = value
    }

    fun setPosterLanguage(value: String) {
        prefs.posterLanguage = value
        posterLanguageState.value = value
    }

    fun setPreloadWifiOnly(value: Boolean) {
        prefs.preloadWifiOnly = value
        preloadWifiOnlyState.value = value
    }

    fun setMetadataRefreshDays(value: Int) {
        prefs.metadataRefreshDays = value
        metadataRefreshDaysState.value = value
    }

    fun setImageCacheLimitMb(value: Int) {
        prefs.imageCacheLimitMb = value
        imageCacheLimitMbState.value = value
    }

    fun setHideLandscapeStatusBar(value: Boolean) {
        prefs.hideLandscapeStatusBar = value
        hideLandscapeStatusBar.value = value
    }

    val reminderLeadMinutes = MutableStateFlow(prefs.reminderLeadMinutes)

    fun setReminderLeadMinutes(minutes: Int) {
        prefs.reminderLeadMinutes = minutes
        reminderLeadMinutes.value = minutes
        viewModelScope.launch {
            runCatching { dev.davidhua.anishelf.reminder.ReminderScheduler.reschedule(getApplication()) }
        }
    }

    val detailColorMode = MutableStateFlow(prefs.detailColorMode)
    val useTmdbProxy = MutableStateFlow(prefs.useTmdbProxy)
    val autoPreloadImages = MutableStateFlow(prefs.autoPreloadImages)

    fun setUseTmdbProxy(value: Boolean) {
        prefs.useTmdbProxy = value
        useTmdbProxy.value = value
    }

    fun setAutoPreloadImages(value: Boolean) {
        prefs.autoPreloadImages = value
        autoPreloadImages.value = value
    }

    /** 预加载所有条目的海报进 Coil 缓存。 */
    fun preloadImages() {
        viewModelScope.launch {
            if (prefs.preloadWifiOnly && !isOnWifi()) {
                _events.emit("已开启「仅 Wi-Fi 预加载」，当前不是 Wi-Fi 网络")
                return@launch
            }
            _busy.value = "预加载图片…"
            val context = getApplication<Application>()
            val loader = coil.Coil.imageLoader(context)
            val list = entries.value.mapNotNull { posterUrlForPreload(it.posterPath) }.distinct()
            var done = 0
            for (url in list) {
                runCatching {
                    val request = coil.request.ImageRequest.Builder(context)
                        .data(url)
                        .size(342)
                        .build()
                    loader.execute(request)
                }
                done++
                if (done % 5 == 0) _busy.value = "预加载图片 $done / ${list.size}"
            }
            _busy.value = null
            _events.emit("已预加载 $done 张海报")
        }
    }

    private fun isOnWifi(): Boolean {
        val cm = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun posterUrlForPreload(path: String?): String? =
        path?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w342$it" }

    /** Coil 磁盘缓存占用（MB）。 */
    suspend fun imageCacheSizeMb(): Long = withContext(Dispatchers.IO) {
        val loader = coil.Coil.imageLoader(getApplication<Application>())
        (loader.diskCache?.size ?: 0L) / (1024 * 1024)
    }

    fun setDetailColorMode(value: String) {
        prefs.detailColorMode = value
        detailColorMode.value = value
    }

    fun setThemeMode(value: String) {
        themeMode.value = value
        container.theme.setMode(value)
    }

    fun setAccent(index: Int) {
        accentIndex.value = index
        container.theme.setAccent(index)
    }
    val language = MutableStateFlow(prefs.language)

    val aiProvider = MutableStateFlow(prefs.aiProvider.ifBlank { "openai" })
    val aiBaseUrl = MutableStateFlow(prefs.aiBaseUrl)
    val aiKey = MutableStateFlow(prefs.aiKey)
    val aiModel = MutableStateFlow(prefs.aiModel)

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun toggleStatusFilter(value: LibraryFilter) {
        val current = _statusFilters.value
        _statusFilters.value = when {
            value == LibraryFilter.ALL -> emptySet()
            current.contains(value) -> current - value
            else -> current + value
        }
    }

    fun toggleTypeFilter(value: String) {
        val current = _typeFilters.value
        _typeFilters.value = if (current.contains(value)) current - value else current + value
    }

    fun clearFilters() {
        _statusFilters.value = emptySet()
        _typeFilters.value = emptySet()
    }

    fun setReminders(enabled: Boolean) {
        prefs.remindersEnabled = enabled
        remindersEnabled.value = enabled
        val context = getApplication<Application>()
        if (enabled) {
            ReminderNotifier.ensureChannel(context)
            // Android 12+ 精确闹钟需要单独授权；不授权会退化成 ±1 分钟内的窗口闹钟
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val am = context.getSystemService(android.app.AlarmManager::class.java)
                if (am != null && !am.canScheduleExactAlarms()) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                android.net.Uri.parse("package:" + context.packageName),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            runCatching { ReminderScheduler.reschedule(context) }
            _events.emit(
                if (enabled) "已开启播出提醒" else "已关闭播出提醒",
            )
        }
    }

    fun setAiringTimeLookup(enabled: Boolean) {
        prefs.airingTimeLookup = enabled
        airingTimeLookup.value = enabled
        if (enabled) refreshReminders()
    }

    fun setEntryReminderLead(entryId: Long, minutes: Int?) {
        viewModelScope.launch {
            repository.setEntryReminderLead(entryId, minutes)
            ReminderScheduler.reschedule(getApplication())
        }
    }

    fun removeReminder(entryId: Long) {
        viewModelScope.launch {
            repository.setAirReminder(entryId, false)
            ReminderScheduler.cancelEntry(getApplication(), entryId)
        }
    }

    fun clearReminders() {
        viewModelScope.launch {
            val armed = repository.entriesWithAirTimes()
            repository.clearReminders()
            armed.forEach { ReminderScheduler.cancelEntry(getApplication(), it.id) }
        }
    }

    fun refreshReminders() {
        viewModelScope.launch {
            runCatching {
                if (prefs.remindersEnabled) ReminderScheduler.reschedule(getApplication())
                else repository.ensureAirTimes()
            }.onSuccess { _events.emit("已刷新播出时间") }
                .onFailure { _events.emit("刷新播出时间失败") }
        }
    }

    fun checkAiringNow() {
        viewModelScope.launch {
            runCatching { ReminderNotifier.checkAndNotify(getApplication()) }
                .onSuccess { _events.emit("已检查今天的播出") }
                .onFailure { _events.emit(it.message ?: "检查失败") }
        }
    }

    fun categoryIdsForEntry(entryId: Long) = repository.observeCategoryIdsForEntry(entryId)

    suspend fun updateEntryCategories(entryId: Long, added: Set<Long>, removed: Set<Long>) =
        repository.updateEntryCategories(entryId, added, removed)

    fun refreshEntryMetadata(entryId: Long) {
        viewModelScope.launch {
            val refreshed = repository.refreshEntryMetadata(entryId)
            _events.emit(if (refreshed) "资料已更新" else "刷新失败，请检查 TMDb 匹配、API Key 或网络")
        }
    }

    fun selectCategory(id: Long?) {
        _selectedCategory.value = id
    }

    fun createCategoryWithAi(description: String) {
        if (description.isBlank()) return
        viewModelScope.launch {
            if (!container.ai.isConfigured) {
                _events.emit("先在设置里配置 AI 后端（Base URL / Key / 模型）")
                return@launch
            }
            _busy.value = "AI 正在整理分类…"
            try {
                val titles = entries.value.map { it.displayTitle }.joinToString("\n")
                val raw = container.ai.complete(
                    system = "你是动漫资料库整理助手。只输出 JSON，不要解释，不要 Markdown 代码块。",
                    user = "用户想把动画按这个想法组织成分类：$description。\n" +
                        "资料库里的标题如下（每行一条）：\n$titles\n" +
                        "请输出 JSON：{\"name\": \"分类名（不超过 8 个字）\", \"titles\": [\"标题\", ...]}，" +
                        "titles 必须从上面的列表里原样挑选，最多 40 个。",
                )
                val parsed = parseAiCategory(raw)
                val id = repository.createCategory(parsed.first, description)
                val matched = repository.assignCategoryByTitles(id, parsed.second)
                _events.emit("已创建「${parsed.first}」，匹配 $matched 部")
            } catch (t: Throwable) {
                _events.emit(t.message ?: "AI 分类失败")
            } finally {
                _busy.value = null
            }
        }
    }

    fun rematchCategory(category: CategoryEntity) {
        if (category.rule.isBlank()) {
            viewModelScope.launch { _events.emit("这个分类没有规则描述，无法重新匹配") }
            return
        }
        viewModelScope.launch {
            if (!container.ai.isConfigured) {
                _events.emit("先在设置里配置 AI 后端")
                return@launch
            }
            _busy.value = "AI 正在重新匹配「${category.name}」…"
            try {
                val titles = entries.value.map { it.displayTitle }.joinToString("\n")
                val raw = container.ai.complete(
                    system = "你是动漫资料库整理助手。只输出 JSON，不要解释，不要 Markdown 代码块。",
                    user = "把这些动画按分类规则挑选出来：${category.rule}。\n" +
                        "资料库里的标题如下（每行一条）：\n$titles\n" +
                        "请输出 JSON：{\"name\": \"${category.name}\", \"titles\": [\"标题\", ...]}，" +
                        "titles 必须从上面的列表里原样挑选，最多 40 个。",
                )
                val parsed = parseAiCategory(raw)
                repository.clearCategoryEntries(category.id)
                val matched = repository.assignCategoryByTitles(category.id, parsed.second)
                _events.emit("「${category.name}」重新匹配到 $matched 部")
            } catch (t: Throwable) {
                _events.emit(t.message ?: "重新匹配失败")
            } finally {
                _busy.value = null
            }
        }
    }

    private fun parseAiCategory(raw: String): Pair<String, List<String>> {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        require(start >= 0 && end > start) { "AI 返回格式不对" }
        val obj = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .parseToJsonElement(raw.substring(start, end + 1)).jsonObject
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "AI 分类"
        val titles = obj["titles"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        require(titles.isNotEmpty()) { "AI 没有挑出任何条目" }
        return name to titles
    }

    fun createCategory(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching { repository.createCategory(name) }
                .onSuccess { _events.emit("已新建分类「${name.trim()}」") }
                .onFailure { _events.emit("同名分类已存在") }
        }
    }

    fun renameCategory(id: Long, name: String) {
        viewModelScope.launch { repository.renameCategory(id, name) }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch {
            repository.deleteCategory(id)
            if (_selectedCategory.value == id) _selectedCategory.value = null
        }
    }

    fun onSortChange(value: LibrarySort) {
        _sort.value = value
        prefs.sort = value.key
    }

    fun cycleViewMode() {
        val next = when (_viewMode.value) {
            "grid" -> "list"
            "list" -> "cover"
            else -> "grid"
        }
        _viewMode.value = next
        prefs.viewMode = next
    }

    fun setHideDropped(value: Boolean) {
        _hideDropped.value = value
        prefs.hideDropped = value
    }

    fun setLanguage(tag: String) {
        prefs.language = tag
        language.value = tag
    }

    fun saveAiSettings(provider: String, baseUrl: String, key: String, model: String, test: Boolean = true) {
        prefs.aiProvider = provider
        prefs.aiBaseUrl = baseUrl
        prefs.aiKey = key
        prefs.aiModel = model
        aiProvider.value = provider
        aiBaseUrl.value = baseUrl.trim()
        aiKey.value = key.trim()
        aiModel.value = model.trim()
        if (!test) return
        viewModelScope.launch {
            _busy.value = "测试 AI 连接…"
            val result = runCatching { container.ai.test() }
            _busy.value = null
            _events.emit(
                result.fold(
                    onSuccess = { "AI 连接成功：${it.take(30)}" },
                    onFailure = { it.message ?: "AI 连接失败" },
                ),
            )
        }
    }

    fun saveApiKey(rawKey: String, requireValidation: Boolean = false) {
        val key = rawKey.trim()
        viewModelScope.launch {
            _busy.value = "验证 API Key…"
            if (!requireValidation) {
                prefs.tmdbKey = key
                apiKey.value = key
            }
            val ok = try {
                key.isNotEmpty() && container.tmdb.validate(key)
            } finally {
                _busy.value = null
            }
            if (requireValidation && ok) {
                prefs.tmdbKey = key
                apiKey.value = key
            }
            _events.emit(
                when {
                    key.isEmpty() -> "已清除 Key"
                    ok -> "Key 有效，可以匹配海报了"
                    else -> "Key 验证失败，请检查后重试"
                },
            )
        }
    }

    private suspend fun readBackup(uri: Uri): AniShelfExport = withContext(Dispatchers.IO) {
        val context = getApplication<Application>()
        val source = context.contentResolver.openInputStream(uri)?.buffered() ?: error("无法读取这个文件")
        source.use { input ->
            input.mark(4)
            val zip = input.read() == 0x50 && input.read() == 0x4b
            input.reset()
            if (zip) return@withContext MallibBackup.read(input, context.cacheDir)
            val bytes = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(bytes.size() + count <= 64 * 1024 * 1024) { "JSON 备份文件过大" }
                bytes.write(buffer, 0, count)
            }
            repository.parseLibraryJson(bytes.toString("UTF-8").removePrefix("\uFEFF"))
        }
    }

    private val _repairPlan = MutableStateFlow<SeasonRepairPlan?>(null)
    internal val repairPlan = _repairPlan.asStateFlow()
    internal val canUndoRepair = repository.canUndoSeasonRepair

    private val _pendingImport = MutableStateFlow<AniShelfExport?>(null)
    internal val pendingImport = _pendingImport.asStateFlow()

    internal fun dismissRepair() {
        _pendingImport.value = null
        _repairPlan.value = null
    }

    internal fun chooseRepair() { _pendingImport.value = null }

    internal fun confirmFullImport() {
        val payload = _pendingImport.value ?: return
        dismissRepair()
        startImport(checkLegacy = false) { payload }
    }

    private fun repairTask(label: String, block: suspend () -> Unit) {
        if (!_busy.compareAndSet(null, label)) return
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                dismissRepair()
                val message = if (error is IllegalStateException || error is IllegalArgumentException)
                    error.message?.take(120) ?: "修复失败，资料库未改变" else "无法处理备份，资料库未改变"
                _importResult.value = message
                _events.emit(message)
            } finally {
                _busy.value = null
            }
        }
    }

    internal fun previewRepair(uri: Uri) = repairTask("正在核对旧版单季…") {
        _repairPlan.value = repository.previewSeasonRepair(readBackup(uri))
    }

    internal fun previewProgress(uri: Uri) = repairTask("正在核对分集进度…") {
        _repairPlan.value = repository.previewAppleProgress(readBackup(uri))
    }

    internal fun applyRepair(plan: SeasonRepairPlan, selected: Set<Int>) = repairTask("正在应用修复…") {
        repository.applySeasonRepair(plan, selected)
        dismissRepair()
        val count = selected.count { plan.choices[it].insertion }
        val message = if (plan.progressOnly) "已补回 ${selected.size} 部作品的分集进度。可在本次运行期间撤销。"
            else "已补回 $count 季，校正 ${selected.size - count} 项。可在本次运行期间撤销。"
        _importResult.value = message
        _events.emit(message)
    }

    internal fun undoRepair() = repairTask("正在撤销修复…") {
        repository.undoSeasonRepair()
        _events.emit("已撤销上次修复")
    }

    fun importLibrary(uri: Uri) = startImport(checkLegacy = true) { readBackup(uri) }

    private fun startImport(checkLegacy: Boolean, load: suspend () -> AniShelfExport) {
        if (_busy.value != null) return
        _importResult.value = null
        _busy.value = "读取导出文件…"
        viewModelScope.launch {
            try {
                val payload = load()
                if (checkLegacy && (payload.appleWatchProjection || payload.scoreScale == null) &&
                    repository.count() > 0
                ) {
                    val seasons = repository.previewSeasonRepair(payload)
                    val plan = if (seasons.choices.isNotEmpty()) seasons else repository.previewAppleProgress(payload)
                    if (plan.choices.isNotEmpty()) {
                        _pendingImport.value = payload
                        _repairPlan.value = plan
                        return@launch
                    }
                }
                val summary = repository.importLibrary(payload.copy(scoreScale = payload.scoreScale ?: 5)) {
                    _busy.value = it
                }
                val message = buildString {
                    append("已导入 ${summary.imported} 条")
                    if (summary.preservedAppleEntries > 0) {
                        append("，${summary.preservedAppleEntries} 条已存在，保留原记录")
                    }
                    if (summary.ambiguousAppleEntries > 0) {
                        append("，${summary.ambiguousAppleEntries} 条可能重复，已跳过，请核对现有记录")
                    }
                    if (payload.scoreScale == null && payload.entries.any { it.animeType != "movie" } &&
                        payload.entries.none { it.androidSeasonProgress != null || it.androidCurrentEpisode != null }
                    ) append("。文件不含分集进度，可在备份与恢复中选择原始 Apple .mallib 补回。")
                    if (summary.skippedImages > 0) append("，跳过 ${summary.skippedImages} 张无法恢复的笔记插图")
                    if (summary.reviewConflicts > 0) {
                        append("，${summary.reviewConflicts} 条总评无法判断新旧，已保留本地内容")
                    }
                }
                _importResult.value = message
                _events.emit(message)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                val message = ex.message ?: "导入失败"
                _importResult.value = message
                _events.emit(message)
                return@launch
            } finally {
                _busy.value = null
            }
            if (prefs.autoPreloadImages) preloadImages()
        }
    }

    fun refreshMetadata() {
        viewModelScope.launch {
            try {
                val total = repository.count()
                _busy.value = "刷新信息 0 / $total"
                _events.emit("开始刷新 $total 条资料…")
                val failed = repository.refreshAllMetadata { done, total ->
                    _busy.value = "刷新信息 $done / $total"
                }
                _busy.value = null
                _events.emit(
                    if (failed > 0) "刷新完成，$failed 条失败（网络或 API Key 问题）"
                    else "全部 ${entries.value.size} 条资料已刷新",
                )
            } catch (t: Throwable) {
                _events.emit(t.message ?: "刷新失败")
            } finally {
                _busy.value = null
            }
        }
    }

    internal fun exportLibrary(uri: Uri, format: LibraryExportFormat) {
        viewModelScope.launch {
            _busy.value = "导出中…"
            try {
                val payload = repository.exportLibrary(includeImages = format in setOf(LibraryExportFormat.JsonFile, LibraryExportFormat.AppleBackup))
                withContext(Dispatchers.IO) {
                    val context = getApplication<Application>()
                    context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                        if (format == LibraryExportFormat.AppleBackup) MallibWriter.write(context, payload, stream)
                        else LibraryFileExport.write(format, payload, stream)
                    } ?: error("无法写入文件")
                }
                _events.emit("已导出 ${format.label}")
            } catch (t: Throwable) {
                _events.emit(t.message ?: "导出失败")
            } finally {
                _busy.value = null
            }
        }
    }

    fun deleteEntry(id: Long) {
        viewModelScope.launch { repository.deleteEntry(id) }
    }

    fun deleteAll() {
        viewModelScope.launch {
            try {
                val armed = repository.entriesWithAirTimes()
                val filesCleared = repository.deleteAll()
                armed.forEach { ReminderScheduler.cancelEntry(getApplication(), it.id) }
                _events.emit(if (filesCleared) "已删除所有已保存动画" else "资料库已清空，但部分笔记文件无法删除")
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                _events.emit("无法清空资料库")
            }
        }
    }
}
