package dev.davidhua.anishelf.ui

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
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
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

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    val localResults: StateFlow<List<EntryEntity>> =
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
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tmdbResults: StateFlow<List<SearchHit>> = _query
        .debounce(350)
        .distinctUntilChanged()
        .flatMapLatest { keyword ->
            flow {
                val trimmed = keyword.trim()
                if (trimmed.length < 2) {
                    emit(emptyList())
                    return@flow
                }
                _busy.value = true
                val hits = runCatching { tmdb.searchMulti(trimmed) }.getOrElse {
                    _events.emit(it.message ?: "搜索失败")
                    emptyList()
                }
                _busy.value = false
                emit(hits)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

    /** 添加整部系列，或只添加某一季。 */
    fun add(hit: SearchHit, season: dev.davidhua.anishelf.data.SeasonSummary? = null, onAdded: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching { repository.addFromSearch(hit, season, container.prefs.defaultNewStatus) }
                .onSuccess { id ->
                    val label = if (season != null) "${hit.title} 第${season.seasonNumber}季" else hit.title
                    _events.emit("已加入资料库：$label")
                    onAdded(id)
                }
                .onFailure { _events.emit(it.message ?: "添加失败") }
        }
    }

    /** 拉某部剧的季列表（供“添加单季”选择用）。 */
    suspend fun seasons(hit: SearchHit): List<dev.davidhua.anishelf.data.SeasonSummary> {
        val detail = runCatching { tmdb.tvDetails(hit.tmdbId) }.getOrNull()
        val parsed = detail?.seasonsList?.filter { it.seasonNumber > 0 }.orEmpty()
        if (parsed.isNotEmpty()) return parsed
        val count = detail?.seasons ?: 0
        if (count <= 0) return emptyList()
        val per = ((detail?.totalEpisodes ?: 0) + count - 1) / count
        return (1..count).map { n ->
            dev.davidhua.anishelf.data.SeasonSummary(n, "第 $n 季", per)
        }
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}·・]+"), "")
}
