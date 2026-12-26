package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.AutoAwesome

data class SettingsCategory(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

val settingsCategories = listOf(
    SettingsCategory("language", "语言", "简介、集名与海报", Icons.Outlined.Language),
    SettingsCategory("library", "资料库与追踪", "默认观看状态、筛选与搁置条目", Icons.Outlined.Tune),
    SettingsCategory("overview", "概况", "动画数量、观看状态与收藏", Icons.Outlined.Insights),
    SettingsCategory("appearance", "外观与交互", "主题、剧照配色、动效与搜索", Icons.Outlined.ColorLens),
    SettingsCategory("playback", "播出与提醒", "新集通知与提前时间", Icons.Outlined.NotificationsNone),
    SettingsCategory("metadata", "元数据与图片", "TMDb、图片缓存与自动刷新", Icons.Outlined.Image),
    SettingsCategory("smart", "智能功能", "AI 服务与模型", Icons.Outlined.AutoAwesome),
    SettingsCategory("sync", "同步与数据", "导入、补全资料与备份", Icons.Outlined.Sync),
    SettingsCategory("about", "关于", "版本、许可与本机数据", Icons.Outlined.Info),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHubScreen(
    onBack: () -> Unit,
    onOpenSection: (String) -> Unit,
) = ExpressivePage {
    val haptics = rememberHaptics()
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("设置", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
                    }
                },
                scrollBehavior = behavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val groups = listOf(
                "偏好设置" to settingsCategories.take(5),
                "服务与数据" to settingsCategories.subList(5, 8),
                "" to settingsCategories.takeLast(1),
            )
            groups.forEachIndexed { group, (heading, categories) ->
                item {
                    val colors = MaterialTheme.colorScheme
                    if (heading.isNotEmpty()) {
                        Text(heading, Modifier.padding(start = 16.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    }
                    GroupedColumn {
                        categories.forEachIndexed { index, category ->
                            Surface(
                                onClick = {
                                    haptics.tick()
                                    onOpenSection(category.key)
                                },
                                shape = groupedItemShape(index, categories.size),
                                color = colors.surfaceContainer,
                            ) {
                                ListItem(
                                    headlineContent = { Text(category.title, style = MaterialTheme.typography.titleMedium) },
                                    supportingContent = { Text(category.subtitle, style = MaterialTheme.typography.bodySmall) },
                                    leadingContent = {
                                        val (background, foreground) = when (group) {
                                            0 -> colors.primaryContainer to colors.onPrimaryContainer
                                            1 -> colors.tertiaryContainer to colors.onTertiaryContainer
                                            else -> colors.secondaryContainer to colors.onSecondaryContainer
                                        }
                                        Surface(Modifier.size(40.dp), CircleShape, background, foreground) {
                                            Box(contentAlignment = Alignment.Center) { Icon(category.icon, null) }
                                        }
                                    },
                                    trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null) },
                                    colors = ListItemDefaults.colors(containerColor = colors.surfaceContainer),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
