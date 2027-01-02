package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.LocalDisplayClock
import dev.davidhua.anishelf.data.EntryEntity
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import dev.davidhua.anishelf.data.LibraryExportFormat
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.data.premiereSchedule
import dev.davidhua.anishelf.data.wantsAiringReminder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import dev.davidhua.anishelf.ui.theme.accentColors
import dev.davidhua.anishelf.ui.theme.accentNames
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Surface
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.ui.theme.PagePadding
import dev.davidhua.anishelf.ui.theme.PanelShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val languageOptions = listOf(
    "system" to "跟随系统",
    "zh-CN" to "中文",
    "en-US" to "English",
    "ja-JP" to "日本語",
)

enum class FirstRunStep(val section: String, val title: String) {
    Language("language", "语言"),
    Tmdb("apikey-legacy", "TMDb 密钥"),
    Ai("smart", "AI 密钥"),
    Backup("sync", "导入和备份"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    vm: LibraryViewModel,
    onBack: () -> Unit,
    section: String? = null,
    firstRunStep: FirstRunStep? = null,
    onSetupNext: () -> Unit = {},
    aboutTools: @Composable () -> Unit = {},
) {
    val activeSection = firstRunStep?.section ?: section
    val show = { key: String -> activeSection == null || activeSection == key }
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
    val watchRegion by vm.watchRegion.collectAsStateWithLifecycle()
    val episodeSpoilerProtection by vm.episodeSpoilerProtection.collectAsStateWithLifecycle()
    val defaultNewStatus by vm.defaultNewStatus.collectAsStateWithLifecycle()
    val defaultLibraryFilter by vm.defaultLibraryFilter.collectAsStateWithLifecycle()
    val airingTimeLookup by vm.airingTimeLookup.collectAsStateWithLifecycle()
    var removeReminder by remember { mutableStateOf<EntryEntity?>(null) }
    var clearReminders by rememberSaveable { mutableStateOf(false) }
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
    val showWeeklyAnimation by vm.showWeeklyAnimation.collectAsStateWithLifecycle()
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
    val context = LocalContext.current
    var notificationsAvailable by remember { mutableStateOf(androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        notificationsAvailable = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> notificationsAvailable = granted }
    val snackbar = remember { SnackbarHostState() }
    var keyDraft by remember(apiKey) { mutableStateOf(apiKey) }
    var aiProviderDraft by remember(aiProvider) { mutableStateOf(aiProvider) }
    var aiBaseDraft by remember(aiBaseUrl) { mutableStateOf(aiBaseUrl) }
    var aiKeyDraft by remember(aiKey) { mutableStateOf(aiKey) }
    var aiModelDraft by remember(aiModel) { mutableStateOf(aiModel) }
    val hasAicore = remember {
        runCatching {
            context.packageManager.getPackageInfo("com.google.android.aicore", 0)
            true
        }.getOrDefault(false)
    }
    var showClearConfirm by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    val pickLibrary = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            result.data?.data?.let(vm::importLibrary)
        }
    }
    val repairPlan by vm.repairPlan.collectAsStateWithLifecycle()
    val canUndoRepair by vm.canUndoRepair.collectAsStateWithLifecycle()
    var undoRepair by remember { mutableStateOf(false) }
    val pickRepair = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::previewRepair)
    }
    val pickProgress = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::previewProgress)
    }
    repairPlan?.let { plan ->
        RepairDialogs(vm, plan, busy != null)
    }
    if (undoRepair) {
        ConfirmAction(
            title = "撤销上次修复？",
            message = "将还原上次修复前的进度和资料，并移除该次补回的条目。受影响条目如有新改动，撤销会停止。",
            action = "撤销修复", enabled = busy == null,
            onDismiss = { undoRepair = false }, onConfirm = vm::undoRepair,
        )
    }
    var exportFormat by rememberSaveable { mutableStateOf(LibraryExportFormat.JsonFile) }
    val exportLibrary = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            result.data?.data?.let { vm.exportLibrary(it, exportFormat) }
        }
    }
    val launchExport: (LibraryExportFormat) -> Unit = { format ->
        exportFormat = format
        launchPicker(onFailure = { scope.launch { snackbar.showSnackbar("无法打开文件保存位置") } }) {
            exportLibrary.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                type = format.mime
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_TITLE, "AniShelf-${LocalDate.now()}.${format.extension}")
            })
        }
    }

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    val focusManager = LocalFocusManager.current
    val canGoBack = firstRunStep != FirstRunStep.Language && busy == null
    val goBack = {
        focusManager.clearFocus()
        onBack()
    }
    BackHandler(enabled = firstRunStep != null) {
        if (canGoBack) goBack()
    }
    val listState = rememberLazyListState()
    LaunchedEffect(firstRunStep) {
        if (firstRunStep != null) listState.scrollToItem(0)
    }
    val behavior = androidx.compose.material3.TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection).imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    if (firstRunStep == null) {
                        Text(settingsCategories.firstOrNull { it.key == section }?.title ?: "设置")
                    } else {
                        Column {
                            Text(
                                "AniShelf 初始设置 · ${firstRunStep.ordinal + 1}/${FirstRunStep.entries.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(firstRunStep.title)
                        }
                    }
                },
                scrollBehavior = behavior,
                navigationIcon = {
                    if (firstRunStep != FirstRunStep.Language) {
                        PageBackButton(onClick = goBack, enabled = canGoBack)
                    }
                },
            )
        },
        snackbarHost = { AppSnackbarHost(snackbar) },
        bottomBar = {
            if (firstRunStep != null) {
                val keyReady = apiKey.isNotBlank() && keyDraft.trim() == apiKey
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    FlowRow(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        when (firstRunStep) {
                            FirstRunStep.Tmdb -> {
                                if (!keyReady) {
                                    TextButton(onClick = {
                                        keyDraft = apiKey
                                        focusManager.clearFocus()
                                        onSetupNext()
                                    }, enabled = busy == null) { Text("暂时跳过") }
                                }
                                Button(onClick = {
                                    focusManager.clearFocus()
                                    if (keyReady) onSetupNext() else vm.saveApiKey(keyDraft, requireValidation = true)
                                }, enabled = busy == null && keyDraft.isNotBlank()) {
                                    Text(if (keyReady) "下一步" else "验证并保存")
                                }
                            }
                            FirstRunStep.Ai -> {
                                Button(onClick = {
                                    focusManager.clearFocus()
                                    if (aiKeyDraft.isNotBlank()) {
                                        vm.saveAiSettings(aiProviderDraft, aiBaseDraft, aiKeyDraft, aiModelDraft, test = false)
                                    }
                                    onSetupNext()
                                }, enabled = busy == null) {
                                    Text(if (aiKeyDraft.isBlank()) "暂时跳过" else "保存并继续")
                                }
                            }
                            FirstRunStep.Language, FirstRunStep.Backup -> {
                                Button(onClick = onSetupNext, enabled = busy == null) {
                                    Text(if (firstRunStep == FirstRunStep.Backup) "开始使用 AniShelf" else "下一步")
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (busy != null) {
                TaskProgress(busy.orEmpty())
                Text(
                    text = busy.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clearAndSetSemantics { },
                )
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = PagePadding, end = PagePadding, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (show("apikey-legacy")) {
                    item {
                        SettingsCard("TMDb API Key") {
                            if (firstRunStep != null) {
                                Hint("使用 TMDb 查找动画并获取海报、简介和分集信息。已有备份时，可以先跳过并导入。")
                            }
                            ApiKeyField(
                                value = keyDraft, onValueChange = { keyDraft = it },
                                enabled = busy == null, placeholder = "粘贴 v3 API Key",
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (firstRunStep == null) {
                                    Button(enabled = busy == null, onClick = { haptics.select(); vm.saveApiKey(keyDraft) }) { Text("保存并验证") }
                                }
                                TextButton(onClick = {
                                    runCatching { uriHandler.openUri("https://www.themoviedb.org/settings/api") }
                                        .onFailure { scope.launch { snackbar.showSnackbar("无法打开 TMDb，请检查浏览器") } }
                                }) { Text("去 TMDb 申请密钥") }
                            }
                            if (firstRunStep != null) {
                                if (apiKey.isNotBlank() && keyDraft.trim() == apiKey) Hint("TMDb 密钥已验证")
                                SettingSwitchRow("使用 TMDb 代理", "直连不稳定时可开启", useTmdbProxy, vm::setUseTmdbProxy)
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
                                FlowRow(Modifier.selectableGroup()) {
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
                            SettingSwitchRow(
                                "显示本周热门动画", "在 TMDb 搜索页未输入关键词时显示", showWeeklyAnimation,
                                vm::setShowWeeklyAnimation,
                            )
                        }
                    }
                }
                if (show("library")) {
                    item {
                        SettingsCard("分集记录") {
                            SettingSwitchRow(
                                "防剧透", "默认折叠未看分集的简介。",
                                episodeSpoilerProtection, vm::setEpisodeSpoilerProtection,
                            )
                        }
                    }
                    item {
                        SettingsCard("默认设置") {
                            SettingMenu(
                                "新条目默认状态", defaultNewStatus.label,
                                WatchStatus.entries.map { it to it.label },
                                isSelected = { it == defaultNewStatus },
                                onSelect = vm::setDefaultNewStatus,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingMenu(
                                "默认筛选",
                                LibraryFilter.entries.firstOrNull { it.name == defaultLibraryFilter }?.label ?: "全部",
                                LibraryFilter.entries.map { it.name to it.label },
                                isSelected = { it == defaultLibraryFilter },
                                onSelect = vm::setDefaultLibraryFilter,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingSwitchRow(
                                "隐藏中断条目", "选择「搁置」筛选时仍可查看。", hideDropped, vm::setHideDropped,
                            )
                        }
                    }
                }
                if (show("appearance")) {
                    item {
                        SettingsCard("横屏显示") {
                            SettingSwitchRow("横屏隐藏状态栏", "横屏浏览 CoverFlow 时全屏显示", hideLandscapeStatusBar, vm::setHideLandscapeStatusBar)
                        }
                    }
                }
                if (show("playback")) {
                    item {
                        SettingsCard("播出") {
                            SettingSwitchRow("播出时间", "查询符合条件的作品的具体播出时刻。", airingTimeLookup, vm::setAiringTimeLookup)
                        }
                    }
                    item {
                        SettingsCard("播出提醒") {
                            SettingSwitchRow("新集提醒", "接收即将播出的剧集通知。", remindersEnabled) { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                vm.setReminders(enabled)
                            }
                            if (remindersEnabled && !notificationsAvailable) {
                                Hint("已开启提醒偏好，但系统通知未开启。")
                                TextButton(onClick = {
                                    launchPicker(onFailure = {
                                        scope.launch { snackbar.showSnackbar("请在系统设置中开启 AniShelf 通知") }
                                    }) {
                                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                    }
                                }) { Text("打开通知设置") }
                            }
                            SettingMenu(
                                "默认提醒时间",
                                leadLabel(reminderLeadMinutes),
                                reminderLeadOptions.map { it to leadLabel(it) } + listOf(-1 to "自定义"),
                                isSelected = { option ->
                                    if (option == -1) reminderLeadMinutes !in reminderLeadOptions
                                    else option == reminderLeadMinutes
                                },
                            ) { minutes ->
                                if (minutes < 0) {
                                    leadDraft = reminderLeadMinutes.toString()
                                    showLeadDialog = true
                                } else vm.setReminderLeadMinutes(minutes)
                            }
                        }
                    }
                    item {
                        val today = LocalDate.now()
                        val tracked = remember(entries, today) {
                            entries.asSequence().filter { it.wantsAiringReminder() && it.animeType != "movie" }
                                .map { entry ->
                                    val next = entry.premiereSchedule(today).filter { it.date >= today }
                                        .filter { it.atMillis == null || it.atMillis > System.currentTimeMillis() }
                                        .minByOrNull { it.date }
                                    entry to next
                                }.filter { (entry, next) -> entry.airReminder || next != null }
                                .sortedWith(compareBy({ it.second?.date ?: LocalDate.MAX }, { it.first.displayTitle }))
                                .toList()
                        }
                        SettingsCard("提醒") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = vm::refreshReminders) { Text("刷新") }
                                TextButton(onClick = { clearReminders = true }, enabled = tracked.isNotEmpty()) { Text("全部移除") }
                            }
                            if (tracked.isEmpty()) Hint("暂无已追踪的播出提醒。")
                            tracked.forEachIndexed { index, (entry, next) ->
                                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.displayTitle, style = MaterialTheme.typography.bodyLarge)
                                        val date = next?.date
                                        val time = next?.atMillis?.let {
                                            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                                                .format(LocalDisplayClock.current.monthDay)
                                        }
                                        Hint(time ?: date?.format(DateTimeFormatter.ofPattern("M月d日")) ?: "暂无排期")
                                    }
                                    MenuValue(
                                        entry.airReminderLeadMinutes?.let(::leadLabel) ?: "默认",
                                        listOf(null to "使用默认设置") + reminderLeadOptions.map { it to leadLabel(it) },
                                        isSelected = { it == entry.airReminderLeadMinutes },
                                    ) { vm.setEntryReminderLead(entry.id, it) }
                                    IconButton(onClick = { removeReminder = entry }) {
                                        Icon(Icons.Outlined.NotificationsOff, "移除 ${entry.displayTitle} 的提醒")
                                    }
                                }
                            }
                        }
                    }
                }
                if (show("metadata")) {
                    item {
                        SettingsCard("观看与搜索") {
                            WatchRegionSetting(watchRegion, vm::setWatchRegion)
                        }
                    }
                    item {
                        SettingsCard("TMDb 连接") {
                            SettingSwitchRow("使用 TMDb 代理", "直连不稳定时可开启", useTmdbProxy, vm::setUseTmdbProxy)
                            SettingAction("API 密钥", "更改密钥", enabled = busy == null) { keyDraft = apiKey; showKeyDialog = true }
                        }
                    }
                    item {
                        SettingsCard("图片") {
                            SettingSwitchRow("自动预加载图片", "添加条目或导入备份时加载", autoPreloadImages, vm::setAutoPreloadImages)
                            SettingAction("只缓存海报与剧照", "预加载图片", enabled = busy == null, onClick = vm::preloadImages)
                            SettingAction(cacheInfo ?: "图片缓存", "查看大小") {
                                scope.launch { cacheInfo = "已占用约 ${vm.imageCacheSizeMb()} MB" }
                            }
                            SettingAction("全部条目的元数据", "刷新信息", enabled = busy == null, onClick = vm::refreshMetadata)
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
                            if (firstRunStep != null) Hint("为 AI 分类配置服务，也可以稍后在设置中添加。")
                            Hint("支持 OpenAI 兼容接口和 Gemini。HTTP 会明文传输密钥，公网请使用 HTTPS。")
                            ChoiceButtons(
                                choices = listOf("openai" to "OpenAI 兼容", "gemini" to "Google Gemini"),
                                selected = aiProviderDraft,
                                onSelect = { aiProviderDraft = it },
                                enabled = busy == null,
                            )
                            val gemini = aiProviderDraft == "gemini"
                            OutlinedTextField(
                                value = aiBaseDraft, onValueChange = { aiBaseDraft = it },
                                enabled = busy == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("Base URL（留空使用默认值）") },
                                placeholder = { Text(if (gemini) "https://generativelanguage.googleapis.com/v1beta" else "https://api.openai.com/v1") },
                            )
                            ApiKeyField(
                                value = aiKeyDraft, onValueChange = { aiKeyDraft = it },
                                enabled = busy == null,
                            )
                            OutlinedTextField(
                                value = aiModelDraft, onValueChange = { aiModelDraft = it },
                                enabled = busy == null,
                                modifier = Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("模型") },
                                placeholder = { Text(if (gemini) "gemini-2.5-flash" else "gpt-4o-mini") },
                            )
                            Button(
                                onClick = { vm.saveAiSettings(aiProviderDraft, aiBaseDraft, aiKeyDraft, aiModelDraft) },
                                enabled = busy == null && (firstRunStep == null || aiKeyDraft.isNotBlank()),
                            ) { Text("保存并测试") }
                            if (firstRunStep == null) {
                                Hint(if (hasAicore) "已检测到 AICore，端侧 Gemini 还需机型支持 ML Kit GenAI。"
                                    else "未检测到 AICore，无法使用 Gemini Nano。云端服务不受影响。")
                            }
                        }
                    }
                }
                if (show("sync")) {
                    item {
                        SettingsCard("Android 系统备份") {
                            Hint("由系统备份资料库、笔记和设置，可在重装或换机时恢复。Google 账号、备份时间和恢复均由 Android 管理。")
                            SettingAction("系统备份与换机", "打开设置") {
                                val opened = listOf(
                                    "com.android.settings.BACKUP_SETTINGS",
                                    Settings.ACTION_PRIVACY_SETTINGS,
                                    Settings.ACTION_SETTINGS,
                                ).any { action ->
                                    runCatching { context.startActivity(Intent(action).setPackage("com.android.settings")) }.isSuccess
                                }
                                if (!opened) scope.launch { snackbar.showSnackbar("请在系统设置中搜索「备份」") }
                            }
                        }
                    }
                    item {
                        SettingsCard("备份与恢复") {
                            if (firstRunStep == null && entries.isNotEmpty()) {
                                SettingAction("修复旧版单季", "选择原备份", enabled = busy == null) {
                                    launchPicker(onFailure = { scope.launch { snackbar.showSnackbar("无法打开文件选择器") } }) {
                                        pickRepair.launch(arrayOf("*/*"))
                                    }
                                }
                                Hint("选用最初的 Apple .mallib 或 iOS JSON 预览缺失单季。仅修复勾选项，保留现有笔记、收藏和分类。优先使用 .mallib 核对进度和日期。")
                                SettingAction("补回 iOS 分集进度", "选择原备份", enabled = busy == null) {
                                    launchPicker(onFailure = { scope.launch { snackbar.showSnackbar("无法打开文件选择器") } }) {
                                        pickProgress.launch(arrayOf("*/*"))
                                    }
                                }
                                Hint("优先使用原始 Apple .mallib。只补回备份中明确记录的分集进度，保留当前逐集标记。旧版 iOS JSON 没有分集进度。")
                                if (canUndoRepair) {
                                    SettingAction("撤销上次修复", "撤销", enabled = busy == null) { undoRepair = true }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            SettingAction("导入 Apple 的 .mallib 或 AniShelf JSON", "选择文件", enabled = busy == null) {
                                haptics.tick()
                                launchPicker(onFailure = { scope.launch { snackbar.showSnackbar("无法打开文件选择器") } }) {
                                    pickLibrary.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                        type = "*/*"
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                    })
                                }
                            }
                            Hint("系统找不到备份时，在文件管理器里长按文件，选择「分享 → 导入到 AniShelf」。")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingMenu(
                                "将资料库保存为文件",
                                "导出为",
                                LibraryExportFormat.entries.map { it to "${it.label} (.${it.extension})" },
                                enabled = busy == null,
                                onSelect = launchExport,
                            )
                            Hint("共 ${entries.size} 部。备份可保留安卓笔记插图，文件导出不含 API 密钥。")
                            if (firstRunStep == null) {
                                SettingAction("更新已导入条目的元数据", "补全资料", enabled = busy == null, onClick = vm::refreshMetadata)
                            }
                        }
                    }
                    if (firstRunStep == null) {
                        item {
                            SettingsCard("删除资料库内容") {
                                TextButton(onClick = { showClearConfirm = true }, enabled = busy == null && entries.isNotEmpty()) {
                                    Text("删除所有已保存动画", color = MaterialTheme.colorScheme.error)
                                }
                            }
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
                            aboutTools()
                        }
                    }
                }
            }
        }
    }

    if (showKeyDialog) {
        InputDialog(
            title = "更改 TMDb API 密钥",
            action = "保存",
            enabled = busy == null,
            onDismiss = { showKeyDialog = false },
            onConfirm = { vm.saveApiKey(keyDraft) },
        ) {
            ApiKeyField(keyDraft, { keyDraft = it }, enabled = busy == null)
        }
    }

    if (showLeadDialog) {
        val minutes = parseReminderMinutes(leadDraft)
        InputDialog(
            title = "自定义提醒时间",
            action = "保存",
            enabled = minutes != null,
            onDismiss = { showLeadDialog = false },
            onConfirm = { minutes?.let(vm::setReminderLeadMinutes) },
        ) {
            OutlinedTextField(
                value = leadDraft,
                onValueChange = { leadDraft = it },
                label = { Text("开播前多少分钟") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = minutes == null,
                supportingText = { Text(if (minutes == null) "请输入 0–120 的整数" else leadLabel(minutes)) },
                singleLine = true,
            )
        }
    }

    removeReminder?.let { entry ->
        RemoveReminderDialog(entry.displayTitle, onDismiss = { removeReminder = null }) {
            vm.removeReminder(entry.id)
        }
    }

    if (clearReminders) {
        ConfirmAction(
            title = "移除全部播出提醒？",
            message = "将移除已订阅作品的播出提醒和单独设置的提前时间。作品与观看进度会保留。需要时可重新订阅。",
            action = "全部移除",
            onDismiss = { clearReminders = false },
            enabled = busy == null,
            onConfirm = vm::clearReminders,
        )
    }

    if (showClearConfirm) {
        ConfirmAction(
            title = "删除所有已保存动画？",
            message = "将删除本机 ${entries.size} 部作品及其评分、观看进度、笔记和插图、分集收藏与提醒。分类文件夹会保留为空。只能从已有备份恢复。",
            action = "删除全部",
            onDismiss = { showClearConfirm = false },
            enabled = busy == null && entries.isNotEmpty(),
            onConfirm = vm::deleteAll,
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
        Surface(Modifier.fillMaxWidth(), PanelShape, MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(PagePadding), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun SettingAction(label: String, action: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
        FilledTonalButton(onClick = onClick, enabled = enabled) { Text(action) }
    }
}

internal fun parseReminderMinutes(input: String): Int? =
    input.takeIf { it.all(Char::isDigit) }?.toIntOrNull()?.takeIf { it in 0..120 }

private val reminderLeadOptions = listOf(0, 5, 15, 30, 60, 120)

private fun leadLabel(minutes: Int) = if (minutes == 0) "开播时" else "提前 ${minutes} 分钟"

@Composable
private fun <T> SettingMenu(
    label: String,
    value: String,
    options: List<Pair<T, String>>,
    isSelected: ((T) -> Boolean)? = null,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
        MenuValue(value, options, isSelected, enabled, onSelect)
    }
}

@Composable
private fun <T> MenuValue(
    value: String,
    options: List<Pair<T, String>>,
    isSelected: ((T) -> Boolean)? = null,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, enabled = enabled) {
            Text(value)
            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null)
        }
        AppMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (key, label) ->
                val choose = {
                    expanded = false
                    onSelect(key)
                }
                if (isSelected == null) {
                    DropdownMenuItem(text = { Text(label) }, onClick = choose)
                } else {
                    ChoiceMenuItem(label, isSelected(key), choose)
                }
            }
        }
    }
}
