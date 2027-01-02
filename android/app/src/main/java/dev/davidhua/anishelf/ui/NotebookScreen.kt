@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.davidhua.anishelf.ui

import kotlinx.coroutines.flow.map
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.CameraDraftPage
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.LibraryNote
import dev.davidhua.anishelf.data.notebookImagePattern
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val ENTIRE_NOTE_FILTER = Int.MIN_VALUE

internal fun notebookReadyToEdit(entry: EntryEntity?, notes: List<EpisodeNoteEntity>?): Boolean =
    entry != null && notes != null

private fun notebookSeasonLabel(season: Int): String = if (season == 0) "特别篇" else "第 $season 季"

internal data class NotePage(val season: Int = 1, val episode: Int = 0) {
    val label: String get() = if (episode == 0) "总评" else "${notebookSeasonLabel(season)} · 第 $episode 集"
}

class NotebookViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val container = (app as AniShelfApp).container
    private val repo = container.repository
    private val id = state.get<Long>("id") ?: 0L
    internal val images = container.notebookImages
    internal val entryRecord = repo.observeEntry(id).map { LocalRecord(it) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
    internal val entry = entryRecord.map { it?.value }.stateIn(viewModelScope, SharingStarted.Lazily, null)
    internal val notes = repo.observeNotes(id).stateIn(viewModelScope, SharingStarted.Lazily, null)
    internal val writeDirectly = state.get<Boolean>("write") == true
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
    private var draftOwner: Any? = null

    private fun imageOwner(): Any = draftOwner ?: Any().also { draftOwner = it }

    internal suspend fun addImage(uri: android.net.Uri) = repo.addDraftImage(imageOwner(), uri)

    internal suspend fun saveCameraDraft(capture: String, active: NotePage, selection: TextRange) {
        val pages = buildList {
            for ((page, value) in drafts) {
                add(CameraDraftPage(page.season, page.episode, value.text, value.selection.start, value.selection.end))
            }
            if (active !in drafts) {
                add(CameraDraftPage(active.season, active.episode, null, selection.start, selection.end))
            }
        }
        repo.saveCameraDraft(capture, pages)
    }

    internal suspend fun restoreCameraDraft(capture: String, active: NotePage): TextRange? {
        drafts[active]?.let { return it.selection }
        var activeSelection: TextRange? = null
        for (page in repo.restoreCameraDraft(capture, imageOwner())) {
            val target = NotePage(page.season, page.episode)
            val range = TextRange(page.selectionStart, page.selectionEnd)
            if (target == active) activeSelection = range
            if (page.text != null && target !in drafts) {
                drafts[target] = TextFieldValue(page.text, range)
            }
        }
        return activeSelection
    }

    internal fun finishCapture(capture: String) {
        repo.scheduleImageCleanup(finishedCapture = capture)
    }

    internal fun retainImages(text: String) {
        if ("anishelf-image:" in text) repo.retainDraftImages(imageOwner(), text)
    }

    internal fun finishDraft() {
        draftOwner?.let { repo.scheduleImageCleanup(finishedDraft = it) }
        draftOwner = null
    }

    override fun onCleared() {
        finishDraft()
        super.onCleared()
    }

    internal var saving by mutableStateOf(false)
        private set

    internal fun save(onResult: (Boolean) -> Unit) {
        if (saving || !notebookReadyToEdit(entryRecord.value?.value, notes.value)) return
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
    onDraftActive: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    posterAccent: StateFlow<Color?>? = null,
) = JournalPage(vm.entryRecord, posterAccent) { record ->
    val item = record?.value
    val notes by vm.notes.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val initialSeason = vm.initialPage?.let { if (it.episode == 0) ENTIRE_NOTE_FILTER else it.season }
    var season by rememberSaveable { mutableStateOf(initialSeason) }
    var episode by rememberSaveable { mutableIntStateOf(vm.initialPage?.episode ?: 0) }
    var editing by rememberSaveable { mutableStateOf(vm.writeDirectly) }
    var returnSeason by rememberSaveable { mutableStateOf(initialSeason) }
    var returnEpisode by rememberSaveable { mutableIntStateOf(vm.initialPage?.episode ?: 0) }
    var sourceMode by rememberSaveable { mutableStateOf(false) }
    var editorMenu by remember { mutableStateOf(false) }
    var moreTools by remember { mutableStateOf(false) }
    var imageSourcePicker by rememberSaveable { mutableStateOf(false) }
    var associatedExpanded by rememberSaveable { mutableStateOf(false) }
    val history = remember { mutableStateMapOf<NotePage, List<TextFieldValue>>() }
    val focusManager = LocalFocusManager.current
    var confirmExit by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var captureName by rememberSaveable { mutableStateOf<String?>(null) }
    var captureResult by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var recoveryFailed by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val dirty = vm.drafts.isNotEmpty()
    val busy = vm.saving || importing || captureName != null
    LaunchedEffect(dirty, busy) { onDraftActive(dirty || busy) }
    val entry = item
    val knownNotes = notes
    val ready = notebookReadyToEdit(entry, knownNotes)
    val locked = busy || !ready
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
    val episodeInfo = remember(episodes) { episodes.associateBy { NotePage(it.seasonNumber, it.number) } }
    val titles = remember(episodes) { episodes.associate { NotePage(it.seasonNumber, it.number) to it.title } }
    val declared = remember(entry?.seasonsJson) { entry?.let(MetadataCodec::seasons).orEmpty() }
    val baseSeason = entry?.seasonNumber?.takeIf { it >= 0 } ?: 1
    val ownedNotes = saved.keys.filter { it.episode > 0 }.map { it.season }
    // Keep old out-of-scope notes reachable without exposing the entire TMDb catalog.
    val catalog = if (entry?.animeType == "season") emptyList() else
        declared.map { it.seasonNumber } + episodes.map { it.seasonNumber } + listOfNotNull(initialSeason)
    val seasons = (catalog + ownedNotes + baseSeason).filter { it >= 0 }.distinct().sorted()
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
        sourceMode = false
        associatedExpanded = false
        editing = true
    }
    var openedInitialPage by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(entry?.id, knownNotes != null) {
        if (openedInitialPage || entry == null || knownNotes == null) return@LaunchedEffect
        openedInitialPage = true
        when {
            vm.writeDirectly -> Unit
            page != null && page !in saved -> openEditor(page)
            vm.initialPage == null && entry.animeType == "movie" -> openEditor(entire)
            vm.initialPage == null -> addMenu = true
        }
    }

    fun done() {
        vm.finishDraft()
        history.clear()
        focusManager.clearFocus()
        if (editing && !vm.writeDirectly) {
            editing = false
            season = returnSeason
            episode = returnEpisode
        } else onBack()
    }
    fun close() {
        if (busy) return
        when {
            dirty -> confirmExit = true
            else -> done()
        }
    }
    fun updateDraft(target: NotePage, updated: TextFieldValue, recordUndo: Boolean = true) {
        if (!ready) return
        val previous = vm.drafts[target] ?: TextFieldValue(saved[target].orEmpty(), selection)
        if (updated.text != previous.text) {
            vm.retainImages(previous.text)
            vm.retainImages(updated.text)
        }
        if (recordUndo && updated.text != previous.text && previous.composition == null) {
            history[target] = (history[target].orEmpty() + previous).takeLast(50)
        }
        selection = updated.selection
        if (updated.text == saved[target].orEmpty()) vm.drafts.remove(target) else vm.drafts[target] = updated
    }

    fun save(exit: Boolean) = vm.save { success ->
        if (success) history.clear()
        if (success && exit) done()
        else report(if (success) "笔记已保存" else "保存中断，剩余草稿仍可重试")
    }

    BackHandler(enabled = editing || dirty || busy, onBack = ::close)
    suspend fun insertImage(uri: android.net.Uri, target: NotePage) {
        try {
            val id = vm.addImage(uri)
            val current = vm.drafts[target] ?: TextFieldValue(saved[target].orEmpty(), selection)
            updateDraft(target, insertNotebookBlock(current, "![插图](anishelf-image:$id)"))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            report("无法插入这张图片")
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (ready && uri != null && page != null) {
            importing = true
            scope.launch {
                try {
                    insertImage(uri, page)
                } finally {
                    importing = false
                }
            }
        }
    }
    val cameraDir = vm.images.cameraDirectory
    fun clearCapture(name: String) {
        cameraDir.resolve(name).delete()
        vm.finishCapture(name)
        captureName = null
        captureResult = null
        recoveryFailed = false
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        captureResult = success
    }
    fun takePhoto(target: NotePage) {
        importing = true
        scope.launch {
            var output: File? = null
            try {
                cameraDir.mkdirs()
                val file = File.createTempFile("note-", ".jpg", cameraDir)
                output = file
                vm.saveCameraDraft(file.name, target, value.selection)
                captureName = file.name
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.notebook-share", file))
                output = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                report("无法打开相机，草稿已保留")
            } finally {
                output?.let { clearCapture(it.name) }
                importing = false
            }
        }
    }
    // A cancelled camera can also return to a new process with an empty ViewModel.
    LaunchedEffect(captureResult, ready, page, recoveryFailed) {
        val name = captureName ?: return@LaunchedEffect
        val success = captureResult ?: return@LaunchedEffect
        if (recoveryFailed || !ready || page == null) return@LaunchedEffect
        try {
            vm.restoreCameraDraft(name, page)?.let { selection = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            recoveryFailed = true
            return@LaunchedEffect
        }
        if (success) insertImage(android.net.Uri.fromFile(cameraDir.resolve(name)), page)
        clearCapture(name)
    }

    val pageHeader: @Composable () -> Unit = {
        if (entry != null) {
            if (!editing) Text(
                entry.displayTitle,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.animeType != "movie" && (!editing || associatedExpanded)) {
                val seasonChoices = buildList {
                    if (!editing) add(null to "全部笔记")
                    add(ENTIRE_NOTE_FILTER to "总评")
                    addAll(seasons.map { it to notebookSeasonLabel(it) })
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
                        episode = if (editing && it != null && it >= 0) availableEpisodes(it).first() else 0
                    }
                    season?.takeIf { it >= 0 }?.let { currentSeason ->
                        val numberChoices = (if (editing) emptyList() else listOf(0 to "本季全部")) +
                        availableEpisodes(currentSeason).map { number ->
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
                        }
                    }
                }
            }
        }
    }

    fun applyFormat(transform: (TextFieldValue) -> TextFieldValue) {
        if (!locked && page != null) updateDraft(page, transform(value))
    }

    fun launchImagePicker() {
        launchPicker(onFailure = { report("无法打开图片选择器，草稿已保留") }) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { AppSnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (editing) "编辑笔记" else "笔记本")
                        if (editing && entry != null) {
                            Text(entry.displayTitle, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                navigationIcon = { PageBackButton(onClick = ::close) },
                actions = {
                    if (editing && ready && page != null) {
                        IconButton(enabled = !locked, onClick = { imageSourcePicker = true }) {
                            Icon(Icons.Outlined.AddPhotoAlternate, "插入图片")
                        }
                    }
                    if (editing && ready) Box {
                        IconButton(enabled = !locked, onClick = { editorMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, "更多编辑选项")
                        }
                        NotebookMenu(expanded = editorMenu, onDismissRequest = { editorMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (sourceMode) "返回文档编辑" else "Markdown 源码") },
                                leadingIcon = { Icon(Icons.Outlined.Code, null) },
                                onClick = { sourceMode = !sourceMode; editorMenu = false },
                            )
                        }
                    }
                    if (ready && (editing || dirty)) TextButton(
                        onClick = { save(editing) },
                        enabled = dirty && !locked,
                    ) { Text(if (vm.saving) "保存中" else "保存") }
                },
            )
        },
        bottomBar = {
            if (ready && editing && page != null) {
                Box(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier.widthIn(max = 368.dp).fillMaxWidth(),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 4.dp,
                    ) {
                        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!sourceMode) {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    FilledTonalIconButton(enabled = !locked, onClick = { moreTools = true }) {
                                        Icon(Icons.Outlined.Add, "插入和段落操作")
                                    }
                                    val paragraph = notebookParagraphRange(value)
                                    val line = value.text.substring(paragraph.first, paragraph.last + 1)
                                    val explicitQuote = parseNotebookToolLine(line)?.tool == NotebookTool.Quote
                                    val inferredQuote = !explicitQuote && inferredNotebookDialogue(line)
                                    NotebookMenu(expanded = moreTools, onDismissRequest = { moreTools = false }) {
                                        DropdownMenuItem(
                                            text = { Text("插入图片") },
                                            leadingIcon = { Icon(Icons.Outlined.AddPhotoAlternate, null) },
                                            onClick = {
                                                moreTools = false
                                                imageSourcePicker = true
                                            },
                                        )
                                        HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                                        DropdownMenuItem(
                                            text = { Text(if (explicitQuote || inferredQuote) "取消台词样式" else "标为台词") },
                                            leadingIcon = { Icon(Icons.Outlined.FormatQuote, null) },
                                            onClick = {
                                                moreTools = false
                                                if (inferredQuote) applyFormat(::keepNotebookItalic)
                                                else applyFormat { setNotebookParagraphPrefix(it, "> ") }
                                            },
                                        )
                                    }
                                }
                                TextButton(
                                    enabled = !locked, onClick = { applyFormat { setNotebookParagraphPrefix(it, "# ") } },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(0.dp),
                                ) { Text(if (notebookHeadingAtCursor(value)) "标题" else "Aa") }
                                IconButton(enabled = !locked, modifier = Modifier.weight(1f),
                                    onClick = { applyFormat { toggleNotebookEmphasis(it, "**") } },
                                ) { Icon(Icons.Outlined.FormatBold, "粗体") }
                                IconButton(enabled = !locked, modifier = Modifier.weight(1f),
                                    onClick = { applyFormat { toggleNotebookEmphasis(it, "*") } },
                                ) { Icon(Icons.Outlined.FormatItalic, "斜体") }
                                IconButton(enabled = !locked, modifier = Modifier.weight(1f),
                                    onClick = { applyFormat { setNotebookParagraphPrefix(it, "- ") } },
                                ) { Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, "项目列表") }
                            } else {
                                Text("Markdown 源码", Modifier.weight(5f).padding(start = 16.dp),
                                    style = MaterialTheme.typography.labelLarge)
                            }
                            IconButton(
                                enabled = !locked && history[page].orEmpty().isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val snapshots = history[page].orEmpty()
                                    snapshots.lastOrNull()?.let {
                                        history[page] = snapshots.dropLast(1)
                                        updateDraft(page, it, recordUndo = false)
                                    }
                                },
                            ) { Icon(Icons.AutoMirrored.Outlined.Undo, "撤销") }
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
                        DropdownMenuItem(text = { Text(if (entire in saved) "编辑总评" else "写总评") }, onClick = {
                            addMenu = false
                            openEditor(entire)
                        })
                        DropdownMenuItem(text = { Text("写分集记录") }, onClick = {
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
            val parts = remember(value.text, sourceMode) {
                if (sourceMode) listOf(NotebookEditorPart(0, value.text))
                else notebookEditorParts(value.text, splitTools = false)
            }
            Column(
                Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState()),
            ) {
                val association = if (page.episode == 0) "总评" else
                    "${notebookSeasonLabel(page.season)} · ${episodeHeading(page, titles)}"
                TextButton(
                    enabled = !locked && entry.animeType != "movie",
                    onClick = { associatedExpanded = !associatedExpanded },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Text(association, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    if (entry.animeType != "movie") Icon(Icons.Outlined.ExpandMore, "关联分集")
                }
                if (associatedExpanded) pageHeader()
                if (importing || captureResult == true) TaskProgress("正在导入插图")
                key(page, sourceMode) {
                    parts.forEachIndexed { index, part ->
                        key(index, part.imageId != null) {
                            val end = part.start + part.text.length
                            val imageId = part.imageId
                            if (imageId != null) {
                                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    NotebookImage(
                                        vm, imageId, part.imageLabel, compact = true,
                                        onRemove = if (locked) null else {
                                            { updateDraft(page, removeNotebookBlock(value.text, part.start, end)) }
                                        },
                                    )
                                }
                            } else {
                                NotebookBodyField(
                                    part = part,
                                    value = value,
                                    enabled = !locked,
                                    sourceMode = sourceMode,
                                    placeholder = if (index == 0) "写下想记住的台词、细节或感想…" else "继续写笔记…",
                                    onChange = { updated ->
                                        val prefix = if (part.start > 0 && part.text.isEmpty() && part.start == value.text.length &&
                                            value.text[part.start - 1] != '\n' && updated.text.isNotEmpty()) "\n" else ""
                                        val start = part.start + prefix.length
                                        updateDraft(page, TextFieldValue(
                                            text = value.text.replaceRange(part.start, end, prefix + updated.text),
                                            selection = TextRange(start + updated.selection.start, start + updated.selection.end),
                                            composition = updated.composition?.let { TextRange(start + it.start, start + it.end) },
                                        ))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                pageHeader()
                if (visiblePages.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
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
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(visiblePages.size, key = { index -> visiblePages[index].label }) { index ->
                            val key = visiblePages[index]
                            val editedAt = if (key.episode == 0) entry.notesEditedAt else
                                knownNotes.firstOrNull { it.seasonNumber == key.season && it.episodeNumber == key.episode }?.updatedAt
                            val note = LibraryNote(entry.id, entry.displayTitle, key.season, key.episode,
                                saved.getValue(key), entry.posterPath, editedAt, entry.backdropPath)
                            EpisodeNoteCard(
                                JournalNote(note, episodeInfo[key]),
                                onClick = { openEditor(key) },
                                onDetail = { onOpenEpisode(key.season, key.episode) },
                                onEdit = { openEditor(key) },
                                fullContent = { NotebookContent(note.text, vm) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (imageSourcePicker && editing && ready && page != null) {
        AlertDialog(
            onDismissRequest = { imageSourcePicker = false },
            title = { Text("插入图片") },
            text = {
                Column {
                    DropdownMenuItem(
                        text = { Text("拍照") },
                        leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                        enabled = !locked,
                        onClick = {
                            imageSourcePicker = false
                            takePhoto(page)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("从相册导入") },
                        leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                        enabled = !locked,
                        onClick = {
                            imageSourcePicker = false
                            launchImagePicker()
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { imageSourcePicker = false }) { Text("取消") }
            },
        )
    }

    if (recoveryFailed) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("无法恢复拍照前的笔记草稿") },
            text = { Text("可以重试恢复。放弃恢复会删除草稿副本和临时照片。") },
            confirmButton = {
                TextButton(onClick = { recoveryFailed = false }) { Text("重试") }
            },
            dismissButton = {
                TextButton(onClick = { captureName?.let { clearCapture(it) } }) {
                    Text("放弃恢复", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("保存笔记草稿？") },
            text = { Text("放弃草稿将丢失所有尚未保存的修改。已保存的笔记会保留。") },
            confirmButton = { TextButton(enabled = !locked, onClick = { confirmExit = false; save(true) }) { Text("保存并返回") } },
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
    if (page.episode == 0) return "总评"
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
    notebookImagePattern.replace(note, "［插图］").lineSequence()
        .joinToString("\n") { parseNotebookToolLine(it)?.display ?: it }.replace(Regex("""(?m)^- """), "• ")
        .replace(Regex("""(?m)^# """), "").replace("**", "").replace(plainItalic, "").trim()

@Composable
private fun NotebookContent(text: String, vm: NotebookViewModel) {
    val parts = remember(text) { notebookEditorParts(text) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        parts.forEach { part ->
            val tool = part.tool
            val imageId = part.imageId
            when {
                tool != null -> NotebookToolPreview(tool)
                imageId != null -> NotebookImage(vm, imageId, part.imageLabel)
                part.text.isNotBlank() -> {
                    Column {
                        part.text.lines().forEach { line ->
                            val heading = line.startsWith("# ")
                            val colors = MaterialTheme.colorScheme
                            val styled = remember(line, colors) {
                                formatNotebookText(line, colors.primary, colors.secondaryContainer).text
                            }
                            Text(styled, style = if (heading) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                                modifier = if (heading) Modifier.semantics { heading() } else Modifier)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotebookMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = 192.dp, max = 264.dp),
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = content,
    )
}

@Composable
private fun NotebookImage(
    vm: NotebookViewModel,
    id: String,
    label: String,
    compact: Boolean = false,
    onRemove: (() -> Unit)? = null,
) {
    val file = vm.images.file(id)
    val context = LocalContext.current
    val description = label.ifBlank { "插图" }
    var ratio by remember(file) { mutableFloatStateOf(0f) }
    var preview by remember(file) { mutableStateOf(false) }
    var menu by remember(file) { mutableStateOf(false) }
    var failed by remember(file) { mutableStateOf(false) }
    val request = remember(context, file) { ImageRequest.Builder(context).data(file).size(960).build() }

    Row(verticalAlignment = Alignment.Top) {
        if (!file.isFile || failed) {
            Text("插图文件无法读取", modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                val heightLimit = if (compact) 216.dp else 320.dp
                val widthLimit = maxWidth
                val width = if (ratio > 0f) minOf(widthLimit, heightLimit * ratio) else minOf(widthLimit, 80.dp)
                val height = if (ratio > 0f) width / ratio else 52.dp
                AsyncImage(
                    model = request,
                    contentDescription = description,
                    modifier = Modifier.size(width, height).clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = ratio > 0f, onClickLabel = "查看插图") { preview = true },
                    contentScale = ContentScale.Fit,
                    onSuccess = { state ->
                        val drawable = state.result.drawable
                        if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                            ratio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
                        }
                    },
                    onError = { failed = true },
                )
            }
        }
        if (onRemove != null) Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "插图操作") }
            NotebookMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("移除插图") },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                    onClick = { menu = false; onRemove() },
                )
            }
        }
    }
    if (preview) Dialog(onDismissRequest = { preview = false }) {
        Surface(shape = RoundedCornerShape(20.dp)) {
            Column {
                IconButton(onClick = { preview = false }, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Outlined.Close, "关闭插图")
                }
                AsyncImage(model = file, contentDescription = description, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp))
            }
        }
    }
}
