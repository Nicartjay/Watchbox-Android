package space.nicart.watchbox.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import space.nicart.watchbox.R

/**
 * Geometric display typeface (Outfit, twin of Radikal) for headers, titles, and big typography.
 */
val DisplayFont: FontFamily = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
)

/**
 * Clean geometric UI typeface (Plus Jakarta Sans, twin of Bambino N) for body, labels, and system UI.
 */
val UiFont: FontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
)

/** Material3 type ramp pairing [DisplayFont] headers with [UiFont] UI elements. */
private fun wbTypography(): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = TextStyle(
            fontFamily = DisplayFont,
            fontSize = WbTokens.Type.pageDisplay,
            lineHeight = WbTokens.Type.pageDisplayLine,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
        ),
        displayMedium = base.displayMedium.copy(
            fontFamily = DisplayFont,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        ),
        displaySmall = TextStyle(
            fontFamily = DisplayFont,
            fontSize = 32.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = DisplayFont,
            fontSize = 28.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = DisplayFont,
            fontSize = 26.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
        ),
        headlineSmall = base.headlineSmall.copy(
            fontFamily = DisplayFont,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.25).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = DisplayFont,
            fontSize = 20.sp,
            lineHeight = WbTokens.Type.materialTitleLargeLine,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = UiFont,
            fontSize = WbTokens.Type.bodyLg,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.15).sp,
        ),
        titleSmall = base.titleSmall.copy(
            fontFamily = UiFont,
            fontWeight = FontWeight.SemiBold,
        ),
        bodyLarge = TextStyle(
            fontFamily = UiFont,
            fontSize = WbTokens.Type.bodyApp,
            lineHeight = WbTokens.Type.bodyAppLine,
            fontWeight = FontWeight.Normal,
        ),
        bodyMedium = TextStyle(
            fontFamily = UiFont,
            fontSize = WbTokens.Type.bodyMd,
            lineHeight = WbTokens.Type.bodyMdLine,
            fontWeight = FontWeight.Normal,
        ),
        bodySmall = TextStyle(
            fontFamily = UiFont,
            fontSize = WbTokens.Type.bodySm,
            lineHeight = WbTokens.Type.bodySmLine,
            fontWeight = FontWeight.Normal,
        ),
        labelLarge = TextStyle(
            fontFamily = UiFont,
            fontSize = WbTokens.Type.bodyMd,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        labelMedium = TextStyle(
            fontFamily = UiFont,
            fontSize = WbTokens.Type.labelSm,
            lineHeight = WbTokens.Type.labelSmLine,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = UiFont,
            fontSize = WbTokens.Type.labelXs,
            lineHeight = WbTokens.Type.labelXsLine,
            fontWeight = FontWeight.Medium,
        ),
    )
}

private fun materialColorSchemeFor(tokens: WbThemeTokens): ColorScheme {
    val c = tokens.colors
    return if (c.isLight) {
        lightColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            primaryContainer = c.focusBackground,
            onPrimaryContainer = c.textPrimary,
            secondary = c.accentStrong,
            onSecondary = c.onAccent,
            tertiary = c.warning,
            onTertiary = Color(0xFF121216),
            background = c.background,
            onBackground = c.textPrimary,
            surface = c.surface,
            onSurface = c.textPrimary,
            surfaceVariant = c.surfaceContainerHigh,
            onSurfaceVariant = c.textSecondary,
            surfaceContainerLowest = c.surface,
            surfaceContainerLow = c.surfaceContainerLow,
            surfaceContainer = c.background,
            surfaceContainerHigh = c.surfaceContainerHigh,
            surfaceContainerHighest = c.surfaceCard,
            outline = c.borderDefault,
            outlineVariant = c.borderSubtle,
            error = c.danger,
            onError = Color.White,
        )
    } else {
        darkColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            primaryContainer = c.focusBackground,
            onPrimaryContainer = c.textPrimary,
            secondary = c.accentStrong,
            onSecondary = c.onAccent,
            tertiary = c.warning,
            onTertiary = Color(0xFF121216),
            background = c.background,
            onBackground = c.textPrimary,
            surface = c.surface,
            onSurface = c.textPrimary,
            surfaceVariant = c.surfaceCard,
            onSurfaceVariant = c.textSecondary,
            surfaceContainerLowest = c.background,
            surfaceContainerLow = c.surfaceContainerLow,
            surfaceContainer = c.surface,
            surfaceContainerHigh = c.surfaceContainerHigh,
            surfaceContainerHighest = c.surfaceCard,
            outline = c.borderDefault,
            outlineVariant = c.borderSubtle,
            error = c.danger,
            onError = Color.White,
        )
    }
}

private fun cinemaRippleFor(isLight: Boolean): RippleConfiguration = RippleConfiguration(
    color = if (isLight) Color(0xFF121216) else Color.White,
    rippleAlpha = RippleAlpha(
        draggedAlpha = if (isLight) 0.10f else 0.14f,
        focusedAlpha = if (isLight) 0.10f else 0.12f,
        hoveredAlpha = if (isLight) 0.06f else 0.08f,
        pressedAlpha = if (isLight) 0.10f else 0.14f,
    ),
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Updates system bar icon contrast to match light vs dark surfaces cleanly on API 24+.
 */
@Composable
private fun ApplySystemBarsAppearance(isLight: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = remember(view) { view.context.findActivity()?.window } ?: return
    SideEffect {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = isLight
        controller.isAppearanceLightNavigationBars = isLight
    }
}

/**
 * Scoped theme override used by dynamic poster-tinted Detail screens and the always-dark player.
 */
@Composable
fun WatchBoxDynamicThemeOverride(
    tokens: WbThemeTokens,
    updateSystemBars: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = remember(tokens) { materialColorSchemeFor(tokens) }
    val ripple = remember(tokens.colors.isLight) { cinemaRippleFor(tokens.colors.isLight) }

    if (updateSystemBars) {
        ApplySystemBarsAppearance(isLight = tokens.colors.isLight)
    }

    CompositionLocalProvider(
        LocalWbTokens provides tokens,
        LocalRippleConfiguration provides ripple,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

/**
 * Root theme.
 *
 * Supports both light ([AppTheme.CINEMA_LIGHT], default) and dark presets while keeping font
 * scaling pinned at 1x on the root density so dense player and hero lockups stay proportioned
 * with [uiScale].
 */
@Composable
fun WatchBoxTheme(
    appTheme: AppTheme = AppTheme.Default,
    /** Active user-created palette when [appTheme] is [AppTheme.CUSTOM]. */
    customPalette: CustomThemePalette? = null,
    /** Multiplier for text and spacing; see [LocalPosterScale] for posters. */
    uiScale: Float = 1f,
    /** Multiplier for poster and card sizes only. */
    posterScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val tokens = remember(appTheme, customPalette) { wbThemeTokens(appTheme, customPalette) }
    val typography = remember { wbTypography() }
    val typeScale = remember { wbTypeScale() }
    val reduceMotion = rememberReduceMotion()
    val colorScheme = remember(tokens) { materialColorSchemeFor(tokens) }
    val cinemaRipple = remember(tokens.colors.isLight) { cinemaRippleFor(tokens.colors.isLight) }

    ApplySystemBarsAppearance(isLight = tokens.colors.isLight)

    val density = LocalDensity.current
    val fixedDensity = remember(density.density, uiScale) {
        Density(density = density.density * uiScale, fontScale = 1f)
    }

    val context = LocalContext.current
    val config = LocalConfiguration.current
    val rawWidthDp = config.screenWidthDp
    val rawHeightDp = config.screenHeightDp
    val widthDp = (rawWidthDp / uiScale).toInt()
    val heightDp = (rawHeightDp / uiScale).toInt()

    val layoutMetrics = remember(widthDp) {
        layoutMetricsFor(detectFormFactor(context, widthDp), widthDp)
    }
    val foldableState = rememberFoldableState(
        widthDp = widthDp,
        heightDp = heightDp,
        isTv = layoutMetrics.isTv,
    )

    CompositionLocalProvider(
        LocalWbTokens provides tokens,
        LocalWbTypeScale provides typeScale,
        LocalLayoutMetrics provides layoutMetrics,
        LocalFoldableState provides foldableState,
        LocalPosterScale provides posterScale,
        LocalReduceMotion provides reduceMotion,
        LocalDensity provides fixedDensity,
        LocalRippleConfiguration provides cinemaRipple,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}

/** `MaterialTheme.wb` — resolved design tokens. */
val MaterialTheme.wb: WbThemeTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalWbTokens.current

/** `MaterialTheme.wbType` — the extended type scale. */
val MaterialTheme.wbType: WbTypeScale
    @Composable
    @ReadOnlyComposable
    get() = LocalWbTypeScale.current
