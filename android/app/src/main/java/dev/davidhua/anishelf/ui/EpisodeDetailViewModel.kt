package dev.davidhua.anishelf.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EpisodeCredits
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.expectedEpisodeCount
import dev.davidhua.anishelf.data.watchFor
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EpisodeDetailViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val container = (app as AniShelfApp).container
    private val repository = container.repository
    internal val spoilerProtection: Boolean get() = container.prefs.episodeSpoilerProtection
    private val entryId: Long = state.get<Long>("id") ?: 0L
    val season: Int = state.get<Int>("season") ?: 1
    val number: Int = state.get<Int>("number") ?: 1

    internal val entryRecord = repository.observeEntry(entryId).map { LocalRecord(it) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val entry = entryRecord.map { it?.value }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val episodes: StateFlow<List<EpisodeInfo>> = entry
        .map { e ->
            if (e == null) return@map emptyList()
            val cached = MetadataCodec.episodes(e).filter { it.seasonNumber == season }
            // Keep the requested page addressable offline and during a partial cache refresh.
            val pages = if (number > 0 && cached.none { it.number == number }) {
                cached + EpisodeInfo(number, season, "")
            } else cached
            pages.sortedBy { it.number }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 本季已收藏的集号。 */
    val favorites: StateFlow<Set<Int>> = repository.observeEpisodeFavorites(entryId)
        .map { list ->
            list.filter { it.seasonNumber == season }.map { it.episodeNumber }.toSet()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleFavorite(episodeNumber: Int) {
        viewModelScope.launch { repository.toggleEpisodeFavorite(entryId, season, episodeNumber) }
    }

    val notes: StateFlow<List<EpisodeNoteEntity>> = repository.observeNotes(entryId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _credits = MutableStateFlow<Map<Int, EpisodeCredits>>(emptyMap())
    val credits: StateFlow<Map<Int, EpisodeCredits>> = _credits.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val _loadingEpisodes = MutableStateFlow(true)
    val loadingEpisodes = _loadingEpisodes.asStateFlow()
    private val _episodeError = MutableStateFlow<String?>(null)
    val episodeError = _episodeError.asStateFlow()
    private var episodeJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch { repository.enrich(entryId) }
        viewModelScope.launch {
            entryRecord.mapNotNull { record ->
                record?.value?.let { it.tmdbId to it.expectedEpisodeCount(season) }
            }.distinctUntilChanged().collect {
                // A request that started with the old catalog may have accepted a partial cache.
                episodeJob?.join()
                loadEpisodes()
            }
        }
        loadCredits(number)
    }

    fun loadEpisodes() {
        if (episodeJob?.isActive == true) return
        _loadingEpisodes.value = true
        _episodeError.value = null
        episodeJob = viewModelScope.launch {
            try {
                _episodeError.value = fetchEpisodes(season, setOf(number))
            } finally {
                _loadingEpisodes.value = false
            }
        }
    }

    private var checkedSeasonCatalogId: Int? = null

    internal suspend fun ensurePickerSeasons(tmdbId: Int): String? {
        if (checkedSeasonCatalogId == tmdbId) return null
        val result = repository.ensureSeasons(entryId)
        val failure = result.exceptionOrNull()
        if (failure is kotlinx.coroutines.CancellationException) throw failure
        if (failure != null) {
            return getApplication<Application>().networkFailure("无法加载分季，请检查网络或 TMDb 配置。")
        }
        checkedSeasonCatalogId = tmdbId
        return null
    }

    internal suspend fun loadPickerSeason(seasonNumber: Int): String? = fetchEpisodes(seasonNumber)

    private suspend fun fetchEpisodes(seasonNumber: Int, required: Set<Int> = emptySet()): String? {
        return try {
            repository.loadSeasonEpisodes(entryId, seasonNumber, required, reportFailure = true)
            null
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            getApplication<Application>().networkFailure("无法加载分集，请检查网络或 TMDb 配置。")
        }
    }

    fun loadCredits(episodeNumber: Int) {
        if (_credits.value.containsKey(episodeNumber)) return
        viewModelScope.launch {
            val credits = repository.loadEpisodeCredits(entryId, season, episodeNumber)
            _credits.value = _credits.value + (episodeNumber to credits)
        }
    }

    fun saveNote(episodeNumber: Int, text: String) {
        viewModelScope.launch {
            repository.saveEpisodeNote(entryId, season, episodeNumber, text)
            _events.emit(if (text.isBlank()) "笔记已删除" else "笔记已保存")
        }
    }

    internal val watchRows = repository.observeWatch(entryId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    internal val watch = combine(entry, watchRows) { item, rows ->
        rows?.let { item?.watchFor(season, it) }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val _completionPrompt = MutableStateFlow(false)
    internal val completionPrompt = _completionPrompt.asStateFlow()

    internal fun finishCompletion(confirm: Boolean) {
        _completionPrompt.value = false
        if (confirm) updateWatch {
            if (!repository.confirmWatchCompletion(entryId)) _events.emit("观看进度已变化，请重新确认")
        }
    }

    fun markEpisode(number: Int, watched: Boolean) {
        updateWatch {
            val changes = repository.markEpisodes(entryId, season, setOf(number), watched)
            _completionPrompt.value = changes.completed && repository.canConfirmWatchCompletion(entryId)
        }
    }

    private fun updateWatch(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                _events.emit("观看记录保存失败，请重试")
            }
        }
    }
}
