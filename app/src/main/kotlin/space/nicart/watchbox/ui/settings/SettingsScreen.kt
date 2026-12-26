package space.nicart.watchbox.ui.settings

import androidx.compose.foundation.shape.CircleShape
import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.cinemaPressScale
import space.nicart.watchbox.core.ui.wbType

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay
import space.nicart.watchbox.BuildConfig
import space.nicart.watchbox.R
import space.nicart.watchbox.core.system.BatteryAction
import space.nicart.watchbox.core.system.BatteryOptimization
import space.nicart.watchbox.core.system.batteryActionFor
import space.nicart.watchbox.core.ui.AppTheme
import space.nicart.watchbox.core.ui.CustomThemePalette
import space.nicart.watchbox.core.ui.LocalFoldableState
import space.nicart.watchbox.core.ui.LocalLayoutMetrics
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.paletteForPreview
import space.nicart.watchbox.core.ui.tvInitialFocus
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.AppSettings
import space.nicart.watchbox.data.local.DOWNLOAD_CONCURRENCY_MAX
import space.nicart.watchbox.data.local.DOWNLOAD_CONCURRENCY_MIN
import space.nicart.watchbox.data.local.ExtensionRepo
import space.nicart.watchbox.data.local.POSTER_SCALE_MAX
import space.nicart.watchbox.data.local.POSTER_SCALE_MIN
import space.nicart.watchbox.data.local.UI_SCALE_MAX
import space.nicart.watchbox.data.local.UI_SCALE_MIN
import space.nicart.watchbox.data.remote.AppUpdate
import space.nicart.watchbox.data.remote.MDBLIST_PREFERENCES_URL
import space.nicart.watchbox.data.remote.StreamingAvailabilityApi
import space.nicart.watchbox.data.remote.ReleaseNote
import space.nicart.watchbox.data.remote.SubtitleProvider
import space.nicart.watchbox.extension.ExtensionUpdateCounts
import space.nicart.watchbox.extension.SourceCollection
import space.nicart.watchbox.extension.findRentaroSource
import space.nicart.watchbox.extension.isShortReels
import space.nicart.watchbox.extension.model.Extension
import space.nicart.watchbox.ui.components.NavOverlayPadding
import space.nicart.watchbox.ui.components.WbBackButton
import space.nicart.watchbox.ui.components.WbChip
import space.nicart.watchbox.ui.components.WbMarkdownText
import space.nicart.watchbox.ui.components.WbPillButton
import space.nicart.watchbox.ui.components.WbScreenHeader
import space.nicart.watchbox.ui.components.sectionHorizontalPadding
import space.nicart.watchbox.ui.download.DownloadDeleteDialog
import space.nicart.watchbox.ui.download.DownloadDeleteTarget
import space.nicart.watchbox.ui.download.formatBytes
import space.nicart.watchbox.ui.extensions.ExtensionIconSlot
import space.nicart.watchbox.ui.player.SubtitleBackground
import space.nicart.watchbox.ui.player.subtitleStyle
import kotlin.math.roundToInt

/** Top-level settings categories, rendered as a side rail on tablets/TV and pill tabs on phones. */
private enum class SettingsSection(
    val titleRes: Int,
    val descRes: Int,
    val icon: ImageVector,
) {
    APPEARANCE(
        titleRes = R.string.settings_appearance,
        descRes = R.string.settings_appearance_desc,
        icon = Icons.Rounded.Palette,
    ),
    PLAYBACK(
        titleRes = R.string.settings_playback,
        descRes = R.string.settings_playback_desc,
        icon = Icons.Rounded.PlayCircle,
    ),
    SUBTITLES(
        titleRes = R.string.settings_subtitles,
        descRes = R.string.settings_subtitles_desc,
        icon = Icons.Rounded.Subtitles,
    ),
    EXTENSIONS(
        titleRes = R.string.settings_extensions_section,
        descRes = R.string.settings_extensions_desc,
        icon = Icons.Rounded.Extension,
    ),
    STORAGE(
        titleRes = R.string.settings_storage_data,
        descRes = R.string.settings_storage_data_desc,
        icon = Icons.Rounded.Storage,
    ),
    ABOUT(
        titleRes = R.string.settings_about_updates,
        descRes = R.string.settings_about_updates_desc,
        icon = Icons.Rounded.Info,
    ),
}

/**
 * Settings.
 *
 * Uses a responsive two-pane master-detail layout on tablets and TVs (`>= 720dp`) and a horizontal
 * category strip on phones so every preference group is one tap away without an endless scroll.
 */
@UnstableApi
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenExtensions: (SourceCollection) -> Unit = {},
    onOpenExtensionSettings: (Extension.Installed) -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val metrics = LocalLayoutMetrics.current
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val storageState by viewModel.storage.collectAsStateWithLifecycle()
    val installedExtensions by viewModel.installedExtensions.collectAsStateWithLifecycle()
    val extensionUpdateCounts by viewModel.extensionUpdateCounts.collectAsStateWithLifecycle()
    val updatingExtensions by viewModel.updatingExtensions.collectAsStateWithLifecycle()
    val changelog by viewModel.changelog.collectAsStateWithLifecycle()
    val tokens = MaterialTheme.wb

    val activeSectionName by viewModel.activeSectionName.collectAsStateWithLifecycle()
    val activeSection = remember(activeSectionName) {
        SettingsSection.entries.firstOrNull { it.name == activeSectionName }
            ?: SettingsSection.APPEARANCE
    }
    var confirmClearDownloads by remember { mutableStateOf(false) }

    // Re-measured on every resume so storage figures stay accurate after returning from downloads.
    val storageLifecycle = LocalLifecycleOwner.current
    DisposableEffect(storageLifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshStorage()
        }
        storageLifecycle.lifecycle.addObserver(observer)
        onDispose { storageLifecycle.lifecycle.removeObserver(observer) }
    }

    var repoDraft by remember { mutableStateOf("") }
    var repoError by remember { mutableStateOf<String?>(null) }
    val addRepoInvalid = stringResource(R.string.settings_repos_invalid)
    val addRepoDuplicate = stringResource(R.string.settings_repos_duplicate)
    val repoFieldFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var repoEditing by remember { mutableStateOf(false) }
    var paletteEditorVisible by remember { mutableStateOf(false) }
    var editingPalette by remember { mutableStateOf<CustomThemePalette?>(null) }

    fun submitRepo() {
        val url = repoDraft.trim()
        repoError = when {
            url.isBlank() -> null
            !url.looksLikeHttpUrl() -> addRepoInvalid
            settings.repos.any { existing ->
                existing.url.equals(ExtensionRepo.normaliseUrl(url), ignoreCase = true)
            } -> addRepoDuplicate

            else -> {
                viewModel.addRepo(url)
                repoDraft = ""
                repoEditing = false
                focusManager.clearFocus()
                null
            }
        }
    }

    val hasUpdate = updateState is UpdateUiState.Available
    val extensionUpdateTotal = extensionUpdateCounts.total

    @Composable
    fun sectionSubtitle(section: SettingsSection): String = when (section) {
        SettingsSection.APPEARANCE ->
            "${settings.activeThemeLabel} · ${(settings.uiScale * 100).roundToInt()}%"

        SettingsSection.PLAYBACK -> buildList {
            if (settings.autoPlayNext) add("Auto-next")
            if (settings.backgroundPlayback) add("Background")
            if (settings.autoplayTrailers) add("Trailers")
        }.ifEmpty { listOf("Standard") }.joinToString(" · ")

        SettingsSection.SUBTITLES ->
            "${settings.subtitleStyle().size.name.lowercase().replaceFirstChar(Char::uppercase)} · " +
                "${settings.subtitleProviders.size} sources"

        SettingsSection.EXTENSIONS -> {
            val installedLabel = if (installedExtensions.size == 1) {
                stringResource(R.string.settings_extensions_count_one)
            } else {
                stringResource(R.string.settings_extensions_count_many, installedExtensions.size)
            }
            val reposLabel = if (settings.repos.size == 1) {
                stringResource(R.string.settings_repos_count_one)
            } else {
                stringResource(R.string.settings_repos_count_many, settings.repos.size)
            }
            when {
                extensionUpdateTotal == 1 ->
                    "${stringResource(R.string.settings_extensions_updates_one)} · $installedLabel"
                extensionUpdateTotal > 1 ->
                    "${stringResource(R.string.settings_extensions_updates_many, extensionUpdateTotal)} · $installedLabel"
                installedExtensions.isNotEmpty() -> "$installedLabel · $reposLabel"
                else -> reposLabel
            }
        }

        SettingsSection.STORAGE -> {
            val combined = storageState.usedBytes + storageState.totalCacheBytes
            if (combined > 0L) formatBytes(combined) else "0 B"
        }

        SettingsSection.ABOUT -> if (hasUpdate) {
            stringResource(R.string.settings_update_badge)
        } else {
            "v${BuildConfig.VERSION_NAME}"
        }
    }

    val foldable = LocalFoldableState.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val padding = sectionHorizontalPadding(maxWidth)
        val isTwoPane = maxWidth >= TWO_PANE_BREAKPOINT
        // Narrower rail on unfolded 600..739dp foldables gives the right detail pane generous
        // breathing room; in book posture align the rail to the left half so nothing sits on the crease.
        val baseRailWidth = if (maxWidth < 740.dp) 212.dp else RAIL_WIDTH
        val railWidth = foldable.verticalHingeLeft?.let { hingeLeft ->
            minOf(baseRailWidth, (hingeLeft - padding - 6.dp).coerceAtLeast(180.dp))
        } ?: baseRailWidth
        val paneGap = foldable.hingeAwareGap(20.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(
                    Brush.verticalGradient(
                        0f to tokens.colors.accent.copy(alpha = 0.09f),
                        0.6f to tokens.colors.accent.copy(alpha = 0.02f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = padding)
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(paneGap),
            ) {
                // Left navigation rail
                Column(
                    modifier = Modifier
                        .width(railWidth)
                        .fillMaxHeight()
                        .padding(bottom = 18.dp + NavOverlayPadding),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.title_settings),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.colors.textPrimary,
                        )
                        VersionBadge(
                            version = "v${BuildConfig.VERSION_NAME}",
                            highlight = hasUpdate,
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .tvInitialFocus(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(SettingsSection.entries, key = { it.name }) { section ->
                            RailNavItem(
                                section = section,
                                subtitle = sectionSubtitle(section),
                                selected = section == activeSection,
                                showBadge = section == SettingsSection.ABOUT && hasUpdate,
                                badgeCount = if (section == SettingsSection.EXTENSIONS) extensionUpdateTotal else 0,
                                onClick = { viewModel.selectSection(section.name) },
                            )
                        }
                    }
                }

                // Right detail pane
                AnimatedContent(
                    targetState = activeSection,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    },
                    label = "settings-detail",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) { section ->
                    SettingsDetailPane(
                        section = section,
                        settings = settings,
                        storageState = storageState,
                        installedExtensions = installedExtensions,
                        extensionUpdateCounts = extensionUpdateCounts,
                        updatingExtensions = updatingExtensions,
                        updateState = updateState,
                        changelog = changelog,
                        isTv = metrics.isTv,
                        viewModel = viewModel,
                        repoDraft = repoDraft,
                        repoError = repoError,
                        repoEditing = repoEditing,
                        repoFieldFocus = repoFieldFocus,
                        onRepoDraftChange = {
                            repoDraft = it
                            repoError = null
                        },
                        onRepoEditingChange = { repoEditing = it },
                        onSubmitRepo = ::submitRepo,
                        onClearRepos = {
                            viewModel.resetRepos()
                            repoDraft = ""
                            repoError = null
                        },
                        onOpenExtensions = onOpenExtensions,
                        onOpenExtensionSettings = onOpenExtensionSettings,
                        onRequestClearDownloads = { confirmClearDownloads = true },
                        onCreateCustomPalette = {
                            editingPalette = null
                            paletteEditorVisible = true
                        },
                        onEditCustomPalette = { palette ->
                            editingPalette = palette
                            paletteEditorVisible = true
                        },
                        contentPadding = PaddingValues(bottom = 24.dp + NavOverlayPadding),
                    )
                }
            }
        } else {
            // Compact phone layout: header + scrollable pill category strip + detail pane
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = padding)
                        .padding(top = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (onBack != null) {
                            WbBackButton(
                                onClick = onBack,
                                frameless = true,
                            )
                        }
                        WbScreenHeader(
                            title = stringResource(R.string.title_settings),
                            modifier = Modifier.weight(1f),
                        )
                        VersionBadge(
                            version = "v${BuildConfig.VERSION_NAME}",
                            highlight = hasUpdate,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = padding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SettingsSection.entries, key = { it.name }) { section ->
                        CompactCategoryChip(
                            section = section,
                            selected = section == activeSection,
                            showBadge = section == SettingsSection.ABOUT && hasUpdate,
                            badgeCount = if (section == SettingsSection.EXTENSIONS) extensionUpdateTotal else 0,
                            onClick = { viewModel.selectSection(section.name) },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                AnimatedContent(
                    targetState = activeSection,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    },
                    label = "settings-compact-detail",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { section ->
                    SettingsDetailPane(
                        section = section,
                        settings = settings,
                        storageState = storageState,
                        installedExtensions = installedExtensions,
                        extensionUpdateCounts = extensionUpdateCounts,
                        updatingExtensions = updatingExtensions,
                        updateState = updateState,
                        changelog = changelog,
                        isTv = metrics.isTv,
                        viewModel = viewModel,
                        repoDraft = repoDraft,
                        repoError = repoError,
                        repoEditing = repoEditing,
                        repoFieldFocus = repoFieldFocus,
                        onRepoDraftChange = {
                            repoDraft = it
                            repoError = null
                        },
                        onRepoEditingChange = { repoEditing = it },
                        onSubmitRepo = ::submitRepo,
                        onClearRepos = {
                            viewModel.resetRepos()
                            repoDraft = ""
                            repoError = null
                        },
                        onOpenExtensions = onOpenExtensions,
                        onOpenExtensionSettings = onOpenExtensionSettings,
                        onRequestClearDownloads = { confirmClearDownloads = true },
                        onCreateCustomPalette = {
                            editingPalette = null
                            paletteEditorVisible = true
                        },
                        onEditCustomPalette = { palette ->
                            editingPalette = palette
                            paletteEditorVisible = true
                        },
                        contentPadding = PaddingValues(
                            start = padding,
                            end = padding,
                            bottom = 24.dp + NavOverlayPadding,
                        ),
                        modifier = Modifier.tvInitialFocus(),
                    )
                }
            }
        }

        // Outside the list, so it is not disposed when switching tabs or scrolling.
        DownloadDeleteDialog(
            target = if (confirmClearDownloads) {
                DownloadDeleteTarget(
                    key = "",
                    label = stringResource(R.string.settings_clear_downloads_target),
                    sizeBytes = storageState.usedBytes,
                )
            } else {
                null
            },
            onConfirm = {
                viewModel.clearDownloads()
                confirmClearDownloads = false
            },
            onDismiss = { confirmClearDownloads = false },
        )

        if (paletteEditorVisible) {
            val activeSwatches = if (settings.theme == AppTheme.CUSTOM && settings.activeCustomPalette != null) {
                settings.activeCustomPalette!!.swatches
            } else {
                settings.theme.swatches
            }
            CustomPaletteEditorDialog(
                initial = editingPalette,
                seedSwatches = activeSwatches,
                onSave = { palette ->
                    viewModel.saveCustomPalette(palette)
                    paletteEditorVisible = false
                    editingPalette = null
                },
                onDismiss = {
                    paletteEditorVisible = false
                    editingPalette = null
                },
            )
        }
    }
}

@UnstableApi
@Composable
private fun SettingsDetailPane(
    section: SettingsSection,
    settings: AppSettings,
    storageState: StorageUiState,
    installedExtensions: List<Extension.Installed>,
    extensionUpdateCounts: ExtensionUpdateCounts,
    updatingExtensions: Set<String>,
    updateState: UpdateUiState,
    changelog: List<ReleaseNote>,
    isTv: Boolean,
    viewModel: SettingsViewModel,
    repoDraft: String,
    repoError: String?,
    repoEditing: Boolean,
    repoFieldFocus: FocusRequester,
    onRepoDraftChange: (String) -> Unit,
    onRepoEditingChange: (Boolean) -> Unit,
    onSubmitRepo: () -> Unit,
    onClearRepos: () -> Unit,
    onOpenExtensions: (SourceCollection) -> Unit,
    onOpenExtensionSettings: (Extension.Installed) -> Unit,
    onRequestClearDownloads: () -> Unit,
    onCreateCustomPalette: () -> Unit,
    onEditCustomPalette: (CustomThemePalette) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = DETAIL_MAX_WIDTH),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "section-hero-${section.name}") {
            SectionHeroHeader(section = section)
        }

        when (section) {
            SettingsSection.APPEARANCE -> {
                val hasRentaro = findRentaroSource(installedExtensions) != null
                if (hasRentaro) {
                    item(key = "tmdb-exclusive-home") {
                        var draftKey by remember(settings.mdblistApiKey) {
                            mutableStateOf(settings.mdblistApiKey)
                        }
                        SettingsGroupCard {
                            GroupedToggleRow(
                                icon = Icons.Rounded.Movie,
                                title = stringResource(R.string.settings_tmdb_exclusive_home),
                                summary = stringResource(R.string.settings_tmdb_exclusive_home_summary),
                                checked = settings.tmdbExclusiveHome,
                                onCheckedChange = viewModel::setTmdbExclusiveHome,
                            )
                            HorizontalDivider(
                                color = MaterialTheme.wb.colors.borderSubtle.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_mdblist_key_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.wb.colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.settings_mdblist_key_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.wb.colors.textMuted,
                                )
                                val uriHandler = LocalUriHandler.current
                                val linkInteraction = remember { MutableInteractionSource() }
                                val linkShape = RoundedCornerShape(8.dp)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .adaptiveFocus(linkInteraction, linkShape, scale = false)
                                        .clip(linkShape)
                                        .clickable(
                                            interactionSource = linkInteraction,
                                            indication = LocalIndication.current,
                                        ) {
                                            runCatching { uriHandler.openUri(MDBLIST_PREFERENCES_URL) }
                                        }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.tmdb_explore_lists_get_key),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.wb.colors.accent,
                                        textDecoration = TextDecoration.Underline,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = MaterialTheme.wb.colors.accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = draftKey,
                                        onValueChange = { draftKey = it },
                                        singleLine = true,
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.settings_mdblist_key_hint),
                                                color = MaterialTheme.wb.colors.textMuted,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    val changed = draftKey.trim() != settings.mdblistApiKey.trim()
                                    WbPillButton(
                                        label = stringResource(R.string.action_save),
                                        onClick = { viewModel.setMdblistApiKey(draftKey) },
                                        enabled = changed,
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.wb.colors.borderSubtle.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            var draftSaKey by remember(settings.streamingAvailabilityApiKey) {
                                mutableStateOf(settings.streamingAvailabilityApiKey)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_streaming_availability_key_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.wb.colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.settings_streaming_availability_key_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.wb.colors.textMuted,
                                )
                                val saUriHandler = LocalUriHandler.current
                                val saLinkInteraction = remember { MutableInteractionSource() }
                                val saLinkShape = RoundedCornerShape(8.dp)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .adaptiveFocus(saLinkInteraction, saLinkShape, scale = false)
                                        .clip(saLinkShape)
                                        .clickable(
                                            interactionSource = saLinkInteraction,
                                            indication = LocalIndication.current,
                                        ) {
                                            runCatching {
                                                saUriHandler.openUri(StreamingAvailabilityApi.DEVELOPER_PORTAL_URL)
                                            }
                                        }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_streaming_availability_get_key),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.wb.colors.accent,
                                        textDecoration = TextDecoration.Underline,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = MaterialTheme.wb.colors.accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedTextField(
                                        value = draftSaKey,
                                        onValueChange = { draftSaKey = it },
                                        singleLine = true,
                                        placeholder = {
                                            Text(
                                                text = stringResource(R.string.settings_streaming_availability_key_hint),
                                                color = MaterialTheme.wb.colors.textMuted,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    val saChanged = draftSaKey.trim() != settings.streamingAvailabilityApiKey.trim()
                                    WbPillButton(
                                        label = stringResource(R.string.action_save),
                                        onClick = { viewModel.setStreamingAvailabilityApiKey(draftSaKey) },
                                        enabled = saChanged,
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "theme") {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_theme),
                        subtitle = "Multi-color palettes inspired by Color Hunt — or build your own.",
                        icon = Icons.Rounded.Palette,
                    ) {
                        PaletteGallerySection(
                            activeTheme = settings.theme,
                            customPalettes = settings.customPalettes,
                            activeCustomPaletteId = settings.activeCustomPaletteId,
                            onSelectPreset = viewModel::setTheme,
                            onSelectCustom = { viewModel.selectCustomPalette(it.id) },
                            onCreateCustom = onCreateCustomPalette,
                            onEditCustom = onEditCustomPalette,
                            onDeleteCustom = { viewModel.deleteCustomPalette(it.id) },
                        )
                    }
                }

                if (!isTv) {
                    item(key = "nav-bar-style") {
                        SettingsSectionCard(
                            title = stringResource(R.string.settings_nav_bar_style),
                            subtitle = stringResource(R.string.settings_nav_bar_style_summary),
                            icon = Icons.Rounded.Tune,
                        ) {
                            NavBarStyleGallery(
                                selected = settings.navBarStyle,
                                onSelect = viewModel::setNavBarStyle,
                            )
                        }
                    }
                }

                item(key = "scale") {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_display),
                        subtitle = stringResource(R.string.settings_scale_summary),
                        icon = Icons.Rounded.Tune,
                    ) {
                        ScaleSlider(
                            label = stringResource(R.string.settings_ui_scale),
                            value = settings.uiScale,
                            range = UI_SCALE_MIN..UI_SCALE_MAX,
                            onValueChange = viewModel::setUiScale,
                        )
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(thickness = 1.dp, color = tokens.colors.borderSubtle)
                        Spacer(Modifier.height(14.dp))
                        ScaleSlider(
                            label = stringResource(R.string.settings_poster_scale),
                            value = settings.posterScale,
                            range = POSTER_SCALE_MIN..POSTER_SCALE_MAX,
                            onValueChange = viewModel::setPosterScale,
                        )
                    }
                }

                item(key = "artwork") {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_artwork),
                        subtitle = stringResource(R.string.settings_artwork_language_note),
                        icon = Icons.Rounded.Image,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_artwork_language),
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.colors.textSecondary,
                        )
                        Spacer(Modifier.height(8.dp))
                        ArtworkLanguageRow(
                            selected = settings.artworkLanguage,
                            onSelect = viewModel::setArtworkLanguage,
                        )
                    }
                }
            }

            SettingsSection.PLAYBACK -> {
                item(key = "playback-group") {
                    SettingsGroupCard {
                        GroupedToggleRow(
                            icon = Icons.Rounded.SkipNext,
                            title = stringResource(R.string.settings_auto_next),
                            checked = settings.autoPlayNext,
                            onCheckedChange = viewModel::setAutoPlayNext,
                        )
                        InsetDivider()
                        GroupedToggleRow(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            title = stringResource(R.string.settings_background_play),
                            summary = stringResource(R.string.settings_background_play_summary),
                            checked = settings.backgroundPlayback,
                            onCheckedChange = viewModel::setBackgroundPlayback,
                        )
                        InsetDivider()
                        GroupedToggleRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = stringResource(R.string.settings_normalize_audio),
                            summary = stringResource(R.string.settings_normalize_audio_summary),
                            checked = settings.normalizeAudio,
                            onCheckedChange = viewModel::setNormalizeAudio,
                        )
                        InsetDivider()
                        GroupedToggleRow(
                            icon = Icons.Rounded.Movie,
                            title = stringResource(R.string.settings_autoplay_trailers),
                            summary = stringResource(R.string.settings_autoplay_trailers_summary),
                            checked = settings.autoplayTrailers,
                            onCheckedChange = viewModel::setAutoplayTrailers,
                        )
                        if (settings.autoplayTrailers) {
                            InsetDivider()
                            GroupedToggleRow(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                title = stringResource(R.string.settings_trailer_mute_button),
                                summary = stringResource(R.string.settings_trailer_mute_button_summary),
                                checked = settings.trailerMuteButton,
                                onCheckedChange = viewModel::setTrailerMuteButton,
                            )
                        }
                    }
                }

                item(key = "battery") {
                    BatteryOptimizationCard()
                }
            }

            SettingsSection.SUBTITLES -> {
                item(key = "subtitles-style") {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_subtitles),
                        icon = Icons.Rounded.Subtitles,
                    ) {
                        val style = settings.subtitleStyle()
                        SubtitlePreview(style = style)

                        Spacer(Modifier.height(16.dp))
                        SubsectionLabel(stringResource(R.string.settings_subtitle_size))
                        Spacer(Modifier.height(8.dp))
                        SubtitleSizeRow(
                            selected = style.size,
                            onSelect = viewModel::setSubtitleSize,
                        )

                        Spacer(Modifier.height(16.dp))
                        SubsectionLabel(stringResource(R.string.settings_subtitle_background))
                        Spacer(Modifier.height(8.dp))
                        SubtitleBackgroundColumn(
                            selected = style.background,
                            onSelect = viewModel::setSubtitleBackground,
                        )

                        if (style.usesEdge) {
                            Spacer(Modifier.height(16.dp))
                            SubsectionLabel(stringResource(R.string.settings_subtitle_edge_width))
                            Spacer(Modifier.height(8.dp))
                            SubtitleEdgeWidthRow(
                                selected = style.edgeWidth,
                                onSelect = viewModel::setSubtitleEdgeWidth,
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        SubsectionLabel(stringResource(R.string.settings_subtitle_color))
                        Spacer(Modifier.height(8.dp))
                        SubtitleColorRow(
                            selected = style.textColor,
                            onSelect = viewModel::setSubtitleTextColor,
                        )

                        Spacer(Modifier.height(16.dp))
                        SubsectionLabel(stringResource(R.string.settings_subtitle_opacity))
                        Spacer(Modifier.height(8.dp))
                        SubtitleOpacityRow(
                            selected = style.backgroundOpacity,
                            onSelect = viewModel::setSubtitleBackgroundOpacity,
                            enabled = style.background == SubtitleBackground.BACKGROUND ||
                                style.background == SubtitleBackground.FULL_BACKGROUND,
                        )
                    }
                }

                item(key = "subtitle-bold") {
                    SettingsGroupCard {
                        GroupedToggleRow(
                            icon = Icons.Rounded.FormatBold,
                            title = stringResource(R.string.settings_subtitle_bold),
                            checked = settings.subtitleBold,
                            onCheckedChange = viewModel::setSubtitleBold,
                        )
                    }
                }

                item(key = "subtitle-online") {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_subtitle_online),
                        subtitle = stringResource(R.string.settings_subtitle_sources_note),
                        icon = Icons.Rounded.AutoAwesome,
                    ) {
                        SubsectionLabel(stringResource(R.string.settings_subtitle_sources))
                        Spacer(Modifier.height(8.dp))
                        SubtitleProviderRow(
                            enabled = settings.subtitleProviders,
                            onToggle = viewModel::toggleSubtitleProvider,
                        )

                        if (SubtitleProvider.OPEN_SUBTITLES_API in settings.subtitleProviders) {
                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider(thickness = 1.dp, color = tokens.colors.borderSubtle)
                            Spacer(Modifier.height(14.dp))
                            SubtitleApiKeyField(
                                saved = settings.subtitleApiKey,
                                onSave = viewModel::setSubtitleApiKey,
                            )
                        }
                    }
                }
            }

            SettingsSection.EXTENSIONS -> {
                val standardExtensions = installedExtensions.filterNot { it.isShortReels }
                val shortReelsExtensions = installedExtensions.filter { it.isShortReels }
                val standardUpdates = extensionUpdateCounts.standard
                val shortReelsUpdates = extensionUpdateCounts.shortReels

                item(key = "extensions-manager") {
                    SettingsGroupCard {
                        GroupedActionRow(
                            icon = Icons.Rounded.LiveTv,
                            title = stringResource(R.string.settings_extensions_tv_movie),
                            summary = stringResource(R.string.settings_extensions_tv_movie_summary),
                            trailingValue = when {
                                standardExtensions.size == 1 -> stringResource(R.string.settings_extensions_count_one)
                                standardExtensions.isNotEmpty() -> stringResource(
                                    R.string.settings_extensions_count_many,
                                    standardExtensions.size,
                                )
                                else -> null
                            },
                            badgeCount = standardUpdates,
                            accent = true,
                            onClick = { onOpenExtensions(SourceCollection.STANDARD) },
                        )
                        InsetDivider()
                        GroupedActionRow(
                            icon = Icons.Rounded.SmartDisplay,
                            title = stringResource(R.string.settings_extensions_shorts),
                            summary = stringResource(R.string.settings_extensions_shorts_summary),
                            trailingValue = when {
                                shortReelsExtensions.size == 1 -> stringResource(R.string.settings_extensions_count_one)
                                shortReelsExtensions.isNotEmpty() -> stringResource(
                                    R.string.settings_extensions_count_many,
                                    shortReelsExtensions.size,
                                )
                                else -> null
                            },
                            badgeCount = shortReelsUpdates,
                            accent = true,
                            onClick = { onOpenExtensions(SourceCollection.SHORT_REELS) },
                        )
                        InsetDivider()
                        GroupedToggleRow(
                            icon = Icons.Rounded.SystemUpdate,
                            title = stringResource(R.string.settings_auto_update_extensions),
                            summary = stringResource(R.string.settings_auto_update_extensions_summary),
                            checked = settings.autoUpdateExtensions,
                            onCheckedChange = viewModel::setAutoUpdateExtensions,
                        )
                    }
                }

                if (installedExtensions.isEmpty()) {
                    item(key = "installed-extensions-empty") {
                        SettingsSectionCard(
                            title = stringResource(R.string.settings_extensions_installed),
                            subtitle = stringResource(R.string.settings_extensions_installed_summary),
                            icon = Icons.Rounded.Apps,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.colors.surface)
                                    .padding(14.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_extensions_none_installed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.colors.textMuted,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingsPillButton(
                                    label = stringResource(R.string.settings_extensions_tv_movie),
                                    icon = Icons.Rounded.LiveTv,
                                    primary = true,
                                    onClick = { onOpenExtensions(SourceCollection.STANDARD) },
                                )
                                SettingsPillButton(
                                    label = stringResource(R.string.settings_extensions_shorts),
                                    icon = Icons.Rounded.SmartDisplay,
                                    onClick = { onOpenExtensions(SourceCollection.SHORT_REELS) },
                                )
                            }
                        }
                    }
                } else {
                    if (standardExtensions.isNotEmpty()) {
                        item(key = "installed-extensions-standard") {
                            SettingsSectionCard(
                                title = stringResource(R.string.settings_extensions_installed_tv_movie),
                                subtitle = stringResource(R.string.settings_extensions_installed_summary),
                                icon = Icons.Rounded.LiveTv,
                                trailingBadge = "${standardExtensions.size}",
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    standardExtensions.forEach { extension ->
                                        InstalledExtensionSettingsRow(
                                            extension = extension,
                                            isUpdating = extension.pkgName in updatingExtensions,
                                            onUpdate = { viewModel.updateExtension(extension) },
                                            onOpenSettings = extension
                                                .takeIf { it.hasConfigurableSources() }
                                                ?.let { { onOpenExtensionSettings(it) } },
                                            onUninstall = { viewModel.uninstallExtension(extension) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (shortReelsExtensions.isNotEmpty()) {
                        item(key = "installed-extensions-shorts") {
                            SettingsSectionCard(
                                title = stringResource(R.string.settings_extensions_installed_shorts),
                                subtitle = stringResource(R.string.settings_extensions_installed_summary),
                                icon = Icons.Rounded.SmartDisplay,
                                trailingBadge = "${shortReelsExtensions.size}",
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    shortReelsExtensions.forEach { extension ->
                                        InstalledExtensionSettingsRow(
                                            extension = extension,
                                            isUpdating = extension.pkgName in updatingExtensions,
                                            onUpdate = { viewModel.updateExtension(extension) },
                                            onOpenSettings = extension
                                                .takeIf { it.hasConfigurableSources() }
                                                ?.let { { onOpenExtensionSettings(it) } },
                                            onUninstall = { viewModel.uninstallExtension(extension) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "nsfw") {
                    SettingsGroupCard {
                        GroupedToggleRow(
                            icon = Icons.Rounded.Visibility,
                            title = stringResource(R.string.settings_nsfw),
                            checked = settings.nsfwSourcesEnabled,
                            onCheckedChange = viewModel::setNsfwEnabled,
                        )
                    }
                }

                item(key = "repos") {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_repos),
                        subtitle = stringResource(R.string.settings_repos_summary),
                        icon = Icons.Rounded.Extension,
                        trailingBadge = if (settings.repos.isNotEmpty()) {
                            "${settings.repos.count { it.enabled }}/${settings.repos.size}"
                        } else {
                            null
                        },
                    ) {
                        if (settings.repos.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.colors.surface)
                                    .padding(14.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_repos_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.colors.textMuted,
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                settings.repos.forEach { repo ->
                                    RepoRow(
                                        repo = repo,
                                        onToggle = { viewModel.setRepoEnabled(repo.url, it) },
                                        onRemove = { viewModel.removeRepo(repo.url) },
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        if (isTv && !repoEditing) {
                            SettingsPillButton(
                                label = repoDraft.ifBlank {
                                    stringResource(R.string.settings_repos_hint)
                                },
                                icon = Icons.Rounded.Add,
                                onClick = { onRepoEditingChange(true) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            OutlinedTextField(
                                value = repoDraft,
                                onValueChange = onRepoDraftChange,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.settings_repos_hint),
                                        color = tokens.colors.textMuted,
                                    )
                                },
                                isError = repoError != null,
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = tokens.colors.surface,
                                    unfocusedContainerColor = tokens.colors.surface,
                                    focusedBorderColor = tokens.colors.accent,
                                    unfocusedBorderColor = tokens.colors.borderSubtle,
                                    focusedTextColor = tokens.colors.textPrimary,
                                    unfocusedTextColor = tokens.colors.textPrimary,
                                    cursorColor = tokens.colors.accent,
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { onSubmitRepo() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(repoFieldFocus),
                            )

                            LaunchedEffect(repoEditing) {
                                if (repoEditing) {
                                    runCatching { repoFieldFocus.requestFocus() }
                                }
                            }
                        }

                        repoError?.let { message ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.colors.danger,
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SettingsPillButton(
                                label = stringResource(R.string.settings_repos_add),
                                icon = Icons.Rounded.Add,
                                primary = true,
                                onClick = onSubmitRepo,
                            )
                            if (settings.repos.isNotEmpty()) {
                                SettingsPillButton(
                                    label = stringResource(R.string.settings_repos_clear),
                                    onClick = onClearRepos,
                                )
                            }
                        }
                    }
                }
            }

            SettingsSection.STORAGE -> {
                item(key = "storage-usage") {
                    StorageOverviewCard(
                        state = storageState,
                        onRequestClearDownloads = onRequestClearDownloads,
                    )
                }

                item(key = "download-prefs") {
                    SettingsGroupCard {
                        GroupedToggleRow(
                            icon = Icons.Rounded.Wifi,
                            title = stringResource(R.string.settings_download_wifi_only),
                            summary = stringResource(R.string.settings_download_wifi_only_summary),
                            checked = settings.downloadWifiOnly,
                            onCheckedChange = viewModel::setDownloadWifiOnly,
                        )
                    }
                }

                item(key = "download-concurrency") {
                    DownloadConcurrencyCard(
                        selected = settings.downloadConcurrency,
                        onSelect = viewModel::setDownloadConcurrency,
                    )
                }

                if (storageState.volumes.size > 1) {
                    item(key = "download-volume") {
                        DownloadVolumeCard(
                            state = storageState,
                            onSelect = viewModel::setDownloadVolume,
                        )
                    }
                }

                item(key = "cache-actions") {
                    val emptyLabel = stringResource(R.string.settings_video_cache_empty)
                    SettingsGroupCard {
                        GroupedActionRow(
                            icon = Icons.Rounded.Image,
                            title = stringResource(R.string.settings_image_cache_clear),
                            summary = stringResource(R.string.settings_image_cache_summary),
                            trailingValue = if (storageState.imageCacheBytes > 0L) {
                                formatBytes(storageState.imageCacheBytes)
                            } else {
                                emptyLabel
                            },
                            onClick = viewModel::clearImageCache,
                        )
                        InsetDivider()
                        GroupedActionRow(
                            icon = Icons.Rounded.Public,
                            title = stringResource(R.string.settings_webview_cache_clear),
                            summary = stringResource(R.string.settings_webview_cache_summary),
                            trailingValue = if (storageState.webViewCacheBytes > 0L) {
                                formatBytes(storageState.webViewCacheBytes)
                            } else {
                                emptyLabel
                            },
                            onClick = viewModel::clearWebViewCache,
                        )
                        InsetDivider()
                        GroupedActionRow(
                            icon = Icons.Rounded.CleaningServices,
                            title = stringResource(R.string.settings_video_cache_clear),
                            summary = stringResource(R.string.settings_video_cache_summary),
                            trailingValue = if (storageState.videoCacheBytes > 0L) {
                                formatBytes(storageState.videoCacheBytes)
                            } else {
                                emptyLabel
                            },
                            onClick = viewModel::clearVideoCache,
                        )
                        InsetDivider()
                        GroupedActionRow(
                            icon = Icons.Rounded.DeleteSweep,
                            title = stringResource(R.string.settings_all_cache_clear),
                            summary = stringResource(R.string.settings_all_cache_summary),
                            trailingValue = if (storageState.totalCacheBytes > 0L) {
                                formatBytes(storageState.totalCacheBytes)
                            } else {
                                emptyLabel
                            },
                            accent = true,
                            onClick = viewModel::clearAllCache,
                        )
                    }
                }

                item(key = "cleanup-actions") {
                    SettingsGroupCard {
                        GroupedActionRow(
                            icon = Icons.Rounded.History,
                            title = stringResource(R.string.settings_clear_history),
                            onClick = viewModel::clearHistory,
                        )
                        InsetDivider()
                        GroupedActionRow(
                            icon = Icons.Rounded.BookmarkRemove,
                            title = stringResource(R.string.settings_clear_list),
                            onClick = viewModel::clearWatchlist,
                        )
                        InsetDivider()
                        GroupedActionRow(
                            icon = Icons.Rounded.DeleteForever,
                            title = stringResource(R.string.settings_clear_downloads),
                            trailingValue = storageState.usedBytes.takeIf { it > 0L }?.let(::formatBytes),
                            destructive = true,
                            onClick = onRequestClearDownloads,
                        )
                    }
                }
            }

            SettingsSection.ABOUT -> {
                item(key = "about-hero") {
                    AboutHeroCard(
                        updateState = updateState,
                        currentVersion = viewModel.currentVersion,
                        onCheck = viewModel::checkForUpdates,
                        onDownload = viewModel::downloadUpdate,
                        onSkip = viewModel::skipUpdate,
                        onDismiss = viewModel::dismissUpdateState,
                    )
                }

                item(key = "auto-update") {
                    SettingsGroupCard {
                        GroupedToggleRow(
                            icon = Icons.Rounded.SystemUpdate,
                            title = stringResource(R.string.settings_auto_check_updates),
                            checked = settings.autoCheckUpdates,
                            onCheckedChange = viewModel::setAutoCheckUpdates,
                        )
                    }
                }

                if (changelog.isNotEmpty()) {
                    item(key = "changelog") {
                        SettingsSectionCard(
                            title = stringResource(R.string.settings_whats_new),
                            icon = Icons.Rounded.AutoAwesome,
                        ) {
                            ChangelogList(entries = changelog)
                        }
                    }
                }

                item(key = "licences") {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_licences),
                        icon = Icons.Rounded.Gavel,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_licence_watchbox),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.colors.textSecondary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.settings_licence_nuvio),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ Navigation chrome

@Composable
private fun VersionBadge(version: String, highlight: Boolean) {
    val tokens = MaterialTheme.wb
    val bg = if (highlight) tokens.colors.accent.copy(alpha = 0.20f) else tokens.colors.surfaceContainerHigh
    val textColor = if (highlight) tokens.colors.accent else tokens.colors.textMuted
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(WbTokens.Radius.glassCapsule))
            .background(bg)
            .padding(horizontal = 11.dp, vertical = 4.dp),
    ) {
        Text(
            text = version,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
        )
    }
}

@Composable
private fun UpdateCountBadge(
    count: Int,
    inverted: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val text = if (count > 99) "99+" else count.toString()
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (inverted) tokens.colors.heroOnPrimaryCta else tokens.colors.danger)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.wbType.tabularSm,
            fontWeight = FontWeight.Bold,
            color = if (inverted) tokens.colors.accent else Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun RailNavItem(
    section: SettingsSection,
    subtitle: String,
    selected: Boolean,
    showBadge: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val hasAlert = showBadge || badgeCount > 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(
                if (selected) tokens.colors.surfaceContainerHigh else Color.Transparent,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (selected) tokens.colors.accent else tokens.colors.surfaceContainerLow,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = section.icon,
                contentDescription = null,
                tint = if (selected) tokens.colors.onAccent else tokens.colors.textSecondary,
                modifier = Modifier.size(19.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = stringResource(section.titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) tokens.colors.textPrimary else tokens.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (hasAlert) tokens.colors.accent else tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        when {
            badgeCount > 0 -> UpdateCountBadge(count = badgeCount)
            showBadge -> Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent),
            )
        }
    }
}

@Composable
private fun CompactCategoryChip(
    section: SettingsSection,
    selected: Boolean,
    showBadge: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)

    Row(
        modifier = Modifier
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(if (selected) tokens.colors.heroPrimaryCta else tokens.colors.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = section.icon,
            contentDescription = null,
            tint = if (selected) tokens.colors.heroOnPrimaryCta else tokens.colors.textSecondary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(section.titleRes),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) tokens.colors.heroOnPrimaryCta else tokens.colors.textSecondary,
            maxLines = 1,
        )
        when {
            badgeCount > 0 -> UpdateCountBadge(count = badgeCount, inverted = selected)
            showBadge && !selected -> Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent),
            )
        }
    }
}

@Composable
private fun SectionHeroHeader(section: SettingsSection) {
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tokens.colors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = section.icon,
                contentDescription = null,
                tint = tokens.colors.accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(section.titleRes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.colors.textPrimary,
            )
            Text(
                text = stringResource(section.descRes),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
            )
        }
    }
}

// ------------------------------------------------------------ Cards & rows

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    subtitle: String? = null,
    trailingBadge: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceContainerLow)
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (trailingBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(WbTokens.Radius.glassCapsule))
                        .background(tokens.colors.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = tokens.colors.textSecondary,
                    )
                }
            }
        }
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
            )
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceContainerLow),
        content = content,
    )
}

@Composable
private fun InsetDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.wb.colors.borderSubtle,
        modifier = Modifier.padding(start = 60.dp, end = 16.dp),
    )
}

@Composable
private fun SubsectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.wb.colors.textMuted,
    )
}

@Composable
private fun GroupedToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val tokens = MaterialTheme.wb
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, RoundedCornerShape(14.dp), scale = false)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (checked) tokens.colors.accent.copy(alpha = 0.14f) else tokens.colors.surfaceElevated,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) tokens.colors.accent else tokens.colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = tokens.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            summary?.let {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = tokens.colors.onAccent,
                checkedTrackColor = tokens.colors.accent,
                uncheckedThumbColor = tokens.colors.textMuted,
                uncheckedTrackColor = tokens.colors.surface,
            ),
        )
    }
}

@Composable
private fun GroupedActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    summary: String? = null,
    trailingValue: String? = null,
    badgeCount: Int = 0,
    accent: Boolean = false,
    destructive: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val tokens = MaterialTheme.wb
    val iconTint = when {
        destructive -> tokens.colors.danger
        accent -> tokens.colors.accent
        else -> tokens.colors.textSecondary
    }
    val iconBg = when {
        destructive -> tokens.colors.danger.copy(alpha = 0.14f)
        accent -> tokens.colors.accent.copy(alpha = 0.14f)
        else -> tokens.colors.surfaceElevated
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .adaptiveFocus(interaction, RoundedCornerShape(14.dp), scale = false)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = when {
                    destructive -> tokens.colors.danger
                    accent -> tokens.colors.accent
                    else -> tokens.colors.textPrimary
                },
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                )
            }
        }
        if (badgeCount > 0) {
            UpdateCountBadge(count = badgeCount)
        } else if (trailingValue != null) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal,
                color = if (accent) tokens.colors.accent else tokens.colors.textMuted,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = tokens.colors.textMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val fill = if (primary) tokens.colors.heroPrimaryCta else tokens.colors.surfaceContainerHigh
    val contentColor = if (primary) tokens.colors.heroOnPrimaryCta else tokens.colors.textPrimary

    Row(
        modifier = modifier
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(fill)
            .then(
                if (primary) Modifier else Modifier.border(1.dp, tokens.colors.borderDefault, shape),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ------------------------------------------------------------ Rich section cards

@Composable
private fun BatteryOptimizationCard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = MaterialTheme.wb

    var exempt by remember { mutableStateOf(BatteryOptimization.isExempt(context)) }
    var unavailable by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exempt = BatteryOptimization.isExempt(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val badgeColor = if (exempt) tokens.colors.success else tokens.colors.warning

    SettingsSectionCard(
        title = stringResource(R.string.settings_battery),
        icon = Icons.Rounded.BatteryChargingFull,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(
                        if (exempt) {
                            R.string.settings_battery_badge_ok
                        } else {
                            R.string.settings_battery_badge_restricted
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeColor,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (exempt) {
                stringResource(R.string.settings_battery_unrestricted)
            } else {
                stringResource(R.string.settings_battery_restricted)
            },
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textMuted,
        )
        if (unavailable) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_battery_unavailable),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.danger,
            )
        }
        Spacer(Modifier.height(14.dp))
        SettingsPillButton(
            label = if (exempt) {
                stringResource(R.string.settings_battery_manage)
            } else {
                stringResource(R.string.settings_battery_allow)
            },
            primary = !exempt,
            onClick = {
                val launched = when (batteryActionFor(exempt)) {
                    BatteryAction.MANAGE -> BatteryOptimization.openSettings(context)
                    BatteryAction.REQUEST -> BatteryOptimization.requestExemption(context) ||
                        BatteryOptimization.openSettings(context)
                }
                unavailable = !launched
            },
        )
    }
}

@Composable
private fun StorageOverviewCard(
    state: StorageUiState,
    onRequestClearDownloads: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val deleteInteraction = remember { MutableInteractionSource() }
    val appUsedBytes = state.usedBytes + state.totalCacheBytes
    val volumeTotal = state.selectedVolumeTotalBytes
        .coerceAtLeast(appUsedBytes + state.freeBytes)
        .coerceAtLeast(1L)
    val otherUsedBytes = (volumeTotal - state.freeBytes - appUsedBytes).coerceAtLeast(0L)

    // Guarantee a visible minimum slice for any non-zero category so megabyte-scale downloads
    // or cache do not vanish on 128-512 GB devices.
    val downloadsWeight = if (state.usedBytes > 0L) {
        (state.usedBytes.toFloat() / volumeTotal.toFloat()).coerceAtLeast(0.05f)
    } else {
        0f
    }
    val cacheWeight = if (state.totalCacheBytes > 0L) {
        (state.totalCacheBytes.toFloat() / volumeTotal.toFloat()).coerceAtLeast(0.05f)
    } else {
        0f
    }
    val otherWeight = if (otherUsedBytes > 0L) {
        (otherUsedBytes.toFloat() / volumeTotal.toFloat()).coerceAtLeast(0.03f)
    } else {
        0f
    }
    val freeWeight = if (state.freeBytes > 0L) {
        (state.freeBytes.toFloat() / volumeTotal.toFloat()).coerceAtLeast(0.04f)
    } else {
        0f
    }

    SettingsSectionCard(
        title = stringResource(R.string.settings_storage_used),
        icon = Icons.Rounded.SdStorage,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StorageStatTile(
                label = stringResource(R.string.settings_storage_downloads_label),
                value = formatBytes(state.usedBytes),
                dotColor = tokens.colors.accent,
                modifier = Modifier.weight(1f),
            )
            StorageStatTile(
                label = stringResource(R.string.settings_storage_cache_label),
                value = formatBytes(state.totalCacheBytes),
                dotColor = tokens.colors.info,
                modifier = Modifier.weight(1f),
            )
            StorageStatTile(
                label = stringResource(R.string.settings_storage_free_label),
                value = formatBytes(state.freeBytes),
                dotColor = tokens.colors.textMuted,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))

        // Segmented capacity bar: Downloads (accent) + Cache (info) + Other device usage (slate) + Free track.
        val barShape = RoundedCornerShape(5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(barShape)
                .background(tokens.colors.surface)
                .border(1.dp, tokens.colors.borderSubtle, barShape),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (downloadsWeight > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(downloadsWeight)
                        .background(tokens.colors.accent),
                )
            }
            if (cacheWeight > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(cacheWeight)
                        .background(tokens.colors.info),
                )
            }
            if (otherWeight > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(otherWeight)
                        .background(tokens.colors.textMuted.copy(alpha = 0.42f)),
                )
            }
            if (freeWeight > 0f) {
                Spacer(modifier = Modifier.weight(freeWeight))
            }
        }

        if (otherUsedBytes > 0L || state.selectedVolumeTotalBytes > 0L) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (otherUsedBytes > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(tokens.colors.textMuted.copy(alpha = 0.55f)),
                        )
                        Text(
                            text = "System & apps · ${formatBytes(otherUsedBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (state.selectedVolumeTotalBytes > 0L) {
                    Text(
                        text = "${formatBytes(state.freeBytes)} / ${formatBytes(state.selectedVolumeTotalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val deleteShape = RoundedCornerShape(12.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .adaptiveFocus(deleteInteraction, deleteShape, scale = false)
                .clip(deleteShape)
                .background(tokens.colors.danger.copy(alpha = 0.12f))
                .border(1.dp, tokens.colors.danger.copy(alpha = 0.34f), deleteShape)
                .clickable(
                    interactionSource = deleteInteraction,
                    indication = LocalIndication.current,
                    onClick = onRequestClearDownloads,
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteForever,
                contentDescription = null,
                tint = tokens.colors.danger,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.settings_clear_downloads),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.danger,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.usedBytes > 0L) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(tokens.colors.danger.copy(alpha = 0.18f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = formatBytes(state.usedBytes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.danger,
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageStatTile(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.colors.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = tokens.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AboutHeroCard(
    updateState: UpdateUiState,
    currentVersion: String,
    onCheck: () -> Unit,
    onDownload: (AppUpdate) -> Unit,
    onSkip: (AppUpdate) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(WbTokens.Radius.sheet)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        tokens.colors.accent.copy(alpha = 0.20f),
                        tokens.colors.surfaceContainerHigh,
                    ),
                ),
            )
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_watchbox_brand),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(56.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "WatchBox",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = tokens.colors.textPrimary,
                )
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(thickness = 1.dp, color = tokens.colors.borderSubtle)
        Spacer(Modifier.height(14.dp))

        when (updateState) {
            is UpdateUiState.Available -> {
                Text(
                    text = stringResource(R.string.update_available, updateState.update.versionName),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.accent,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Installed: $currentVersion · ${updateState.update.apkSizeBytes.asMegabytes()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                )

                updateState.update.releaseNotes.takeIf { it.isNotBlank() }?.let { notes ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(14.dp))

                val downloadFocus = remember { FocusRequester() }
                val isFocusDriven = LocalLayoutMetrics.current.isFocusDriven
                LaunchedEffect(updateState.update.versionName) {
                    if (!isFocusDriven) return@LaunchedEffect
                    repeat(UPDATE_FOCUS_ATTEMPTS) {
                        withFrameNanos { }
                        runCatching { downloadFocus.requestFocus() }
                        delay(UPDATE_FOCUS_RETRY_MS)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsPillButton(
                        label = stringResource(R.string.update_download),
                        icon = Icons.Rounded.CloudDownload,
                        primary = true,
                        onClick = { onDownload(updateState.update) },
                        focusRequester = downloadFocus,
                    )
                    SettingsPillButton(
                        label = stringResource(R.string.update_skip),
                        onClick = { onSkip(updateState.update) },
                    )
                }
            }

            is UpdateUiState.Downloading -> {
                Text(
                    text = stringResource(R.string.update_downloading, updateState.percent),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = tokens.colors.textPrimary,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { updateState.percent / 100f },
                    color = tokens.colors.accent,
                    trackColor = tokens.colors.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
            }

            UpdateUiState.Launching -> {
                Text(
                    text = stringResource(R.string.update_launching),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textSecondary,
                )
            }

            UpdateUiState.Checking -> {
                Text(
                    text = stringResource(R.string.update_checking),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textSecondary,
                )
            }

            UpdateUiState.UpToDate -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.update_up_to_date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.success,
                        modifier = Modifier.weight(1f),
                    )
                    SettingsPillButton(
                        label = stringResource(R.string.settings_check_now),
                        icon = Icons.Rounded.Cached,
                        onClick = onDismiss,
                    )
                }
            }

            is UpdateUiState.Failed -> {
                Text(
                    text = stringResource(R.string.update_failed, updateState.message),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.danger,
                )
                Spacer(Modifier.height(10.dp))
                SettingsPillButton(
                    label = stringResource(R.string.settings_check_now),
                    icon = Icons.Rounded.Cached,
                    onClick = onCheck,
                )
            }

            UpdateUiState.Idle -> {
                SettingsPillButton(
                    label = stringResource(R.string.settings_check_now),
                    icon = Icons.Rounded.Cached,
                    primary = true,
                    onClick = onCheck,
                )
            }
        }
    }
}

@Composable
private fun ChangelogList(entries: List<ReleaseNote>) {
    val tokens = MaterialTheme.wb

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        entries.forEachIndexed { index, entry ->
            if (index > 0) {
                HorizontalDivider(thickness = 1.dp, color = tokens.colors.borderSubtle)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(tokens.colors.accent.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = entry.version,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.colors.accent,
                    )
                }

                entry.notes.takeIf { it.isNotBlank() }?.let { notes ->
                    WbMarkdownText(
                        markdown = notes,
                        textColor = tokens.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun InstalledExtensionSettingsRow(
    extension: Extension.Installed,
    isUpdating: Boolean,
    onUpdate: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onUninstall: () -> Unit,
) {
    val tokens = MaterialTheme.wb
    val updateInteraction = remember { MutableInteractionSource() }
    val settingsInteraction = remember { MutableInteractionSource() }
    val deleteInteraction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    val meta = remember(extension) {
        buildString {
            append("v${extension.versionName}")
            if (extension.lang.isNotBlank()) append(" · ${extension.lang.uppercase()}")
            append(" · ${extension.sources.size} source")
            if (extension.sources.size != 1) append("s")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.colors.surfaceCard),
            contentAlignment = Alignment.Center,
        ) {
            ExtensionIconSlot(
                drawable = extension.icon,
                iconUrl = null,
                modifier = Modifier.size(32.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = extension.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (extension.hasUpdate) {
            val updatePillShape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .adaptiveFocus(updateInteraction, updatePillShape, scale = false)
                    .clip(updatePillShape)
                    .background(tokens.colors.accent)
                    .clickable(
                        enabled = !isUpdating,
                        interactionSource = updateInteraction,
                        indication = LocalIndication.current,
                        onClick = onUpdate,
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(
                        color = tokens.colors.onAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(13.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = stringResource(R.string.extensions_update),
                        tint = tokens.colors.onAccent,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.settings_extensions_update_available),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.onAccent,
                )
            }
        }

        if (onOpenSettings != null) {
            val pillShape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .adaptiveFocus(settingsInteraction, pillShape, scale = false)
                    .clip(pillShape)
                    .background(tokens.colors.accent.copy(alpha = 0.14f))
                    .border(
                        width = 1.dp,
                        color = tokens.colors.accent.copy(alpha = 0.35f),
                        shape = pillShape,
                    )
                    .clickable(
                        interactionSource = settingsInteraction,
                        indication = LocalIndication.current,
                        onClick = onOpenSettings,
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.extensions_settings),
                    tint = tokens.colors.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.settings_extensions_configure),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.colors.accent,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.settings_extensions_no_prefs),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
            )
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .adaptiveFocus(deleteInteraction, RoundedCornerShape(10.dp), scale = false)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.colors.danger.copy(alpha = 0.12f))
                .border(1.dp, tokens.colors.danger.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = deleteInteraction,
                    indication = LocalIndication.current,
                    onClick = onUninstall,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.extensions_uninstall),
                tint = tokens.colors.danger,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RepoRow(
    repo: ExtensionRepo,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val removeInteraction = remember { MutableInteractionSource() }
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.colors.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (repo.enabled) tokens.colors.success else tokens.colors.textDisabled),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = repo.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (repo.enabled) {
                    tokens.colors.textPrimary
                } else {
                    tokens.colors.textMuted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = repo.url,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Switch(
            checked = repo.enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = tokens.colors.onAccent,
                checkedTrackColor = tokens.colors.accent,
                uncheckedThumbColor = tokens.colors.textMuted,
                uncheckedTrackColor = tokens.colors.surfaceCard,
            ),
        )

        Box(
            modifier = Modifier
                .size(34.dp)
                .adaptiveFocus(removeInteraction, RoundedCornerShape(10.dp), scale = false)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.colors.surfaceElevated)
                .clickable(
                    interactionSource = removeInteraction,
                    indication = LocalIndication.current,
                    onClick = onRemove,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.settings_repos_remove),
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DownloadVolumeCard(
    state: StorageUiState,
    onSelect: (String) -> Unit,
) {
    SettingsSectionCard(
        title = stringResource(R.string.settings_download_location),
        subtitle = stringResource(R.string.settings_download_location_summary),
        icon = Icons.Rounded.SdStorage,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.volumes.forEach { volume ->
                val selected = volume.id == state.selectedVolume
                val name = stringResource(
                    if (volume.isRemovable) {
                        R.string.settings_volume_removable
                    } else {
                        R.string.settings_volume_internal
                    },
                    formatBytes(volume.freeBytes),
                )
                SettingsPillButton(
                    label = name,
                    icon = if (selected) Icons.Rounded.Check else null,
                    primary = selected,
                    onClick = { onSelect(volume.id) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DownloadConcurrencyCard(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    SettingsSectionCard(
        title = stringResource(R.string.settings_download_concurrency),
        subtitle = stringResource(R.string.settings_download_concurrency_summary),
        icon = Icons.Rounded.Speed,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (count in DOWNLOAD_CONCURRENCY_MIN..DOWNLOAD_CONCURRENCY_MAX) {
                WbChip(
                    label = count.toString(),
                    selected = count == selected,
                    onClick = { onSelect(count) },
                )
            }
        }
    }
}

private fun Long.asMegabytes(): String = "%.1f MB".format(this / 1024.0 / 1024.0)

private fun String.looksLikeHttpUrl(): Boolean {
    val trimmed = trim()
    if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false
    val host = trimmed.substringAfter("://").substringBefore('/')
    return host.isNotBlank() && host.contains('.')
}

private const val UPDATE_FOCUS_ATTEMPTS = 12
private const val UPDATE_FOCUS_RETRY_MS = 60L
private val TWO_PANE_BREAKPOINT = 600.dp
private val RAIL_WIDTH = 264.dp
private val DETAIL_MAX_WIDTH = 760.dp
