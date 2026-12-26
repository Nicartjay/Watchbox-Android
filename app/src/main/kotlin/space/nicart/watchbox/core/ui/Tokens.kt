package space.nicart.watchbox.core.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens for WatchBox's Hybrid Cinema Glass UI.
 *
 * Raw scales live in [WbTokens]; resolved, theme-aware values live in [WbThemeTokens] and
 * are reached via `MaterialTheme.wb`.
 */
object WbTokens {

    /** Spacing scale (4dp / 8dp rhythm). */
    object Space {
        val none = 0.dp
        val hairline = 0.5.dp
        val s1 = 1.dp
        val s2 = 2.dp
        val s3 = 3.dp
        val s4 = 4.dp
        val s5 = 5.dp
        val s6 = 6.dp
        val s7 = 7.dp
        val s8 = 8.dp
        val s10 = 10.dp
        val s12 = 12.dp
        val s14 = 14.dp
        val s16 = 16.dp
        val s18 = 18.dp
        val s20 = 20.dp
        val s22 = 22.dp
        val s24 = 24.dp
        val s28 = 28.dp
        val s32 = 32.dp
        val s36 = 36.dp
        val s40 = 40.dp
        val s48 = 48.dp
        val s56 = 56.dp
        val s64 = 64.dp
        val s72 = 72.dp
        val s80 = 80.dp
        val s96 = 96.dp
    }

    /** Corner radii aligned to concentric cinema surfaces. */
    object Radius {
        val none = 0.dp
        val xs = 4.dp
        val sm = 6.dp
        val md = 10.dp
        val lg = 14.dp
        val xl = 18.dp
        val xxl = 24.dp
        val full = 999.dp

        val card = xl
        val compactCard = md
        val sheet = 26.dp
        val dialog = xxl
        val button = full
        val chip = full
        val poster = md
        val landscapeCard = 12.dp
        val hubTile = lg
        val glassCapsule = full
        val avatar = full
        val playerPanel = xxl
    }

    /** Border widths. */
    object Border {
        val hairline = 0.5.dp
        val thin = 1.dp
        val medium = 2.dp
    }

    /** Elevation. */
    object Elevation {
        val none = 0.dp
        val raised = 2.dp
        val modal = 10.dp
        val overlay = 14.dp
        val playerControls = 4.dp
    }

    /** Alpha values. */
    object Opacity {
        const val INVISIBLE = 0f
        const val DISABLED = 0.38f
        const val SECONDARY = 0.74f
        const val MUTED = 0.62f
        const val SELECTED = 0.14f
        const val HOVER = 0.08f
        const val PRESSED = 0.14f
        const val SUBTLE = 0.06f
        const val MEDIUM = 0.52f
        const val STRONG = 0.78f
        const val OVERLAY_LIGHT = 0.35f
        const val OVERLAY_MEDIUM = 0.58f
        const val OVERLAY_HEAVY = 0.84f
        const val VISIBLE = 1f
    }

    /** Legacy motion durations + easings (prefer [WbMotion] springs for new UI). */
    object Motion {
        const val INSTANT = 0
        const val FAST = 150
        const val NORMAL = 220
        const val SHEET_ENTER = 300
        const val SHEET_EXIT = 220
        const val SLOW = 400
        const val CINEMATIC = 700

        val standard = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
        val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val decelerate = CubicBezierEasing(0f, 0f, 0f, 1f)
        val accelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    }

    /** Icon sizes. */
    object Icon {
        val xs = 12.dp
        val sm = 16.dp
        val md = 20.dp
        val lg = 24.dp
        val xl = 32.dp
        val xxl = 40.dp
    }

    /** Raw type scale with Apple HIG optical proportions. */
    object Type {
        val labelXs = 11.sp
        val labelXsLine = 14.sp
        val labelSm = 12.sp
        val labelSmLine = 16.sp
        val bodySm = 13.sp
        val bodySmLine = 18.sp
        val bodyMd = 14.sp
        val bodyMdLine = 20.sp
        val bodyApp = 15.sp
        val bodyAppLine = 22.sp
        val bodyLg = 16.sp
        val bodyLgLine = 22.sp
        val titleSm = 18.sp
        val titleSmLine = 23.sp
        val titleMd = 21.sp
        val titleMdLine = 26.sp
        val headline = 26.sp
        val headlineLine = 32.sp
        val titleLg = 28.sp
        val titleLgLine = 34.sp
        val displaySm = 34.sp
        val displaySmLine = 40.sp
        val pageDisplay = 38.sp
        val pageDisplayLine = 44.sp
        val displayMd = 48.sp
        val displayMdLine = 54.sp
        val materialTitleLargeLine = 24.sp

        val trackingNone = 0.sp
        val trackingPageDisplay = (-1.1).sp
        val trackingHeadline = (-0.6).sp
        val trackingLabel = 0.7.sp
    }

    /** Width breakpoints in dp. */
    object Breakpoint {
        val phone = 0.dp
        val largePhone = 420.dp
        val tablet = 600.dp
        val largeTablet = 840.dp
        val desktop = 1024.dp
        val playerWide = 1280.dp
    }

    /** Stacking order. */
    object Z {
        const val BASE = 0f
        const val STICKY_HEADER = 2f
        const val NAVIGATION = 4f
        const val SHEET = 8f
        const val DIALOG = 10f
        const val PLAYER_OVERLAY = 12f
        const val TOAST = 16f
    }
}

/** Resolved semantic colours for both Content and Liquid Glass layers. */
@Immutable
data class WbColorTokens(
    val isLight: Boolean,
    val background: Color,
    val backgroundAmoled: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceCard: Color,
    val surfaceContainerLow: Color,
    val surfaceContainerHigh: Color,
    val surfaceGlassRegular: Color,
    val surfaceGlassClear: Color,
    val glassRimTop: Color,
    val glassRimBottom: Color,
    val surfaceSheet: Color,
    val surfaceDialog: Color,
    val surfacePopover: Color,
    val nativeChrome: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textDisabled: Color,
    val textInverse: Color,
    val accent: Color,
    val accentStrong: Color,
    val onAccent: Color,
    /** Luminous primary hero action fill (crisp cinema white #FFFFFF) and dark ink. */
    val heroPrimaryCta: Color,
    val heroOnPrimaryCta: Color,
    val ambientGlow: Color,
    val focusRing: Color,
    val focusBackground: Color,
    val borderSubtle: Color,
    val borderDefault: Color,
    val borderStrong: Color,
    val borderFocus: Color,
    val borderSelected: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    val neutral: Color,
    val overlayScrim: Color,
    val overlayHover: Color,
    val overlayPressed: Color,
    val overlaySelected: Color,
    val overlayDisabled: Color,
    val shimmer: Color,
    val skeleton: Color,
    val playerControlsBackground: Color,
    val playerControlsForeground: Color,
    val playerTimelineTrack: Color,
    val playerTimelineFill: Color,
    val playerSubtitlePreview: Color,
    val playerBuffering: Color,
    val parentalGuide: Color,
)

/** Semantic spacing. */
@Immutable
data class WbSpacingTokens(
    val screenHorizontal: androidx.compose.ui.unit.Dp = 16.dp,
    val screenTop: androidx.compose.ui.unit.Dp = 10.dp,
    val screenBottom: androidx.compose.ui.unit.Dp = 18.dp,
    val sectionGap: androidx.compose.ui.unit.Dp = 28.dp,
    val listGap: androidx.compose.ui.unit.Dp = 12.dp,
    val railGap: androidx.compose.ui.unit.Dp = 12.dp,
    val cardPadding: androidx.compose.ui.unit.Dp = 18.dp,
    val cardPaddingCompact: androidx.compose.ui.unit.Dp = 14.dp,
    val controlGap: androidx.compose.ui.unit.Dp = 8.dp,
    val dialogPadding: androidx.compose.ui.unit.Dp = 22.dp,
    val sheetPadding: androidx.compose.ui.unit.Dp = 20.dp,
    val playerOverlayPadding: androidx.compose.ui.unit.Dp = 24.dp,
)

/** Shapes derived from [WbTokens.Radius]. */
@Immutable
data class WbShapeTokens(
    val card: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.card),
    val compactCard: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.compactCard),
    val sheet: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.sheet),
    val dialog: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.dialog),
    val button: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.button),
    val chip: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.chip),
    val poster: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.poster),
    val landscapeCard: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.landscapeCard),
    val hubTile: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.hubTile),
    val glassCapsule: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.glassCapsule),
    val avatar: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.avatar),
    val playerPanel: RoundedCornerShape = RoundedCornerShape(WbTokens.Radius.playerPanel),
)

/** Per-component constants. */
@Immutable
data class WbComponentTokens(
    val navItemShape: RoundedCornerShape = RoundedCornerShape(999.dp),
    val navIconSize: androidx.compose.ui.unit.Dp = 24.dp,
    val navItemMaxWidth: androidx.compose.ui.unit.Dp = 150.dp,
    val sheetMaxWidth: androidx.compose.ui.unit.Dp = 520.dp,
    val dialogMaxWidth: androidx.compose.ui.unit.Dp = 460.dp,
    val chipHorizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
    val chipVerticalPadding: androidx.compose.ui.unit.Dp = 10.dp,
    val posterRadius: androidx.compose.ui.unit.Dp = 10.dp,
    val avatarSize: androidx.compose.ui.unit.Dp = 48.dp,
    val playerPanelMaxWidth: androidx.compose.ui.unit.Dp = 600.dp,
)

@Immutable
data class WbThemeTokens(
    val colors: WbColorTokens,
    val spacing: WbSpacingTokens = WbSpacingTokens(),
    val shapes: WbShapeTokens = WbShapeTokens(),
    val components: WbComponentTokens = WbComponentTokens(),
)

/**
 * Builds the resolved token set for [theme] (and [customPalette] when [theme] is [AppTheme.CUSTOM]).
 */
fun wbThemeTokens(
    theme: AppTheme,
    customPalette: CustomThemePalette? = null,
): WbThemeTokens {
    val p = paletteFor(theme, customPalette)

    val background = Color(p.background)
    val surface = Color(p.backgroundElevated)
    val card = Color(p.backgroundCard)
    val accent = Color(p.secondary)
    val onAccent = Color(p.onSecondary)
    val highlight = Color(p.highlight)
    val brandOrange = Color(0xFFF8B432)

    if (p.isLight) {
        val ink = Color(0xFF121216)
        val containerLow = surface
        val containerHigh = lerp(background, ink, 0.06f)
        val textSecondary = Color(0xFF5A606A)
        val textMuted = Color(0xFF8B9096)

        return WbThemeTokens(
            colors = WbColorTokens(
                isLight = true,
                background = background,
                backgroundAmoled = Color.Black,
                surface = surface,
                surfaceElevated = surface,
                surfaceCard = card,
                surfaceContainerLow = containerLow,
                surfaceContainerHigh = containerHigh,
                surfaceGlassRegular = surface.copy(alpha = 0.90f),
                surfaceGlassClear = surface.copy(alpha = 0.72f),
                glassRimTop = ink.copy(alpha = 0.14f),
                glassRimBottom = ink.copy(alpha = 0.06f),
                surfaceSheet = surface,
                surfaceDialog = surface,
                surfacePopover = card,
                nativeChrome = background,
                textPrimary = ink,
                textSecondary = textSecondary,
                textMuted = textMuted,
                textDisabled = textMuted.copy(alpha = WbTokens.Opacity.DISABLED),
                textInverse = Color.White,
                accent = accent,
                accentStrong = Color(p.secondaryVariant),
                onAccent = onAccent,
                heroPrimaryCta = accent,
                heroOnPrimaryCta = onAccent,
                ambientGlow = lerp(accent, highlight, 0.25f),
                focusRing = Color(p.focusRing),
                focusBackground = Color(p.focusBackground),
                borderSubtle = ink.copy(alpha = 0.08f),
                borderDefault = ink.copy(alpha = 0.16f),
                borderStrong = ink.copy(alpha = 0.28f),
                borderFocus = Color(p.focusRing),
                borderSelected = accent.copy(alpha = WbTokens.Opacity.STRONG),
                success = Color(0xFF10B981),
                warning = brandOrange,
                danger = Color(0xFFE11D48),
                info = accent,
                neutral = textMuted,
                overlayScrim = Color.Black.copy(alpha = 0.42f),
                overlayHover = ink.copy(alpha = 0.05f),
                overlayPressed = ink.copy(alpha = 0.10f),
                overlaySelected = accent.copy(alpha = 0.12f),
                overlayDisabled = ink.copy(alpha = 0.12f),
                shimmer = ink.copy(alpha = 0.06f),
                skeleton = containerHigh,
                playerControlsBackground = Color.Black.copy(alpha = 0.72f),
                playerControlsForeground = Color.White,
                playerTimelineTrack = ink.copy(alpha = 0.14f),
                playerTimelineFill = accent,
                playerSubtitlePreview = Color.Black.copy(alpha = 0.55f),
                playerBuffering = accent,
                parentalGuide = Color(0xFF7F1D1D),
            ),
        )
    }

    val containerLow = surface
    val containerHigh = card
    val borderBase = Color(p.borderTint)
    val textMuted = Color(0xFF8B9096)
    val textSecondary = Color(0xFFB4B8C0)

    return WbThemeTokens(
        colors = WbColorTokens(
            isLight = false,
            background = background,
            backgroundAmoled = Color.Black,
            surface = surface,
            surfaceElevated = surface,
            surfaceCard = card,
            surfaceContainerLow = containerLow,
            surfaceContainerHigh = containerHigh,
            surfaceGlassRegular = surface.copy(alpha = 0.90f),
            surfaceGlassClear = background.copy(alpha = 0.62f),
            glassRimTop = Color.White.copy(alpha = 0.16f),
            glassRimBottom = Color.White.copy(alpha = 0.06f),
            surfaceSheet = surface,
            surfaceDialog = surface,
            surfacePopover = card,
            nativeChrome = background,
            textPrimary = Color(0xFFF3F6FA),
            textSecondary = textSecondary,
            textMuted = textMuted,
            textDisabled = textMuted.copy(alpha = WbTokens.Opacity.DISABLED),
            textInverse = background,
            accent = accent,
            accentStrong = Color(p.secondaryVariant),
            onAccent = onAccent,
            heroPrimaryCta = accent,
            heroOnPrimaryCta = onAccent,
            ambientGlow = lerp(accent, highlight, 0.35f),
            focusRing = Color(p.focusRing),
            focusBackground = Color(p.focusBackground),
            borderSubtle = Color.White.copy(alpha = 0.09f),
            borderDefault = Color.White.copy(alpha = 0.18f),
            borderStrong = borderBase,
            borderFocus = Color(p.focusRing),
            borderSelected = accent.copy(alpha = WbTokens.Opacity.STRONG),
            success = Color(0xFF34D399),
            warning = brandOrange,
            danger = Color(0xFFF43F5E),
            info = highlight,
            neutral = textMuted,
            overlayScrim = Color.Black.copy(alpha = WbTokens.Opacity.OVERLAY_MEDIUM),
            overlayHover = Color.White.copy(alpha = WbTokens.Opacity.HOVER),
            overlayPressed = Color.White.copy(alpha = WbTokens.Opacity.PRESSED),
            overlaySelected = Color.White.copy(alpha = WbTokens.Opacity.SELECTED),
            overlayDisabled = Color.Black.copy(alpha = WbTokens.Opacity.DISABLED),
            shimmer = Color.White.copy(alpha = 0.08f),
            skeleton = containerLow,
            playerControlsBackground = Color.Black.copy(alpha = 0.72f),
            playerControlsForeground = Color.White,
            playerTimelineTrack = Color.White.copy(alpha = 0.26f),
            playerTimelineFill = accent,
            playerSubtitlePreview = Color.Black.copy(alpha = 0.55f),
            playerBuffering = accent,
            parentalGuide = Color(0xFF5D1F1F),
        ),
    )
}

internal val LocalWbTokens = compositionLocalOf {
    wbThemeTokens(AppTheme.Default)
}
