package dev.davidhua.anishelf

import dev.davidhua.anishelf.ui.theme.contrastRatio
import dev.davidhua.anishelf.ui.LibraryBackdrop
import dev.davidhua.anishelf.ui.rememberLibraryBackdrop
import dev.davidhua.anishelf.ui.libraryGlass
import dev.davidhua.anishelf.ui.rememberTouchExploration
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import dev.davidhua.anishelf.ui.FloatingPageAction
import dev.davidhua.anishelf.ui.floatingSideOffset
import dev.davidhua.anishelf.ui.showFloatingTabLabel
import dev.davidhua.anishelf.ui.theme.ImmersiveMode
import androidx.core.net.toUri
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import dev.davidhua.anishelf.ui.SettingsHubScreen
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.davidhua.anishelf.ui.installVariantDestinations
import dev.davidhua.anishelf.ui.VariantAboutTools
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import dev.davidhua.anishelf.ui.CategoriesScreen
import dev.davidhua.anishelf.ui.CategoryDetailScreen
import dev.davidhua.anishelf.ui.CategoryDetailViewModel
import dev.davidhua.anishelf.ui.DetailViewModel
import dev.davidhua.anishelf.ui.EntryDetailScreen
import dev.davidhua.anishelf.ui.EpisodesScreen
import dev.davidhua.anishelf.ui.EpisodeDetailScreen
import dev.davidhua.anishelf.ui.EpisodeDetailViewModel
import dev.davidhua.anishelf.ui.LibraryScreen
import dev.davidhua.anishelf.ui.LibraryViewModel
import dev.davidhua.anishelf.ui.ScheduleScreen
import dev.davidhua.anishelf.widget.EXTRA_NOTE
import dev.davidhua.anishelf.widget.noteRoute
import dev.davidhua.anishelf.widget.EXTRA_SCHEDULE_EPISODE
import dev.davidhua.anishelf.widget.EXTRA_WATCH_SEASON
import dev.davidhua.anishelf.ui.SearchHubScreen
import dev.davidhua.anishelf.ui.SearchHubViewModel
import dev.davidhua.anishelf.ui.SettingsScreen
import dev.davidhua.anishelf.ui.FirstRunStep
import dev.davidhua.anishelf.ui.StatsScreen
import dev.davidhua.anishelf.ui.LibraryNotebookEntryScreen
import dev.davidhua.anishelf.ui.LibraryNotebookScreen
import dev.davidhua.anishelf.ui.theme.AniShelfTheme

class MainActivity : ComponentActivity() {
    private var widgetNote by mutableStateOf<String?>(null)
    private var widgetEpisode by mutableStateOf<String?>(null)
    private var widgetEntry by mutableStateOf(0L)
    private var widgetWatchSeason by mutableStateOf<Int?>(null)
    private var pendingShortcut by mutableStateOf<LauncherShortcut?>(null)
    private var shortcutDrawPending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetNote = (savedInstanceState ?: intent.extras)?.getString(EXTRA_NOTE)
        widgetEpisode = (savedInstanceState ?: intent.extras)?.getString(EXTRA_SCHEDULE_EPISODE)
        widgetEntry = (savedInstanceState ?: intent.extras)?.getLong("widgetEntry", 0L) ?: 0L
        widgetWatchSeason = (savedInstanceState ?: intent.extras)?.getInt(EXTRA_WATCH_SEASON, -1)?.takeIf { it >= 0 }
        val shortcutAction = if (savedInstanceState == null) {
            intent.action
        } else {
            savedInstanceState.getString("pendingLauncherShortcut")
        }
        pendingShortcut = LauncherShortcut.fromAction(shortcutAction)
        val container = (application as AniShelfApp).container
        if (pendingShortcut != null && !container.prefs.needsFirstRunSetup) {
            deferShortcutDraw()
        }
        enableEdgeToEdge()
        setContent {
            val mode by container.theme.mode.collectAsStateWithLifecycle()
            val accent by container.theme.accent.collectAsStateWithLifecycle()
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
            AniShelfTheme(
                mode = mode,
                accentIndex = accent,
                darkTheme = androidx.compose.foundation.isSystemInDarkTheme(),
                reducedMotion = reduceAnimations,
            ) {
                val scheme = MaterialTheme.colorScheme
                val darkStatusIcons = contrastRatio(scheme.surface, Color.Black) >= contrastRatio(scheme.surface, Color.White)
                val darkNavigationIcons = contrastRatio(scheme.background, Color.Black) >= contrastRatio(scheme.background, Color.White)
                androidx.compose.runtime.SideEffect {
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = darkStatusIcons
                        isAppearanceLightNavigationBars = darkNavigationIcons
                    }
                }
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
                                    if (pendingShortcut != null) deferShortcutDraw()
                                    needsSetup = false
                                } else {
                                    setupStep = next
                                }
                            },
                        )
                    } else {
                        AppRoot(
                            reduceAnimations = reduceAnimations,
                            shortcut = pendingShortcut,
                            widgetEntry = widgetEntry,
                            widgetNote = widgetNote,
                            widgetEpisode = widgetEpisode,
                            widgetWatchSeason = widgetWatchSeason,
                            onWidgetHandled = {
                                widgetEntry = 0L
                                widgetNote = null
                                widgetEpisode = null
                                widgetWatchSeason = null
                            },
                            onShortcutHandled = { pendingShortcut = null },
                            onShortcutContentReady = { shortcutDrawPending = false },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        widgetNote = intent.getStringExtra(EXTRA_NOTE)
        widgetEpisode = intent.getStringExtra(EXTRA_SCHEDULE_EPISODE)
        widgetEntry = intent.getLongExtra("widgetEntry", 0L)
        widgetWatchSeason = intent.getIntExtra(EXTRA_WATCH_SEASON, -1).takeIf { it >= 0 }
        val shortcut = LauncherShortcut.fromAction(intent.action) ?: return
        if (!(application as AniShelfApp).container.prefs.needsFirstRunSetup) {
            deferShortcutDraw()
        }
        pendingShortcut = shortcut
    }

    private fun deferShortcutDraw() {
        if (shortcutDrawPending) return
        shortcutDrawPending = true
        val decorView = window.decorView
        decorView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (shortcutDrawPending) return false
                decorView.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("widgetEntry", widgetEntry)
        outState.putString(EXTRA_NOTE, widgetNote)
        outState.putString(EXTRA_SCHEDULE_EPISODE, widgetEpisode)
        widgetWatchSeason?.let { outState.putInt(EXTRA_WATCH_SEASON, it) }
        outState.putString("pendingLauncherShortcut", pendingShortcut?.action)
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

private fun NavBackStackEntry.artworkEntryId(): Long? = when (destination.route) {
    "library-notebook/{entryId}" -> arguments?.getLong("entryId")
    "entry/{id}", "episodes/{id}?season={season}", "episode/{id}/{season}/{number}",
    "notebook/{id}/{season}/{number}?write={write}" -> arguments?.getLong("id")
    else -> null
}

private fun sharesArtwork(first: NavBackStackEntry, second: NavBackStackEntry): Boolean =
    first.artworkEntryId()?.let { it == second.artworkEntryId() } == true

private const val NotebookCrossfadeMillis = 240

private fun isDetailNotebookPair(first: NavBackStackEntry, second: NavBackStackEntry): Boolean =
    sharesArtwork(first, second) && setOf(first.destination.route, second.destination.route) ==
        setOf("entry/{id}", "library-notebook/{entryId}")

@Composable
private fun detailArtworkViewModel(nav: NavHostController, destination: NavBackStackEntry): DetailViewModel? {
    val detail = remember(destination) {
        destination.artworkEntryId()?.let { id ->
            runCatching { nav.getBackStackEntry("entry/$id") }.getOrNull()
        }
    } ?: return null
    return viewModel(viewModelStoreOwner = detail)
}

@Composable
private fun AppRoot(
    reduceAnimations: Boolean,
    widgetEntry: Long,
    widgetNote: String?,
    widgetEpisode: String?,
    widgetWatchSeason: Int?,
    onWidgetHandled: () -> Unit,
    shortcut: LauncherShortcut?,
    onShortcutHandled: () -> Unit,
    onShortcutContentReady: () -> Unit,
) {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val context = LocalContext.current
    var barVisible by remember { mutableStateOf(true) }
    var showNavHost by remember { mutableStateOf(shortcut == null) }
    var shortcutEntryId by remember { mutableStateOf<String?>(null) }
    val viewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)

    LaunchedEffect(route) { barVisible = true }
    val touchExploration = rememberTouchExploration()
    val showChrome = route in topLevelRoutes && !ImmersiveMode.hideChrome
    val sideOffset = floatingSideOffset()
    val libraryBackdrop = rememberLibraryBackdrop()
    val categoriesBackdrop = rememberLibraryBackdrop()
    val scheduleBackdrop = rememberLibraryBackdrop()
    val visibleBackdrop = when (route) {
        "library" -> libraryBackdrop
        "categories" -> categoriesBackdrop
        "schedule" -> scheduleBackdrop
        else -> null
    }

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

    val graph = remember(nav, context, libraryBackdrop, categoriesBackdrop, scheduleBackdrop) {
        nav.createGraph(startDestination = "library") {
            composable("library") {
                val vm: LibraryViewModel = viewModel()
                val openLibraryEntry: (Long) -> Unit = { id ->
                    val fromCoverFlow = dev.davidhua.anishelf.ui.theme.OrientationPolicy.coverFlowActive
                    nav.navigate("entry/$id")
                    nav.currentBackStackEntry?.savedStateHandle?.set("fromCoverFlow", fromCoverFlow)
                }
                LibraryScreen(
                    vm = vm,
                    onOpenEntry = openLibraryEntry,
                    onOpenSettings = { nav.navigate("settings") },
                    onScroll = { visible -> barVisible = visible },
                    onOpenNotebook = { nav.navigate("library-notebook") },
                    onOpenUrl = { url -> openExternal(context, url) },
                    onOpenPortraitEntry = openLibraryEntry,
                    backdrop = libraryBackdrop,
                )
            }

            composable("categories") {
                val vm: LibraryViewModel = viewModel()
                CategoriesScreen(
                    vm = vm,
                    onOpenCategory = { id -> nav.navigate("category/$id") },
                    backdrop = categoriesBackdrop,
                    onOpenSettings = { nav.navigate("settings") },
                )
            }

            composable(
                route = "schedule",
            ) { destination ->
                val state = destination.savedStateHandle
                val episode by state.getStateFlow<String?>(EXTRA_SCHEDULE_EPISODE, null)
                    .collectAsStateWithLifecycle()
                ScheduleScreen(
                    vm = viewModel(),
                    selectedKey = episode,
                    onSelectEpisode = { state[EXTRA_SCHEDULE_EPISODE] = it },
                    onBack = { nav.popBackStack() },
                    onOpenEntry = { id -> nav.navigate("entry/$id") },
                    showBack = false,
                    backdrop = scheduleBackdrop,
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
                    onOpenTmdbSettings = { nav.navigate("settings/metadata") },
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
                val detail = detailArtworkViewModel(nav, entry)
                val initialEntry = if (detail != null) {
                    val record by detail.entryRecord.collectAsStateWithLifecycle()
                    record?.value
                } else null
                LibraryNotebookEntryScreen(
                    vm = viewModel(),
                    onBack = { nav.popBackStack() },
                    onOpenNote = { season, number -> nav.navigate("notebook/$entryId/$season/$number") },
                    onOpenEpisode = { season, number -> nav.navigate("episode/$entryId/$season/$number") },
                    onWriteNote = { season, number ->
                        nav.navigate("notebook/$entryId/$season/$number?write=true") { launchSingleTop = true }
                    },
                    posterAccent = detail?.posterAccent,
                    initialEntry = initialEntry,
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
                    SettingsScreen(
                        vm = vm,
                        onBack = { nav.popBackStack() },
                        section = section,
                        aboutTools = { VariantAboutTools(nav) },
                    )
                }
            }

            composable("entry/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val vm: DetailViewModel = viewModel()
                val entryId = entry.arguments?.getLong("id") ?: 0L
                EntryDetailScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenEntry = { id -> nav.navigate("entry/$id") },
                    onOpenEpisode = { season, number -> nav.navigate("episode/$entryId/$season/$number") },
                    onOpenEpisodes = { season ->
                        nav.navigate("episodes/$entryId?season=${season ?: -1}") { launchSingleTop = true }
                    },
                    onOpenNotebook = { nav.navigate("library-notebook/$entryId") },
                    onOpenNote = { season, number -> nav.navigate("notebook/$entryId/$season/$number") },
                    onOpenUrl = { url -> openExternal(context, url) },
                    onOpenCategory = { id -> nav.navigate("category/$id") },
                )
            }

            composable(
                route = "episodes/{id}?season={season}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("season") { type = NavType.IntType; defaultValue = -1 },
                ),
            ) { episodes ->
                val id = requireNotNull(episodes.arguments).getLong("id")
                val season = episodes.arguments?.getInt("season")?.takeIf { it >= 0 }
                val detailEntry = remember(episodes) {
                    runCatching { nav.getBackStackEntry("entry/$id") }.getOrNull()
                }
                val vm: DetailViewModel = viewModel(viewModelStoreOwner = detailEntry ?: episodes)
                EpisodesScreen(
                    vm = vm,
                    initialSeason = season,
                    onBack = { nav.popBackStack() },
                    onOpenEpisode = { episodeSeason, number ->
                        nav.navigate("episode/$id/$episodeSeason/$number") { launchSingleTop = true }
                    },
                )
            }

            composable(
                route = "notebook/{id}/{season}/{number}?write={write}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("season") { type = NavType.IntType },
                    navArgument("number") { type = NavType.IntType },
                    navArgument("write") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { notebook ->
                val vm: dev.davidhua.anishelf.ui.NotebookViewModel = viewModel()
                dev.davidhua.anishelf.ui.NotebookScreen(
                    vm,
                    onDraftActive = { notebook.savedStateHandle["activeNotebookDraft"] = it },
                    onBack = { nav.popBackStack() },
                    onOpenEpisode = { season, number ->
                        val id = requireNotNull(notebook.arguments).getLong("id")
                        nav.navigate("episode/$id/$season/$number") { launchSingleTop = true }
                    },
                    posterAccent = detailArtworkViewModel(nav, notebook)?.posterAccent,
                )
            }

            composable(
                route = "episode/{id}/{season}/{number}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("season") { type = NavType.IntType },
                    navArgument("number") { type = NavType.IntType },
                ),
            ) { episode ->
                val id = requireNotNull(episode.arguments).getLong("id")
                val vm: EpisodeDetailViewModel = viewModel()
                EpisodeDetailScreen(
                    posterAccent = detailArtworkViewModel(nav, episode)?.posterAccent,
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenNotebook = { number ->
                        val entryId = vm.entry.value?.id
                        if (entryId != null) nav.navigate("notebook/$entryId/${vm.season}/$number")
                    },
                    onOpenSeasonEpisode = { season, number ->
                        nav.navigate("episode/$id/$season/$number") {
                            popUpTo(episode.destination.id) { inclusive = true }
                        }
                    },
                )
            }
            installVariantDestinations(nav)
        }
    }

    LaunchedEffect(shortcut) {
        if (shortcut != null) {
            if (!showNavHost) {
                // Prepare the library and shortcut back stack before mounting the first screen.
                nav.setViewModelStore(viewModelStoreOwner.viewModelStore)
                nav.graph = graph
            }
            // Resetting the stack would destroy the editor and its unsaved attachments.
            if (nav.currentBackStackEntry?.savedStateHandle?.get<Boolean>("activeNotebookDraft") == true) {
                showNavHost = true
                onShortcutHandled()
                android.widget.Toast.makeText(context, "请先保存或关闭当前笔记", android.widget.Toast.LENGTH_SHORT).show()
                return@LaunchedEffect
            }
            val previousId = nav.currentBackStackEntry?.id
            nav.navigateToShortcut(shortcut)
            if (nav.currentBackStackEntry?.id != previousId) {
                shortcutEntryId = nav.currentBackStackEntry?.id
            }
            showNavHost = true
            onShortcutHandled()
        }
    }

    if (!showNavHost) return

    LaunchedEffect(widgetEntry, widgetEpisode, widgetNote, widgetWatchSeason) {
        if (widgetNote != null) {
            val dao = (context.applicationContext as AniShelfApp).container.db.episodeNoteDao()
            val route = noteRoute(widgetNote, dao::hasNote)
            nav.navigate("library-notebook") { popUpTo("library") }
            if (route != null) nav.navigate(route)
            onWidgetHandled()
        } else if (widgetEpisode != null) {
            if (nav.currentDestination?.route != "schedule") {
                nav.navigate("schedule") { popUpTo("library") }
            }
            nav.currentBackStackEntry?.savedStateHandle?.set(EXTRA_SCHEDULE_EPISODE, widgetEpisode)
            onWidgetHandled()
        } else if (widgetEntry > 0) {
            val app = context.applicationContext as AniShelfApp
            if (app.container.repository.entry(widgetEntry) != null) {
                // Different IDs share the entry/{id} destination. Reusing its ViewModel
                // would retain the previous SavedStateHandle and show the first title.
                if (nav.currentDestination?.route != "entry/{id}" ||
                    nav.currentBackStackEntry?.arguments?.getLong("id") != widgetEntry
                ) {
                    nav.navigate("entry/$widgetEntry") { popUpTo("library") }
                }
                if (widgetWatchSeason != null) {
                    nav.navigate("episodes/$widgetEntry?season=$widgetWatchSeason") { launchSingleTop = true }
                }
            }
            onWidgetHandled()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = nav,
            graph = graph,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                when {
                    reduceAnimations || targetState.id == shortcutEntryId -> EnterTransition.None
                    isDetailNotebookPair(initialState, targetState) -> fadeIn(tween(NotebookCrossfadeMillis))
                    initialState.destination.route == "library" && targetState.destination.route == "entry/{id}" &&
                        dev.davidhua.anishelf.ui.theme.OrientationPolicy.coverFlowActive -> fadeIn(tween(320))
                    else -> slideIntoContainer(
                        AnimatedContentTransitionScope.SlideDirection.Left,
                        tween(300),
                    ) + if (sharesArtwork(initialState, targetState)) EnterTransition.None else fadeIn(tween(200))
                }
            },
            exitTransition = {
                when {
                    reduceAnimations || targetState.id == shortcutEntryId -> ExitTransition.None
                    isDetailNotebookPair(initialState, targetState) -> ExitTransition.KeepUntilTransitionsFinished
                    initialState.destination.route == "library" && targetState.destination.route == "entry/{id}" &&
                        dev.davidhua.anishelf.ui.theme.OrientationPolicy.coverFlowActive -> fadeOut(tween(320))
                    else -> slideOutOfContainer(
                        AnimatedContentTransitionScope.SlideDirection.Left,
                        tween(300),
                    ) + if (sharesArtwork(initialState, targetState)) ExitTransition.None else fadeOut(tween(200))
                }
            },
            popEnterTransition = {
                if (reduceAnimations || isDetailNotebookPair(initialState, targetState)) EnterTransition.None
                else if (targetState.destination.route == "library" &&
                    initialState.savedStateHandle.get<Boolean>("fromCoverFlow") == true
                ) fadeIn(tween(260))
                else slideIntoContainer(
                    AnimatedContentTransitionScope.SlideDirection.Right,
                    tween(300),
                ) + if (sharesArtwork(initialState, targetState)) EnterTransition.None else fadeIn(tween(200))
            },
            popExitTransition = {
                if (reduceAnimations) ExitTransition.None
                else if (isDetailNotebookPair(initialState, targetState)) fadeOut(tween(NotebookCrossfadeMillis))
                else if (targetState.destination.route == "library" &&
                    initialState.savedStateHandle.get<Boolean>("fromCoverFlow") == true
                ) fadeOut(tween(260))
                else slideOutOfContainer(
                    AnimatedContentTransitionScope.SlideDirection.Right,
                    tween(300),
                ) + if (sharesArtwork(initialState, targetState)) ExitTransition.None else fadeOut(tween(200))
            },
        )

        SideEffect {
            val currentEntry = nav.currentBackStackEntry
            if (shortcutEntryId != currentEntry?.id) shortcutEntryId = null
            if (shortcut == null && backStackEntry != null && backStackEntry == currentEntry) {
                onShortcutContentReady()
            }
        }

        val showTabs = showChrome && (route != "library" || barVisible || touchExploration)
        val openingFromShortcut = shortcutEntryId != null && backStackEntry?.id == shortcutEntryId
        FloatingTabBar(
            route = route,
            reducedMotion = reduceAnimations || openingFromShortcut,
            backdrop = visibleBackdrop,
            visible = showTabs,
            onSelect = nav::selectTab,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp),
        )
        if (showChrome) {
            FloatingPageAction(
                icon = Icons.Outlined.Search,
                label = "搜索",
                backdrop = visibleBackdrop,
                onClick = { nav.navigate("search") { launchSingleTop = true } },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                    .padding(end = 12.dp, bottom = sideOffset),
            )
        }
    }
}

private fun android.content.Context.tryOpen(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: android.content.ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

private fun openExternal(context: android.content.Context, url: String) {
    val uri = url.toUri()
    val opened = when (uri.scheme?.lowercase()) {
        "vidhub", "open-vidhub" -> openVidHub(context, uri)
        "bilibili" -> {
            val pili = Intent(Intent.ACTION_VIEW, uri).setPackage("com.example.piliplus")
            val client = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            val keyword = Uri.encode(uri.getQueryParameter("keyword").orEmpty())
            val fallback = "https://search.bilibili.com/all?keyword=$keyword".toUri()
            context.tryOpen(pili) || context.tryOpen(client) || context.tryOpen(Intent(Intent.ACTION_VIEW, fallback))
        }
        else -> context.tryOpen(Intent(Intent.ACTION_VIEW, uri))
    }
    if (!opened) {
        android.widget.Toast.makeText(context, "无法打开链接，请检查可用的应用或浏览器", android.widget.Toast.LENGTH_SHORT).show()
    }
}

// VidHub has no public title-search route. Keep the existing clipboard handoff.
private fun openVidHub(context: android.content.Context, uri: Uri): Boolean {
    val keyword = uri.getQueryParameter("keyword").orEmpty()
    val copied = keyword.isNotBlank() && runCatching {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        checkNotNull(clipboard).setPrimaryClip(android.content.ClipData.newPlainText("AniShelf", keyword))
    }.isSuccess
    val launch = context.packageManager.getLaunchIntentForPackage("com.oumi.utility.media.hub")
        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val opened = (launch != null && context.tryOpen(launch)) ||
        listOf("open-vidhub://x-callback-url/open", "vidhub://").any { candidate ->
            context.tryOpen(Intent(Intent.ACTION_VIEW, candidate.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        }
    if (!opened) {
        return context.tryOpen(Intent(Intent.ACTION_VIEW, "https://okaapps.com/product/1659622164".toUri()))
    }
    val message = when {
        copied -> "已复制「$keyword」，可在 VidHub 里搜索"
        keyword.isNotBlank() -> "未能复制标题，请在 VidHub 中手动输入"
        else -> "已打开 VidHub"
    }
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
    return true
}

@Composable
internal fun FloatingTabBar(
    route: String?,
    visible: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean,
    backdrop: LibraryBackdrop?,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reducedMotion) EnterTransition.None else slideInVertically(tween(240)) { it + 40 } + fadeIn(tween(180)),
        exit = if (reducedMotion) ExitTransition.None else slideOutVertically(tween(200)) { it + 40 } + fadeOut(tween(120)),
    ) {
        val shape = RoundedCornerShape(30.dp)
        val tint = MaterialTheme.colorScheme.surface
        Surface(
            shape = shape,
            color = if (backdrop != null) Color.Transparent else tint,
            shadowElevation = 2.dp,
        ) {
            val glass = if (backdrop != null) Modifier.libraryGlass(backdrop, tint, opacity = 0.72f) else Modifier
            Row(
                modifier = glass.selectableGroup().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tabs.forEach { tab ->
                    val selected = route == tab.route
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else Color.Transparent,
                            )
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .selectable(selected, role = Role.Tab) { onSelect(tab.route) }
                            .semantics { contentDescription = tab.label }
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = when {
                                selected -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp),
                        )
                        if (selected && showFloatingTabLabel()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                modifier = Modifier.clearAndSetSemantics { },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
