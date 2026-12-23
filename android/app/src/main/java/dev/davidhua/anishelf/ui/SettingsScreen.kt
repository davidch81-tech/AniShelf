package dev.davidhua.anishelf.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import android.Manifest
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import dev.davidhua.anishelf.ui.theme.accentColors
import dev.davidhua.anishelf.ui.theme.accentNames
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Surface
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val languageOptions = listOf(
    "system" to "跟随系统",
    "zh-CN" to "中文",
    "en-US" to "English",
    "ja-JP" to "日本語",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    vm: LibraryViewModel,
    onBack: () -> Unit,
    onOpenStats: () -> Unit,
    section: String? = null,
) = ExpressivePage {
    val show = { key: String -> section == null || section == key }
    val apiKey by vm.apiKey.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val language by vm.language.collectAsStateWithLifecycle()
    val hideDropped by vm.hideDropped.collectAsStateWithLifecycle()
    val aiProvider by vm.aiProvider.collectAsStateWithLifecycle()
    val aiBaseUrl by vm.aiBaseUrl.collectAsStateWithLifecycle()
    val aiKey by vm.aiKey.collectAsStateWithLifecycle()
    val aiModel by vm.aiModel.collectAsStateWithLifecycle()
    val remindersEnabled by vm.remindersEnabled.collectAsStateWithLifecycle()
    val reminderLeadMinutes by vm.reminderLeadMinutes.collectAsStateWithLifecycle()
    val hideLandscapeStatusBar by vm.hideLandscapeStatusBar.collectAsStateWithLifecycle()
    val coverFlowReflection by vm.coverFlowReflection.collectAsStateWithLifecycle()
    val reflectionFraction by vm.reflectionFraction.collectAsStateWithLifecycle()
    val focusOverviewLines by vm.focusOverviewLines.collectAsStateWithLifecycle()
    val focusShowRating by vm.focusShowRating.collectAsStateWithLifecycle()
    val reduceAnimations by vm.reduceAnimations.collectAsStateWithLifecycle()
    val showDetailLogo by vm.showDetailLogo.collectAsStateWithLifecycle()
    val searchDefaultTab by vm.searchDefaultTab.collectAsStateWithLifecycle()
    val searchLanguage by vm.searchLanguage.collectAsStateWithLifecycle()
    val posterLanguage by vm.posterLanguageState.collectAsStateWithLifecycle()
    val metadataRefreshDays by vm.metadataRefreshDaysState.collectAsStateWithLifecycle()
    val imageCacheLimitMb by vm.imageCacheLimitMbState.collectAsStateWithLifecycle()
    val preloadWifiOnly by vm.preloadWifiOnlyState.collectAsStateWithLifecycle()
    var showLeadDialog by remember { mutableStateOf(false) }
    var leadDraft by remember { mutableStateOf("15") }
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val accentIndex by vm.accentIndex.collectAsStateWithLifecycle()
    val detailColorMode by vm.detailColorMode.collectAsStateWithLifecycle()
    val useTmdbProxy by vm.useTmdbProxy.collectAsStateWithLifecycle()
    val autoPreloadImages by vm.autoPreloadImages.collectAsStateWithLifecycle()
    var showKeyDialog by remember { mutableStateOf(false) }
    var cacheInfo by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = rememberHaptics()
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }
    val snackbar = remember { SnackbarHostState() }
    var keyDraft by remember(apiKey) { mutableStateOf(apiKey) }
    var aiProviderDraft by remember(aiProvider) { mutableStateOf(aiProvider) }
    var aiBaseDraft by remember(aiBaseUrl) { mutableStateOf(aiBaseUrl) }
    var aiKeyDraft by remember(aiKey) { mutableStateOf(aiKey) }
    var aiModelDraft by remember(aiModel) { mutableStateOf(aiModel) }
    val context = LocalContext.current
    val hasAicore = remember {
        runCatching {
            context.packageManager.getPackageInfo("com.google.android.aicore", 0)
            true
        }.getOrDefault(false)
    }
    var showClearConfirm by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    val pickJson = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) vm.importJson(uri) }

    val exportJson = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) vm.exportJson(uri) }

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    val behavior = androidx.compose.material3.TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection).imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(settingsCategories.firstOrNull { it.key == section }?.title ?: "设置") },
                scrollBehavior = behavior,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (busy != null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = busy.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (show("apikey-legacy")) {
                    item {
                        SettingsCard("TMDb API Key") {
                            OutlinedTextField(
                                value = keyDraft, onValueChange = { keyDraft = it },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                label = { Text("API Key") }, placeholder = { Text("粘贴 v3 API Key") },
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { haptics.select(); vm.saveApiKey(keyDraft) }) { Text("保存并验证") }
                                TextButton(onClick = { uriHandler.openUri("https://www.themoviedb.org/settings/api") }) { Text("去申请") }
                            }
                        }
                    }
                }
                if (show("language")) {
                    item {
                        SettingsCard("动画信息语言") {
                            Hint("用于简介、Logo 和集名。系统语言不受支持时用中文，缺少译文时依次尝试原文和英文。")
                            ChoiceButtons(languageOptions, language, vm::setLanguage)
                        }
                    }
                    item {
                        SettingsCard("海报与 Logo 语言") {
                            Hint("没有对应图片时使用英文版。")
                            ChoiceButtons(listOf("zh" to "中文", "ja" to "日本語", "en" to "English", "original" to "原版"),
                                posterLanguage, vm::setPosterLanguage)
                        }
                    }
                }
                if (show("appearance")) {
                    item {
                        SettingsCard("主题颜色") {
                            Hint("Android 12 及以上可跟随系统壁纸配色。")
                            ChoiceButtons(listOf("system" to "跟随系统", "custom" to "自定义", "mono" to "黑白"),
                                themeMode, vm::setThemeMode)
                            if (themeMode == "custom") {
                                FlowRow {
                                    accentColors.forEachIndexed { index, color ->
                                        val selected = accentIndex == index
                                        Box(
                                            Modifier.size(48.dp).clip(CircleShape)
                                                .selectable(selected, role = Role.RadioButton) {
                                                    haptics.select()
                                                    vm.setAccent(index)
                                                }
                                                .semantics { contentDescription = accentNames[index] },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Surface(Modifier.size(36.dp), CircleShape, color) {
                                                if (selected) Icon(Icons.Outlined.Check, null, Modifier.padding(6.dp), tint = Color.White)
                                            }
                                        }
                                    }
                                }
                                Hint(accentNames[accentIndex.coerceIn(accentNames.indices)])
                            }
                        }
                    }
                    item {
                        SettingsCard("详情页配色") {
                            ChoiceButtons(listOf("theme" to "统一主题色", "poster" to "跟随剧照"),
                                detailColorMode, vm::setDetailColorMode)
                        }
                    }
                    item {
                        SettingsCard("CoverFlow 与动效") {
                            SettingSwitchRow("显示倒影", "在海报下方显示倒影", coverFlowReflection, vm::setCoverFlowReflection)
                            Text("倒影高度")
                            val heights = listOf(0.12f to "矮", 0.22f to "默认", 0.32f to "高")
                            ChoiceButtons(heights, heights.minBy { kotlin.math.abs(reflectionFraction - it.first) }.first, vm::setReflectionFraction)
                            Text("聚焦简介行数")
                            ChoiceButtons(listOf(3 to "3 行", 5 to "5 行", 0 to "全文"), focusOverviewLines, vm::setFocusOverviewLines)
                            SettingSwitchRow("聚焦显示评分与集数", "横屏时显示在简介旁", focusShowRating, vm::setFocusShowRating)
                            SettingSwitchRow("详情页显示 Logo", "关闭后显示文字标题", showDetailLogo, vm::setDetailLogo)
                            SettingSwitchRow("减少动画", "关闭主题渐变和聚焦动画", reduceAnimations, vm::setReduceAnimations)
                        }
                    }
                    item {
                        SettingsCard("搜索") {
                            Text("默认打开")
                            ChoiceButtons(listOf("tmdb" to "TMDb", "library" to "资料库"), searchDefaultTab, vm::setSearchDefaultTab)
                            Text("搜索语言")
                            ChoiceButtons(listOf("zh" to "中文", "ja" to "日本語", "en" to "English"), searchLanguage, vm::setSearchLanguage)
                        }
                    }
                }
                if (show("library") || show("appearance")) {
                    item {
                        SettingsCard("显示") {
                            SettingSwitchRow("隐藏搁置条目", "在「全部」中隐藏已搁置的动画", hideDropped, vm::setHideDropped)
                            FilledTonalButton(onClick = onOpenStats) { Text("查看资料库统计") }
                            SettingSwitchRow("横屏隐藏状态栏", "横屏浏览 CoverFlow 时全屏显示", hideLandscapeStatusBar, vm::setHideLandscapeStatusBar)
                        }
                    }
                }
                if (show("playback")) {
                    item {
                        SettingsCard("播出提醒") {
                            SettingSwitchRow("新集提醒", "按 TVmaze 时间提醒。只有日期时，每天 09:00 检查。", remindersEnabled) { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                }
                                vm.setReminders(enabled)
                            }
                            Text("提前多久提醒")
                            val times = listOf(0 to "开播时", 15 to "15 分钟", 30 to "30 分钟", 60 to "1 小时")
                            ChoiceButtons(times, reminderLeadMinutes, vm::setReminderLeadMinutes)
                            TextButton(onClick = {
                                leadDraft = reminderLeadMinutes.toString()
                                showLeadDialog = true
                            }) {
                                Text(if (times.any { it.first == reminderLeadMinutes }) "自定义提前时间" else "自定义 · 提前 $reminderLeadMinutes 分钟")
                            }
                            FilledTonalButton(onClick = vm::checkAiringNow) { Text("立即检查今天的播出") }
                        }
                    }
                }
                if (show("metadata")) {
                    item {
                        SettingsCard("TMDb 连接") {
                            SettingSwitchRow("使用 TMDb 代理", "直连不稳定时可开启", useTmdbProxy, vm::setUseTmdbProxy)
                            SettingAction("API 密钥", "更改密钥") { keyDraft = apiKey; showKeyDialog = true }
                        }
                    }
                    item {
                        SettingsCard("图片") {
                            SettingSwitchRow("自动预加载图片", "添加条目或导入备份时加载", autoPreloadImages, vm::setAutoPreloadImages)
                            SettingAction("只缓存海报与剧照", "预加载图片", vm::preloadImages)
                            SettingAction(cacheInfo ?: "图片缓存", "查看大小") {
                                scope.launch { cacheInfo = "已占用约 ${vm.imageCacheSizeMb()} MB" }
                            }
                            SettingAction("全部条目的元数据", "刷新信息", vm::refreshMetadata)
                        }
                    }
                    item {
                        SettingsCard("缓存与刷新") {
                            Text("元数据自动刷新")
                            ChoiceButtons(listOf(0 to "关闭", 1 to "1 天", 7 to "7 天", 30 to "30 天"),
                                metadataRefreshDays, vm::setMetadataRefreshDays)
                            Text("图片缓存上限")
                            ChoiceButtons(listOf(150, 250, 500).map { it to "$it MB" }, imageCacheLimitMb, vm::setImageCacheLimitMb)
                            Hint("更改上限后，重启应用生效。")
                            SettingSwitchRow("仅 Wi-Fi 预加载图片", "移动网络下不批量下载海报", preloadWifiOnly, vm::setPreloadWifiOnly)
                        }
                    }
                }
                if (show("smart")) {
                    item {
                        SettingsCard("AI 服务") {
                            Hint("支持 OpenAI 兼容接口和 Gemini。HTTP 会明文传输密钥，公网请使用 HTTPS。")
                            ChoiceButtons(listOf("openai" to "OpenAI 兼容", "gemini" to "Google Gemini"), aiProviderDraft) {
                                aiProviderDraft = it
                            }
                            val gemini = aiProviderDraft == "gemini"
                            OutlinedTextField(
                                value = aiBaseDraft, onValueChange = { aiBaseDraft = it },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("Base URL（留空使用默认值）") },
                                placeholder = { Text(if (gemini) "https://generativelanguage.googleapis.com/v1beta" else "https://api.openai.com/v1") },
                            )
                            OutlinedTextField(
                                value = aiKeyDraft, onValueChange = { aiKeyDraft = it },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                label = { Text("API Key") },
                            )
                            OutlinedTextField(
                                value = aiModelDraft, onValueChange = { aiModelDraft = it },
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("模型") },
                                placeholder = { Text(if (gemini) "gemini-2.5-flash" else "gpt-4o-mini") },
                            )
                            Button(onClick = { vm.saveAiSettings(aiProviderDraft, aiBaseDraft, aiKeyDraft, aiModelDraft) }) { Text("保存并测试") }
                            Hint(if (hasAicore) "已检测到 AICore，端侧 Gemini 还需机型支持 ML Kit GenAI。"
                                else "未检测到 AICore，无法使用 Gemini Nano。云端服务不受影响。")
                        }
                    }
                }
                if (show("sync")) {
                    item {
                        SettingsCard("从 iPhone 导入") {
                            Hint("在 iPhone 的 AniShelf 设置中打开「数据管理」，导出 JSON 并传到本机。")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { haptics.tick(); pickJson.launch(arrayOf("*/*")) }) { Text("选择 JSON") }
                                FilledTonalButton(onClick = vm::refreshMetadata) { Text("补全资料") }
                            }
                            Hint("资料库共 ${entries.size} 条，重复导入会更新已有条目。")
                        }
                    }
                    item {
                        SettingsCard("备份") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = { exportJson.launch("anishelf-backup.json") }) { Text("导出 JSON") }
                                TextButton(onClick = { showClearConfirm = true }) {
                                    Text("清空资料库", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            Hint("JSON 可导回 iOS 版，不含 TMDb 密钥。")
                        }
                    }
                }
                if (show("about")) {
                    item {
                        val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                        SettingsCard("AniShelf  $version") {
                            Hint("原项目 © Samuel He，采用 Apache License 2.0。本应用为个人自用的非官方安卓移植，与原作者无关。对外分发请改名并保留许可证与版权声明。")
                            Hint("This product uses the TMDB API but is not endorsed or certified by TMDB.")
                            Hint("评分、进度与笔记保存在本机。卸载会删除数据，请提前导出备份。")
                        }
                    }
                }
            }
        }
    }

    if (showKeyDialog) {
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            title = { Text("更改 TMDb API 密钥") },
            text = {
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("API Key") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showKeyDialog = false
                    vm.saveApiKey(keyDraft)
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showKeyDialog = false }) { Text("取消") }
            },
        )
    }

    if (showLeadDialog) {
        AlertDialog(
            onDismissRequest = { showLeadDialog = false },
            title = { Text("自定义提醒时间") },
            text = {
                OutlinedTextField(
                    value = leadDraft,
                    onValueChange = { leadDraft = it.filter { c -> c.isDigit() } },
                    label = { Text("开播前多少分钟（0–120）") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val minutes = leadDraft.toIntOrNull() ?: 15
                    vm.setReminderLeadMinutes(minutes.coerceIn(0, 120))
                    showLeadDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showLeadDialog = false }) { Text("取消") }
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空整个资料库？") },
            text = { Text("会删除本机所有条目和笔记，无法恢复。建议先导出 JSON 备份。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        vm.deleteAll()
                    },
                ) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
        Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SettingAction(label: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
        FilledTonalButton(onClick = onClick) { Text(action) }
    }
}
