package space.nicart.watchbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import space.nicart.watchbox.AppContainer
import space.nicart.watchbox.core.ui.LocalAnimatedVisibilityScope
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.LocalReduceMotion
import space.nicart.watchbox.core.ui.LocalSharedTransitionScope
import space.nicart.watchbox.core.ui.WbMotion
import space.nicart.watchbox.core.ui.usesShortReelsSection
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.AppSettings
import space.nicart.watchbox.data.local.DownloadEntry
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.extension.findRentaroSource
import space.nicart.watchbox.ui.browse.BrowseScreen
import space.nicart.watchbox.ui.browse.BrowseViewModel
import space.nicart.watchbox.ui.browse.ShortsExploreScreen
import space.nicart.watchbox.ui.browse.ShortsExploreViewModel
import space.nicart.watchbox.ui.browse.SourceListScreen
import space.nicart.watchbox.ui.browse.SourceListViewModel
import space.nicart.watchbox.ui.browse.TmdbExploreScreen
import space.nicart.watchbox.ui.browse.TmdbExploreViewModel
import space.nicart.watchbox.ui.detail.DetailScreen
import space.nicart.watchbox.ui.detail.DetailViewModel
import space.nicart.watchbox.ui.extensions.ExtensionsScreen
import space.nicart.watchbox.ui.extensions.ExtensionsViewModel
import space.nicart.watchbox.ui.home.CountryTrendingScreen
import space.nicart.watchbox.ui.home.CountryTrendingViewModel
import space.nicart.watchbox.ui.home.HomeScreen
import space.nicart.watchbox.ui.home.HomeViewModel
import space.nicart.watchbox.ui.home.TmdbHomeScreen
import space.nicart.watchbox.ui.home.TmdbHomeViewModel
import space.nicart.watchbox.ui.library.HistoryScreen
import space.nicart.watchbox.ui.library.LibraryScreen
import space.nicart.watchbox.ui.library.LibraryViewModel
import space.nicart.watchbox.ui.navigation.AppTab
import space.nicart.watchbox.ui.navigation.Routes
import space.nicart.watchbox.ui.navigation.WbNavigationBar
import space.nicart.watchbox.ui.navigation.WbNavigationRail
import space.nicart.watchbox.ui.navigation.appTabs
import space.nicart.watchbox.ui.navigation.backDestination
import space.nicart.watchbox.ui.navigation.extensionCollection
import space.nicart.watchbox.ui.navigation.phoneTabs
import space.nicart.watchbox.ui.navigation.rememberWbNavBarScrollState
import space.nicart.watchbox.ui.person.PersonDetailScreen
import space.nicart.watchbox.ui.person.PersonDetailViewModel
import space.nicart.watchbox.ui.studio.StudioDetailScreen
import space.nicart.watchbox.ui.studio.StudioDetailViewModel
import space.nicart.watchbox.ui.player.PlayerScreen
import space.nicart.watchbox.ui.player.PlayerViewModel
import space.nicart.watchbox.ui.player.subtitleStyle
import space.nicart.watchbox.ui.search.SearchScreen
import space.nicart.watchbox.ui.search.SearchViewModel
import space.nicart.watchbox.ui.settings.SettingsScreen
import space.nicart.watchbox.ui.settings.SettingsViewModel
import space.nicart.watchbox.ui.source.SourcePreferenceGroup
import space.nicart.watchbox.ui.source.SourceSettingsScreen
import space.nicart.watchbox.ui.source.readSourcePreferences
import space.nicart.watchbox.ui.startup.StartupLoadState
import space.nicart.watchbox.ui.startup.StartupSplashOverlay
import space.nicart.watchbox.ui.update.UpdatePromptDialog
import space.nicart.watchbox.ui.update.UpdatePromptState
import space.nicart.watchbox.ui.update.UpdatePromptViewModel

/**
 * Root navigation wrapped in [SharedTransitionLayout] for seamless poster-to-detail cinema morphs.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@UnstableApi
@Composable
fun WatchBoxApp(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    val updateViewModel: UpdatePromptViewModel = viewModel(
        factory = UpdatePromptViewModel.factory(
            store = container.store,
            checker = container.updateChecker,
            installer = container.updateInstaller,
        ),
    )
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    var startupDone by rememberSaveable { mutableStateOf(false) }
    var startupState by remember { mutableStateOf(StartupLoadState()) }

    // Measured root center of the middle Search FAB for circular screen unmask / shrink.
    var searchRevealOrigin by remember { mutableStateOf<Offset?>(null) }

    val openDownloadsCount by container.openDownloadsRequestCount.collectAsStateWithLifecycle()
    LaunchedEffect(openDownloadsCount) {
        if (openDownloadsCount > 0L) {
            navController.popBackStack(Routes.Tabs, inclusive = false)
        }
    }

    // Safety cap so the start-page packing overlay can never trap the app offline.
    LaunchedEffect(startupDone) {
        if (!startupDone) {
            delay(18_000L)
            startupState = startupState.copy(dataReady = true, allImagesLoaded = true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.wb.colors.background),
    ) {
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.Tabs,
                    enterTransition = {
                        fadeIn(tween(if (reduceMotion) 0 else WbMotion.STANDARD_MS))
                    },
                    exitTransition = {
                        fadeOut(tween(if (reduceMotion) 0 else WbMotion.EXIT_MS))
                    },
                    popEnterTransition = {
                        fadeIn(tween(if (reduceMotion) 0 else WbMotion.STANDARD_MS))
                    },
                    popExitTransition = {
                        fadeOut(tween(if (reduceMotion) 0 else WbMotion.EXIT_MS))
                    },
                ) {
                    composable<Routes.Tabs>(
                        exitTransition = {
                            if (!reduceMotion &&
                                searchRevealOrigin != null &&
                                targetState.destination.hasRoute<Routes.Search>()
                            ) {
                                // Keep the current tab visible beneath the expanding circular mask.
                                fadeOut(tween(SEARCH_REVEAL_ENTER_MS), targetAlpha = 0.99f)
                            } else {
                                fadeOut(tween(if (reduceMotion) 0 else WbMotion.EXIT_MS))
                            }
                        },
                        popEnterTransition = {
                            if (!reduceMotion &&
                                searchRevealOrigin != null &&
                                initialState.destination.hasRoute<Routes.Search>()
                            ) {
                                fadeIn(tween(SEARCH_REVEAL_EXIT_MS), initialAlpha = 0.99f)
                            } else {
                                fadeIn(tween(if (reduceMotion) 0 else WbMotion.STANDARD_MS))
                            }
                        },
                    ) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            TabShell(
                                container = container,
                                onOpenAnime = navController::openAnime,
                                onPlayAnime = navController::playAnime,
                                onResume = navController::openPlayer,
                                onOpenSearch = {
                                    searchRevealOrigin = null
                                    navController.navigate(Routes.Search())
                                },
                                onSearchFabClick = { origin ->
                                    searchRevealOrigin = if (origin != Offset.Unspecified) origin else Offset.Unspecified
                                    navController.navigate(Routes.Search())
                                },
                                onOpenPerson = { person, sourceId ->
                                    navController.navigate(
                                        Routes.Person(
                                            personId = person.id,
                                            name = person.name,
                                            role = person.role,
                                            profileUrl = person.profileUrl.orEmpty(),
                                            sourceId = sourceId,
                                        ),
                                    )
                                },
                                onOpenSettings = { navController.navigate(Routes.Settings) },
                                onOpenExtensions = { collection ->
                                    navController.navigate(Routes.Extensions(collection))
                                },
                                onOpenExtensionSettings = { extension ->
                                    navController.navigate(
                                        Routes.SourceSettings(extension.pkgName, extension.name),
                                    )
                                },
                                onOpenSource = { id, name ->
                                    navController.navigate(Routes.SourceBrowse(id, name))
                                },
                                onOpenCountryTrending = { sourceId, sourceName, countryCode ->
                                    navController.navigate(
                                        Routes.CountryTrending(
                                            sourceId = sourceId,
                                            sourceName = sourceName,
                                            initialCountryCode = countryCode,
                                        ),
                                    )
                                },
                                onPlayDownload = { entry ->
                                    navController.navigate(
                                        Routes.Player(
                                            sourceId = entry.sourceId,
                                            animeUrl = entry.animeUrl,
                                            episodeUrl = entry.episodeUrl,
                                            sourceName = entry.sourceName,
                                        ),
                                    )
                                },
                                onStartupStateChanged = { next ->
                                    if (!startupDone) startupState = next
                                },
                            )
                        }
                    }

                    composable<Routes.Detail>(
                        enterTransition = {
                            if (reduceMotion) fadeIn(tween(0))
                            else scaleIn(
                                initialScale = 0.96f,
                                animationSpec = WbMotion.defaultSpatial(),
                            ) + fadeIn(WbMotion.defaultEffects())
                        },
                        popExitTransition = {
                            if (reduceMotion) fadeOut(tween(0))
                            else scaleOut(
                                targetScale = 0.96f,
                                animationSpec = WbMotion.fastEffects(),
                            ) + fadeOut(WbMotion.fastEffects())
                        },
                    ) { entry ->
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            val route = entry.toRoute<Routes.Detail>()
                            val viewModel: DetailViewModel = viewModel(
                                key = "detail-${route.sourceId}-${route.animeUrl}",
                                factory = DetailViewModel.factory(
                                    repository = container.repository,
                                    store = container.store,
                                    countryResolver = container.countryResolver,
                                    downloads = container.downloadController,
                                    downloadStorage = container.downloadStorage,
                                    subtitleRepository = container.subtitleRepository,
                                    sourceId = route.sourceId,
                                    animeUrl = route.animeUrl,
                                    batchDownloads = container.batchDownloads,
                                ),
                            )
                            DetailScreen(
                                viewModel = viewModel,
                                onBack = navController::popBackStack,
                                extensionForSource = container.extensionManager::extensionForSource,
                                onOpenAnime = navController::openAnime,
                                onOpenPerson = { person ->
                                    navController.navigate(
                                        Routes.Person(
                                            personId = person.id,
                                            name = person.name,
                                            role = person.role,
                                            profileUrl = person.profileUrl.orEmpty(),
                                            sourceId = route.sourceId,
                                        ),
                                    )
                                },
                                onOpenStudio = { studio ->
                                    navController.navigate(
                                        Routes.Studio(
                                            studioId = studio.id,
                                            name = studio.name,
                                            logoUrl = studio.logoUrl.orEmpty(),
                                            sourceId = route.sourceId,
                                        ),
                                    )
                                },
                                onPlay = { episode, resumeMs ->
                                    navController.navigate(
                                        Routes.Player(
                                            sourceId = route.sourceId,
                                            animeUrl = route.animeUrl,
                                            episodeUrl = episode.url,
                                            resumeMs = resumeMs,
                                            sourceName = viewModel.uiState.value.detail?.sourceName.orEmpty(),
                                        ),
                                    )
                                },
                                autoPlay = route.autoPlay,
                            )
                        }
                    }

                    composable<Routes.Player> { entry ->
                        val route = entry.toRoute<Routes.Player>()
                        val viewModel: PlayerViewModel = viewModel(
                            key = "player-${route.sourceId}-${route.episodeUrl}",
                            factory = PlayerViewModel.factory(
                                repository = container.repository,
                                subtitles = container.subtitleRepository,
                                skips = container.skipRepository,
                                store = container.store,
                                downloadEngine = container.downloadEngine,
                                sourceId = route.sourceId,
                                animeUrl = route.animeUrl,
                                episodeUrl = route.episodeUrl,
                                resumeMs = route.resumeMs,
                                savedSourceName = route.sourceName,
                            ),
                        )
                        val playerSettings by container.store.settings
                            .collectAsStateWithLifecycle(initialValue = AppSettings())

                        PlayerScreen(
                            viewModel = viewModel,
                            castManager = container.castManager,
                            onBack = navController::popBackStack,
                            subtitleStyle = playerSettings.subtitleStyle(),
                            onSetSubtitleSize = { size ->
                                scope.launch { container.store.setSubtitleSize(size) }
                            },
                            onSetSubtitleBackground = { background ->
                                scope.launch { container.store.setSubtitleBackground(background) }
                            },
                            onSetSubtitleEdgeWidth = { width ->
                                scope.launch { container.store.setSubtitleEdgeWidth(width) }
                            },
                            onSetSubtitleColor = { color ->
                                scope.launch { container.store.setSubtitleTextColor(color) }
                            },
                        )
                    }

                    composable<Routes.Person> { entry ->
                        val route = entry.toRoute<Routes.Person>()
                        val viewModel: PersonDetailViewModel = viewModel(
                            key = "person-${route.personId}-${route.name}",
                            factory = PersonDetailViewModel.factory(
                                repository = container.repository,
                                personId = route.personId,
                                name = route.name,
                                role = route.role,
                                profileUrl = route.profileUrl,
                                preferredSourceId = route.sourceId,
                            ),
                        )
                        PersonDetailScreen(
                            viewModel = viewModel,
                            onBack = navController::popBackStack,
                            onOpenAnime = navController::openAnime,
                            onSearchTitle = { query ->
                                searchRevealOrigin = null
                                navController.navigate(Routes.Search(initialQuery = query))
                            },
                        )
                    }

                    composable<Routes.Studio> { entry ->
                        val route = entry.toRoute<Routes.Studio>()
                        val viewModel: StudioDetailViewModel = viewModel(
                            key = "studio-${route.studioId}-${route.name}",
                            factory = StudioDetailViewModel.factory(
                                repository = container.repository,
                                studioId = route.studioId,
                                name = route.name,
                                logoUrl = route.logoUrl,
                                preferredSourceId = route.sourceId,
                            ),
                        )
                        StudioDetailScreen(
                            viewModel = viewModel,
                            onBack = navController::popBackStack,
                            onOpenAnime = navController::openAnime,
                            onSearchTitle = { query ->
                                searchRevealOrigin = null
                                navController.navigate(Routes.Search(initialQuery = query))
                            },
                        )
                    }

                    composable<Routes.CountryTrending> { entry ->
                        val route = entry.toRoute<Routes.CountryTrending>()
                        val viewModel: CountryTrendingViewModel = viewModel(
                            key = "country-trending-${route.sourceId}-${route.initialCountryCode}",
                            factory = CountryTrendingViewModel.factory(
                                repository = container.repository,
                                countryResolver = container.countryResolver,
                                rentaroSourceId = route.sourceId,
                                rentaroSourceName = route.sourceName,
                                initialCountryCode = route.initialCountryCode,
                            ),
                        )
                        CountryTrendingScreen(
                            viewModel = viewModel,
                            onBack = navController::popBackStack,
                            onOpenAnime = navController::openAnime,
                        )
                    }

                    composable<Routes.Search>(
                        enterTransition = {
                            if (reduceMotion) {
                                fadeIn(tween(0))
                            } else if (searchRevealOrigin != null) {
                                // Keep Search fully opaque while the circular mask unmasks it.
                                fadeIn(tween(SEARCH_REVEAL_ENTER_MS), initialAlpha = 0.99f)
                            } else {
                                fadeIn(tween(WbMotion.STANDARD_MS))
                            }
                        },
                        popExitTransition = {
                            if (reduceMotion) {
                                fadeOut(tween(0))
                            } else if (searchRevealOrigin != null) {
                                fadeOut(tween(SEARCH_REVEAL_EXIT_MS), targetAlpha = 0.99f)
                            } else {
                                fadeOut(tween(WbMotion.EXIT_MS))
                            }
                        },
                    ) { entry ->
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            val route = entry.toRoute<Routes.Search>()
                            val viewModel: SearchViewModel = viewModel(
                                key = "search-route-${route.initialQuery}",
                                factory = SearchViewModel.factory(
                                    repository = container.repository,
                                    store = container.store,
                                    extensions = container.extensionManager,
                                    initialQuery = route.initialQuery,
                                ),
                            )
                            val revealOrigin = searchRevealOrigin
                            val revealProgress by transition.animateFloat(
                                transitionSpec = {
                                    when {
                                        EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible ->
                                            tween(SEARCH_REVEAL_ENTER_MS, easing = FastOutSlowInEasing)
                                        EnterExitState.Visible isTransitioningTo EnterExitState.PostExit ->
                                            tween(SEARCH_REVEAL_EXIT_MS, easing = FastOutSlowInEasing)
                                        else -> tween(0)
                                    }
                                },
                                label = "searchCircularReveal",
                            ) { state ->
                                if (state == EnterExitState.Visible) 1f else 0f
                            }
                            val revealModifier = if (!reduceMotion && revealOrigin != null && revealProgress < 0.999f) {
                                Modifier
                                    .fillMaxSize()
                                    .clip(CircularRevealShape(revealProgress, revealOrigin))
                                    .background(MaterialTheme.wb.colors.background)
                            } else {
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.wb.colors.background)
                            }
                            Box(modifier = revealModifier) {
                                SearchScreen(
                                    viewModel = viewModel,
                                    onOpenAnime = navController::openAnime,
                                    onOpenPerson = { person, sourceId ->
                                        navController.navigate(
                                            Routes.Person(
                                                personId = person.id,
                                                name = person.name,
                                                role = person.role,
                                                profileUrl = person.profileUrl.orEmpty(),
                                                sourceId = sourceId,
                                            ),
                                        )
                                    },
                                    onBack = navController::popBackStack,
                                )
                            }
                        }
                    }

                    composable<Routes.Settings> {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            val viewModel: SettingsViewModel = viewModel(
                                key = "settings-route",
                                factory = SettingsViewModel.factory(
                                    store = container.store,
                                    updateChecker = container.updateChecker,
                                    updateInstaller = container.updateInstaller,
                                    downloads = container.downloadController,
                                    downloadStorage = container.downloadStorage,
                                    cacheManager = container.cacheManager,
                                    extensionManager = container.extensionManager,
                                    currentVersion = space.nicart.watchbox.BuildConfig.VERSION_NAME,
                                ),
                            )
                            SettingsScreen(
                                viewModel = viewModel,
                                onOpenExtensions = { collection ->
                                    navController.navigate(Routes.Extensions(collection))
                                },
                                onOpenExtensionSettings = { extension ->
                                    navController.navigate(
                                        Routes.SourceSettings(extension.pkgName, extension.name),
                                    )
                                },
                                onBack = navController::popBackStack,
                            )
                        }
                    }

                    composable<Routes.SourceBrowse> { entry ->
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            val route = entry.toRoute<Routes.SourceBrowse>()
                            val viewModel: BrowseViewModel = viewModel(
                                key = "browse-${route.sourceId}",
                                factory = BrowseViewModel.factory(container.repository, route.sourceId),
                            )
                            val sourceIcon = remember(route.sourceId) {
                                container.extensionManager.installed.value
                                    .firstOrNull { ext -> ext.sources.any { it.id == route.sourceId } }
                                    ?.icon
                            }
                            BrowseScreen(
                                sourceName = route.sourceName,
                                sourceIcon = sourceIcon,
                                viewModel = viewModel,
                                supportsLatest = container.extensionManager
                                    .catalogueSourceById(route.sourceId)
                                    ?.let { runCatching { it.supportsLatest }.getOrDefault(false) }
                                    ?: false,
                                onBack = navController::popBackStack,
                                onOpenAnime = navController::openAnime,
                            )
                        }
                    }

                    composable<Routes.Extensions> { entry ->
                        val route = entry.toRoute<Routes.Extensions>()
                        val viewModel: ExtensionsViewModel = viewModel(
                            key = "extensions-${route.collection}",
                            factory = ExtensionsViewModel.factory(
                                container.extensionManager,
                                container.store,
                                route.collection,
                            ),
                        )
                        ExtensionsScreen(
                            viewModel = viewModel,
                            onBack = navController::popBackStack,
                            onOpenSettings = { extension ->
                                navController.navigate(
                                    Routes.SourceSettings(extension.pkgName, extension.name),
                                )
                            },
                        )
                    }

                    composable<Routes.SourceSettings> { entry ->
                        val route = entry.toRoute<Routes.SourceSettings>()
                        val context = LocalContext.current

                        val groups = remember(route.pkgName) {
                            container.extensionManager.installed.value
                                .firstOrNull { it.pkgName == route.pkgName }
                                ?.sources
                                ?.map { source ->
                                    SourcePreferenceGroup(
                                        sourceId = source.id,
                                        sourceName = source.name,
                                        preferences = readSourcePreferences(context, source),
                                    )
                                }
                                ?.filter { it.preferences.isNotEmpty() }
                                .orEmpty()
                        }

                        SourceSettingsScreen(
                            extensionName = route.extensionName,
                            groups = groups,
                            onBack = navController::popBackStack,
                        )
                    }
                }
            }
        }

        UpdatePromptDialog(
            state = updateState,
            onDownload = {
                (updateState as? UpdatePromptState.Available)
                    ?.let { updateViewModel.download(it.update) }
            },
            onSkip = {
                (updateState as? UpdatePromptState.Available)
                    ?.let { updateViewModel.skip(it.update) }
            },
            onDismiss = updateViewModel::dismiss,
        )

        if (!startupDone) {
            StartupSplashOverlay(
                state = startupState,
                onFinished = { startupDone = true },
            )
        }
    }
}

private const val SEARCH_REVEAL_ENTER_MS = 340
private const val SEARCH_REVEAL_EXIT_MS = 260

/**
 * Circular unmask clip shape that expands the Search screen directly out of the center Search
 * FAB on enter and shrinks it cleanly back into the FAB on Back.
 */
private class CircularRevealShape(
    private val progress: Float,
    private val origin: Offset,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (progress >= 0.999f) return Outline.Rectangle(size.toRect())
        val center = if (origin != Offset.Unspecified) {
            origin
        } else {
            Offset(size.width / 2f, (size.height - with(density) { 46.dp.toPx() }).coerceAtLeast(0f))
        }
        val startRadius = with(density) { 26.dp.toPx() }
        val maxRadius = hypot(
            maxOf(center.x, size.width - center.x),
            maxOf(center.y, size.height - center.y),
        ) * 1.04f
        val radius = (startRadius + (maxRadius - startRadius) * progress.coerceIn(0f, 1f))
            .coerceAtLeast(0f)
        val path = Path().apply {
            addOval(Rect(center = center, radius = radius))
        }
        return Outline.Generic(path)
    }
}

private fun NavHostController.openAnime(card: AnimeCard) {
    navigate(Routes.Detail(card.sourceId, card.url, card.title))
}

private fun NavHostController.playAnime(card: AnimeCard) {
    navigate(Routes.Detail(card.sourceId, card.url, card.title, autoPlay = true))
}

private fun NavHostController.openPlayer(entry: WatchHistoryEntry) {
    navigate(
        Routes.Player(
            sourceId = entry.sourceId,
            animeUrl = entry.animeUrl,
            episodeUrl = entry.episodeUrl,
            resumeMs = entry.positionMs,
            sourceName = entry.sourceName,
        ),
    )
}

@UnstableApi
@Composable
private fun TabShell(
    container: AppContainer,
    onOpenAnime: (AnimeCard) -> Unit,
    onResume: (WatchHistoryEntry) -> Unit,
    onOpenSearch: () -> Unit,
    onSearchFabClick: (Offset) -> Unit,
    onOpenPerson: (space.nicart.watchbox.data.remote.TmdbPerson, Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExtensions: (SourceCollection) -> Unit,
    onOpenExtensionSettings: (space.nicart.watchbox.extension.model.Extension.Installed) -> Unit,
    onOpenSource: (sourceId: Long, sourceName: String) -> Unit,
    onOpenCountryTrending: (sourceId: Long, sourceName: String, countryCode: String) -> Unit,
    onPlayAnime: (AnimeCard) -> Unit,
    onPlayDownload: (DownloadEntry) -> Unit,
    onStartupStateChanged: (StartupLoadState) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    val stateHolder = rememberSaveableStateHolder()
    val navScrollState = rememberWbNavBarScrollState()
    BackHandler(enabled = selectedTab.backDestination() != null) {
        selectedTab = selectedTab.backDestination() ?: AppTab.HOME
        navScrollState.reveal()
    }
    val metrics = LocalLayoutMetrics.current
    val separateShortReels = usesShortReelsSection(
        metrics.formFactor,
        LocalConfiguration.current.smallestScreenWidthDp,
    )
    val homeCollection = if (separateShortReels) SourceCollection.STANDARD else SourceCollection.ALL
    val tabs = if (metrics.usesNavRail) appTabs(showShortReels = separateShortReels) else phoneTabs()
    val openDownloadsSignal by container.openDownloadsRequestCount.collectAsStateWithLifecycle()
    LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0L) {
            selectedTab = AppTab.LIBRARY
        }
    }

    LaunchedEffect(tabs) {
        if (selectedTab !in tabs) selectedTab = AppTab.HOME
    }
    val extensionUpdateCounts by container.extensionManager.updateCounts
        .collectAsStateWithLifecycle()
    val installedExtensions by container.extensionManager.installed
        .collectAsStateWithLifecycle()
    val installedLoaded by container.extensionManager.installedLoaded
        .collectAsStateWithLifecycle()
    val appSettingsOrNull by container.store.settings
        .collectAsStateWithLifecycle(initialValue = null)
    val appSettings = appSettingsOrNull ?: AppSettings()
    val homeReadyToMount = appSettingsOrNull != null && installedLoaded
    val rentaroSource = remember(installedExtensions) { findRentaroSource(installedExtensions) }
    val openSettingsAction: () -> Unit = if (metrics.usesNavRail) {
        { selectedTab = AppTab.SETTINGS }
    } else {
        onOpenSettings
    }

    val openSaved: (WatchlistEntry) -> Unit = { entry ->
        onOpenAnime(
            AnimeCard(
                sourceId = entry.sourceId,
                url = entry.animeUrl,
                title = entry.title,
                posterUrl = entry.posterUrl,
                sourceName = entry.sourceName,
            ),
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val contentInset = if (metrics.usesNavRail) TABLET_RAIL_WIDTH else 0.dp

        Box(modifier = Modifier.fillMaxSize().padding(start = contentInset)) {
            stateHolder.SaveableStateProvider(selectedTab.name) {
                when (selectedTab) {
                    AppTab.HOME -> {
                        if (!homeReadyToMount) {
                            Box(Modifier.fillMaxSize())
                        } else if (appSettings.tmdbExclusiveHome && rentaroSource != null) {
                            val tmdbViewModel: TmdbHomeViewModel = viewModel(
                                key = "tmdb-home-${rentaroSource.sourceId}-$homeCollection",
                                factory = TmdbHomeViewModel.factory(
                                    repository = container.repository,
                                    extensions = container.extensionManager,
                                    store = container.store,
                                    countryResolver = container.countryResolver,
                                    homeCache = container.tmdbHomeCache,
                                    prefetchImages = container.prefetchImages,
                                    preloadImagesWithProgress = container.preloadImagesWithProgress,
                                    rentaroSourceId = rentaroSource.sourceId,
                                    rentaroSourceName = rentaroSource.sourceName,
                                    collection = homeCollection,
                                ),
                            )
                            TmdbHomeScreen(
                                viewModel = tmdbViewModel,
                                onOpenAnime = onOpenAnime,
                                onPlayAnime = onPlayAnime,
                                onResume = onResume,
                                onOpenSaved = openSaved,
                                onInstallExtensions = { onOpenExtensions(homeCollection) },
                                onOpenCountryTrending = { countryCode ->
                                    onOpenCountryTrending(
                                        rentaroSource.sourceId,
                                        rentaroSource.sourceName,
                                        countryCode,
                                    )
                                },
                                onOpenSearch = onOpenSearch,
                                extensionUpdateCount = extensionUpdateCounts.forCollection(homeCollection),
                                navScrollState = navScrollState,
                                onStartupStateChanged = onStartupStateChanged,
                            )
                        } else {
                            val viewModel: HomeViewModel = viewModel(
                                key = "home-$homeCollection",
                                factory = HomeViewModel.factory(
                                    repository = container.repository,
                                    extensions = container.extensionManager,
                                    store = container.store,
                                    collection = homeCollection,
                                    preloadImagesWithProgress = container.preloadImagesWithProgress,
                                ),
                            )
                            HomeScreen(
                                viewModel = viewModel,
                                onOpenAnime = onOpenAnime,
                                onPlayAnime = onPlayAnime,
                                onResume = onResume,
                                onOpenSaved = openSaved,
                                onBrowseSource = onOpenSource,
                                onInstallExtensions = { onOpenExtensions(homeCollection) },
                                onOpenSettings = openSettingsAction,
                                onOpenSearch = onOpenSearch,
                                onOpenShortReels = { selectedTab = AppTab.SHORT_REELS },
                                showShortReelsSection = !separateShortReels,
                                extensionUpdateCount = extensionUpdateCounts.forCollection(homeCollection),
                                navScrollState = navScrollState,
                                onStartupStateChanged = onStartupStateChanged,
                            )
                        }
                    }

                    AppTab.SEARCH -> {
                        val viewModel: SearchViewModel = viewModel(
                            key = "search",
                            factory = SearchViewModel.factory(
                                container.repository,
                                container.store,
                                container.extensionManager,
                            ),
                        )
                        SearchScreen(
                            viewModel = viewModel,
                            onOpenAnime = onOpenAnime,
                            onOpenPerson = onOpenPerson,
                        )
                    }

                    AppTab.BROWSE -> {
                        if (appSettings.tmdbExclusiveHome && rentaroSource != null) {
                            val exploreVm: TmdbExploreViewModel = viewModel(
                                key = "tmdb-explore-${rentaroSource.sourceId}",
                                factory = TmdbExploreViewModel.factory(
                                    repository = container.repository,
                                    store = container.store,
                                    prefetchImages = container.prefetchImages,
                                    rentaroSourceId = rentaroSource.sourceId,
                                    rentaroSourceName = rentaroSource.sourceName,
                                ),
                            )
                            TmdbExploreScreen(
                                viewModel = exploreVm,
                                onOpenAnime = onOpenAnime,
                                showShortsSwitch = true,
                                shortsContent = {
                                    val shortsVm: ShortsExploreViewModel = viewModel(
                                        key = "tmdb-shorts-explore",
                                        factory = ShortsExploreViewModel.factory(
                                            repository = container.repository,
                                            extensions = container.extensionManager,
                                            store = container.store,
                                            prefetchImages = container.prefetchImages,
                                        ),
                                    )
                                    ShortsExploreScreen(
                                        viewModel = shortsVm,
                                        onOpenAnime = onOpenAnime,
                                        onPlayAnime = onPlayAnime,
                                        onResume = onResume,
                                        onOpenSaved = openSaved,
                                        onOpenSource = onOpenSource,
                                        onOpenExtensions = { onOpenExtensions(SourceCollection.SHORT_REELS) },
                                        showHeader = false,
                                    )
                                },
                            )
                        } else {
                            val collection = selectedTab.extensionCollection(separateShortReels)
                            val context = LocalContext.current
                            val viewModel: SourceListViewModel = viewModel(
                                key = "sources-$collection",
                                factory = SourceListViewModel.factory(
                                    extensions = container.extensionManager,
                                    repository = container.repository,
                                    collection = collection,
                                    previewCacheDir = context.cacheDir.resolve(
                                        space.nicart.watchbox.core.system.AppCacheManager.SOURCE_PREVIEWS_DIR,
                                    ),
                                ),
                            )
                            SourceListScreen(
                                viewModel = viewModel,
                                onOpenSource = { onOpenSource(it.id, it.name) },
                                onOpenExtensions = { onOpenExtensions(collection) },
                                updateCount = extensionUpdateCounts.forCollection(collection),
                            )
                        }
                    }

                    AppTab.SHORT_REELS -> {
                        if (appSettings.tmdbExclusiveHome && rentaroSource != null) {
                            val shortsVm: ShortsExploreViewModel = viewModel(
                                key = "tmdb-shorts-explore",
                                factory = ShortsExploreViewModel.factory(
                                    repository = container.repository,
                                    extensions = container.extensionManager,
                                    store = container.store,
                                    prefetchImages = container.prefetchImages,
                                ),
                            )
                            ShortsExploreScreen(
                                viewModel = shortsVm,
                                onOpenAnime = onOpenAnime,
                                onPlayAnime = onPlayAnime,
                                onResume = onResume,
                                onOpenSaved = openSaved,
                                onOpenSource = onOpenSource,
                                onOpenExtensions = { onOpenExtensions(SourceCollection.SHORT_REELS) },
                                showHeader = true,
                            )
                        } else {
                            val collection = selectedTab.extensionCollection(separateShortReels)
                            val context = LocalContext.current
                            val viewModel: SourceListViewModel = viewModel(
                                key = "sources-$collection",
                                factory = SourceListViewModel.factory(
                                    extensions = container.extensionManager,
                                    repository = container.repository,
                                    collection = collection,
                                    previewCacheDir = context.cacheDir.resolve(
                                        space.nicart.watchbox.core.system.AppCacheManager.SOURCE_PREVIEWS_DIR,
                                    ),
                                ),
                            )
                            SourceListScreen(
                                viewModel = viewModel,
                                onOpenSource = { onOpenSource(it.id, it.name) },
                                onOpenExtensions = { onOpenExtensions(collection) },
                                updateCount = extensionUpdateCounts.forCollection(collection),
                            )
                        }
                    }

                    AppTab.HISTORY -> {
                        val viewModel: LibraryViewModel = viewModel(
                            key = "library",
                            factory = LibraryViewModel.factory(
                                store = container.store,
                                downloads = container.downloadController,
                                storage = container.downloadStorage,
                                repository = container.repository,
                            ),
                        )
                        HistoryScreen(
                            viewModel = viewModel,
                            onOpenAnime = onOpenAnime,
                            onResume = onResume,
                        )
                    }

                    AppTab.LIBRARY -> {
                        val viewModel: LibraryViewModel = viewModel(
                            key = "library",
                            factory = LibraryViewModel.factory(
                                store = container.store,
                                downloads = container.downloadController,
                                storage = container.downloadStorage,
                                repository = container.repository,
                            ),
                        )
                        LibraryScreen(
                            viewModel = viewModel,
                            onOpenAnime = onOpenAnime,
                            onResume = onResume,
                            onPlayDownload = onPlayDownload,
                            onOpenSettings = openSettingsAction,
                            onOpenHistory = { selectedTab = AppTab.HISTORY },
                            openDownloadsSignal = openDownloadsSignal,
                        )
                    }

                    AppTab.SETTINGS -> {
                        val viewModel: SettingsViewModel = viewModel(
                            key = "settings",
                            factory = SettingsViewModel.factory(
                                store = container.store,
                                updateChecker = container.updateChecker,
                                updateInstaller = container.updateInstaller,
                                downloads = container.downloadController,
                                downloadStorage = container.downloadStorage,
                                cacheManager = container.cacheManager,
                                extensionManager = container.extensionManager,
                                currentVersion = space.nicart.watchbox.BuildConfig.VERSION_NAME,
                            ),
                        )
                        SettingsScreen(
                            viewModel = viewModel,
                            onOpenExtensions = onOpenExtensions,
                            onOpenExtensionSettings = onOpenExtensionSettings,
                        )
                    }
                }
            }
        }

        if (metrics.usesNavRail) {
            WbNavigationRail(
                selected = selectedTab,
                onSelect = { selectedTab = it },
                expanded = true,
                updateCounts = extensionUpdateCounts,
                tabs = tabs,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        } else {
            WbNavigationBar(
                selected = selectedTab,
                onSelect = { tab ->
                    selectedTab = tab
                    navScrollState.reveal()
                },
                style = appSettings.navBarStyle,
                onOpenSearch = onOpenSearch,
                onSearchFabClick = onSearchFabClick,
                scrollState = navScrollState,
                updateCounts = extensionUpdateCounts,
                tabs = tabs,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

private val TABLET_RAIL_WIDTH = 220.dp
