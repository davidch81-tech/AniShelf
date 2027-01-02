package dev.davidhua.anishelf.ui

import android.app.Application
import dev.davidhua.anishelf.data.WatchBatch
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.CategoryEntity
import androidx.core.graphics.drawable.toBitmap
import dev.davidhua.anishelf.data.Credits
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.WatchStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class DetailViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val container = (app as AniShelfApp).container
    val reduceMotion = container.reduceAnimations
    private val repository = container.repository
    private val ai = container.ai
    private val id: Long = state.get<Long>("id") ?: 0L

    internal val defaultWatchRegion: String get() = container.prefs.watchRegion
    internal suspend fun officialHomepage(entry: EntryEntity) = repository.officialHomepage(entry)
    internal suspend fun directProviderLinks(entry: EntryEntity, region: String) =
        repository.directProviderLinks(entry, region)
    internal suspend fun watchProviders(entry: EntryEntity) = repository.watchProviders(entry)
    internal suspend fun socialLinks(entry: EntryEntity) = repository.socialLinks(entry)

    internal val entryRecord = repository.observeEntry(id).map { LocalRecord(it) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val entry = entryRecord.map { it?.value }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val notes: StateFlow<List<EpisodeNoteEntity>> = repository.observeNotes(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allEntries: StateFlow<List<EntryEntity>> = repository.observeEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setAirReminder(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAirReminder(id, enabled)
            runCatching { dev.davidhua.anishelf.reminder.ReminderScheduler.reschedule(getApplication()) }
            if (enabled) {
                val context = getApplication<Application>()
                val prefs = dev.davidhua.anishelf.data.Prefs(context)
                if (!prefs.remindersEnabled) {
                    prefs.remindersEnabled = true
                    dev.davidhua.anishelf.reminder.ReminderNotifier.ensureChannel(context)
                }
            }
            _events.emit(if (enabled) "已订阅开播提醒" else "已取消开播提醒")
        }
    }

    fun entriesFeaturing(personName: String, entries: List<EntryEntity>): List<EntryEntity> =
        entries.filter { candidate ->
            candidate.id != id && runCatching {
                val credits = MetadataCodec.credits(candidate)
                credits.characters.any { it.name == personName } || credits.staff.any { it.name == personName }
            }.getOrDefault(false)
        }

    val credits: StateFlow<Credits> = entry
        .map { it?.let(MetadataCodec::credits) ?: Credits() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Credits())

    val episodes: StateFlow<List<EpisodeInfo>> = entry
        .map { it?.let(MetadataCodec::episodes) ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _aiSummary = MutableStateFlow<String?>(null)
    val aiSummary: StateFlow<String?> = _aiSummary.asStateFlow()

    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()

    val favoriteEpisodes: StateFlow<Set<Pair<Int, Int>>> = repository.observeEpisodeFavorites(id)
        .map { list -> list.map { it.seasonNumber to it.episodeNumber }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    internal fun setEpisodeFavorites(season: Int, episodes: Set<Int>, favorite: Boolean) {
        viewModelScope.launch {
            try {
                repository.setEpisodeFavorites(id, season, episodes, favorite)
                _events.emit(if (favorite) "已收藏所选分集" else "已取消收藏所选分集")
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _events.emit("分集收藏更新失败，请重试")
            }
        }
    }

    fun toggleEpisodeFavorite(season: Int, episode: Int) {
        viewModelScope.launch { repository.toggleEpisodeFavorite(id, season, episode) }
    }

    val categories: StateFlow<List<CategoryEntity>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categoryIds: StateFlow<List<Long>?> = repository.observeCategoryIdsForEntry(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 这条动画所属的分类，以及分类里“其他的”作品（用于详情页底部分类卡）。 */
    data class CategoryRow(
        val id: Long,
        val name: String,
        val total: Int,
        val others: List<EntryEntity>,
    )

    val categoryRows: StateFlow<List<CategoryRow>> = kotlinx.coroutines.flow.combine(
        categories,
        categoryIds,
        repository.observeEntries(),
        repository.observeCategoryRefs(),
    ) { cats, mine, all, refs ->
        val byId = all.associateBy { it.id }
        cats.filter { it.id in mine.orEmpty() }.map { category ->
            val ids = refs.filter { it.categoryId == category.id }.map { it.entryId }
            val others = ids.filter { it != id }.mapNotNull { byId[it] }
            CategoryRow(category.id, category.name, ids.size, others)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _loadingSeasons = MutableStateFlow<Set<Int>>(emptySet())
    val loadingSeasons = _loadingSeasons.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val prefs = dev.davidhua.anishelf.data.Prefs(app)
    val showDetailLogo = container.showDetailLogo
    private val _detailColorMode = MutableStateFlow(prefs.detailColorMode)
    val detailColorMode: StateFlow<String> = _detailColorMode.asStateFlow()

    private val _posterAccent = MutableStateFlow<androidx.compose.ui.graphics.Color?>(null)
    val posterAccent: StateFlow<androidx.compose.ui.graphics.Color?> = _posterAccent.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val item = entry.filterNotNull().firstOrNull()
            val missingInfo = item != null && (
                item.tagline.isNullOrBlank() ||
                    item.logoPath == null ||
                    MetadataCodec.seasons(item).size < 2
                )
            runCatching { repository.enrich(id, force = missingInfo) }
            runCatching { repository.ensureSeasons(id) }
        }
        viewModelScope.launch {
            entry.collect { item ->
                if (item != null) loadAccent(item)
            }
        }
    }

    fun setDetailColorMode(mode: String) {
        prefs.detailColorMode = mode
        _detailColorMode.value = mode
        if (mode != "poster") _posterAccent.value = null else entry.value?.let { loadAccent(it) }
    }

    private var accentKey: String? = null

    private fun loadAccent(item: EntryEntity) {
        if (_detailColorMode.value != "poster") return
        val url = backdropUrl(item.backdropPath) ?: posterUrl(item.posterPath, 500)
        if (url == null) return
        if (url == accentKey) return
        accentKey = url
        viewModelScope.launch {
            val color = loadArtworkAccent(getApplication(), url)
            if (accentKey == url && _detailColorMode.value == "poster") _posterAccent.value = color
        }
    }

    private val _seasonErrors = MutableStateFlow<Map<Int, String>>(emptyMap())
    val seasonErrors = _seasonErrors.asStateFlow()
    private val seasonJobs = mutableMapOf<Int, kotlinx.coroutines.Job>()

    fun loadSeason(seasonNumber: Int, force: Boolean = false, requiredEpisodes: Set<Int> = emptySet()): Job {
        val previous = seasonJobs[seasonNumber]
        if (!force && requiredEpisodes.isEmpty() && previous?.isActive == true) return previous
        return viewModelScope.launch {
            previous?.join()
            _seasonErrors.value = _seasonErrors.value - seasonNumber
            _loadingSeasons.value = _loadingSeasons.value + seasonNumber
            try {
                repository.loadSeasonEpisodes(id, seasonNumber, requiredEpisodes, reportFailure = true, force = force)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _seasonErrors.value = _seasonErrors.value + (seasonNumber to getApplication<Application>()
                    .networkFailure("分集加载失败，请检查网络或 TMDb 配置。"))
            } finally {
                _loadingSeasons.value = _loadingSeasons.value - seasonNumber
            }
        }.also { seasonJobs[seasonNumber] = it }
    }

    internal suspend fun loadSeasonForProgress(seasonNumber: Int, requiredEpisodes: Set<Int>): Set<Int> {
        loadSeason(seasonNumber, requiredEpisodes = requiredEpisodes).join()
        // The observed list may still be displaying the pre-load cache.
        val current = repository.entry(id) ?: return emptySet()
        return MetadataCodec.episodes(current).asSequence()
            .filter { it.seasonNumber == seasonNumber && it.number > 0 }
            .map { it.number }
            .toSet()
    }

    private val _refreshingSeasons = MutableStateFlow(false)
    val refreshingSeasons = _refreshingSeasons.asStateFlow()
    private val _seasonRefreshFailed = MutableStateFlow(false)
    val seasonRefreshFailed = _seasonRefreshFailed.asStateFlow()

    fun refreshSeasons(seasonNumber: Int) {
        if (!_refreshingSeasons.compareAndSet(false, true)) return
        _seasonRefreshFailed.value = false
        viewModelScope.launch {
            try {
                repository.ensureSeasons(id, force = true)
                    .onSuccess { count ->
                        loadSeason(seasonNumber, force = true)
                        _events.emit("季列表已更新：共 $count 季")
                    }
                    .onFailure { _seasonRefreshFailed.value = true }
            } finally {
                _refreshingSeasons.value = false
            }
        }
    }

    fun rematch() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                if (repository.rematchTmdb(id)) {
                    repository.enrich(id, force = true)
                    repository.ensureSeasons(id)
                    _events.emit("已更新 TMDb 匹配")
                } else {
                    _events.emit("未找到可用的 TMDb 匹配，请检查网络或 API Key")
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _events.emit("重新匹配失败，请重试")
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun refreshData() {
        viewModelScope.launch {
            _refreshing.value = true
            val ok = runCatching { repository.enrich(id, force = true) }.isSuccess
            _refreshing.value = false
            _events.emit(if (ok) "资料已更新" else "刷新失败，检查 API Key 或网络")
        }
    }

    /** 用自己配置的 AI 后端给这条动画写 3 条看点。 */
    fun summarizeWithAi() {
        val item = entry.value ?: return
        viewModelScope.launch {
            if (!ai.isConfigured) {
                _events.emit("先在设置里配置 AI 后端（Base URL / Key / 模型）")
                return@launch
            }
            _aiBusy.value = true
            runCatching {
                ai.complete(
                    system = "你是动画资料助手。用简体中文回答，最多 3 条要点，每条一行，不要客套话。",
                    user = "动画《${item.displayTitle}》（${item.year ?: "年份未知"}）简介：" +
                        "${item.overview ?: "暂无简介"}。请总结：1) 讲什么 2) 风格和看点 3) 适合谁看。",
                )
            }.onSuccess { _aiSummary.value = it }
                .onFailure { _events.emit(it.message ?: "AI 请求失败") }
            _aiBusy.value = false
        }
    }

    suspend fun updateCategories(added: Set<Long>, removed: Set<Long>) =
        repository.updateEntryCategories(id, added, removed)

    fun setStatus(status: WatchStatus) {
        viewModelScope.launch { repository.setStatus(id, status) }
    }

    fun setScore(score: Double?) {
        viewModelScope.launch { repository.setScore(id, score) }
    }

    fun toggleFavorite() {
        viewModelScope.launch { repository.toggleFavorite(id) }
    }

    fun episodeNote(season: Int, episode: Int): Flow<dev.davidhua.anishelf.data.EpisodeNoteEntity?> =
        repository.observeNotes(id).map { list ->
            list.firstOrNull { it.seasonNumber == season && it.episodeNumber == episode }
        }

    fun saveEpisodeNote(season: Int, episode: Int, text: String) {
        viewModelScope.launch {
            repository.saveEpisodeNote(id, season, episode, text)
            _events.emit("本集笔记已保存")
        }
    }

    fun saveNotes(text: String) {
        viewModelScope.launch {
            repository.saveNotes(id, text)
            _events.emit("笔记已保存")
        }
    }

    fun setStartedDate(value: String?) {
        val current = entry.value ?: return
        viewModelScope.launch { repository.setDates(id, value, current.dateFinished) }
    }

    fun setFinishedDate(value: String?) {
        val current = entry.value ?: return
        viewModelScope.launch { repository.setDates(id, current.dateStarted, value) }
    }

    internal val watchRows = repository.observeWatch(id)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    internal var episodeLayout: EpisodeLayout
        get() = EpisodeLayout.entries.find { it.name == container.prefs.episodeLayout } ?: EpisodeLayout.List
        set(value) { container.prefs.episodeLayout = value.name }

    private val _completionPrompt = MutableStateFlow(false)
    internal val completionPrompt = _completionPrompt.asStateFlow()

    internal fun finishCompletion(confirm: Boolean) {
        _completionPrompt.value = false
        if (confirm) updateWatch {
            if (!repository.confirmWatchCompletion(id)) _events.emit("观看进度已变化，请重新确认")
        }
    }

    private val pendingUndo = MutableStateFlow<WatchBatch?>(null)
    internal val undo = pendingUndo.asStateFlow()

    internal fun dismissUndo(batch: WatchBatch) {
        if (pendingUndo.compareAndSet(batch, null) && batch.completed) updateWatch {
            if (repository.canConfirmWatchCompletion(id)) _completionPrompt.value = true
        }
    }

    internal fun undoWatch(batch: WatchBatch) {
        if (!pendingUndo.compareAndSet(batch, null)) return
        updateWatch {
            val count = repository.undoEpisodes(id, batch)
            _events.emit("已撤销 $count 集的更改")
        }
    }

    internal fun markEpisodes(season: Int, numbers: Set<Int>, watched: Boolean, batch: Boolean) {
        updateWatch {
            val changes = repository.markEpisodes(id, season, numbers, watched)
            if (changes.edits.isEmpty()) _events.emit("观看状态已是目标状态")
            else {
                if (!watched) _completionPrompt.value = false
                if (batch) pendingUndo.value = changes
                else _completionPrompt.value = changes.completed && repository.canConfirmWatchCompletion(id)
            }
        }
    }

    private fun updateWatch(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _events.emit("观看记录更新失败，请重试")
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteEntry(id)
            onDone()
        }
    }
}

internal suspend fun loadArtworkAccent(app: Application, url: String): androidx.compose.ui.graphics.Color? {
    val request = coil.request.ImageRequest.Builder(app).data(url).size(48).allowHardware(false).build()
    return try {
        val drawable = coil.Coil.imageLoader(app).execute(request).drawable ?: return null
        dominantColor(drawable.toBitmap(48, 48))
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
}

/** 取一张缩略图的“有彩色”平均色，过暗/过灰时回退到派生色。 */
internal fun dominantColor(bitmap: android.graphics.Bitmap): androidx.compose.ui.graphics.Color {
    var r = 0.0; var g = 0.0; var b = 0.0; var weight = 0.0
    for (y in 0 until bitmap.height) {
        for (x in 0 until bitmap.width) {
            val c = bitmap.getPixel(x, y)
            val rr = android.graphics.Color.red(c) / 255.0
            val gg = android.graphics.Color.green(c) / 255.0
            val bb = android.graphics.Color.blue(c) / 255.0
            val max = maxOf(rr, gg, bb); val min = minOf(rr, gg, bb)
            val saturation = if (max <= 0.0) 0.0 else (max - min) / max
            val w = 0.15 + saturation
            r += rr * w; g += gg * w; b += bb * w; weight += w
        }
    }
    if (weight == 0.0) return androidx.compose.ui.graphics.Color(0xFF6B4E71)
    var cr = (r / weight).toFloat()
    var cg = (g / weight).toFloat()
    var cb = (b / weight).toFloat()
    val maxC = maxOf(cr, cg, cb)
    val minC = minOf(cr, cg, cb)
    val sat = if (maxC <= 0f) 0f else (maxC - minC) / maxC
    if (sat < 0.18f) {
        // 太灰：往暖紫方向推一点，避免变成脏灰
        cr = (cr + 0.18f).coerceAtMost(1f)
        cb = (cb + 0.22f).coerceAtMost(1f)
    }
    val lum = 0.299f * cr + 0.587f * cg + 0.114f * cb
    if (lum < 0.30f) {
        val k = 0.42f / (lum + 0.0001f)
        cr = (cr * k).coerceAtMost(1f); cg = (cg * k).coerceAtMost(1f); cb = (cb * k).coerceAtMost(1f)
    }
    return androidx.compose.ui.graphics.Color(cr, cg, cb)
}
