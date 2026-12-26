package space.nicart.watchbox.extension

import android.content.Context
import android.util.Log
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import space.nicart.watchbox.extension.loader.ExtensionLoader
import space.nicart.watchbox.data.local.ExtensionRepo
import space.nicart.watchbox.extension.model.Extension
import space.nicart.watchbox.extension.model.InstallStep
import space.nicart.watchbox.extension.model.LoadResult

/**
 * Owns the installed/available extension lists and the sources they expose.
 *
 * Sources are resolved by id, because that is what the rest of the app persists:
 * a library entry or watch-history row references a source id, and the extension
 * that provided it may be uninstalled and reinstalled underneath.
 */
class ExtensionManager(
    private val context: Context,
    private val repoApi: ExtensionRepoApi,
    private val installer: ExtensionInstaller,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reloadMutex = Mutex()
    private val autoUpdateMutex = Mutex()
    private val attemptedAutoUpdates = mutableSetOf<Pair<String, Long>>()

    private val _installed = MutableStateFlow<List<Extension.Installed>>(emptyList())
    val installed: StateFlow<List<Extension.Installed>> = _installed.asStateFlow()

    private val _available = MutableStateFlow<List<Extension.Available>>(emptyList())
    val available: StateFlow<List<Extension.Available>> = _available.asStateFlow()

    private val _untrusted = MutableStateFlow<List<Extension.Untrusted>>(emptyList())
    val untrusted: StateFlow<List<Extension.Untrusted>> = _untrusted.asStateFlow()

    /** Load failures, surfaced so a broken extension is visible rather than silent. */
    private val _failures = MutableStateFlow<List<LoadResult.Error>>(emptyList())
    val failures: StateFlow<List<LoadResult.Error>> = _failures.asStateFlow()

    /** True when the last refresh reached every enabled repository. */
    private val _lastRefreshComplete = MutableStateFlow(false)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** True once the initial installed-extension scan has completed at least once. */
    private val _installedLoaded = MutableStateFlow(false)
    val installedLoaded: StateFlow<Boolean> = _installedLoaded.asStateFlow()

    /** All catalogue sources from every installed extension, keyed by source id. */
    val sources: StateFlow<Map<Long, AnimeSource>>
        get() = _sources.asStateFlow()

    private val _sources = MutableStateFlow<Map<Long, AnimeSource>>(emptyMap())

    /**
     * Loads installed extensions, then refreshes the repository indexes.
     *
     * Ordered rather than concurrent: update detection compares installed against
     * available, so refreshing first would reconcile against an empty installed
     * list and find nothing. [repoProvider] is a lambda because the manager is
     * constructed before the settings store is readable.
     *
     * Runs off the main thread and is never awaited, so a slow or unreachable
     * repository delays the update badge but not app startup.
     */
    fun init(repoProvider: (suspend () -> List<ExtensionRepo>)? = null) {
        scope.launch {
            reloadInstalled()

            val repos = repoProvider?.let { provider ->
                runCatching { provider() }.getOrNull()
            } ?: return@launch

            // Failures are already reported per repo inside refreshAvailable; at
            // startup there is no UI to show them in, so the result is dropped and
            // the Extensions screen reports them on its own refresh.
            runCatching { refreshAvailable(repos) }
        }
    }

    /**
     * Installed extensions with a newer build in some enabled repository.
     *
     * Exposed as a flow so a badge can react without the Extensions screen having
     * been opened.
     */
    val updateCounts: StateFlow<ExtensionUpdateCounts> = _installed
        .map { list -> list.extensionUpdateCounts() }
        .stateIn(scope, SharingStarted.Eagerly, ExtensionUpdateCounts())

    val updateCount: StateFlow<Int> = updateCounts
        .map { it.total }
        .stateIn(scope, SharingStarted.Eagerly, 0)

    // ------------------------------------------------------------ installed

    suspend fun reloadInstalled() = reloadMutex.withLock {
        _isLoading.value = true
        try {
            val results = ExtensionLoader.loadExtensions(context)

            val loaded = results.filterIsInstance<LoadResult.Success>().map { it.extension }
            _installed.value = loaded.sortedBy { it.name.lowercase() }
            _untrusted.value = results.filterIsInstance<LoadResult.Untrusted>()
                .map { it.extension }
            val errors = results.filterIsInstance<LoadResult.Error>()
            _failures.value = errors

            // Logged as well as shown. The banner is the user-facing report, but a load failure
            // is exactly the thing to capture over adb - the reason is already specific, it just
            // was not recoverable once the screen had moved on.
            errors.forEach { Log.w(TAG, "load failed: ${it.pkgName}: ${it.reason}") }

            _sources.value = loaded
                .flatMap { it.sources }
                .associateBy { it.id }

            reconcileUpdates()
        } finally {
            _isLoading.value = false
            _installedLoaded.value = true
        }
    }

    fun sourceById(id: Long): AnimeSource? = _sources.value[id]

    /**
     * The extension a source belongs to.
     *
     * Needed because a source has no icon of its own - the icon belongs to the
     * extension that created it, and [sources] flattens that association away. Walking
     * the installed list is cheap: it holds a handful of entries, not thousands.
     */
    fun extensionForSource(sourceId: Long): Extension.Installed? =
        _installed.value.firstOrNull { extension ->
            extension.sources.any { it.id == sourceId }
        }

    fun catalogueSourceById(id: Long): AnimeCatalogueSource? =
        _sources.value[id] as? AnimeCatalogueSource

    /** Also accepts a saved name so downloaded content remains identifiable offline. */
    fun isShortReelsSource(sourceId: Long, savedSourceName: String = ""): Boolean {
        val extension = extensionForSource(sourceId)
        val source = extension?.sources?.firstOrNull { it.id == sourceId } ?: sourceById(sourceId)
        return isShortReelsProvider(source?.name.orEmpty(), extension?.name.orEmpty()) ||
            isShortReelsProvider(savedSourceName)
    }

    /** Every browsable source in the requested collection, in a stable display order. */
    fun catalogueSources(
        collection: SourceCollection = SourceCollection.ALL,
    ): List<AnimeCatalogueSource> = _installed.value
        .flatMap { extension ->
            extension.sources.filterIsInstance<AnimeCatalogueSource>()
                .filter { collection.includes(isShortReelsProvider(it.name, extension.name)) }
        }
        .sortedBy { it.name.lowercase() }

    // ------------------------------------------------------------ available

    /**
     * Fetches every enabled repository and merges the results.
     *
     * Repositories are fetched concurrently and failures are reported per repo
     * rather than aborting: with several configured, one unreachable repo must not
     * hide the extensions the others listed.
     *
     * When a package appears in more than one repository the highest [versionCode]
     * wins, matching how the loader resolves duplicate installed APKs.
     */
    suspend fun refreshAvailable(repos: List<ExtensionRepo>): RepoRefreshResult {
        val enabled = repos.filter { it.enabled }

        if (enabled.isEmpty()) {
            // Distinct from a failure: the user has switched everything off, so the
            // empty list is correct and must not be reported as an error.
            _available.value = emptyList()
            _lastRefreshComplete.value = true
            reconcileUpdates()
            return RepoRefreshResult(failures = emptyList(), succeeded = 0)
        }

        val results = coroutineScope {
            enabled.map { repo ->
                async { repo to repoApi.fetchIndex(repo.url) }
            }.awaitAll()
        }

        val failures = results.mapNotNull { (repo, result) ->
            result.exceptionOrNull()?.let { error ->
                RepoFailure(
                    repo = repo,
                    message = error.message ?: "Could not reach this repository.",
                )
            }
        }

        _available.value = mergeRepoEntries(
            results.mapNotNull { (repo, result) ->
                result.getOrNull()?.let { entries -> repo.url to entries }
            },
        )
        // Obsolete detection is only sound with a complete picture; see
        // reconcileUpdates.
        _lastRefreshComplete.value = failures.isEmpty()
        reconcileUpdates()

        return RepoRefreshResult(
            failures = failures,
            succeeded = enabled.size - failures.size,
        )
    }

    /**
     * Flags installed extensions that the repo has a newer build of, and those
     * the repo no longer lists at all.
     */
    private fun reconcileUpdates() {
        val availableByPkg = _available.value.associateBy { it.pkgName }
        if (availableByPkg.isEmpty()) return

        // "Not in any repo" can only be concluded when every enabled repository
        // answered. After a partial refresh, an extension from the repo that failed
        // would otherwise be wrongly marked obsolete.
        val canDetectObsolete = _lastRefreshComplete.value

        _installed.value = _installed.value.map { ext ->
            val remote = availableByPkg[ext.pkgName]
            when {
                remote == null && !canDetectObsolete -> ext
                remote == null -> ext.copy(hasUpdate = false, isObsolete = true)
                remote.versionCode > ext.versionCode ||
                    remote.libVersion > ext.libVersion ->
                    ext.copy(hasUpdate = true, isObsolete = false)

                else -> ext.copy(hasUpdate = false, isObsolete = false)
            }
        }
    }

    /** Available entries with no installed counterpart. */
    fun installable(): List<Extension.Available> {
        val installedPkgs = _installed.value.map { it.pkgName }.toSet()
        return _available.value.filterNot { it.pkgName in installedPkgs }
    }

    // -------------------------------------------------------------- install

    fun install(extension: Extension.Available) = installer.install(extension)

    /**
     * Automatically downloads and installs every pending extension update once per
     * `(pkgName, versionCode)` pair in the current session, then reloads installed extensions
     * when at least one update succeeds.
     */
    suspend fun updateAllAvailable(): Int = autoUpdateMutex.withLock {
        val targets = pendingExtensionUpdates(
            installed = _installed.value,
            available = _available.value,
            attempted = attemptedAutoUpdates,
        )
        if (targets.isEmpty()) return@withLock 0

        var updated = 0
        for (remote in targets) {
            attemptedAutoUpdates += remote.pkgName to remote.versionCode
            var installed = false
            installer.install(remote).collect { step ->
                when (step) {
                    InstallStep.Installed -> installed = true
                    InstallStep.Error -> Log.w(
                        TAG,
                        "auto-update failed for ${remote.pkgName}: ${installer.lastError}",
                    )
                    else -> Unit
                }
            }
            if (installed) updated++
        }

        if (updated > 0) {
            reloadInstalled()
        }
        updated
    }

    suspend fun uninstall(pkgName: String): Boolean {
        val removed = installer.uninstall(pkgName)
        if (removed) reloadInstalled()
        return removed
    }

    val lastInstallError: String? get() = installer.lastError
}

/**
 * Resolves the available remote builds that should be auto-installed for [installed] extensions
 * flagged with `hasUpdate`, skipping any `(pkgName, versionCode)` pair already tried in [attempted].
 */
internal fun pendingExtensionUpdates(
    installed: List<Extension.Installed>,
    available: List<Extension.Available>,
    attempted: Set<Pair<String, Long>> = emptySet(),
): List<Extension.Available> {
    if (installed.isEmpty() || available.isEmpty()) return emptyList()
    val availableByPkg = available.associateBy { it.pkgName }
    return installed
        .filter { it.hasUpdate }
        .mapNotNull { ext ->
            val remote = availableByPkg[ext.pkgName] ?: return@mapNotNull null
            val isNewer = remote.versionCode > ext.versionCode || remote.libVersion > ext.libVersion
            if (!isNewer) return@mapNotNull null
            if ((remote.pkgName to remote.versionCode) in attempted) return@mapNotNull null
            remote
        }
}

/**
 * Merges per-repository index results into one list.
 *
 * When several repositories carry the same package the highest [versionCode] wins,
 * mirroring how the loader resolves duplicate installed APKs. Without that a user
 * with two overlapping repos would see every shared extension twice, and which
 * copy installed would depend on repository order.
 *
 * Each entry is tagged with the repository it came from so the list can be filtered
 * by origin and the winner can be attributed.
 *
 * Extracted from [ExtensionManager.refreshAvailable] so it is testable without
 * network access.
 */
internal fun mergeRepoEntries(
    results: List<Pair<String, List<Extension.Available>>>,
): List<Extension.Available> = results
    .flatMap { (repoUrl, entries) -> entries.map { it.copy(repoUrl = repoUrl) } }
    .groupBy { it.pkgName }
    .map { (_, entries) -> entries.maxBy { it.versionCode } }
    .sortedBy { it.name.lowercase() }

/** One repository that could not be read. */
data class RepoFailure(val repo: ExtensionRepo, val message: String)

/**
 * Outcome of a multi-repository refresh.
 *
 * Carries both halves so the UI can say "3 of 4 repositories loaded" rather than
 * choosing between a total success and a total failure.
 */
data class RepoRefreshResult(
    val failures: List<RepoFailure>,
    val succeeded: Int,
) {
    val allFailed: Boolean get() = succeeded == 0 && failures.isNotEmpty()
    val hasFailures: Boolean get() = failures.isNotEmpty()
}

private const val TAG = "WbExtensions"
