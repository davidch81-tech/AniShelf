package dev.davidhua.anishelf.ui

import androidx.compose.runtime.LaunchedEffect
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import dev.davidhua.anishelf.data.EntryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class EntryAction(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Share("分享", Icons.Outlined.Share),
    Categories("添加到分类", Icons.Outlined.CollectionsBookmark),
    Poster("保存海报", Icons.Outlined.Download),
    Delete("删除", Icons.Outlined.DeleteOutline),
    Refresh("刷新元数据", Icons.Outlined.Refresh),
    Search("搜索", Icons.Outlined.Search),
}

@Composable
internal fun LibraryEntryActions(
    entry: EntryEntity?,
    onDismiss: () -> Unit,
    vm: LibraryViewModel,
    snackbar: SnackbarHostState,
    onOpenUrl: (String) -> Unit,
) {
    var showProviders by rememberSaveable(entry?.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingPoster by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleteTitle by rememberSaveable { mutableStateOf("") }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val savePoster = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val url = pendingPoster
        pendingPoster = null
        if (uri != null && url != null) {
            scope.launch {
                val message = try {
                    withContext(Dispatchers.IO) {
                        val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
                        val result = context.imageLoader.execute(request) as? SuccessResult
                        val bitmap = checkNotNull(result).drawable.toBitmap()
                        val stream = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                        stream.use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 96, it)) }
                    }
                    "已保存海报"
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    "保存海报失败"
                }
                snackbar.showSnackbar(message)
            }
        }
    }

    if (entry != null) {
        val poster = posterUrl(entry.posterPath, 780)
        AppSheet(onDismiss = onDismiss) {
            androidx.activity.compose.BackHandler(enabled = showProviders) { showProviders = false }
            val menuScroll = rememberScrollState()
            LaunchedEffect(showProviders) { menuScroll.scrollTo(0) }
            Column(Modifier.fillMaxWidth().verticalScroll(menuScroll).padding(bottom = 12.dp)) {
                if (showProviders) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { showProviders = false }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回作品操作")
                        }
                        SheetTitle("搜索平台")
                    }
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                    )
                    val query = Uri.encode(entry.title)
                    val providers = listOf(
                        "哔哩哔哩" to "bilibili://search?keyword=$query",
                        "YouTube" to "https://www.youtube.com/results?search_query=$query",
                        "Netflix" to "https://www.netflix.com/search?q=$query",
                    )
                    providers.forEach { (name, url) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            trailingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                            onClick = {
                                showProviders = false
                                onDismiss()
                                onOpenUrl(url)
                            },
                        )
                    }
                } else {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    )
                    EntryAction.entries.forEach { action ->
                        DropdownMenuItem(
                            text = {
                                if (action == EntryAction.Delete) Text(action.label, color = MaterialTheme.colorScheme.error)
                                else Text(action.label)
                            },
                            leadingIcon = { Icon(action.icon, contentDescription = null) },
                            enabled = action != EntryAction.Poster || poster != null,
                            onClick = {
                                if (action == EntryAction.Search) {
                                    showProviders = true
                                } else {
                                    onDismiss()
                                }
                                when (action) {
                                    EntryAction.Share -> shareTitle(context, entry)
                                    EntryAction.Categories -> categoryEntryId = entry.id
                                    EntryAction.Poster -> {
                                        pendingPoster = poster
                                        val name = entry.title.map { char ->
                                            if (char.isISOControl() || char in "\\/:*?\"<>|") '_' else char
                                        }.joinToString("").trim().take(100).ifBlank { "AniShelf" }
                                        launchPicker(onFailure = {
                                            pendingPoster = null
                                            scope.launch { snackbar.showSnackbar("无法打开海报保存位置") }
                                        }) { savePoster.launch("$name.jpg") }
                                    }
                                    EntryAction.Delete -> {
                                        deleteTitle = entry.title
                                        deleteId = entry.id
                                    }
                                    EntryAction.Refresh -> vm.refreshEntryMetadata(entry.id)
                                    EntryAction.Search -> Unit
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    categoryEntryId?.let { id ->
        val categories by vm.categories.collectAsStateWithLifecycle()
        val ids by remember(id) { vm.categoryIdsForEntry(id) }.collectAsStateWithLifecycle(initialValue = null)
        CategoryMembershipSheet(
            categories = categories,
            assignedIds = ids,
            onDismiss = { categoryEntryId = null },
            onSave = { added, removed -> vm.updateEntryCategories(id, added, removed) },
        )
    }

    deleteId?.let { id ->
        DeleteEntryDialog(deleteTitle, onDismiss = { deleteId = null }) { vm.deleteEntry(id) }
    }
}
