package dev.davidhua.anishelf.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ScheduleViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as AniShelfApp).container.repository
    private val ai = (app as AniShelfApp).container.ai

    data class EpisodeKey(val entryId: Long, val season: Int, val number: Int)

    private val _translations = MutableStateFlow<Map<EpisodeKey, String>>(emptyMap())
    val translations: StateFlow<Map<EpisodeKey, String>> = _translations

    private val _translating = MutableStateFlow<Set<EpisodeKey>>(emptySet())
    val translating: StateFlow<Set<EpisodeKey>> = _translating

    private val _episodeDetails = MutableStateFlow<Map<EpisodeKey, EpisodeInfo>>(emptyMap())
    val episodeDetails: StateFlow<Map<EpisodeKey, EpisodeInfo>> = _episodeDetails

    private val _loadingEpisode = MutableStateFlow<Set<EpisodeKey>>(emptySet())
    val loadingEpisode: StateFlow<Set<EpisodeKey>> = _loadingEpisode

    private val _favorites = MutableStateFlow<Map<EpisodeKey, Boolean>>(emptyMap())
    val favorites: StateFlow<Map<EpisodeKey, Boolean>> = _favorites

    fun toggleFavorite(key: EpisodeKey) {
        viewModelScope.launch {
            val now = repository.toggleEpisodeFavorite(key.entryId, key.season, key.number)
            _favorites.value = _favorites.value + (key to now)
        }
    }

    private val _translationErrors = MutableStateFlow<Map<EpisodeKey, String>>(emptyMap())
    val translationErrors: StateFlow<Map<EpisodeKey, String>> = _translationErrors

    private val _episodeErrors = MutableStateFlow<Map<EpisodeKey, String>>(emptyMap())
    val episodeErrors = _episodeErrors.asStateFlow()
    private val completedEpisodes = mutableSetOf<EpisodeKey>()

    fun loadEpisode(entryId: Long, season: Int, number: Int) {
        val key = EpisodeKey(entryId, season, number)
        if (key in completedEpisodes || key in _loadingEpisode.value) return
        _loadingEpisode.value = _loadingEpisode.value + key
        _episodeErrors.value = _episodeErrors.value - key
        viewModelScope.launch {
            try {
                repository.episodeDetails(entryId, season, number)?.let {
                    _episodeDetails.value = _episodeDetails.value + (key to it)
                }
                completedEpisodes.add(key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _episodeErrors.value = _episodeErrors.value + (key to getApplication<Application>()
                    .networkFailure("无法加载远程分集详情。"))
            } finally {
                _loadingEpisode.value = _loadingEpisode.value - key
            }
        }
        viewModelScope.launch {
            try {
                val favorite = repository.isEpisodeFavorite(entryId, season, number)
                if (key !in _favorites.value) _favorites.value = _favorites.value + (key to favorite)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Favorite state can be read again when the sheet is reopened.
            }
        }
    }

    val entries = repository.observeEntries()
        .map<List<EntryEntity>, List<EntryEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    init { refresh() }

    fun refresh() {
        if (!_busy.compareAndSet(false, true)) return
        _message.value = null
        viewModelScope.launch {
            try {
                repository.ensureAirTimes(reportFailure = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _message.value = getApplication<Application>().networkFailure("刷新播出时间失败。")
            } finally {
                _busy.value = false
            }
        }
    }

    fun translateEpisode(key: EpisodeKey, animeTitle: String, text: String) {
        if (text.isBlank()) {
            _translationErrors.value = _translationErrors.value + (key to "这一集还没有简介可以翻译")
            return
        }
        if (key in _translating.value) return
        viewModelScope.launch {
            if (!ai.isConfigured) {
                _translationErrors.value = _translationErrors.value + (key to "请先在设置中配置 AI 服务、密钥和模型。")
                return@launch
            }
            _translationErrors.value = _translationErrors.value - key
            _translating.value = _translating.value + key
            runCatching {
                ai.complete(
                    system = "你是动画字幕翻译。把用户给出的剧集简介翻译成简体中文。" +
                        "只输出译文，不要解释、不要加引号、不要重复原文。",
                    user = "动画《$animeTitle》第 ${key.number} 集简介：\n$text",
                )
            }.onSuccess { result ->
                _translations.value = _translations.value + (key to result.trim())
                _translationErrors.value = _translationErrors.value - key
            }.onFailure {
                _translationErrors.value = _translationErrors.value + (key to getApplication<Application>().networkFailure("翻译失败，请检查 AI 服务配置或重试。"))
            }
            _translating.value = _translating.value - key
        }
    }
}
