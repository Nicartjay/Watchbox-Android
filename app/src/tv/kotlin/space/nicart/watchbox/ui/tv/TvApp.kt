package space.nicart.watchbox.ui.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import space.nicart.watchbox.AppContainer
import space.nicart.watchbox.data.local.AppSettings
import space.nicart.watchbox.data.local.WatchHistoryEntry
import space.nicart.watchbox.data.local.WatchlistEntry
import space.nicart.watchbox.domain.AnimeCard
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.extension.findRentaroSource
import space.nicart.watchbox.ui.detail.DetailScreen
import space.nicart.watchbox.ui.detail.DetailViewModel
import space.nicart.watchbox.ui.extensions.ExtensionsScreen
import space.nicart.watchbox.ui.extensions.ExtensionsViewModel
import space.nicart.watchbox.ui.home.CountryTrendingScreen
import space.nicart.watchbox.ui.home.CountryTrendingViewModel
import space.nicart.watchbox.ui.home.TmdbHomeScreen
import space.nicart.watchbox.ui.home.TmdbHomeViewModel
import space.nicart.watchbox.ui.library.HistoryScreen
import space.nicart.watchbox.ui.library.LibraryScreen
import space.nicart.watchbox.ui.library.LibraryViewModel
import space.nicart.watchbox.ui.navigation.AppTab
import space.nicart.watchbox.ui.navigation.extensionCollection
import space.nicart.watchbox.ui.navigation.Routes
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
import space.nicart.watchbox.ui.browse.BrowseViewModel
import space.nicart.watchbox.ui.browse.ShortsExploreScreen
import space.nicart.watchbox.ui.browse.ShortsExploreViewModel
import space.nicart.watchbox.ui.browse.SourceListViewModel
import space.nicart.watchbox.ui.browse.TmdbExploreScreen
import space.nicart.watchbox.ui.browse.TmdbExploreViewModel
import androidx.compose.foundation.layout.Box
import space.nicart.watchbox.ui.update.UpdatePromptDialog
import space.nicart.watchbox.ui.update.UpdatePromptState
import space.nicart.watchbox.ui.update.UpdatePromptViewModel
import androidx.compose.ui.platform.LocalContext
import space.nicart.watchbox.ui.source.SourcePreferenceGroup
import space.nicart.watchbox.ui.source.SourceSettingsScreen
import space.nicart.watchbox.ui.source.readSourcePreferences

/**
 * TV entry point.
 *
 * Deliberately a parallel root rather than a branch inside the phone app. Every
 * ViewModel, repository and route is shared - only the presentation differs - so a
 * TV layout change cannot regress the phone UI, and the phone APK ships none of
 * this code.
 *
 * Screens that are already usable with a D-pad are reused as-is. Detail, Library,
 * Search, Settings and Extensions are list-based and become focusable once their
 * rows are, so re-implementing them for TV would be duplication without benefit.
 * Home is replaced because its phone layout - a scrolling hero card - reads badly at
 * distance.
 */
@UnstableApi
@Composable
fun TvApp(container: AppContainer, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    // App-scoped launch check, as on the phone. It matters more here: a television is the
    // device least likely to be updated deliberately, since there is no store entry and
    // sideloading a new APK by remote is tedious.
    val updateViewModel: UpdatePromptViewModel = viewModel(
        factory = UpdatePromptViewModel.factory(
            store = container.store,
            checker = container.updateChecker,
            installer = container.updateInstaller,
        ),
    )
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val openDownloadsSignal by container.openDownloadsRequestCount.collectAsStateWithLifecycle()

    // Collected above NavHost so returning from Detail/Player never resets `appSettings`
    // to `AppSettings()` for a frame (which previously unmounted TmdbHomeScreen and
    // TmdbExploreScreen, wiping their scroll positions and back-focus targets).
    val appSettings by container.store.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val installedExtensions by container.extensionManager.installed
        .collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(openDownloadsSignal) {
        if (openDownloadsSignal > 0L) {
            navController.popBackStack(Routes.Tabs, inclusive = false)
        }
    }

    Box(modifier = modifier) {

    NavHost(
        navController = navController,
        startDestination = Routes.Tabs,
    ) {
        composable<Routes.Tabs> {
            TvTabShell(container = container) { tab, selectTab ->
                androidx.compose.runtime.LaunchedEffect(openDownloadsSignal) {
                    if (openDownloadsSignal > 0L) {
                        selectTab(AppTab.LIBRARY)
                    }
                }
                TvTabContent(
                    tab = tab,
                    container = container,
                    navController = navController,
                    appSettings = appSettings,
                    installedExtensions = installedExtensions,
                    onSelectTab = selectTab,
                )
            }
        }

        composable<Routes.Detail> { entry ->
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
                onOpenAnime = { navController.openAnime(it) },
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
                onOpenAnime = { navController.openAnime(it) },
                onSearchTitle = { query ->
                    navController.navigate(Routes.Search(initialQuery = query))
                },
            )
        }

        composable<Routes.Studio> { entry ->
            val route = entry.toRoute<Routes.Studio>()
            val viewModel: StudioDetailViewModel = viewModel(
                key = "tv-studio-${route.studioId}-${route.name}",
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
                onOpenAnime = { navController.openAnime(it) },
                onSearchTitle = { query ->
                    navController.navigate(Routes.Search(initialQuery = query))
                },
            )
        }

        composable<Routes.CountryTrending> { entry ->
            val route = entry.toRoute<Routes.CountryTrending>()
            val viewModel: CountryTrendingViewModel = viewModel(
                key = "tv-country-trending-${route.sourceId}-${route.initialCountryCode}",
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
                onOpenAnime = { navController.openAnime(it) },
            )
        }

        composable<Routes.Search> { entry ->
            val route = entry.toRoute<Routes.Search>()
            val viewModel: SearchViewModel = viewModel(
                key = "tv-search-route-${route.initialQuery}",
                factory = SearchViewModel.factory(
                    repository = container.repository,
                    store = container.store,
                    extensions = container.extensionManager,
                    initialQuery = route.initialQuery,
                ),
            )
            SearchScreen(
                viewModel = viewModel,
                onOpenAnime = { navController.openAnime(it) },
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

        composable<Routes.Player> { entry ->
            val route = entry.toRoute<Routes.Player>()
            val viewModel: PlayerViewModel = viewModel(
                key = "player-${route.sourceId}-${route.episodeUrl}",
                factory = PlayerViewModel.factory(
                    container.repository,
                    container.subtitleRepository,
                    container.skipRepository,
                    container.store,
                    container.downloadEngine,
                    route.sourceId,
                    route.animeUrl,
                    route.episodeUrl,
                    route.resumeMs,
                    savedSourceName = route.sourceName,
                ),
            )
            val settings by container.store.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            PlayerScreen(
                viewModel = viewModel,
                castManager = container.castManager,
                onBack = navController::popBackStack,
                subtitleStyle = settings.subtitleStyle(),
                onSetSubtitleSize = { scope.launch { container.store.setSubtitleSize(it) } },
                onSetSubtitleBackground = {
                    scope.launch { container.store.setSubtitleBackground(it) }
                },
                onSetSubtitleEdgeWidth = {
                    scope.launch { container.store.setSubtitleEdgeWidth(it) }
                },
                onSetSubtitleColor = {
                    scope.launch { container.store.setSubtitleTextColor(it) }
                },
            )
        }

        composable<Routes.SourceBrowse> { entry ->
            val route = entry.toRoute<Routes.SourceBrowse>()
            val viewModel: BrowseViewModel = viewModel(
                key = "browse-${route.sourceId}",
                factory = BrowseViewModel.factory(container.repository, route.sourceId),
            )
            val artwork: TvArtworkViewModel = viewModel(
                key = "tv-artwork-browse-${route.sourceId}",
                factory = TvArtworkViewModel.factory(container.repository),
            )
            val sourceIcon = remember(route.sourceId) {
                container.extensionManager.installed.value
                    .firstOrNull { ext -> ext.sources.any { it.id == route.sourceId } }
                    ?.icon
            }
            TvSourceBrowseScreen(
                sourceName = route.sourceName,
                sourceIcon = sourceIcon,
                viewModel = viewModel,
                artworkViewModel = artwork,
                supportsLatest = container.extensionManager
                    .catalogueSourceById(route.sourceId)
                    ?.let { runCatching { it.supportsLatest }.getOrDefault(false) }
                    ?: false,
                onBack = navController::popBackStack,
                onOpenAnime = { navController.openAnime(it) },
            )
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
                // Navigates, as on the phone. This was an empty lambda, so the per-extension
                // settings button was present, focusable and did nothing at all - and the
                // destination it needs was never registered on this nav host either.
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

            // Read once per visit rather than per recomposition: building the preference
            // tree runs extension code and touches SharedPreferences.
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

        // Above the nav host so it shows on whichever tab the user landed on.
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
    }
}

@UnstableApi
@Composable
private fun TvTabContent(
    tab: AppTab,
    container: AppContainer,
    navController: NavHostController,
    appSettings: AppSettings,
    installedExtensions: List<space.nicart.watchbox.extension.model.Extension.Installed>,
    onSelectTab: (AppTab) -> Unit,
) {
    val openAnime: (AnimeCard) -> Unit = { navController.openAnime(it) }

    when (tab) {
        AppTab.HOME -> {
            val rentaroSource = remember(installedExtensions) { findRentaroSource(installedExtensions) }

            if (appSettings.tmdbExclusiveHome && rentaroSource != null) {
                val tmdbViewModel: TmdbHomeViewModel = viewModel(
                    key = "tv-tmdb-home-${rentaroSource.sourceId}",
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
                        collection = SourceCollection.STANDARD,
                    ),
                )
                val navScrollState = rememberWbNavBarScrollState()
                val openSaved: (WatchlistEntry) -> Unit = { entry ->
                    openAnime(
                        AnimeCard(
                            sourceId = entry.sourceId,
                            url = entry.animeUrl,
                            title = entry.title,
                            posterUrl = entry.posterUrl,
                            sourceName = entry.sourceName,
                        ),
                    )
                }
                TmdbHomeScreen(
                    viewModel = tmdbViewModel,
                    onOpenAnime = openAnime,
                    onPlayAnime = { card ->
                        navController.navigate(
                            Routes.Detail(
                                sourceId = card.sourceId,
                                animeUrl = card.url,
                                title = card.title,
                                autoPlay = true,
                            ),
                        )
                    },
                    onResume = { entry -> navController.openPlayer(entry) },
                    onOpenSaved = openSaved,
                    onInstallExtensions = { navController.navigate(Routes.Extensions(SourceCollection.STANDARD)) },
                    onOpenCountryTrending = { countryCode ->
                        navController.navigate(
                            Routes.CountryTrending(
                                sourceId = rentaroSource.sourceId,
                                sourceName = rentaroSource.sourceName,
                                initialCountryCode = countryCode,
                            ),
                        )
                    },
                    navScrollState = navScrollState,
                    showTopBar = false,
                )
                return
            }

            val viewModel: TvHomeViewModel = viewModel(
                key = "tv-home",
                factory = TvHomeViewModel.factory(
                    container.repository,
                    container.extensionManager,
                    container.store,
                ),
            )
            val artwork: TvArtworkViewModel = viewModel(
                key = "tv-artwork",
                factory = TvArtworkViewModel.factory(container.repository),
            )

            // The same instance the shell owns - resolved by key, not created here - so the
            // hero can see when the source drawer is covering it.
            val sourceViewModel: TvSourceViewModel = viewModel(
                key = "tv-source",
                factory = TvSourceViewModel.factory(
                    container.extensionManager,
                    container.store,
                ),
            )
            val pickerOpen by sourceViewModel.pickerOpen.collectAsStateWithLifecycle()

            TvHomeScreen(
                viewModel = viewModel,
                artworkViewModel = artwork,
                onOpenAnime = openAnime,
                onResume = { entry -> navController.openPlayer(entry) },
                // Switches tab rather than navigating: repositories live in the
                // Settings tab, which is not a nav destination.
                onOpenSettings = { onSelectTab(AppTab.SETTINGS) },
                onOpenShortReels = { onSelectTab(AppTab.SHORT_REELS) },
                pickerOpen = pickerOpen,
                onPlay = { request ->
                    navController.navigate(
                        Routes.Player(
                            sourceId = request.sourceId,
                            animeUrl = request.animeUrl,
                            episodeUrl = request.episodeUrl,
                            resumeMs = request.resumeMs,
                            sourceName = container.extensionManager.sourceById(request.sourceId)?.name.orEmpty(),
                        ),
                    )
                },
            )
        }

        AppTab.SEARCH -> {
            val viewModel: SearchViewModel = viewModel(
                key = "search",
                factory = SearchViewModel.factory(
                    container.repository,
                    container.store,
                    container.extensionManager,
                    SourceCollection.STANDARD,
                ),
            )
            // Search follows the rail's source rather than querying everything: on a
            // television one source is the chosen channel, and grouped multi-source
            // results are a phone affordance that needs far more scrolling with a
            // remote. Driven from the stored id so the two cannot disagree.
            val settings by container.store.settings.collectAsStateWithLifecycle(
                initialValue = null,
            )
            val tvSourceId = settings?.tvSourceId
            LaunchedEffect(tvSourceId) {
                viewModel.onSelectSource(tvSourceId)
            }

            TvSearchScreen(
                viewModel = viewModel,
                onOpenAnime = openAnime,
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
            )
        }

        AppTab.BROWSE, AppTab.SHORT_REELS -> {
            val rentaroSource = remember(installedExtensions) { findRentaroSource(installedExtensions) }
            if (appSettings.tmdbExclusiveHome && rentaroSource != null) {
                if (tab == AppTab.BROWSE) {
                    val exploreVm: TmdbExploreViewModel = viewModel(
                        key = "tv-tmdb-explore-${rentaroSource.sourceId}",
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
                        onOpenAnime = openAnime,
                        showShortsSwitch = false,
                        shortsContent = {},
                    )
                    return
                } else {
                    val shortsVm: ShortsExploreViewModel = viewModel(
                        key = "tv-tmdb-shorts-explore",
                        factory = ShortsExploreViewModel.factory(
                            repository = container.repository,
                            extensions = container.extensionManager,
                            store = container.store,
                            prefetchImages = container.prefetchImages,
                        ),
                    )
                    val openSaved: (WatchlistEntry) -> Unit = { entry ->
                        openAnime(
                            AnimeCard(
                                sourceId = entry.sourceId,
                                url = entry.animeUrl,
                                title = entry.title,
                                posterUrl = entry.posterUrl,
                                sourceName = entry.sourceName,
                            ),
                        )
                    }
                    ShortsExploreScreen(
                        viewModel = shortsVm,
                        onOpenAnime = openAnime,
                        onPlayAnime = { card ->
                            navController.navigate(
                                Routes.Detail(
                                    sourceId = card.sourceId,
                                    animeUrl = card.url,
                                    title = card.title,
                                    autoPlay = true,
                                ),
                            )
                        },
                        onResume = { entry -> navController.openPlayer(entry) },
                        onOpenSaved = openSaved,
                        onOpenSource = { id, name -> navController.navigate(Routes.SourceBrowse(id, name)) },
                        onOpenExtensions = { navController.navigate(Routes.Extensions(SourceCollection.SHORT_REELS)) },
                        showHeader = true,
                    )
                    return
                }
            }

            val collection = tab.extensionCollection()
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
            val updateCounts by container.extensionManager.updateCounts
                .collectAsStateWithLifecycle()

            TvSourceListScreen(
                viewModel = viewModel,
                updateCount = updateCounts.forCollection(collection),
                onOpenSource = { source ->
                    navController.navigate(
                        Routes.SourceBrowse(source.id, source.name),
                    )
                },
                onOpenExtensions = { navController.navigate(Routes.Extensions(collection)) },
            )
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
                onOpenAnime = openAnime,
                onResume = { entry -> navController.openPlayer(entry) },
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
                onOpenAnime = openAnime,
                onResume = { entry -> navController.openPlayer(entry) },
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
                onOpenHistory = { onSelectTab(AppTab.HISTORY) },
                openDownloadsSignal = container.openDownloadsRequestCount
                    .collectAsStateWithLifecycle().value,
            )
        }

        AppTab.SETTINGS -> {
            val viewModel: SettingsViewModel = viewModel(
                key = "settings",
                factory = SettingsViewModel.factory(
                    container.store,
                    container.updateChecker,
                    container.updateInstaller,
                    container.downloadController,
                    container.downloadStorage,
                    container.cacheManager,
                    container.extensionManager,
                    space.nicart.watchbox.BuildConfig.VERSION_NAME,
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
            )
        }
    }
}

private fun NavHostController.openAnime(card: AnimeCard) {
    navigate(Routes.Detail(card.sourceId, card.url, card.title))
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
