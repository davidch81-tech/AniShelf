@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.davidhua.anishelf.ui

import kotlinx.coroutines.flow.map
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import dev.davidhua.anishelf.ui.theme.ArtworkColorTheme
import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.notebookImagePattern
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val ENTIRE_NOTE_FILTER = Int.MIN_VALUE

internal data class NotePage(val season: Int = 1, val episode: Int = 0) {
    val label: String get() = if (episode == 0) "整部笔记" else "第 $season 季 · 第 $episode 集"
}

class NotebookViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val container = (app as AniShelfApp).container
    private val repo = container.repository
    private val id = state.get<Long>("id") ?: 0L
    internal val images = container.notebookImages
    internal val reduceMotion = container.reduceAnimations
    internal val entryRecord = repo.observeEntry(id).map { LocalRecord(it) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
    internal val entry = entryRecord.map { it?.value }.stateIn(viewModelScope, SharingStarted.Lazily, null)
    internal val notes = repo.observeNotes(id).stateIn(viewModelScope, SharingStarted.Lazily, null)
    internal val initialPage = state.get<Int>("number")?.let { number ->
        val season = state.get<Int>("season") ?: 1
        when {
            number > 0 -> NotePage(season, number)
            number == 0 && (season == ENTIRE_NOTE_FILTER || season == 0) -> NotePage()
            else -> null
        }
    }
    internal suspend fun loadSeason(season: Int, required: Set<Int>) = repo.loadSeasonEpisodes(id, season, required)
    internal val drafts = mutableStateMapOf<NotePage, TextFieldValue>()
    internal var saving by mutableStateOf(false)
        private set

    internal fun save(onResult: (Boolean) -> Unit) {
        if (saving) return
        val snapshot = drafts.toMap()
        saving = true
        viewModelScope.launch {
            try {
                for ((page, draft) in snapshot) {
                    if (page.episode == 0) repo.saveNotes(id, draft.text.trim())
                    else repo.saveEpisodeNote(id, page.season, page.episode, draft.text)
                    drafts.remove(page)
                }
                onResult(true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onResult(false)
            } finally {
                saving = false
            }
        }
    }
}

@Composable
fun NotebookScreen(
    vm: NotebookViewModel,
    onBack: () -> Unit,
    posterAccent: Color? = null,
) = ArtworkColorTheme(colors = entryDetailColors(posterAccent)) {
    val record by vm.entryRecord.collectAsStateWithLifecycle()
    val item = record?.value
    val notes by vm.notes.collectAsStateWithLifecycle()
    val reduced by vm.reduceMotion.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val initialSeason = vm.initialPage?.let { if (it.episode == 0) ENTIRE_NOTE_FILTER else it.season }
    var season by rememberSaveable { mutableStateOf(initialSeason) }
    var episode by rememberSaveable { mutableIntStateOf(vm.initialPage?.episode ?: 0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var returnSeason by rememberSaveable { mutableStateOf(initialSeason) }
    var returnEpisode by rememberSaveable { mutableIntStateOf(vm.initialPage?.episode ?: 0) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val dirty = vm.drafts.isNotEmpty()
    val locked = vm.saving || importing
    val entry = item
    val knownNotes = notes
    val entire = NotePage()
    val page = when {
        season == ENTIRE_NOTE_FILTER -> entire
        episode > 0 -> season?.let { NotePage(it, episode) }
        else -> null
    }
    val saved = remember(entry?.notes, knownNotes) {
        buildMap {
            entry?.notes?.takeIf(String::isNotBlank)?.let { put(entire, it) }
            knownNotes.orEmpty().forEach { note ->
                if (note.text.isNotBlank()) put(NotePage(note.seasonNumber, note.episodeNumber), note.text)
            }
        }
    }
    val episodes = remember(entry?.episodesJson) { entry?.let(MetadataCodec::episodes).orEmpty() }
    val titles = remember(episodes) { episodes.associate { NotePage(it.seasonNumber, it.number) to it.title } }
    val declared = remember(entry?.seasonsJson) { entry?.let(MetadataCodec::seasons).orEmpty() }
    val baseSeason = entry?.seasonNumber?.takeIf { it > 0 } ?: 1
    val seasons = (declared.map { it.seasonNumber } + episodes.map { it.seasonNumber } +
        saved.keys.filter { it.episode > 0 }.map { it.season } + listOfNotNull(baseSeason, initialSeason))
        .filter { it >= 0 }.distinct().sorted()
    val notedEpisodes = saved.keys.filter { it.episode > 0 }
        .groupBy({ it.season }, { it.episode }).mapValues { (_, numbers) -> numbers.toSet() }
    LaunchedEffect(entry?.tmdbId, season, episode, notedEpisodes) {
        if (entry?.tmdbId != null && entry.animeType != "movie") {
            // Load the selected season first, then fill titles for existing notes.
            (listOfNotNull(season?.takeIf { it >= 0 }) + notedEpisodes.keys.sorted()).distinct().forEach { target ->
                val required = notedEpisodes[target].orEmpty()
                vm.loadSeason(target, if (target == season && episode > 0) required + episode else required)
            }
        }
    }
    fun availableEpisodes(targetSeason: Int): List<Int> {
        val cached = episodes.filter { it.seasonNumber == targetSeason }.map { it.number }
        val noted = saved.keys.filter { it.season == targetSeason && it.episode > 0 }.map { it.episode }
        val count = declared.firstOrNull { it.seasonNumber == targetSeason }?.episodeCount?.takeIf { it > 0 }
            ?: entry?.totalEpisodes?.takeIf { seasons.size == 1 && targetSeason == baseSeason && it > 0 }
            ?: 0
        val numbered = if (count > 0) (1..count.coerceAtMost(2000)).toList() else emptyList()
        return (numbered + cached + noted + listOfNotNull(vm.initialPage?.takeIf { it.season == targetSeason }?.episode))
            .filter { it > 0 }.distinct().sorted().ifEmpty { listOf(1) }
    }
    val visiblePages = saved.keys.filter { key ->
        when {
            season == null -> true
            season == ENTIRE_NOTE_FILTER -> key.episode == 0
            else -> key.episode > 0 && key.season == season && (episode == 0 || key.episode == episode)
        }
    }.sortedWith(compareBy({ if (it.episode == 0) 0 else it.season }, { it.episode }))
    val stored = saved[page].orEmpty()
    var selection by remember(page, stored) { mutableStateOf(TextRange.Zero) }
    val value = vm.drafts[page] ?: TextFieldValue(stored, selection)

    fun report(message: String) { scope.launch { snackbar.showSnackbar(message) } }
    fun openEditor(target: NotePage) {
        returnSeason = season
        returnEpisode = episode
        season = if (target.episode == 0) ENTIRE_NOTE_FILTER else target.season
        episode = target.episode
        editing = true
        preview = false
    }
    fun done() {
        if (editing) {
            editing = false
            preview = false
            season = returnSeason
            episode = returnEpisode
        } else onBack()
    }
    fun close() {
        if (locked) return
        if (dirty) confirmExit = true else done()
    }
    fun save(exit: Boolean) = vm.save { success ->
        if (success && exit) done()
        else report(if (success) "笔记已保存" else "保存中断，剩余草稿仍可重试")
    }

    BackHandler(enabled = editing || dirty || locked, onBack = ::close)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = page
        if (uri != null && target != null) {
            importing = true
            scope.launch {
                try {
                    val id = vm.images.add(uri)
                    vm.drafts[target] = replaceSelection(vm.drafts[target] ?: value, "\n![插图](anishelf-image:$id)\n")
                    preview = true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    report("无法插入这张图片")
                } finally {
                    importing = false
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { AppSnackbarHost(snackbar) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    TopAppBar(
                        title = { Text(if (editing) "编辑笔记" else "笔记本") },
                        navigationIcon = { PageBackButton(onClick = ::close) },
                        actions = {
                            if (editing || dirty) TextButton(onClick = { save(editing) }, enabled = dirty && !locked) {
                                Text(if (vm.saving) "保存中" else "保存")
                            }
                        },
                    )
                    if (entry != null && knownNotes != null) {
                        Text(
                            entry.title,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (entry.animeType != "movie") {
                            val seasonChoices = buildList {
                                add(null as Int? to "全部笔记")
                                add(ENTIRE_NOTE_FILTER to "整部笔记")
                                addAll(seasons.map { it to "第 $it 季" })
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                NotebookDropdown(
                                    label = seasonChoices.firstOrNull { it.first == season }?.second ?: "全部笔记",
                                    choices = seasonChoices,
                                    selected = season,
                                    enabled = !locked,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    season = it
                                    episode = 0
                                    editing = editing && it == ENTIRE_NOTE_FILTER
                                }
                                season?.takeIf { it >= 0 }?.let { currentSeason ->
                                    val numberChoices = listOf(0 to "本季全部") + availableEpisodes(currentSeason).map { number ->
                                        val label = episodeHeading(NotePage(currentSeason, number), titles)
                                        number to label
                                    }
                                    NotebookDropdown(
                                        label = if (episode > 0) episodeHeading(NotePage(currentSeason, episode), titles) else "本季全部",
                                        choices = numberChoices,
                                        selected = episode,
                                        enabled = !locked,
                                        modifier = Modifier.weight(1.35f),
                                    ) {
                                        episode = it
                                        if (it == 0) editing = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (entry != null && knownNotes != null && !editing) {
                Box {
                    ExtendedFloatingActionButton(
                        onClick = {
                            when {
                                page != null -> openEditor(page)
                                entry.animeType == "movie" -> openEditor(entire)
                                else -> addMenu = true
                            }
                        },
                        icon = { Icon(Icons.Outlined.Edit, null) },
                        text = { Text(if (page != null && page in saved) "编辑笔记" else "写笔记") },
                    )
                    AppMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                        DropdownMenuItem(text = { Text(if (entire in saved) "编辑整部笔记" else "写整部笔记") }, onClick = {
                            addMenu = false
                            openEditor(entire)
                        })
                        DropdownMenuItem(text = { Text("写分集笔记") }, onClick = {
                            addMenu = false
                            val target = season?.takeIf { it >= 0 } ?: baseSeason
                            val candidates = availableEpisodes(target)
                            val next = candidates.firstOrNull { NotePage(target, it) !in saved } ?: candidates.first()
                            openEditor(NotePage(target, next))
                        })
                    }
                }
            }
        },
    ) { padding ->
        if (entry == null || knownNotes == null) {
            val missing = record != null && entry == null
            ContentState(
                if (missing) "该作品已不在资料库中" else "正在加载笔记",
                Modifier.fillMaxSize().padding(padding),
                loading = !missing,
                action = "返回",
                onAction = if (missing) ::close else null,
            )
        } else if (editing && page != null) {
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(episodeHeading(page, titles), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp))
                if (!preview) {
                    var formatMenu by remember { mutableStateOf(false) }
                    Box {
                        FilledTonalButton(onClick = { formatMenu = true }, enabled = !locked) {
                            Text(if (notebookHeadingAtCursor(value)) "标题" else "正文")
                            Icon(Icons.Outlined.ExpandMore, "更改文本形式")
                        }
                        AppMenu(expanded = formatMenu, onDismissRequest = { formatMenu = false }) {
                            listOf(true to "标题", false to "正文").forEach { (heading, label) ->
                                ChoiceMenuItem(label, heading == notebookHeadingAtCursor(value)) {
                                    val edited = setNotebookHeading(value, heading)
                                    selection = edited.selection
                                    if (edited.text == stored) vm.drafts.remove(page) else vm.drafts[page] = edited
                                    formatMenu = false
                                }
                            }
                        }
                    }
                }
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (!preview) {
                        IconButton(enabled = !locked, onClick = { vm.drafts[page] = wrapSelection(value, "**", "粗体") }) {
                            Icon(Icons.Outlined.FormatBold, "粗体")
                        }
                        IconButton(enabled = !locked, onClick = { vm.drafts[page] = wrapSelection(value, "*", "斜体") }) {
                            Icon(Icons.Outlined.FormatItalic, "斜体")
                        }
                        IconButton(enabled = !locked, onClick = {
                            val content = value.text.substring(value.selection.min, value.selection.max)
                            vm.drafts[page] = replaceSelection(value, "\n" + content.ifBlank { "列表项" }.lines().joinToString("\n") { "- $it" })
                        }) { Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, "项目列表") }
                        IconButton(enabled = !locked, onClick = {
                            launchPicker(onFailure = { report("无法打开图片选择器，草稿已保留") }) {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        }) { Icon(Icons.Outlined.AddPhotoAlternate, "插入图片") }
                    }
                    TextButton(onClick = { preview = !preview }) { Text(if (preview) "继续编辑" else "预览") }
                }
                if (importing) TaskProgress("正在导入插图")
                val editor: @Composable (Boolean) -> Unit = { showingPreview ->
                    if (showingPreview) {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                            item {
                                NotebookContent(value.text, vm, onRemove = if (locked) null else { range ->
                                    val updated = value.text.removeRange(range.first, range.last + 1)
                                    if (updated == stored) vm.drafts.remove(page)
                                    else vm.drafts[page] = TextFieldValue(updated, TextRange(range.first))
                                })
                            }
                        }
                    } else {
                        key(page) {
                            TextField(
                                value = value,
                                onValueChange = {
                                    selection = it.selection
                                    if (it.text == stored) vm.drafts.remove(page) else vm.drafts[page] = it
                                },
                                enabled = !locked,
                                modifier = Modifier.fillMaxSize(),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                ),
                                shape = RoundedCornerShape(24.dp),
                                textStyle = MaterialTheme.typography.bodyLarge,
                                placeholder = { Text("写下想记住的台词、细节或感想…") },
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp)) {
                    if (reduced) editor(preview)
                    else AnimatedContent(preview, label = "notebook-view") { editor(it) }
                }
            }
        } else if (visiblePages.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(bottom = 56.dp)) {
                    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Edit, null, Modifier.size(32.dp))
                        }
                    }
                    Text(if (saved.isEmpty()) "笔记本还空着" else "这里还没有笔记", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (page?.episode?.let { it > 0 } == true) "点右下角，记下这一集的感想。" else "点右下角，写下想记住的台词、细节或感想。",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visiblePages.size, key = { index -> visiblePages[index].label }) { index ->
                    val key = visiblePages[index]
                    DetailPanel {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(key.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                val title = titles[key]
                                if (!title.isNullOrBlank() && title != "第 ${key.episode} 集") {
                                    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                                }
                            }
                            IconButton(onClick = { openEditor(key) }) {
                                Icon(Icons.Outlined.Edit, "编辑${key.label}")
                            }
                        }
                        NotebookContent(saved.getValue(key), vm)
                    }
                }
            }
        }
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("保存笔记草稿？") },
            text = { Text("放弃草稿将丢失所有尚未保存的修改。已保存的笔记会保留。") },
            confirmButton = { TextButton(onClick = { confirmExit = false; save(true) }) { Text("保存并返回") } },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) { Text("继续编辑") }
                TextButton(onClick = { vm.drafts.clear(); confirmExit = false; done() }) {
                    Text("放弃草稿", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

private fun episodeHeading(page: NotePage, titles: Map<NotePage, String>): String {
    if (page.episode == 0) return "整部笔记"
    val number = "第 ${page.episode} 集"
    val title = titles[page]?.trim()?.takeIf { it.isNotEmpty() && it != number }
    return if (title == null) number else "$number · $title"
}

@Composable
private fun <T> NotebookDropdown(
    label: String,
    choices: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(enabled = enabled, onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ExpandMore, null)
        }
        AppMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { (key, title) ->
                ChoiceMenuItem(title, key == selected) {
                    expanded = false
                    onSelect(key)
                }
            }
        }
    }
}

private fun replaceSelection(value: TextFieldValue, text: String): TextFieldValue {
    val start = value.selection.min
    return TextFieldValue(value.text.replaceRange(start, value.selection.max, text), TextRange(start + text.length))
}

private fun wrapSelection(value: TextFieldValue, marker: String, placeholder: String): TextFieldValue {
    val selected = value.text.substring(value.selection.min, value.selection.max)
    val body = selected.ifEmpty { placeholder }
    val updated = replaceSelection(value, "$marker$body$marker")
    return if (selected.isNotEmpty()) updated else updated.copy(
        selection = TextRange(value.selection.min + marker.length, value.selection.min + marker.length + body.length),
    )
}

private fun notebookLineStart(value: TextFieldValue): Int =
    value.text.lastIndexOf('\n', value.selection.min - 1) + 1

internal fun notebookHeadingAtCursor(value: TextFieldValue): Boolean =
    value.text.startsWith("# ", notebookLineStart(value))

internal fun setNotebookHeading(value: TextFieldValue, heading: Boolean): TextFieldValue {
    val start = notebookLineStart(value)
    if (heading == notebookHeadingAtCursor(value)) return value
    val text = if (heading) value.text.replaceRange(start, start, "# ") else value.text.removeRange(start, start + 2)
    fun adjust(position: Int) = if (heading) position + 2 else (position - 2).coerceAtLeast(start)
    return TextFieldValue(text, TextRange(adjust(value.selection.start), adjust(value.selection.end)))
}

internal fun noteExcerpt(note: String): String =
    notebookImagePattern.replace(note, "［插图］").replace(Regex("""(?m)^- """), "• ")
        .replace(Regex("""(?m)^# """), "").replace("**", "").trim()

@Composable
private fun NotebookContent(
    text: String,
    vm: NotebookViewModel,
    onRemove: ((IntRange) -> Unit)? = null,
) {
    val attachments = remember(text) { notebookImagePattern.findAll(text).toList() }
    val passages = remember(text) { notebookImagePattern.split(text) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (text.isBlank()) Text("这页还是空白", style = MaterialTheme.typography.bodyMedium)
        passages.forEachIndexed { index, paragraph ->
            if (paragraph.isNotBlank()) {
                Column {
                    paragraph.trim('\n').lines().forEach { rawLine ->
                        val heading = rawLine.startsWith("# ")
                        val styled = remember(rawLine) {
                            val line = when {
                                heading -> rawLine.removePrefix("# ")
                                rawLine.startsWith("- ") -> "• " + rawLine.removePrefix("- ")
                                else -> rawLine
                            }
                            val markup = Regex("""\*\*([^*]+)\*\*|\*([^*]+)\*""")
                            buildAnnotatedString {
                                var end = 0
                                for (match in markup.findAll(line)) {
                                    append(line.substring(end, match.range.first))
                                    if (match.groups[1] != null) {
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(match.groupValues[1]) }
                                    } else {
                                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(match.groupValues[2]) }
                                    }
                                    end = match.range.last + 1
                                }
                                append(line.substring(end))
                            }
                        }
                        Text(styled, style = if (heading) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                            modifier = if (heading) Modifier.semantics { heading() } else Modifier)
                    }
                }
            }
            attachments.getOrNull(index)?.let { image ->
                val file = vm.images.file(image.groupValues[2])
                if (file.isFile) {
                    Surface(shape = RoundedCornerShape(16.dp)) {
                        AsyncImage(
                            model = file,
                            contentDescription = image.groupValues[1],
                            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                } else Text("插图文件缺失", color = MaterialTheme.colorScheme.onSurfaceVariant)
                onRemove?.let { remove -> TextButton(onClick = { remove(image.range) }) { Text("移除插图") } }
            }
        }
    }
}
