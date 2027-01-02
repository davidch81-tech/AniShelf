package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.SeasonRepairPlan

@Composable
internal fun RepairDialogs(vm: LibraryViewModel, plan: SeasonRepairPlan, busy: Boolean) {
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    if (pending != null) {
        AlertDialog(
            onDismissRequest = vm::dismissRepair,
            title = { Text(if (plan.progressOnly) "发现可补回的分集进度" else "发现可修复的单季") },
            text = { Text("建议先预览修复，保留当前资料库。普通导入会合并整个文件，可能更新已有条目。") },
            confirmButton = { TextButton(enabled = !busy, onClick = vm::chooseRepair) { Text("预览修复") } },
            dismissButton = { TextButton(enabled = !busy, onClick = vm::confirmFullImport) { Text("仍然普通导入") } },
        )
    } else {
        SeasonRepairSheet(plan, busy, vm::dismissRepair) { vm.applyRepair(plan, it) }
    }
}

@Composable
internal fun SeasonRepairSheet(
    plan: SeasonRepairPlan,
    busy: Boolean,
    dismiss: () -> Unit,
    apply: (Set<Int>) -> Unit,
) {
    var selected by remember(plan) { mutableStateOf(emptySet<Int>()) }
    val additions = plan.choices.indices.filter { index ->
        val choice = plan.choices[index]
        if (plan.progressOnly) !choice.confirmTitle else choice.insertion
    }.toSet()
    AppSheet(onDismiss = dismiss, dismissEnabled = !busy) {
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(horizontal = 20.dp)) {
            SheetTitle(if (plan.progressOnly) "补回 iOS 分集进度" else "修复旧版单季")
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(if (plan.progressOnly) {
                        when {
                            plan.choices.isNotEmpty() -> "可核对 ${plan.choices.size} 部作品。保留逐集标记、更高进度及观看状态。标题不同的作品需单独勾选。"
                            plan.source.entries.none { e -> e.androidSeasonProgress.orEmpty().values.any { it > 0 } || (e.androidCurrentEpisode ?: 0) > 0 } ->
                                "文件没有分集进度。请使用原始 Apple .mallib，单靠「在看」或「看过」无法判断具体集数。"
                            else -> "没有需要补回的进度。已保留当前记录。"
                        }
                    } else if (plan.choices.isEmpty()) "没有可安全修复的单季。"
                        else "可补回 ${additions.size} 季，校正 ${plan.choices.size - additions.size} 项。请排除主动删除的作品。当前评分、笔记、收藏、分类和逐集标记会保留。")
                    if (plan.choices.isNotEmpty()) {
                        Text("仅本次运行可撤销最近一次修复。建议先导出当前库。", style = MaterialTheme.typography.bodySmall)
                    }
                    if (additions.isNotEmpty()) {
                        TextButton(enabled = !busy, onClick = {
                            selected = if (selected.containsAll(additions)) selected - additions else selected + additions
                        }) { Text(if (selected.containsAll(additions)) "取消选择补回项" else "选择全部补回项") }
                    }
                }
                itemsIndexed(plan.choices) { index, choice ->
                    Row(Modifier.fillMaxWidth().toggleable(index in selected, enabled = !busy, role = Role.Checkbox) {
                        selected = if (it) selected + index else selected - index
                    }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = index in selected, onCheckedChange = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(choice.title, style = MaterialTheme.typography.titleSmall)
                            Text(choice.description, style = MaterialTheme.typography.bodyMedium,
                                color = if (choice.progress != null || choice.confirmTitle) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (plan.skipped.isNotEmpty()) item { Text("已跳过，需单独核对", style = MaterialTheme.typography.titleSmall) }
                items(plan.skipped) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = dismiss, enabled = !busy) { Text("关闭") }
                if (plan.choices.isNotEmpty()) {
                    Button(onClick = { apply(selected) }, enabled = !busy && selected.isNotEmpty()) {
                        Text("修复所选 ${selected.size} 项")
                    }
                }
            }
        }
    }
}
