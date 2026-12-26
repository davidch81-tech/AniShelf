package dev.davidhua.anishelf.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import dev.davidhua.anishelf.FloatingTabBar
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.ui.coverflow.CoverFlow
import dev.davidhua.anishelf.ui.theme.AniShelfTheme
import dev.davidhua.anishelf.ui.theme.ArtworkColorTheme
import dev.davidhua.anishelf.ui.theme.accentColors
import dev.davidhua.anishelf.ui.theme.contrastRatio
import dev.davidhua.anishelf.ui.theme.schemeForAccent
import kotlinx.coroutines.launch
import java.util.Locale

private val galleryEntries = listOf("云岛列车", "夜海邮局", "纸月天文台", "山间信号站").mapIndexed { index, title ->
    EntryEntity(id = index + 1L, dedupeKey = "gallery-$index", title = title, totalEpisodes = 12)
}
private val appearanceOptions = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色")
private val paletteOptions = listOf("standard" to "默认", "dynamic" to "动态", "custom" to "强调色", "mono" to "黑白")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ComponentGallery(onBack: () -> Unit, onOpenLibrary: () -> Unit) {
    var appearance by rememberSaveable { mutableStateOf("system") }
    var palette by rememberSaveable { mutableStateOf("dynamic") }
    var accent by rememberSaveable { mutableStateOf(0) }
    var reduced by rememberSaveable { mutableStateOf(false) }
    var cover by rememberSaveable { mutableStateOf(false) }
    var narrow by rememberSaveable { mutableStateOf(false) }
    var largeType by rememberSaveable { mutableStateOf(false) }
    var state by rememberSaveable { mutableStateOf("normal") }
    var overlay by rememberSaveable { mutableStateOf<String?>(null) }
    val systemDark = isSystemInDarkTheme()
    val dark = appearance == "dark" || (appearance == "system" && systemDark)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deviceDensity = LocalDensity.current
    val report: (String) -> Unit = { message -> scope.launch { snackbar.showSnackbar(message) } }

    AniShelfTheme(
        mode = if (palette in listOf("custom", "mono")) palette else "system",
        accentIndex = accent,
        darkTheme = dark,
        reducedMotion = reduced,
        useDynamicColors = palette == "dynamic",
    ) {
        Scaffold(
            modifier = Modifier.imePadding(),
            topBar = {
                TopAppBar(title = { Text("Debug 组件展示台") }, navigationIcon = { PageBackButton(onBack) })
            },
            snackbarHost = { AppSnackbarHost(snackbar) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
                CompositionLocalProvider(LocalDensity provides Density(
                    deviceDensity.density,
                    if (largeType) maxOf(deviceDensity.fontScale, 1.5f) else deviceDensity.fontScale,
                )) {
                    LazyColumn(
                        modifier = Modifier.widthIn(max = if (narrow) 320.dp else 650.dp).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item("theme") {
                            GallerySection("配色与版面") {
                                ChoiceButtons(appearanceOptions, appearance, { appearance = it })
                                ChoiceButtons(paletteOptions, palette, { palette = it })
                                if (palette == "dynamic" && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                    Text("Android 11 及以下显示默认配色。")
                                }
                                if (palette == "custom") {
                                    ChoiceButtons(accentColors.indices.map { it to "颜色 ${it + 1}" }, accent, { accent = it })
                                }
                                SettingSwitchRow("320dp 宽度", "", narrow) { narrow = it }
                                SettingSwitchRow("大字体", "", largeType) { largeType = it }
                                SettingSwitchRow("减少动画", "", reduced) { reduced = it }
                                ThemePairs()
                            }
                        }
                        item("cover") {
                            GallerySection("Cover Flow 切换") {
                                Text("对照列表和 Cover Flow，两个布局都使用上方选定的外观。")
                                SettingSwitchRow("Cover Flow", "", cover) { cover = it }
                                GalleryCoverPreview(cover, reduced, report)
                                TextButton(onClick = onOpenLibrary) { Text("去资料库验证实际切换") }
                            }
                        }
                        item("controls") {
                            GallerySection("按钮、选择与输入") {
                                ChoiceButtons(
                                    listOf("normal" to "正常", "disabled" to "禁用", "long" to "长文本"),
                                    state,
                                    { state = it },
                                )
                                GalleryControls(state, report)
                            }
                        }
                        item("posters") {
                            GallerySection("海报、记录与分组") {
                                PosterRecordSamples(dark, report)
                            }
                        }
                        item("status") {
                            GallerySection("内容状态与反馈") {
                                GalleryStatus(report)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(onClick = { overlay = "sheet" }) { Text("底部面板") }
                                    FilledTonalButton(onClick = { overlay = "confirm" }) { Text("确认框") }
                                    FilledTonalButton(onClick = { overlay = "input" }) { Text("输入框") }
                                    FilledTonalButton(onClick = { report("这是一条测试提示") }) { Text("提示消息") }
                                }
                                GalleryMenu(report)
                            }
                        }
                    }
                }
            }
            GalleryOverlay(overlay, onDismiss = { overlay = null }, report = report)
        }
    }
}

@Composable
private fun GallerySection(title: String, content: @Composable ColumnScope.() -> Unit) {
    DetailPanel {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetTitle(title)
            content()
        }
    }
}

@Composable
private fun ThemePairs() {
    val c = MaterialTheme.colorScheme
    val pairs = listOf(
        Triple("页面背景", c.background, c.onBackground),
        Triple("表面", c.surface, c.onSurface),
        Triple("主要按钮", c.primary, c.onPrimary),
        Triple("强调容器", c.primaryContainer, c.onPrimaryContainer),
        Triple("错误容器", c.errorContainer, c.onErrorContainer),
    )
    GroupedColumn {
        pairs.forEachIndexed { index, (label, background, foreground) ->
            Surface(
                Modifier.fillMaxWidth(),
                shape = groupedItemShape(index, pairs.size),
                color = background,
                contentColor = foreground,
            ) {
                Text(
                    "$label  ${String.format(Locale.ROOT, "%.2f", contrastRatio(background, foreground))}:1",
                    Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun GalleryCoverPreview(cover: Boolean, reduced: Boolean, report: (String) -> Unit) {
    val backdrop = rememberLibraryBackdrop()
    var position by rememberSaveable { mutableStateOf(0f) }
    var tab by rememberSaveable { mutableStateOf("library") }
    val base = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.86f).clipToBounds().background(base),
    ) {
        val viewport = Modifier.fillMaxSize().background(base)
        Box(backdrop?.source(viewport) ?: viewport) {
            if (cover) {
                CoverFlow(
                    entries = galleryEntries,
                    onOpenEntry = { report("预览作品") },
                    initialPosition = position,
                    onPositionChange = { position = it },
                    onLongPressEntry = { report("预览更多操作") },
                )
            } else {
                Column(
                    Modifier.fillMaxSize().padding(top = 12.dp, bottom = 64.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    galleryEntries.forEach { entry ->
                        Surface(
                            Modifier.weight(1f).fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(entry.title) }
                        }
                    }
                }
            }
        }
        FloatingTabBar(
            route = tab, visible = true, onSelect = { tab = it }, reducedMotion = reduced,
            backdrop = backdrop, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalleryControls(state: String, report: (String) -> Unit) {
    val enabled = state != "disabled"
    var query by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var selection by rememberSaveable { mutableStateOf(0) }
    var switched by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { report("已按下主要按钮") }, enabled = enabled) { Text("主要操作") }
        FilledTonalButton(onClick = { report("已按下次要按钮") }, enabled = enabled) { Text("次要操作") }
        TextButton(onClick = { report("已按下文字按钮") }, enabled = enabled) { Text("文字按钮") }
    }
    ChoiceButtons(
        listOf(0 to "第一项", 1 to if (state == "long") "可换行的长选项文字" else "第二项", 2 to "第三项"),
        selection, { selection = it }, enabled = enabled,
    )
    SettingSwitchRow("示例开关", "可用整行切换", switched) { switched = it }
    LibrarySearchField(query, { query = it }, "搜索示例", enabled = enabled)
    ApiKeyField(key, { key = it }, enabled = enabled, placeholder = "使用虚构字符")
}

@Composable
private fun PosterRecordSamples(dark: Boolean, report: (String) -> Unit) {
    var score by rememberSaveable { mutableStateOf<Double?>(7.0) }
    var progress by rememberSaveable { mutableStateOf(3) }
    var artwork by rememberSaveable { mutableStateOf("theme") }
    ChoiceButtons(listOf("theme" to "主题色", "light" to "亮剧照", "dark" to "暗剧照"), artwork, { artwork = it })
    val sampleColors = remember(artwork, dark) {
        when (artwork) {
            "light" -> schemeForAccent(Color(0xFFFFE2A5), dark)
            "dark" -> schemeForAccent(Color(0xFF24345A), dark)
            else -> null
        }
    }
    ArtworkColorTheme(sampleColors) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            galleryEntries.take(2).forEach { entry ->
                Box(Modifier.weight(1f)) { PosterCard(entry, onClick = { report("海报缺图示例") }) }
            }
        }
        DetailPanel {
            Text("我的评分", style = MaterialTheme.typography.titleMedium)
            StarRating(score, { score = it })
            Text("观看进度 $progress / 12", style = MaterialTheme.typography.bodyMedium)
            EpisodeProgressSlider(progress, 12, { progress = it })
        }
    }
}

@Composable
private fun GalleryStatus(report: (String) -> Unit) {
    var state by rememberSaveable { mutableStateOf("loading") }
    ChoiceButtons(listOf("loading" to "加载", "empty" to "空白", "error" to "错误", "success" to "成功"), state, { state = it })
    val panel = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 210.dp)
    when (state) {
        "loading" -> {
            TaskProgress("正在读取样本")
            ContentState("正在加载", panel, loading = true)
            TextButton(onClick = { state = "success" }) { InlineProgress(); Text("  完成加载") }
        }
        "empty" -> ContentState("这里还没有内容", panel)
        "error" -> ContentState("无法加载样本", panel, onAction = {
            state = "success"
            report("重试成功")
        })
        else -> ContentState("已加载示例", panel)
    }
}

@Composable
private fun GalleryMenu(report: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(0) }
    Box {
        TextButton(onClick = { expanded = true }) { Text("锚点菜单") }
        AppMenu(expanded, onDismissRequest = { expanded = false }) {
            listOf("标题", "时间").forEachIndexed { index, label ->
                ChoiceMenuItem(label, checked = index == selected, onClick = {
                    selected = index
                    expanded = false
                    report("已选择$label")
                })
            }
        }
    }
}

@Composable
private fun GalleryOverlay(overlay: String?, onDismiss: () -> Unit, report: (String) -> Unit) {
    when (overlay) {
        "sheet" -> MenuSheet(visible = true, onDismiss = onDismiss, title = "底部面板") {
            Text("面板中的操作仅影响示例。")
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
        "confirm" -> ConfirmAction(
            title = "清除示例？", message = "确认后会显示模拟结果。", action = "清除",
            onDismiss = onDismiss, onConfirm = { report("示例已确认") },
        )
        "input" -> {
            var value by rememberSaveable { mutableStateOf("") }
            InputDialog(
                title = "示例输入", action = "完成", enabled = value.isNotBlank(),
                onDismiss = onDismiss, onConfirm = { report("示例输入已确认") },
            ) {
                LibrarySearchField(value, { value = it }, "输入示例")
            }
        }
    }
}
