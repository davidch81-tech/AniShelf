package dev.davidhua.anishelf

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import dev.davidhua.anishelf.ui.SettingsHubScreen
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.davidhua.anishelf.ui.CategoriesScreen
import dev.davidhua.anishelf.ui.CategoryDetailScreen
import dev.davidhua.anishelf.ui.CategoryDetailViewModel
import dev.davidhua.anishelf.ui.DetailViewModel
import dev.davidhua.anishelf.ui.EntryDetailScreen
import dev.davidhua.anishelf.ui.EpisodeDetailScreen
import dev.davidhua.anishelf.ui.EpisodeDetailViewModel
import dev.davidhua.anishelf.ui.LibraryScreen
import dev.davidhua.anishelf.ui.LibraryViewModel
import dev.davidhua.anishelf.ui.ScheduleScreen
import dev.davidhua.anishelf.ui.SearchHubScreen
import dev.davidhua.anishelf.ui.SearchHubViewModel
import dev.davidhua.anishelf.ui.SettingsScreen
import dev.davidhua.anishelf.ui.FirstRunStep
import dev.davidhua.anishelf.ui.StatsScreen
import dev.davidhua.anishelf.ui.LibraryNotebookEntryScreen
import dev.davidhua.anishelf.ui.LibraryNotebookScreen
import dev.davidhua.anishelf.ui.theme.AniShelfTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val container = (application as AniShelfApp).container
            val mode by container.theme.mode.collectAsStateWithLifecycle()
            val accent by container.theme.accent.collectAsStateWithLifecycle()
            val forceDark = dev.davidhua.anishelf.ui.theme.ImmersiveMode.forceDark
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    // 深色主题下所有页面都用浅色状态栏图标（之前只看 CoverFlow 的 forceDark，分类/概况会是黑图标）
    val darkChrome = forceDark || systemDark
            val hideLandscapeStatusBar by container.hideLandscapeStatusBar.collectAsStateWithLifecycle()
            val reduceAnimations by container.reduceAnimations.collectAsStateWithLifecycle()
            val landscapeNow = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE
            androidx.compose.runtime.LaunchedEffect(landscapeNow, hideLandscapeStatusBar) {
                val activity = this@MainActivity
                val controller = androidx.core.view.WindowCompat.getInsetsController(
                    activity.window,
                    activity.window.decorView,
                )
                if (landscapeNow && hideLandscapeStatusBar) {
                    controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                } else {
                    controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                }
            }
            androidx.compose.runtime.SideEffect {
                val window = (this as? android.app.Activity)?.window
                if (window != null) {
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                        .isAppearanceLightStatusBars = !darkChrome
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                        .isAppearanceLightNavigationBars = !darkChrome
                }
            }
            AniShelfTheme(
                mode = mode,
                accentIndex = accent,
                darkTheme = forceDark || androidx.compose.foundation.isSystemInDarkTheme(),
                reducedMotion = reduceAnimations,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    var setupStep by rememberSaveable { mutableStateOf(FirstRunStep.Language) }
                    var needsSetup by remember { mutableStateOf(container.prefs.needsFirstRunSetup) }
                    if (needsSetup) {
                        SettingsScreen(
                            vm = viewModel(key = "first-run"),
                            onBack = { setupStep = FirstRunStep.entries[setupStep.ordinal - 1] },
                            firstRunStep = setupStep,
                            onSetupNext = {
                                val next = FirstRunStep.entries.getOrNull(setupStep.ordinal + 1)
                                if (next == null) {
                                    container.prefs.finishFirstRunSetup()
                                    needsSetup = false
                                } else {
                                    setupStep = next
                                }
                            },
                        )
                    } else {
                        AppRoot()
                    }
                }
            }
        }
    }
}

private data class TabSpec(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val tabs = listOf(
    TabSpec("library", "资料库", Icons.AutoMirrored.Outlined.MenuBook),
    TabSpec("categories", "分类", Icons.Outlined.Category),
    TabSpec("schedule", "时间表", Icons.Outlined.CalendarMonth),
)

private val topLevelRoutes = tabs.map { it.route }.toSet()

@Composable
private fun AppRoot() {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val context = LocalContext.current
    var barVisible by remember { mutableStateOf(true) }
    val forceDark = dev.davidhua.anishelf.ui.theme.ImmersiveMode.forceDark
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    // 深色主题下所有页面都用浅色状态栏图标（之前只看 CoverFlow 的 forceDark，分类/概况会是黑图标）
    val darkChrome = forceDark || systemDark
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(route) { barVisible = true }

    // 只允许资料库的 CoverFlow 横屏，其它页面锁定竖屏
    LaunchedEffect(route, dev.davidhua.anishelf.ui.theme.OrientationPolicy.coverFlowActive) {
        // 让进入/退出详情页的转场动画先播完，再切换方向，避免动画被配置变更打断
        kotlinx.coroutines.delay(300)
        val activity = context as? android.app.Activity
        val allowLandscape = route == "library" &&
            dev.davidhua.anishelf.ui.theme.OrientationPolicy.coverFlowActive
        activity?.requestedOrientation = if (allowLandscape) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = nav,
            startDestination = "library",
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                slideIntoContainer(
                    AnimatedContentTransitionScope.SlideDirection.Left,
                    tween(300),
                ) + fadeIn(tween(200))
            },
            exitTransition = {
                slideOutOfContainer(
                    AnimatedContentTransitionScope.SlideDirection.Left,
                    tween(300),
                ) + fadeOut(tween(200))
            },
            popEnterTransition = {
                slideIntoContainer(
                    AnimatedContentTransitionScope.SlideDirection.Right,
                    tween(300),
                ) + fadeIn(tween(200))
            },
            popExitTransition = {
                slideOutOfContainer(
                    AnimatedContentTransitionScope.SlideDirection.Right,
                    tween(300),
                ) + fadeOut(tween(200))
            },
        ) {
            composable("library") {
                val vm: LibraryViewModel = viewModel()
                LibraryScreen(
                    vm = vm,
                    onOpenEntry = { id -> nav.navigate("entry/$id") },
                    onOpenSettings = { nav.navigate("settings") },
                    onScroll = { visible -> barVisible = visible },
                    onOpenNotebook = { nav.navigate("library-notebook") },
                    onOpenUrl = { url -> openExternal(context, url) },
                    onOpenPortraitEntry = { id -> nav.navigate("entry/$id") },
                )
            }

            composable("categories") {
                val vm: LibraryViewModel = viewModel()
                CategoriesScreen(
                    vm = vm,
                    onOpenCategory = { id -> nav.navigate("category/$id") },
                    onOpenSettings = { nav.navigate("settings") },
                )
            }

            composable(
                route = "schedule",
            ) {
                ScheduleScreen(
                    vm = viewModel(),
                    onBack = { nav.popBackStack() },
                    onOpenEntry = { id -> nav.navigate("entry/$id") },
                    showBack = false,
                )
            }

            composable(
                route = "category/{categoryId}",
                arguments = listOf(navArgument("categoryId") { type = NavType.LongType }),
            ) {
                val vm: CategoryDetailViewModel = viewModel()
                CategoryDetailScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenEntry = { id -> nav.navigate("entry/$id") },
                )
            }

            composable("search") {
                val vm: SearchHubViewModel = viewModel()
                SearchHubScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenEntry = { id -> nav.navigate("entry/$id") },
                    onAdded = { id ->
                        nav.navigate("entry/$id") {
                            popUpTo("search") { inclusive = false }
                        }
                    },
                )
            }

            composable("library-notebook") {
                LibraryNotebookScreen(
                    vm = viewModel(),
                    onBack = { nav.popBackStack() },
                    onOpenEntry = { id -> nav.navigate("library-notebook/$id") },
                    onOpenNote = { id, season, number -> nav.navigate("notebook/$id/$season/$number") },
                )
            }

            composable(
                route = "library-notebook/{entryId}",
                arguments = listOf(navArgument("entryId") { type = NavType.LongType }),
            ) { entry ->
                val entryId = entry.arguments?.getLong("entryId") ?: 0L
                LibraryNotebookEntryScreen(
                    vm = viewModel(),
                    onBack = { nav.popBackStack() },
                    onOpenNote = { season, number -> nav.navigate("notebook/$entryId/$season/$number") },
                    onWriteNote = { nav.navigate("notebook/$entryId/1/0") },
                )
            }

            composable("settings") {
                SettingsHubScreen(
                    onBack = { nav.popBackStack() },
                    onOpenSection = { key -> nav.navigate("settings/$key") },
                )
            }

            composable(
                route = "settings/{section}",
                arguments = listOf(navArgument("section") { type = NavType.StringType }),
            ) { backStackEntry ->
                val vm: LibraryViewModel = viewModel()
                val section = backStackEntry.arguments?.getString("section")
                if (section == "overview") {
                    StatsScreen(vm = vm, onBack = { nav.popBackStack() })
                } else {
                    SettingsScreen(vm = vm, onBack = { nav.popBackStack() }, section = section)
                }
            }

            composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val vm: DetailViewModel = viewModel()
                val entryId = entry.arguments?.getLong("id") ?: 0L
                val reopenEpisodes by entry.savedStateHandle
                    .getStateFlow("reopenEpisodes", false)
                    .collectAsStateWithLifecycle()
                EntryDetailScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenEntry = { id -> nav.navigate("entry/$id") },
                    onOpenEpisode = { season, number ->
                        entry.savedStateHandle["reopenEpisodes"] = true
                        nav.navigate("episode/$entryId/$season/$number")
                    },
                    onOpenNotebook = { season, number -> nav.navigate("notebook/$entryId/$season/$number") },
                    onOpenUrl = { url -> openExternal(context, url) },
                    onOpenCategory = { id -> nav.navigate("category/$id") },
                    reopenEpisodes = reopenEpisodes,
                    onReopenConsumed = { entry.savedStateHandle["reopenEpisodes"] = false },
                )
            }

            composable(
                route = "notebook/{id}/{season}/{number}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("season") { type = NavType.IntType },
                    navArgument("number") { type = NavType.IntType },
                ),
            ) {
                val vm: dev.davidhua.anishelf.ui.NotebookViewModel = viewModel()
                dev.davidhua.anishelf.ui.NotebookScreen(vm, onBack = { nav.popBackStack() })
            }

            composable(
                route = "episode/{id}/{season}/{number}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("season") { type = NavType.IntType },
                    navArgument("number") { type = NavType.IntType },
                ),
            ) {
                val vm: EpisodeDetailViewModel = viewModel()
                EpisodeDetailScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenNotebook = { number ->
                        val id = vm.entry.value?.id
                        if (id != null) nav.navigate("notebook/$id/${vm.season}/$number")
                    },
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 10.dp)
                .fillMaxSize(),
        ) {
            FloatingTabBar(
                route = route,
                dark = forceDark,
                visible = route in topLevelRoutes && barVisible &&
                    !dev.davidhua.anishelf.ui.theme.ImmersiveMode.hideChrome,
                onSelect = { target ->
                    nav.navigate(target) {
                        popUpTo("library") { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            AnimatedVisibility(
                visible = route in topLevelRoutes &&
                    !dev.davidhua.anishelf.ui.theme.ImmersiveMode.hideChrome,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                enter = slideInVertically(tween(240)) { it + 40 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(200)) { it + 40 } + fadeOut(tween(120)),
            ) {
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = if (forceDark) Color(0xFF1D1B19) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier.clickable { nav.navigate("search") },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "搜索",
                            tint = if (forceDark) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Google 相册风格的浮动 Tab：默认只有图标，选中项展开文字。 */
/**
 * 打开外部链接。B 站链接优先交给已安装的 PiliPlus（包名固定），
 * 没有客户端时才回退浏览器。菜单里仍叫「Bilibili」。
 */
private fun openExternal(context: android.content.Context, url: String) {
    if (url.startsWith("vidhub://", ignoreCase = true) || url.startsWith("open-vidhub://", ignoreCase = true)) {
        openVidHub(context, url)
        return
    }
    if (url.startsWith("bilibili://", ignoreCase = true)) {
        val pm = context.packageManager
        val uri = Uri.parse(url)
        // 1) 明确交给 PiliPlus
        val pili = Intent(Intent.ACTION_VIEW, uri).setPackage("com.example.piliplus")
        if (pili.resolveActivity(pm) != null) {
            runCatching { context.startActivity(pili) }
            return
        }
        // 2) 其它已安装的 B 站客户端（官方 / 第三方）
        val anyClient = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        if (anyClient.resolveActivity(pm) != null) {
            runCatching { context.startActivity(anyClient) }
            return
        }
        // 3) 没有客户端：浏览器搜索
        val keyword = uri.getQueryParameter("keyword").orEmpty()
        val fallback = "https://search.bilibili.com/all?keyword=" + java.net.URLEncoder.encode(keyword, "UTF-8")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallback))) }
        return
    }
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/**
 * VidHub：安卓包名固定；它没有公开的「按标题搜索」深链，所以把标题写进剪贴板，
 * 再一步打开 App（没装则去官网）。菜单文案仍然是 VidHub。
 */
private fun openVidHub(context: android.content.Context, url: String) {
    val keyword = runCatching { Uri.parse(url).getQueryParameter("keyword") }.getOrNull().orEmpty()
    if (keyword.isNotBlank()) {
        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("AniShelf", keyword))
    }
    val pm = context.packageManager
    // 1) 安卓版 VidHub
    val launch = pm.getLaunchIntentForPackage("com.oumi.utility.media.hub")
        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (launch != null) {
        runCatching { context.startActivity(launch) }
        android.widget.Toast.makeText(
            context,
            if (keyword.isNotBlank()) "已复制「$keyword」，可在 VidHub 里搜索" else "已打开 VidHub",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
        return
    }
    // 2) 其它平台客户端注册过的 scheme
    for (candidate in listOf(
        "open-vidhub://x-callback-url/open",
        "vidhub://",
    )) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(candidate)).addCategory(Intent.CATEGORY_BROWSABLE)
        if (intent.resolveActivity(pm) != null) {
            runCatching { context.startActivity(intent) }
            return
        }
    }
    // 3) 没装：去官网
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://okaapps.com/product/1659622164")),
        )
    }
}

@Composable
private fun FloatingTabBar(
    route: String?,
    visible: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(tween(240)) { it + 40 } + fadeIn(tween(180)),
        exit = slideOutVertically(tween(200)) { it + 40 } + fadeOut(tween(120)),
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = if (dark) Color(0xFF1D1B19) else MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 10.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tabs.forEach { tab ->
                    val selected = route == tab.route
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                when {
                                    selected && dark -> Color.White.copy(alpha = 0.16f)
                                    selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    dark -> Color(0xFF1D1B19)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            )
                            .clickable { onSelect(tab.route) }
                            .padding(horizontal = if (selected) 14.dp else 12.dp, vertical = 10.dp)
                            .animateContentSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = when {
                                selected && dark -> Color.White
                                selected -> MaterialTheme.colorScheme.primary
                                dark -> Color.White.copy(alpha = 0.65f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp),
                        )
                        if (selected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (dark) Color.White else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
