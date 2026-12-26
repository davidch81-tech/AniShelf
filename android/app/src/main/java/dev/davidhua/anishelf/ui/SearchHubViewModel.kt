package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.SeasonSummary
import kotlinx.coroutines.CancellationException
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.SearchHit
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SearchMode(val label: String) {
    TMDB("TMDb"),
    LIBRARY("资料库"),
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchHubViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as AniShelfApp).container
    private val repository = container.repository
    private val tmdb = container.tmdb

    private val _mode = MutableStateFlow(
        if (container.prefs.searchDefaultTab == "library") SearchMode.LIBRARY else SearchMode.TMDB,
    )
    val mode: StateFlow<SearchMode> = _mode.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    internal sealed interface TmdbSearch {
        data object Idle : TmdbSearch
        data object Loading : TmdbSearch
        data object MissingKey : TmdbSearch
        data class Results(val hits: List<SearchHit>) : TmdbSearch
        data class Failure(val message: String) : TmdbSearch
    }

    private val attempt = MutableStateFlow(0)
    fun retrySearch() { attempt.value++ }

    fun refreshSearchConfiguration() {
        if (tmdbSearch.value == TmdbSearch.MissingKey && container.prefs.tmdbKey.isNotBlank()) {
            retrySearch()
        }
    }

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val localResults: StateFlow<List<EntryEntity>?> =
        combine(repository.observeEntries(), _query) { all, query ->
            val keyword = query.trim()
            if (keyword.isEmpty()) {
                emptyList()
            } else {
                all.filter { entry ->
                    entry.title.contains(keyword, ignoreCase = true) ||
                        entry.parentTitle?.contains(keyword, ignoreCase = true) == true ||
                        entry.overview?.contains(keyword, ignoreCase = true) == true
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    internal val tmdbSearch = combine(_query, _mode, attempt) { query, mode, _ -> query.trim() to mode }
        .flatMapLatest { (keyword, mode) ->
            flow<TmdbSearch> {
                if (mode != SearchMode.TMDB || keyword.length < 2) {
                    emit(TmdbSearch.Idle)
                    return@flow
                }
                emit(TmdbSearch.Loading)
                kotlinx.coroutines.delay(350)
                val result = try {
                    if (container.prefs.tmdbKey.isBlank()) TmdbSearch.MissingKey
                    else TmdbSearch.Results(tmdb.searchMulti(keyword))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    TmdbSearch.Failure(getApplication<Application>().networkFailure("搜索失败，请检查网络或 TMDb API Key 后重试。"))
                }
                emit(result)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), TmdbSearch.Idle)

    /** 某条 TMDb 结果在资料库里的添加状态：整部 or 部分季度。 */
    data class AddState(
        val wholeAdded: Boolean = false,
        val addedSeasons: Set<Int> = emptySet(),
    ) {
        val anyAdded: Boolean get() = wholeAdded || addedSeasons.isNotEmpty()
    }

    val addStates: StateFlow<Map<Int, AddState>> = repository.observeEntries()
        .map { list ->
            list.filter { it.tmdbId != null }
                .groupBy { it.tmdbId!! }
                .mapValues { (_, entries) ->
                    AddState(
                        wholeAdded = entries.any { it.animeType != "season" },
                        addedSeasons = entries.mapNotNull {
                            if (it.animeType == "season") it.seasonNumber else null
                        }.toSet(),
                    )
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** 归一化后的标题集合 + TMDb id，用来判断结果是否已经在资料库里。 */
    val libraryTitles: StateFlow<Set<String>> = repository.observeEntries()
        .map { list -> list.map { normalize(it.title) }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val libraryTmdbIds: StateFlow<Set<Int>> = repository.observeEntries()
        .map { list -> list.mapNotNull { it.tmdbId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setMode(value: SearchMode) {
        _mode.value = value
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun isAdded(hit: SearchHit): Boolean =
        libraryTmdbIds.value.contains(hit.tmdbId) || libraryTitles.value.contains(normalize(hit.title))

    /** 由界面传入已收集的集合，避免 stateIn 没人订阅时 value 为空。 */
    fun isAdded(hit: SearchHit, ids: Set<Int>, titles: Set<String>): Boolean =
        ids.contains(hit.tmdbId) || titles.contains(normalize(hit.title))

    private val _adding = MutableStateFlow(false)
    val adding = _adding.asStateFlow()

    fun add(
        hit: SearchHit,
        season: SeasonSummary? = null,
        onAdded: (Long) -> Unit,
        onFailure: (() -> Unit)? = null,
    ) {
        if (!_adding.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val id = try {
                    repository.addFromSearch(hit, season, container.prefs.defaultNewStatus)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (onFailure != null) onFailure() else _events.emit(error.message ?: "添加失败")
                    return@launch
                }
                val label = if (season != null) "${hit.title} 第${season.seasonNumber}季" else hit.title
                _events.emit("已加入资料库：$label")
                onAdded(id)
            } finally {
                _adding.value = false
            }
        }
    }

    // Leave request failures distinct from a successful response with no season metadata.
    suspend fun seasons(hit: SearchHit): List<SeasonSummary> {
        val detail = tmdb.tvDetails(hit.tmdbId)
        return seasonChoices(detail.seasonsList, detail.seasons, detail.totalEpisodes)
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}·・]+"), "")
}

// A season number is both the lazy-list key and the identity used for "already added".
internal fun seasonChoices(
    summaries: List<SeasonSummary>,
    count: Int?,
    totalEpisodes: Int?,
): List<SeasonSummary> {
    val known = summaries.filter { it.seasonNumber > 0 }.distinctBy { it.seasonNumber }
    if (known.isNotEmpty()) return known
    if (count == null || count <= 0) return emptyList()
    val per = ((totalEpisodes ?: 0) + count - 1) / count
    return (1..count).map { n -> SeasonSummary(n, "第 $n 季", per) }
}
