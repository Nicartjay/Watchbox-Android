package space.nicart.watchbox

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import space.nicart.watchbox.ui.home.DarkBackgroundLogoTransformation
import eu.kanade.tachiyomi.network.NetworkHelper
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import space.nicart.watchbox.core.network.DailyImageCacheInterceptor
import space.nicart.watchbox.core.network.HttpClientFactory
import space.nicart.watchbox.core.network.StaleOnErrorImageInterceptor
import space.nicart.watchbox.core.network.ensureDailyImageCachePolicy
import space.nicart.watchbox.core.system.AppCacheManager
import space.nicart.watchbox.cast.CastManager
import space.nicart.watchbox.data.local.ARTWORK_LANGUAGE_DEFAULT
import space.nicart.watchbox.data.local.TmdbHomeCache
import space.nicart.watchbox.data.local.WatchBoxStore
import space.nicart.watchbox.data.remote.TmdbApi
import space.nicart.watchbox.data.remote.CountryResolver
import space.nicart.watchbox.data.remote.DesktopBrowseApi
import space.nicart.watchbox.data.remote.UpdateChecker
import space.nicart.watchbox.data.remote.UpdateInstaller
import space.nicart.watchbox.extension.ExtensionInstaller
import space.nicart.watchbox.extension.ExtensionManager
import space.nicart.watchbox.extension.ExtensionRepoApi
import space.nicart.watchbox.data.remote.AniSkipApi
import space.nicart.watchbox.data.remote.ArmApi
import space.nicart.watchbox.data.remote.SubtitleApi
import space.nicart.watchbox.data.remote.ChainedRatingApi
import space.nicart.watchbox.data.remote.SheguRatingApi
import space.nicart.watchbox.data.remote.FallbackTrailers
import space.nicart.watchbox.data.remote.TmdbType
import space.nicart.watchbox.data.remote.WeCollegeTrailerApi
import space.nicart.watchbox.data.remote.ItunesSoundtrackApi
import space.nicart.watchbox.data.remote.StreamingAvailabilityApi
import space.nicart.watchbox.data.remote.WikipediaPersonApi
import space.nicart.watchbox.data.remote.YouTubeTrailerApi
import space.nicart.watchbox.data.remote.WikidataRatingApi
import space.nicart.watchbox.domain.AnimeRepository
import space.nicart.watchbox.domain.SkipRepository
import space.nicart.watchbox.domain.SubtitleRepository
import space.nicart.watchbox.extension.installExtensionInjekt
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import space.nicart.watchbox.download.DownloadController
import space.nicart.watchbox.download.DownloadEngine
import space.nicart.watchbox.download.DownloadNotifications
import space.nicart.watchbox.download.DownloadStorage
import space.nicart.watchbox.download.DownloadStreamResolver
import space.nicart.watchbox.download.MediaDownloadService
import space.nicart.watchbox.download.FfmpegDownloader
import space.nicart.watchbox.data.remote.IntroDbApi
import space.nicart.watchbox.ui.download.BatchDownloadCoordinator

/**
 * Application + service locator.
 *
 * A hand-rolled container rather than Hilt/Koin: the graph is small, and this
 * keeps the build free of an annotation processor.
 *
 * Note the ordering constraint in [onCreate] — the Injekt graph the extension
 * runtime depends on must exist before any extension class is instantiated, so
 * it is installed first and eagerly.
 */
class WatchBoxApplication : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        // Extensions resolve NetworkHelper and Application through Injekt from
        // their own constructors, so this must run before any source is loaded.
        val networkHelper = installExtensionInjekt(this)

        container = AppContainer(this, networkHelper)

        // A "no seek" temp file only outlives its player if the app was killed or crashed
        // mid-playback. Nothing can be playing yet at launch, so any found now is an orphan.
        Thread {
            space.nicart.watchbox.ui.player.ProgressiveTempFile.clearStale(cacheDir)
        }.start()

        // Checks for extension updates on every launch. The repository list is
        // supplied lazily because the store is read from disk, which must not
        // happen on the main thread during onCreate.
        container.extensionManager.init(
            repoProvider = { container.store.currentSettings().repos },
        )

        // Initialised eagerly so a Chromecast session started from the system UI
        // is already visible the first time the player opens.
        container.castManager.initialise()

        // The relay preference is restored off the main thread: the store reads from disk, and
        // the value is only needed once a cast is actually started.
        CoroutineScope(Dispatchers.IO).launch {
            container.castManager.setForceProxy(
                container.store.currentSettings().castForceProxy,
            )
        }

        // Created eagerly and cheaply: posting a notification to a channel that does not
        // exist is dropped silently, and the service posts its first one before any UI has
        // had a chance to create it.
        MediaDownloadService.ensureChannel(this)

        // The artwork language is observed, not read once.
        //
        // Changing it has to take effect while Settings is still open - the alternative is a
        // preference that appears to do nothing until the app is restarted. TmdbApi drops its
        // cache on a change, so already-seen titles are re-resolved rather than keeping the
        // logos chosen under the previous language.
        CoroutineScope(Dispatchers.IO).launch {
            container.store.settings
                .map { it.artworkLanguage }
                .distinctUntilChanged()
                .collect { container.setArtworkLanguage(it) }
        }

        // Automatically downloads and installs extension updates whenever enabled (default on)
        // and new versions are detected across configured repositories.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            combine(
                container.store.settings
                    .map { it.autoUpdateExtensions }
                    .distinctUntilChanged(),
                container.extensionManager.updateCount,
            ) { autoUpdate, count -> autoUpdate && count > 0 }
                .collect { shouldUpdate ->
                    if (shouldUpdate) {
                        runCatching { container.extensionManager.updateAllAvailable() }
                    }
                }
        }
    }

    /**
     * Shared Coil loader.
     *
     * Reuses the extensions' OkHttp client (cookies, UA, Cloudflare clearance, connection pool)
     * without its 5 MB general HTTP cache so images are cached solely in Coil's 256 MB disk cache.
     * [DailyImageCacheInterceptor] stamps a 24-hour `Cache-Control` window on every image response
     * so images load from local cache all day without re-downloading, then refresh daily.
     * [StaleOnErrorImageInterceptor] keeps cached images visible offline even after 24 hours.
     */
    override fun newImageLoader(): ImageLoader {
        val imageCacheDir = cacheDir.resolve(AppCacheManager.IMAGE_CACHE_DIR)
        ensureDailyImageCachePolicy(cacheDir = cacheDir, imageCacheDir = imageCacheDir)

        return ImageLoader.Builder(this)
            .okHttpClient {
                container.networkHelper.client.newBuilder()
                    .cache(null)
                    .addNetworkInterceptor(DailyImageCacheInterceptor())
                    .build()
            }
            .components {
                add(StaleOnErrorImageInterceptor())
            }
            .crossfade(220)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(imageCacheDir)
                    .maxSizeBytes(512L * 1024 * 1024)
                    .build()
            }
            // Serve cached images directly from disk across restarts without HTTP revalidation
            // latency; explicit cache clears live in Settings -> Storage.
            .respectCacheHeaders(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .build()
    }
}

/**
 * Opted in for the download engine.
 *
 * Media3 marks its whole offline API unstable, and the container holds three of its types.
 * Applied to the container rather than to each property because a constructor call cannot be
 * covered by a `@get:` annotation - the initialiser runs outside the getter.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class AppContainer(
    application: Application,
    val networkHelper: NetworkHelper,
) {

    val store: WatchBoxStore = WatchBoxStore(application)

    private val plainClient: HttpClient = HttpClientFactory.createPlainClient()

    private val trailerClient: HttpClient = HttpClientFactory.createTrailerClient()

    private val repoApi = ExtensionRepoApi(plainClient)

    private val artworkCacheDir = application.cacheDir.resolve(AppCacheManager.ARTWORK_CACHE_DIR)

    val tmdbHomeCache = TmdbHomeCache(artworkCacheDir)

    /**
     * Artwork enrichment only. Extensions expose a portrait poster and nothing
     * else, so backdrops, title logos and episode stills come from here.
     *
     * Backed by a persistent disk cache so resolved artwork URLs survive app restarts.
     */
    private val tmdbApi = TmdbApi(
        client = plainClient,
        apiKey = BuildConfig.TMDB_API_KEY,
        diskCacheDir = artworkCacheDir,
    )

    /** Warms Coil's disk cache with homepage posters, backdrops, and logos for instant reopens. */
    val prefetchImages: (List<String>) -> Unit = { urls ->
        val loader = application.imageLoader
        urls.forEach { url ->
            val request = ImageRequest.Builder(application)
                .data(url)
                .diskCacheKey(url)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            loader.enqueue(request)
        }
    }

    /**
     * Preloads every URL in [urls] through Coil (disk + memory cache) with bounded concurrency
     * and invokes [onProgress] after each image completes so the startup packing animation
     * reflects real homepage image readiness.
     */
    val preloadImagesWithProgress: suspend (List<String>, (Int, Int) -> Unit) -> Unit = { rawUrls, onProgress ->
        val urls = rawUrls.filter { it.isNotBlank() }.distinct()
        val total = urls.size
        if (total == 0) {
            onProgress(0, 0)
        } else {
            val loader = application.imageLoader
            val completed = AtomicInteger(0)
            val gate = Semaphore(8)
            onProgress(0, total)
            withTimeoutOrNull(14_000L) {
                coroutineScope {
                    urls.map { url ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                withTimeoutOrNull(4_500L) {
                                    val isDarkLogo = url.endsWith("#dark-logo")
                                    val isHd = url.endsWith("#hd")
                                    val cleanUrl = when {
                                        isDarkLogo -> url.removeSuffix("#dark-logo")
                                        isHd -> url.removeSuffix("#hd")
                                        else -> url
                                    }
                                    val request = ImageRequest.Builder(application)
                                        .data(cleanUrl)
                                        .memoryCacheKey(url)
                                        .diskCacheKey(cleanUrl)
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .diskCachePolicy(CachePolicy.ENABLED)
                                        .apply {
                                            if (isDarkLogo) {
                                                allowHardware(false)
                                                transformations(DarkBackgroundLogoTransformation)
                                            }
                                            if (isHd) {
                                                precision(Precision.EXACT)
                                            }
                                        }
                                        .build()
                                    runCatching { loader.execute(request) }
                                }
                                onProgress(completed.incrementAndGet(), total)
                            }
                        }
                    }.awaitAll()
                }
            }
            onProgress(total, total)
        }
    }

    val cacheManager = AppCacheManager(
        context = application,
        networkHelper = networkHelper,
        clearArtworkCache = {
            tmdbApi.clearCache()
            tmdbHomeCache.clear()
        },
    )

    private val installer = ExtensionInstaller(application, plainClient)

    val extensionManager = ExtensionManager(
        context = application,
        repoApi = repoApi,
        installer = installer,
    )

    val repository = AnimeRepository(
        extensions = extensionManager,
        tmdb = tmdbApi,
        // Keyless, on the plain client: Wikidata is not a content source, so it
        // wants none of the extensions' cookies or Referer.
        // The richer source first, the keyless one behind it. The primary answers an
        // audience score and live figures but fails often; the fallback is dependable
        // for well-known films and silent on most television.
        ratingProvider = ChainedRatingApi(
            primary = SheguRatingApi(plainClient),
            fallback = WikidataRatingApi(plainClient),
        ),
        // Also on the plain client, and for the same reason: a trailer host is not a
        // content source and wants none of the extensions' cookies or Referer.
        // WeCollege first: it answers every title tried and serves a direct MP4. YouTube
        // behind it retires shegu, which stopped answering (Cloudflare 1033); it resolves
        // TMDB's own video keys to a playable HLS manifest.
        trailerProvider = FallbackTrailers(
            WeCollegeTrailerApi(trailerClient),
            YouTubeTrailerApi(
                client = trailerClient,
                videos = { tmdbId, isMovie ->
                    tmdbApi.videos(tmdbId, if (isMovie) TmdbType.MOVIE else TmdbType.TV)
                },
            ),
        ),
        wikipedia = WikipediaPersonApi(plainClient),
        desktopBrowse = DesktopBrowseApi(plainClient, tmdbApi),
        soundtrackApi = ItunesSoundtrackApi(plainClient),
        streamingAvailability = StreamingAvailabilityApi(plainClient),
        streamingAvailabilityKey = { store.currentSettings().streamingAvailabilityApiKey },
    )

    @Volatile
    private var appliedArtworkLanguage: String? = null

    /**
     * Applies the artwork-language preference.
     *
     * Exposed on the container because [tmdbApi] is private to it: the language belongs to
     * the artwork layer, and nothing outside needs a handle on the client itself.
     *
     * The persisted weekly [tmdbHomeCache] is already keyed by language, so we only clear it
     * when the user explicitly switches away from an already-applied language — never on the
     * initial startup emission, which would wipe the cold-start cache on every launch.
     */
    fun setArtworkLanguage(code: String) {
        val normalized = code.trim().lowercase().ifBlank { ARTWORK_LANGUAGE_DEFAULT }
        val previous = appliedArtworkLanguage
        appliedArtworkLanguage = normalized
        tmdbApi.setArtworkLanguage(normalized)
        if (previous != null && previous != normalized) {
            tmdbHomeCache.clear()
        }
    }

    /** Online subtitle search, on the shared app-level client. */
    /**
     * Opening/ending timestamps, and the id mapping they need.
     *
     * Both reuse the plain client rather than the extensions' one: neither service is a content
     * source, so neither wants a source's cookies or Referer.
     */
    val skipRepository = SkipRepository(
        aniSkip = AniSkipApi(plainClient),
        arm = ArmApi(plainClient),
        // Also on the plain client, and for the same reason: a timestamp database is not a
        // content source and wants none of the extensions' cookies or Referer.
        introDb = IntroDbApi(plainClient),
    )

    val subtitleRepository = SubtitleRepository(
        context = application,
        api = SubtitleApi(plainClient),
        store = store,
    )

    /**
     * Casting. One per process because it owns the local proxy socket and the
     * Cast SDK session, neither of which can be duplicated per screen.
     *
     * Reuses the extensions' OkHttp client so the proxy's upstream fetches carry
     * the same cookie jar and connection pool the player already uses.
     */
    val castManager = CastManager(application, networkHelper.client)

    /**
     * In-app updates from GitHub Releases.
     *
     * Compares release tags against BuildConfig.VERSION_NAME rather than
     * versionCode: CI derives the code from the run number, and the GitHub API
     * does not expose an asset's versionCode without downloading the APK.
     */
    /**
     * Resolves the viewer's country for TMDB availability.
     *
     * Shares the plain client: this is a keyless public endpoint, so it needs none of the
     * extension client's cookie jar or interceptors.
     */
    val countryResolver = CountryResolver(plainClient)

    val updateChecker = UpdateChecker(plainClient, BuildConfig.VERSION_NAME)

    val updateInstaller = UpdateInstaller(application, plainClient)

    // ------------------------------------------------------------ downloads
    //
    // Media3's offline API is marked unstable, so the declarations that touch its types
    // opt in explicitly. See the annotation on this class.

    val downloadStorage = DownloadStorage(application)

    val downloadNotifications = DownloadNotifications(application)

    /**
     * Resolves a download's stream afresh whenever it is needed.
     *
     * Shares the one repository, so a resolve for a download goes through the same extension
     * instance and cookie jar as one for playback - a source that sets a cookie on the
     * manifest request needs the download's segment requests to carry it too.
     */
    private val downloadStreamResolver = DownloadStreamResolver(repository)

    /**
     * The download engine.
     *
     * Constructed here but not started: `manager()` opens a database and scans the cache
     * index, which most sessions never need, so the first caller pays for it.
     */
    val downloadEngine = DownloadEngine(
        context = application,
        storage = downloadStorage,
        resolver = downloadStreamResolver,
    )

    /**
     * What the UI talks to. Nothing else in the app touches the engine directly.
     */
    /** Remuxing downloader, for streams Media3 cannot fetch at all. */
    val ffmpegDownloader = FfmpegDownloader(application)

    val downloadController = DownloadController(
        context = application,
        engine = downloadEngine,
        ffmpeg = ffmpegDownloader,
        store = store,
        storage = downloadStorage,
        resolver = downloadStreamResolver,
        repository = repository,
        subtitleRepository = subtitleRepository,
    )

    val batchDownloads = BatchDownloadCoordinator(
        repository = repository,
        downloads = downloadController,
        store = store,
    )

    /** Increments whenever the user taps a download notification to jump straight to Library → Downloads. */
    val openDownloadsRequestCount = kotlinx.coroutines.flow.MutableStateFlow(0L)

    fun requestOpenDownloads() {
        openDownloadsRequestCount.value = openDownloadsRequestCount.value + 1L
    }

    init {
        downloadController.onCancelTitleBatch = batchDownloads::cancel
        downloadController.onCancelAllBatches = batchDownloads::cancelAll
    }
}
