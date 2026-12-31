package dev.davidhua.anishelf.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class WeeklyAnimationSnapshot(val fetchedAt: Long, val hits: List<SearchHit>) {
    fun isFresh(now: Long) = now - fetchedAt in 0 until 6 * 60 * 60 * 1000L
}

internal data class WeeklyAnimation(
    val type: SearchType,
    val snapshot: WeeklyAnimationSnapshot? = null,
    val issue: Issue? = null,
    val loading: Boolean = false,
) {
    enum class Issue { MISSING_KEY, NETWORK }
}

internal class WeeklyAnimationRepository(context: Context, private val tmdb: TmdbClient) {
    private val cache = context.getSharedPreferences("tmdb_weekly_animation_cache", Context.MODE_PRIVATE)

    fun observe(type: SearchType, language: String, hasKey: Boolean) = flow {
        val key = "week_${type.endpoint}_$language"
        val cached = cache.getString(key, null)?.let {
            runCatching { Json.decodeFromString<WeeklyAnimationSnapshot>(it) }.getOrNull()
        }
        when {
            !hasKey -> emit(WeeklyAnimation(type, cached, WeeklyAnimation.Issue.MISSING_KEY))
            cached?.isFresh(System.currentTimeMillis()) == true -> emit(WeeklyAnimation(type, cached))
            else -> {
                emit(WeeklyAnimation(type, cached, loading = true))
                val fresh = try {
                    val hits = tmdb.weeklyAnimation(type, language)
                    WeeklyAnimationSnapshot(System.currentTimeMillis(), hits).also {
                        cache.edit().putString(key, Json.encodeToString(it)).apply()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (fresh == null) emit(WeeklyAnimation(type, cached, WeeklyAnimation.Issue.NETWORK))
                else emit(WeeklyAnimation(type, fresh))
            }
        }
    }
}
