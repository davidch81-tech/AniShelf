package dev.davidhua.anishelf.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeCredits
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.progressForSeason
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EpisodeDetailViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val repository = (app as AniShelfApp).container.repository
    private val entryId: Long = state.get<Long>("id") ?: 0L
    val season: Int = state.get<Int>("season") ?: 1
    val number: Int = state.get<Int>("number") ?: 1

    val entry: StateFlow<EntryEntity?> = repository.observeEntry(entryId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val episodes: StateFlow<List<EpisodeInfo>> = entry
        .map { e ->
            e?.let(MetadataCodec::episodes)
                ?.filter { it.seasonNumber == season }
                ?.sortedBy { it.number }
                ?: emptyList()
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

    init {
        viewModelScope.launch { repository.enrich(entryId) }
        viewModelScope.launch { repository.loadSeasonEpisodes(entryId, season) }
        loadCredits(number)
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

    fun markWatched(episodeNumber: Int) {
        viewModelScope.launch { repository.setSeasonProgress(entryId, season, episodeNumber) }
    }

    fun markUnwatched(episodeNumber: Int) {
        viewModelScope.launch { repository.setSeasonProgress(entryId, season, (episodeNumber - 1).coerceAtLeast(0)) }
    }

    fun episodeWatched(entry: EntryEntity?, episodeNumber: Int): Boolean =
        (entry?.progressForSeason(season) ?: 0) >= episodeNumber
}
