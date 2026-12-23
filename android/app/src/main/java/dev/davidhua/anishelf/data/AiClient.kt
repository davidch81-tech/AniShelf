package dev.davidhua.anishelf.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 自己填 Key 的 AI 后端，两条协议：
 * - openai：任何 OpenAI 兼容的 /chat/completions（OpenAI、DeepSeek、OpenRouter、Ollama、LM Studio、one-api…）
 * - gemini：Google AI Studio 的 generateContent
 */
class AiClient(
    private val prefs: Prefs,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    val provider: String get() = prefs.aiProvider.ifBlank { "openai" }

    val isConfigured: Boolean
        get() = prefs.aiKey.isNotBlank() && defaultBaseUrl().isNotBlank() &&
            (provider == "gemini" || prefs.aiModel.isNotBlank())

    fun defaultBaseUrl(): String = when (provider) {
        "gemini" -> "https://generativelanguage.googleapis.com/v1beta"
        else -> "https://api.openai.com/v1"
    }

    fun baseUrl(): String = prefs.aiBaseUrl.ifBlank { defaultBaseUrl() }.trimEnd('/')

    fun model(): String = prefs.aiModel.ifBlank {
        if (provider == "gemini") "gemini-2.5-flash" else "gpt-4o-mini"
    }

    suspend fun test(): String = complete(
        system = "你是一个测试助手。",
        user = "只回复四个字：连接成功",
    )

    suspend fun complete(system: String, user: String): String = withContext(Dispatchers.IO) {
        val key = prefs.aiKey
        if (key.isBlank()) throw IllegalStateException("还没有填 AI API Key")
        when (provider) {
            "gemini" -> gemini(key, system, user)
            else -> openAiCompatible(key, system, user)
        }
    }

    private fun openAiCompatible(key: String, system: String, user: String): String {
        val body = buildJsonObject {
            put("model", model())
            put("temperature", 0.7)
            putJsonArray("messages") {
                add(buildJsonObject { put("role", "system"); put("content", system) })
                add(buildJsonObject { put("role", "user"); put("content", user) })
            }
        }.toString()

        val request = Request.Builder()
            .url("${baseUrl()}/chat/completions")
            .header("Authorization", "Bearer $key")
            .post(body.toRequestBody(mediaType))
            .build()

        return http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("AI 请求失败（HTTP ${response.code}）：${text.take(160)}")
            val content = json.parseToJsonElement(text).jsonObject["choices"]
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("message")
                ?.jsonObject?.get("content")
                ?.jsonPrimitive?.contentOrNull
            content?.trim().takeUnless { it.isNullOrBlank() }
                ?: throw IOException("AI 返回内容为空")
        }
    }

    private fun gemini(key: String, system: String, user: String): String {
        val body = buildJsonObject {
            putJsonObject("system_instruction") {
                putJsonArray("parts") { add(buildJsonObject { put("text", system) }) }
            }
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") { add(buildJsonObject { put("text", user) }) }
                    },
                )
            }
        }.toString()

        val url = "${baseUrl()}/models/${model()}:generateContent?key=$key"
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(mediaType))
            .build()

        return http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Gemini 请求失败（HTTP ${response.code}）：${text.take(160)}")
            val parts = json.parseToJsonElement(text).jsonObject["candidates"]
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("parts")
                ?.jsonArray
            val content = parts?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("")
                ?.trim()
            content.takeUnless { it.isNullOrBlank() } ?: throw IOException("Gemini 返回内容为空")
        }
    }
}
