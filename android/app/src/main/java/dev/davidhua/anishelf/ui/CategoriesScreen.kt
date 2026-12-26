package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.DropdownMenuItem
import dev.davidhua.anishelf.ui.posterUrl
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.ui.theme.GroupedItemSpacing
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.CategoryEntity

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun CategoriesScreen(
    vm: LibraryViewModel,
    onOpenCategory: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    backdrop: LibraryBackdrop? = null,
) {
    val snapshot by vm.categorySnapshot.collectAsStateWithLifecycle()
    val categories = snapshot.orEmpty()
    val counts by vm.categoryCounts.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberHaptics()

    var showCreate by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var aiPrompt by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var editingName by remember { mutableStateOf("") }
    var showCreateOptions by remember { mutableStateOf(false) }
    val posters by vm.categoryPosters.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    androidx.compose.runtime.DisposableEffect(backdrop) {
        onDispose { backdrop?.origin = null }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("分类") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "设置")
                    }
                },
            )
        },
        snackbarHost = { AppSnackbarHost(snackbar, aboveNavigation = true) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            modifier = backdrop?.source(Modifier.fillMaxSize()) ?: Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = floatingContentPadding() + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(GroupedItemSpacing),
        ) {
            if (busy != null) {
                item {
                    TaskProgress(busy.orEmpty())
                    Text(
                        text = busy.orEmpty(),
                        modifier = Modifier.clearAndSetSemantics { },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (snapshot == null) {
                item { ContentState("正在加载分类", Modifier.fillMaxWidth(), loading = true) }
            } else if (categories.isEmpty()) {
                item {
                    Text(
                        text = "还没有分类。可以手动新建，也可以用一句话让 AI 帮你分：「把运动社团相关的挑出来」这种。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }

            itemsIndexed(categories, key = { _, c -> c.id }) { index, category ->
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    Card(
                        shape = groupedItemShape(index, categories.size),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    haptics.tick()
                                    onOpenCategory(category.id)
                                },
                                onLongClick = {
                                    haptics.select()
                                    menuOpen = true
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${counts[category.id] ?: 0} 部",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (category.rule.isNotBlank()) {
                                    Text(
                                        text = category.rule,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            CategoryPosterStrip(posters[category.id].orEmpty())
                        }
                    }
                    AppMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("按规则重新匹配") },
                            enabled = busy == null,
                            onClick = {
                                menuOpen = false
                                vm.rematchCategory(category)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("重命名") },
                            onClick = {
                                menuOpen = false
                                editing = category
                                editingName = category.name
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除分类", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                deleting = category
                            },
                        )
                    }
                }
            }
        }

        FloatingPageAction(
            icon = Icons.Outlined.Add,
            label = "新建分类",
            modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding()
                .padding(start = 12.dp, bottom = floatingSideOffset()),
            onClick = { haptics.tick(); showCreateOptions = true },
        )
        }
    }

    MenuSheet(visible = showCreateOptions, onDismiss = { showCreateOptions = false }, title = "选择创建方式") {
        CategoryOptionRow(
            title = "新建分类",
            subtitle = "手动起名，再自己挑条目",
            shape = groupedItemShape(0, 2),
        ) {
            showCreateOptions = false
            newName = ""
            showCreate = true
        }
        Spacer(modifier = Modifier.height(GroupedItemSpacing))
        CategoryOptionRow(
            title = "AI 建分类",
            subtitle = "用一句话描述，让 AI 从资料库里挑",
            shape = groupedItemShape(1, 2),
        ) {
            showCreateOptions = false
            aiPrompt = ""
            showAi = true
        }
    }

    deleting?.let { category ->
        ConfirmAction(
            title = "删除分类？",
            message = "将删除分类「${category.name}」及其与作品的关联。作品、观看进度和笔记仍保留在资料库中。此操作无法撤销。",
            action = "删除分类",
            onDismiss = { deleting = null },
            enabled = busy == null,
        ) { vm.deleteCategory(category.id) }
    }

    if (showCreate) {
        InputDialog(
            title = "新建分类",
            action = "创建",
            enabled = newName.isNotBlank() && busy == null,
            onDismiss = { showCreate = false },
            onConfirm = { vm.createCategory(newName) },
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("分类名") },
                singleLine = true,
            )
        }
    }

    if (showAi) {
        InputDialog(
            title = "用 AI 建分类",
            action = "生成",
            enabled = aiPrompt.isNotBlank() && busy == null,
            onDismiss = { showAi = false },
            onConfirm = { vm.createCategoryWithAi(aiPrompt) },
        ) {
            Column {
                Text(
                    text = "描述你想怎么分，AI 会从你的资料库里挑标题。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = aiPrompt,
                    onValueChange = { aiPrompt = it },
                    label = { Text("比如：运动社团、热血竞技类") },
                    minLines = 2,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    editing?.let { category ->
        InputDialog(
            title = "重命名分类",
            action = "保存",
            enabled = editingName.isNotBlank() && busy == null,
            onDismiss = { editing = null },
            onConfirm = { vm.renameCategory(category.id, editingName) },
        ) {
            OutlinedTextField(
                value = editingName,
                onValueChange = { editingName = it },
                label = { Text("分类名") },
                singleLine = true,
            )
        }
    }
}

@Composable
private fun CategoryOptionRow(
    title: String,
    subtitle: String,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}


@Composable
internal fun CategoryPosterStrip(paths: List<String>) {
    if (paths.isEmpty()) return
    Row(
        modifier = Modifier.width(168.dp).height(68.dp).clip(RoundedCornerShape(10.dp)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        paths.take(4).forEach { path ->
            Artwork(
                url = posterUrl(path, 200),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}
