package dev.davidhua.anishelf.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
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

    fun loadEpisode(entryId: Long, season: Int, number: Int) {
        val key = EpisodeKey(entryId, season, number)
        if (key in _episodeDetails.value || key in _loadingEpisode.value) return
        viewModelScope.launch {
            _loadingEpisode.value = _loadingEpisode.value + key
            runCatching { repository.episodeDetails(entryId, season, number) }
                .getOrNull()
                ?.let { _episodeDetails.value = _episodeDetails.value + (key to it) }
            runCatching { repository.isEpisodeFavorite(entryId, season, number) }
                .getOrNull()
                ?.let { _favorites.value = _favorites.value + (key to it) }
            _loadingEpisode.value = _loadingEpisode.value - key
        }
    }

    val entries: StateFlow<List<EntryEntity>> = repository.observeEntries()
        .map { list ->
            list.filter { it.nextAirAtMillis != null }
                .sortedBy { it.nextAirAtMillis }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    init { refresh() }

    fun refresh() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { repository.ensureAirTimes() }
                .onFailure { _message.value = "刷新播出时间失败：${it.message ?: "网络错误"}" }
            if (_message.value == null) {
                _message.value = if (entries.value.isEmpty()) "资料库里还没有可追踪的播出时间" else null
            }
            _busy.value = false
        }
    }

    fun consumeMessage() { _message.value = null }

    fun translateEpisode(key: EpisodeKey, animeTitle: String, text: String) {
        if (text.isBlank()) {
            _translationErrors.value = _translationErrors.value + (key to "这一集还没有简介可以翻译")
            return
        }
        if (key in _translating.value) return
        viewModelScope.launch {
            if (!ai.isConfigured) {
                _message.value = "先在设置里配置 AI 后端（Base URL / Key / 模型）"
                return@launch
            }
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
                _translationErrors.value = _translationErrors.value + (key to (it.message ?: "翻译失败"))
            }
            _translating.value = _translating.value - key
        }
    }
}
