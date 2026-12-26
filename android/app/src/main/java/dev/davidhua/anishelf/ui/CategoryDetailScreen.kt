package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDetailScreen(
    vm: CategoryDetailViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
) {
    val record by vm.categoryRecord.collectAsStateWithLifecycle()
    val category = record?.value
    val contents by vm.contents.collectAsStateWithLifecycle()
    val entries = contents?.members.orEmpty()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberHaptics()

    Scaffold(
        floatingActionButton = {
            if (category != null) {
                FloatingActionButton(onClick = { showAdd = true }) {
                    Icon(Icons.Outlined.Add, "添加作品")
                }
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(category?.name ?: "分类") },
                navigationIcon = {
                    PageBackButton(onClick = onBack)
                },
            )
        },
    ) { padding ->
        val panel = Modifier.fillMaxSize().padding(padding)
        if (record == null || contents == null) {
            ContentState("正在加载分类", panel, loading = true)
        } else if (category == null) {
            ContentState("该分类已不存在", panel, action = "返回", onAction = onBack)
        } else if (entries.isEmpty()) {
            ContentState("这个分类还没有作品", panel, action = "添加作品", onAction = { showAdd = true })
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 108.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    PosterCard(entry, onClick = {
                        haptics.tick()
                        onOpenEntry(entry.id)
                    })
                }
            }
        }
    }
    if (showAdd && category != null) {
        AddCategoryEntriesSheet(contents?.available, { showAdd = false }, vm::addEntries)
    }
}
