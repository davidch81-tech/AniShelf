package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.LibraryRepository
import dev.davidhua.anishelf.data.WorkIdentity
import dev.davidhua.anishelf.data.SeasonIdentityConflict
import dev.davidhua.anishelf.data.acceptsCollection
import dev.davidhua.anishelf.data.workIdentity
import dev.davidhua.anishelf.data.SeasonSummary
import kotlinx.coroutines.CancellationException
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.SearchHit
import dev.davidhua.anishelf.data.SearchType
import dev.davidhua.anishelf.data.TvDetails
import dev.davidhua.anishelf.data.WeeklyAnimation
import dev.davidhua.anishelf.data.WeeklyAnimationRepository
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.isAnimationGenre
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SearchMode(val label: String) {
    TMDB("TMDb"),
    LIBRARY("资料库"),
}

internal enum class SearchLanguage(val code: String, val tag: String, val label: String) {
    CHINESE("zh", "zh-CN", "中文"),
    JAPANESE("ja", "ja-JP", "日本語"),
    ENGLISH("en", "en-US", "English");

    companion object {
        fun from(code: String) = entries.firstOrNull { it.code == code } ?: CHINESE
    }
}

internal data class SearchInput(
    val mode: SearchMode,
    val language: SearchLanguage,
    val query: String = "",
    val type: SearchType = SearchType.ALL,
    val attempt: Int = 0,
) {
    fun normalized() = copy(query = query.trim())

    fun matches(entry: EntryEntity): Boolean {
        val movie = entry.searchMediaType == "movie"
        if (type == SearchType.MOVIE && !movie || type == SearchType.SERIES && movie) return false
        val matched = entry.title.contains(query, ignoreCase = true) || entry.displayTitle.contains(query, ignoreCase = true) ||
            entry.parentTitle?.contains(query, ignoreCase = true) == true ||
            entry.overview?.contains(query, ignoreCase = true) == true
        if (!matched) return false
        // Imported entries and freshly added seasons can lack genre metadata until refresh.
        val genres = MetadataCodec.genres(entry)
        return genres.isEmpty() || genres.any(::isAnimationGenre)
    }
}

internal sealed interface SearchResult {
    data object Idle : SearchResult
    data object Loading : SearchResult
    data object MissingKey : SearchResult
    data class Remote(val hits: List<SearchHit>) : SearchResult
    data class Local(val entries: List<EntryEntity>) : SearchResult
    data class Failure(val message: String) : SearchResult
}

internal fun updatedHistory(history: List<String>, query: String): List<String> {
    val term = query.trim()
    if (term.isEmpty()) return history
    return (listOf(term) + history.filterNot { it.equals(term, ignoreCase = true) }).take(10)
}

internal data class WeeklyAnimationKey(val type: SearchType, val language: SearchLanguage)

// A rematch can change the TMDb namespace without changing the local tracking format.
internal val EntryEntity.searchMediaType: String
    get() = if (tmdbId != null) mediaType else if (animeType == "movie") "movie" else "tv"

internal fun searchAddStates(entries: List<EntryEntity>) = entries.filter { it.tmdbId != null }
    .groupBy { it.mediaType to requireNotNull(it.tmdbId) }
    .mapValues { (_, group) -> SearchHubViewModel.AddState(group) }

@OptIn(ExperimentalCoroutinesApi::class)
class SearchHubViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as AniShelfApp).container
    private val repository = container.repository
    private val tmdb = container.tmdb
    private val prefs = container.prefs
    private var defaultLanguage = SearchLanguage.from(prefs.searchLanguage)
    private val _input = MutableStateFlow(
        SearchInput(
            mode = if (prefs.searchDefaultTab == "library") SearchMode.LIBRARY else SearchMode.TMDB,
            language = defaultLanguage,
        ),
    )
    internal val input = _input.asStateFlow()
    private val _history = MutableStateFlow(prefs.recentSearches(input.value.mode.name))
    val history = _history.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    fun setMode(mode: SearchMode) {
        _input.value = input.value.copy(mode = mode)
        _history.value = prefs.recentSearches(mode.name)
    }

    internal fun setType(type: SearchType) {
        _input.value = input.value.copy(type = type)
    }

    internal fun setLanguage(language: SearchLanguage) {
        _input.value = input.value.copy(language = language)
    }

    fun onQueryChange(query: String) {
        _input.value = input.value.copy(query = query)
    }

    fun submit(query: String) {
        onQueryChange(query.trim())
        saveHistory(updatedHistory(history.value, query))
    }

    fun clearHistory() = saveHistory(emptyList())

    private fun saveHistory(queries: List<String>) {
        _history.value = queries
        prefs.saveRecentSearches(input.value.mode.name, queries)
    }

    fun retrySearch() {
        _input.value = input.value.copy(attempt = input.value.attempt + 1)
    }

    private val weeklyRepository = WeeklyAnimationRepository(app, tmdb)
    private val _weeklyEnabled = MutableStateFlow(prefs.showWeeklyAnimation)
    val weeklyEnabled = _weeklyEnabled.asStateFlow()
    private val weeklyRefresh = MutableStateFlow(0)

    fun refreshWeeklyAnimation() {
        weeklyRefresh.value++
    }

    internal val weeklyAnimation = combine(
        input.map {
            if (it.mode == SearchMode.TMDB && it.query.isBlank()) WeeklyAnimationKey(it.type, it.language)
            else null
        }.distinctUntilChanged(),
        weeklyEnabled,
        weeklyRefresh,
    ) { key, enabled, _ -> key.takeIf { enabled } }.flatMapLatest { key ->
        if (key == null) flowOf(null)
        else {
            val types = if (key.type == SearchType.ALL) listOf(SearchType.SERIES, SearchType.MOVIE)
                else listOf(key.type)
            val configured = prefs.tmdbKey.isNotBlank()
            combine(types.map { weeklyRepository.observe(it, key.language.tag, configured) }) { shelves ->
                key to shelves.toList()
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), null)

    fun refreshSearchConfiguration() {
        _weeklyEnabled.value = prefs.showWeeklyAnimation
        refreshWeeklyAnimation()
        val language = SearchLanguage.from(prefs.searchLanguage)
        if (language != defaultLanguage) {
            defaultLanguage = language
            setLanguage(language)
        }
        if (response.value?.second == SearchResult.MissingKey && prefs.tmdbKey.isNotBlank()) {
            retrySearch()
        }
    }

    // Associate every emission with its input so an old response cannot flash during a filter change.
    internal val response = input.map { it.normalized() }
        .distinctUntilChanged()
        .flatMapLatest { request ->
            flow<SearchResult> {
                when {
                    request.query.isEmpty() -> emit(SearchResult.Idle)
                    request.mode == SearchMode.LIBRARY -> emitAll(
                        repository.observeEntries().map { SearchResult.Local(it.filter(request::matches)) },
                    )
                    prefs.tmdbKey.isBlank() -> emit(SearchResult.MissingKey)
                    else -> {
                        emit(SearchResult.Loading)
                        delay(350)
                        val result = try {
                            SearchResult.Remote(tmdb.searchTitles(request.query, request.type, request.language.tag))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            SearchResult.Failure(getApplication<Application>().networkFailure(
                                "搜索失败，请检查网络或 TMDb API Key 后重试。",
                            ))
                        }
                        emit(result)
                    }
                }
            }.map { request to it }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), null)

    data class AddState(val entries: List<EntryEntity> = emptyList()) {
        val movie = entries.firstOrNull()?.searchMediaType == "movie"
        val wholeEntry = entries.firstOrNull { movie || it.animeType != "season" }
        val wholeAdded: Boolean get() = wholeEntry != null
        val canManageSeasons = !movie && entries.none { it.animeType == "movie" }
    }

    val addStates = repository.observeEntries()
        .map(::searchAddStates)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    internal fun correctDates(details: CollectionDetails, entries: List<EntryEntity>) {
        if (!_adding.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                repository.correctSeasonDates(details.parent, entries)
                _events.emit("首播日已校正")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _events.emit("资料已变化，请重新打开管理核对。")
            } finally {
                _adding.value = false
            }
        }
    }

    internal fun remove(confirmed: List<EntryEntity>, parent: WorkIdentity? = null, season: Int? = null) {
        if (confirmed.isEmpty() || !_adding.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (season == null) repository.removeSearchEntries(confirmed, parent)
                else repository.removeSearchSeason(requireNotNull(parent), season, confirmed)
                _events.emit("已从资料库移除")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SeasonIdentityConflict) {
                _events.emit("作品资料或已加入的季度有变化，请重新打开管理并确认。")
            } catch (_: Exception) {
                _events.emit("移除失败，资料库未变更")
            } finally {
                _adding.value = false
            }
        }
    }

    internal suspend fun preview(hit: SearchHit, language: SearchLanguage) =
        tmdb.searchWorkDetails(hit, language.tag)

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
                    if (error is SeasonIdentityConflict) _events.emit("作品版本冲突，已取消加入。请检查 TMDb 匹配。")
                    else if (onFailure != null) onFailure() else _events.emit(error.message ?: "添加失败")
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

    internal suspend fun collectionDetails(hit: SearchHit): CollectionDetails =
        if (hit.mediaType == "movie") {
            val movie = tmdb.movieDetails(hit.tmdbId)
            val parent = hit.workIdentity().copy(releaseDate = movie.releaseDate)
            if (!parent.sameWork(hit.workIdentity())) throw SeasonIdentityConflict()
            CollectionDetails(hit, parent)
        } else {
            repository.tvCollectionDetails(hit, tmdb.tvDetails(hit.tmdbId))
        }
}

internal fun EntryEntity.collectionHit(): SearchHit? = tmdbId?.let { id ->
    // A season's artwork and first air date do not describe its parent or its siblings.
    val series = takeUnless { animeType == "season" }
    SearchHit(id, searchMediaType, parentTitle ?: title, null, series?.year, series?.posterPath, 0.0)
}

internal fun SearchHit.withTvDetails(detail: TvDetails) = copy(
    year = detail.releaseDate?.take(4)?.toIntOrNull(),
    releaseDate = detail.releaseDate,
    posterPath = detail.posterPath ?: posterPath,
    overview = detail.overview ?: overview,
)

internal class CollectionDetails(
    val hit: SearchHit,
    val parent: WorkIdentity,
    val choices: List<SeasonSummary> = emptyList(),
) {
    fun verifiedFor(entries: List<EntryEntity>, season: Int? = null): Boolean =
        parent.acceptsCollection(entries, season)
}

internal fun LibraryRepository.tvCollectionDetails(hit: SearchHit, detail: TvDetails): CollectionDetails {
    // Only the picker may fill gaps in TMDb's directory. A generated row cannot prove ownership.
    val remote = hit.withTvDetails(detail)
    val parent = remote.workIdentity().copy(
        seasons = detail.seasonsList,
        declaredSeasonCount = detail.seasons,
    )
    if (!parent.sameWork(hit.workIdentity())) throw SeasonIdentityConflict()
    return CollectionDetails(
        remote, parent,
        seasonChoices(buildSeasonList(detail), detail.seasons, detail.totalEpisodes),
    )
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
