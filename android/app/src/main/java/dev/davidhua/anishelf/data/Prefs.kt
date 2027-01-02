package dev.davidhua.anishelf.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 极简本地设置：TMDb Key、元数据语言、资料库默认行为。 */
class Prefs(context: Context) {
    private val local = context.getSharedPreferences("anishelf", Context.MODE_PRIVATE)
    private val sp = context.getSharedPreferences("anishelf_preferences", Context.MODE_PRIVATE)

    init {
        synchronized(Prefs::class.java) {
            if (!local.contains("first_run_complete")) {
                val existingInstall = sp.all.isNotEmpty() || local.all.isNotEmpty() ||
                    context.getDatabasePath(AppDatabase.FILE_NAME).exists()
                local.edit().putBoolean("first_run_complete", existingInstall).commit()
            }
            if (!sp.getBoolean("migrated_preferences", false)) {
                val editor = sp.edit()
                local.all.filterKeys { it !in setOf("tmdb_key", "ai_key", "ai_base_url", "first_run_complete") }.forEach { (key, value) ->
                    if (sp.contains(key)) return@forEach
                    when (value) {
                        is Boolean -> editor.putBoolean(key, value)
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is Float -> editor.putFloat(key, value)
                        is String -> editor.putString(key, value)
                    }
                }
                editor.putBoolean("migrated_preferences", true).commit()
            }
        }
    }

    val needsFirstRunSetup: Boolean
        get() = !local.getBoolean("first_run_complete", false)

    fun finishFirstRunSetup() {
        local.edit().putBoolean("first_run_complete", true).apply()
    }

    internal var notebookImageOptions: NotebookImageOptions
        get() = decodeNotebookImageOptions(sp.getString("notebook_image_options", null))
        set(value) = sp.edit().putString("notebook_image_options", encodeNotebookImageOptions(value)).apply()

    var episodeLayout: String
        get() = sp.getString("episode_layout", "List").orEmpty()
        set(value) = sp.edit().putString("episode_layout", value).apply()

    var watchRegion: String
        get() = sp.getString("watch_region", "").orEmpty()
        set(value) = sp.edit().putString("watch_region", value).apply()

    var episodeSpoilerProtection: Boolean
        get() = sp.getBoolean("episode_spoiler_protection", true)
        set(value) = sp.edit().putBoolean("episode_spoiler_protection", value).apply()

    var airingTimeLookup: Boolean
        get() = sp.getBoolean("airing_time_lookup", true)
        set(value) = sp.edit().putBoolean("airing_time_lookup", value).apply()

    var defaultNewStatus: WatchStatus
        get() = WatchStatus.from(sp.getString("default_new_status", null))
        set(value) = sp.edit().putString("default_new_status", value.raw).apply()

    var defaultLibraryFilter: String
        get() = sp.getString("default_library_filter", "ALL").orEmpty()
        set(value) = sp.edit().putString("default_library_filter", value).apply()

    var tmdbKey: String
        get() = local.getString("tmdb_key", "").orEmpty().trim()
        set(value) = local.edit().putString("tmdb_key", value.trim()).apply()

    /** 详情简介/Logo 用哪种语言；system 跟随系统（仅识别中/日/英，其它回退中文）。 */
    fun resolvedLanguage(): String {
        fun tag(lang: String): String = when (lang) {
            "zh" -> "zh-CN"
            "ja" -> "ja-JP"
            "en" -> "en-US"
            else -> "zh-CN"
        }
        return when (language) {
            "system", "" -> tag(java.util.Locale.getDefault().language)
            else -> language
        }
    }

    /** TMDb 的 language 参数，如 zh-CN / en-US / ja-JP */
    var language: String
        get() = sp.getString("language", "zh-CN").orEmpty()
        set(value) = sp.edit().putString("language", value).apply()

    var hideDropped: Boolean
        get() = sp.getBoolean("hide_dropped", false)
        set(value) = sp.edit().putBoolean("hide_dropped", value).apply()

    var sort: String
        get() = sp.getString("sort", "title").orEmpty()
        set(value) = sp.edit().putString("sort", value).apply()

    /** grid / list / cover */
    var viewMode: String
        get() = sp.getString("view_mode", if (sp.getBoolean("list_view", false)) "list" else "grid").orEmpty()
        set(value) = sp.edit().putString("view_mode", value).apply()

    // ---- AI 后端：openai（任意 OpenAI 兼容接口） / gemini（Google AI Studio）----
    var aiProvider: String
        get() = sp.getString("ai_provider", "openai").orEmpty()
        set(value) = sp.edit().putString("ai_provider", value).apply()

    var aiBaseUrl: String
        get() = local.getString("ai_base_url", "").orEmpty().trim()
        set(value) = local.edit().putString("ai_base_url", value.trim()).apply()

    var aiKey: String
        get() = local.getString("ai_key", "").orEmpty().trim()
        set(value) = local.edit().putString("ai_key", value.trim()).apply()

    var aiModel: String
        get() = sp.getString("ai_model", "").orEmpty().trim()
        set(value) = sp.edit().putString("ai_model", value.trim()).apply()

    /** system / custom / mono */
    /** 使用 api.tmdb.org 镜像域（直连不稳定时可打开）。 */
    var useTmdbProxy: Boolean
        get() = sp.getBoolean("use_tmdb_proxy", false)
        set(value) = sp.edit().putBoolean("use_tmdb_proxy", value).apply()

    /** 添加条目 / 导入备份时自动预加载海报。 */
    var autoPreloadImages: Boolean
        get() = sp.getBoolean("auto_preload_images", false)
        set(value) = sp.edit().putBoolean("auto_preload_images", value).apply()

    /** theme = 统一主题色；poster = 跟随剧照取色 */
    var detailColorMode: String
        get() = sp.getString("detail_color_mode", "theme").orEmpty()
        set(value) = sp.edit().putString("detail_color_mode", value).apply()

    var themeMode: String
        get() = sp.getString("theme_mode", "system").orEmpty()
        set(value) = sp.edit().putString("theme_mode", value).apply()

    var accentIndex: Int
        get() = sp.getInt("accent_index", 0)
        set(value) = sp.edit().putInt("accent_index", value).apply()

    /** 提前多少分钟提醒（默认 15）。 */
    var reminderLeadMinutes: Int
        get() = sp.getInt("reminder_lead_minutes", 15)
        set(value) = sp.edit().putInt("reminder_lead_minutes", value.coerceIn(0, 120)).apply()


    /** CoverFlow 倒影开关。 */
    var showCoverFlowReflection: Boolean
        get() = sp.getBoolean("coverflow_reflection", true)
        set(value) = sp.edit().putBoolean("coverflow_reflection", value).apply()

    /** 倒影高度比例（占海报高度的比例）。 */
    var reflectionFraction: Float
        get() = sp.getFloat("reflection_fraction", 0.22f)
        set(value) = sp.edit().putFloat("reflection_fraction", value.coerceIn(0.08f, 0.4f)).apply()

    /** 详情页是否显示 Logo（关闭则用文字标题）。 */
    var showDetailLogo: Boolean
        get() = sp.getBoolean("detail_logo", true)
        set(value) = sp.edit().putBoolean("detail_logo", value).apply()

    /** 搜索页默认 Tab：tmdb / library。 */
    var searchDefaultTab: String
        get() = sp.getString("search_default_tab", "tmdb").orEmpty()
        set(value) = sp.edit().putString("search_default_tab", value).apply()

    internal fun recentSearches(source: String): List<String> {
        val stored = local.getString("recent_searches_$source", null) ?: return emptyList()
        return runCatching { Json.decodeFromString<List<String>>(stored) }.getOrDefault(emptyList())
    }

    internal fun saveRecentSearches(source: String, queries: List<String>) {
        local.edit().putString("recent_searches_$source", Json.encodeToString(queries)).apply()
    }

    var showWeeklyAnimation: Boolean
        get() = sp.getBoolean("show_weekly_animation", true)
        set(value) = sp.edit().putBoolean("show_weekly_animation", value).apply()

    /** 搜索语言：zh / ja / en。 */
    var searchLanguage: String
        get() = sp.getString("search_language", "zh").orEmpty()
        set(value) = sp.edit().putString("search_language", value).apply()

    /** 海报/Logo 语言：zh / ja / en / original。 */
    var posterLanguage: String
        get() = sp.getString("poster_language", "zh").orEmpty()
        set(value) = sp.edit().putString("poster_language", value).apply()

    /** 减少动画（转场、主题渐变都变立即完成）。 */
    var reduceAnimations: Boolean
        get() = sp.getBoolean("reduce_animations", false)
        set(value) = sp.edit().putBoolean("reduce_animations", value).apply()

    /** 横屏聚焦简介行数：3 / 5 / 0（全部）。 */
    var focusOverviewLines: Int
        get() = sp.getInt("focus_overview_lines", 3)
        set(value) = sp.edit().putInt("focus_overview_lines", value).apply()

    /** 横屏聚焦是否显示评分/集数。 */
    var focusShowRating: Boolean
        get() = sp.getBoolean("focus_show_rating", true)
        set(value) = sp.edit().putBoolean("focus_show_rating", value).apply()

    /** 预加载图片只在 Wi-Fi 下执行。 */
    var preloadWifiOnly: Boolean
        get() = sp.getBoolean("preload_wifi_only", false)
        set(value) = sp.edit().putBoolean("preload_wifi_only", value).apply()

    /** 元数据自动刷新间隔（天），0 = 不自动刷新。 */
    var metadataRefreshDays: Int
        get() = sp.getInt("metadata_refresh_days", 7)
        set(value) = sp.edit().putInt("metadata_refresh_days", value.coerceIn(0, 90)).apply()

    /** Coil 图片磁盘缓存上限（MB）。 */
    var imageCacheLimitMb: Int
        get() = sp.getInt("image_cache_limit_mb", 250)
        set(value) = sp.edit().putInt("image_cache_limit_mb", value.coerceIn(50, 2000)).apply()

    /** 横屏时隐藏状态栏（默认开）。 */
    var hideLandscapeStatusBar: Boolean
        get() = sp.getBoolean("hide_landscape_status_bar", true)
        set(value) = sp.edit().putBoolean("hide_landscape_status_bar", value).apply()

    /** 上次 CoverFlow 浏览到的位置（以卡片索引的浮点值记）。 */
    var coverFlowPosition: Float
        get() = sp.getFloat("cover_flow_position", 0f)
        set(value) = sp.edit().putFloat("cover_flow_position", value).apply()

    var remindersEnabled: Boolean
        get() = sp.getBoolean("reminders_enabled", false)
        set(value) = sp.edit().putBoolean("reminders_enabled", value).apply()
}
