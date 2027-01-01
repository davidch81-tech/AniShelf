package dev.davidhua.anishelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.PreviewStaffRole
import dev.davidhua.anishelf.data.SearchHit
import dev.davidhua.anishelf.data.SearchWorkDetails
import dev.davidhua.anishelf.data.isAnimationGenre
import java.util.Locale
import kotlinx.coroutines.CancellationException

private val PreviewInset = 20.dp

@Composable
internal fun SearchWorkPreview(
    hit: SearchHit,
    local: EntryEntity?,
    load: (suspend () -> SearchWorkDetails)?,
    onDismiss: () -> Unit,
    onOpenEntry: (() -> Unit)?,
    action: String,
    onAction: () -> Unit,
    adding: Boolean,
) {
    var details by remember(hit) { mutableStateOf<SearchWorkDetails?>(null) }
    var failed by remember(hit) { mutableStateOf(false) }
    var attempt by remember(hit) { mutableIntStateOf(0) }
    LaunchedEffect(hit, attempt) {
        if (load == null) return@LaunchedEffect
        failed = false
        try {
            details = load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val backdrop = backdropUrl(details?.backdropPath ?: local?.backdropPath)
    val poster = posterUrl(details?.posterPath ?: hit.posterPath ?: local?.posterPath, 500)
    val overview = details?.overview ?: hit.overview ?: local?.overview
    val studios = details?.companies.orEmpty().ifEmpty { local?.let(MetadataCodec::productionCompanies).orEmpty() }
    val genres = details?.genres.orEmpty().ifEmpty {
        local?.let(MetadataCodec::genres).orEmpty().filterNot(::isAnimationGenre)
    }.distinct()
    val regions = details?.regions.orEmpty().map {
        Locale.Builder().runCatching { setRegion(it).build().getDisplayCountry(Locale.SIMPLIFIED_CHINESE) }
            .getOrDefault(it)
    }
    val credits = details?.credits ?: local?.let(MetadataCodec::credits)
    val inset = Modifier.padding(horizontal = PreviewInset)
    val listState = rememberLazyListState()
    val contentScroll = remember(listState) { PreviewContentScroll { listState.canScrollBackward } }
    AppSheet(onDismiss = onDismiss, showDragHandle = false) {
        Box {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp).nestedScroll(contentScroll)
                    .pointerInput(contentScroll) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            contentScroll.beginGesture()
                        }
                    },
                overscrollEffect = null,
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item("artwork") { PreviewArtwork(backdrop, poster, hit.title) }
                item("title") {
                    Row(
                        Modifier.fillMaxWidth().then(inset),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SheetTitle(hit.title)
                            val type = if (hit.mediaType == "movie") "电影" else "剧集"
                            Text(
                                listOfNotNull(type, hit.year, regions.takeIf { it.isNotEmpty() }?.joinToString("、"))
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (genres.isNotEmpty()) {
                                Text(
                                    "类型  ${genres.joinToString(" · ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (studios.isNotEmpty()) {
                                Text(
                                    studios.take(4).joinToString("、"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Button(enabled = !adding, onClick = onAction) { Text(action) }
                    }
                }
                if (onOpenEntry != null) {
                    item("library-detail") {
                        Surface(
                            onClick = onOpenEntry,
                            modifier = Modifier.fillMaxWidth().then(inset),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("打开资料库详情", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                            }
                        }
                    }
                }
                overview?.takeIf { it.isNotBlank() }?.let { summary ->
                    item("overview") { PreviewSynopsis(summary, inset) }
                }
                if (credits != null && credits.characters.isNotEmpty()) item("cast") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("演员与配音", inset, style = MaterialTheme.typography.titleMedium)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = PreviewInset),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(credits.characters.take(8)) { person ->
                                Surface(
                                    modifier = Modifier.width(100.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        PreviewPortrait(person.name, person.profilePath, Modifier.size(48.dp))
                                        Text(person.name, style = MaterialTheme.typography.labelLarge, maxLines = 2,
                                            overflow = TextOverflow.Ellipsis)
                                        val character = previewCharacterName(person.character)
                                        if (character.isNotEmpty()) Text(
                                            character,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (credits != null && (details != null || credits.staff.isNotEmpty())) item("staff") {
                    Column(inset, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("制作职员", style = MaterialTheme.typography.titleMedium)
                        PreviewStaffRole.entries.forEach { role ->
                            val people = credits.staff.filter { role.matches(it.job) }.distinctBy { it.name }.take(3)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text(role.label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                                if (people.isEmpty()) {
                                    Text("暂无资料", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall)
                                } else {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(people, key = { it.name }) { person ->
                                            Row(verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                PreviewPortrait(person.name, person.profilePath, Modifier.size(32.dp))
                                                Text(person.name, style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (failed) item("retry") {
                    Column(inset) {
                        SheetError("详细资料加载失败。")
                        TextButton(onClick = { attempt++ }) { Text("重试") }
                    }
                } else if (load != null && details == null) item("loading") {
                    ContentLoading("正在加载详细资料", inset.size(36.dp))
                }
            }
            val hasArtwork = backdrop != null || poster != null
            val handle = if (hasArtwork) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            Box(
                Modifier.align(Alignment.TopCenter).size(width = 96.dp, height = 42.dp)
                    // Hit-test this strip ahead of the list, without consuming the sheet's drag.
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    Modifier.padding(top = 12.dp)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = if (hasArtwork) 0.48f else 0f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Box(Modifier.width(32.dp).height(4.dp).background(handle, CircleShape))
                }
            }
        }
    }
}

private val voiceSuffix = Regex("(?:\\s*[(（]\\s*voice\\s*[)）])+\\s*$", RegexOption.IGNORE_CASE)

internal fun previewCharacterName(character: String): String = character.replace(voiceSuffix, "").trim()

// Only a new gesture that starts at the list top can pull the sheet down.
internal class PreviewContentScroll(private val canScrollBackward: () -> Boolean) : NestedScrollConnection {
    private var startedAtTop = false
    private var handedOff = false

    fun beginGesture() {
        startedAtTop = !canScrollBackward()
        handedOff = false
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (startedAtTop && source == NestedScrollSource.UserInput && available.y > 0 && !canScrollBackward()) {
            handedOff = true
            return Offset.Zero
        }
        return Offset(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val passToSheet = handedOff
        startedAtTop = false
        handedOff = false
        return if (passToSheet) Velocity.Zero else Velocity(0f, available.y)
    }
}

@Composable
private fun PreviewArtwork(backdrop: String?, poster: String?, title: String) {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    if (backdrop == null && poster == null) {
        Spacer(Modifier.height(26.dp))
        return
    }
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
        Artwork(backdrop ?: poster, Modifier.matchParentSize(), title)
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.3f), 0.62f to Color.Transparent, 1f to surface),
            ),
        )
    }
}

@Composable
private fun PreviewPortrait(name: String, path: String?, modifier: Modifier) {
    Artwork(posterUrl(path, 185), modifier.clip(CircleShape), name)
}

@Composable
private fun PreviewSynopsis(summary: String, modifier: Modifier = Modifier) {
    var expanded by remember(summary) { mutableStateOf(false) }
    var clipped by remember(summary) { mutableStateOf(false) }
    val compact = remember(summary) { summary.replace(Regex("\\s+"), " ").trim() }
    Column(modifier) {
        Text(
            if (expanded) summary else compact,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow },
        )
        if (clipped || expanded) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "收起简介" else "展开简介")
            }
        }
    }
}
