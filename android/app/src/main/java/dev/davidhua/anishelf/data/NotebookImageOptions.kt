package dev.davidhua.anishelf.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal enum class NotebookImageTone(val label: String) { App("跟随应用"), Light("浅色"), Dark("深色") }

@Serializable
internal data class NotebookImageOptions(
    val tone: NotebookImageTone = NotebookImageTone.App,
    val includePoster: Boolean = true,
    val includeLogo: Boolean = false,
    val textOnly: Boolean = false,
    val expressive: Boolean = false,
    val includeEdited: Boolean = false,
    val includeWatched: Boolean = false,
    val watermark: Boolean = true,
) {
    val showsPoster: Boolean get() = includePoster && !textOnly
    val showsLogo: Boolean get() = includeLogo && !textOnly
}

private val notebookImageOptionsJson = Json { ignoreUnknownKeys = true }

internal fun encodeNotebookImageOptions(options: NotebookImageOptions): String =
    notebookImageOptionsJson.encodeToString(options)

internal fun decodeNotebookImageOptions(encoded: String?): NotebookImageOptions =
    try {
        if (encoded == null) NotebookImageOptions() else notebookImageOptionsJson.decodeFromString(encoded)
    } catch (_: IllegalArgumentException) {
        NotebookImageOptions()
    }
