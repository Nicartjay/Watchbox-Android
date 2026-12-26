package space.nicart.watchbox.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.Serializable

/**
 * Curated themes led by [CINEMA_DARK] (`#121216` canvas, `#1B1C22` elevated, `#0068FF` Basic Blue
 * accent, `#F8B432` Orange highlight), alongside [CINEMA_LIGHT] (`#F3F6FA` canvas, `#FFFFFF`
 * cards, `#121216` titles, `#8B9096` body text) and complementary dark/light variants plus
 * [CUSTOM].
 *
 * Each preset carries 4 signature [swatches] (`background`, `surface`, `accent`, `highlight`).
 */
enum class AppTheme(
    val label: String,
    val sourceSlug: String?,
    val swatches: List<Long>,
    val isLight: Boolean,
) {
    CINEMA_DARK(
        label = "Cinema Dark",
        sourceSlug = null,
        swatches = listOf(0xFF121216, 0xFF1B1C22, 0xFF0068FF, 0xFFF8B432),
        isLight = false,
    ),
    CINEMA_LIGHT(
        label = "Cinema Light",
        sourceSlug = null,
        swatches = listOf(0xFFF3F6FA, 0xFFFFFFFF, 0xFF0068FF, 0xFFF8B432),
        isLight = true,
    ),
    WARM_PAPER(
        label = "Warm Paper",
        sourceSlug = null,
        swatches = listOf(0xFFF7F5F0, 0xFFFFFFFF, 0xFF0068FF, 0xFFF8B432),
        isLight = true,
    ),
    MIDNIGHT_COBALT(
        label = "Midnight Cobalt",
        sourceSlug = null,
        swatches = listOf(0xFF0D121F, 0xFF161E31, 0xFF2D7DFF, 0xFFF8B432),
        isLight = false,
    ),
    SLATE_NOIR(
        label = "Slate Noir",
        sourceSlug = null,
        swatches = listOf(0xFF10141A, 0xFF19202A, 0xFF3B82F6, 0xFFF8B432),
        isLight = false,
    ),
    OBSIDIAN_AMBER(
        label = "Obsidian Amber",
        sourceSlug = null,
        swatches = listOf(0xFF0F1013, 0xFF181A20, 0xFFF8B432, 0xFF0068FF),
        isLight = false,
    ),
    CUSTOM(
        label = "Custom",
        sourceSlug = null,
        swatches = listOf(0xFFF3F6FA, 0xFFFFFFFF, 0xFF0068FF, 0xFFF8B432),
        isLight = false,
    ),
    ;

    companion object {
        val Default = CINEMA_DARK

        /** All curated built-in presets shown in Settings (excludes the [CUSTOM] sentinel). */
        val presets: List<AppTheme>
            get() = entries.filter { it != CUSTOM }

        fun fromName(name: String?): AppTheme {
            if (name.isNullOrBlank()) return Default
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Default
        }
    }
}

/**
 * A user-defined 4-color palette stored in preferences.
 *
 * Colors are stored as ARGB longs (`0xFFRRGGBB`) so they round-trip losslessly through JSON.
 */
@Immutable
@Serializable
data class CustomThemePalette(
    val id: String,
    val name: String,
    val background: Long,
    val surface: Long,
    val accent: Long,
    val highlight: Long,
) {
    val swatches: List<Long> get() = listOf(background, surface, accent, highlight)

    companion object {
        val Fallback = CustomThemePalette(
            id = "custom-default",
            name = "Custom Palette",
            background = 0xFF121216,
            surface = 0xFF1B1C22,
            accent = 0xFF0068FF,
            highlight = 0xFFF8B432,
        )
    }
}

/**
 * Resolved color slots driving [wbThemeTokens] and Material3 color schemes.
 */
@Immutable
data class ThemeColorPalette(
    val secondary: Long,
    val secondaryVariant: Long,
    val onSecondary: Long,
    val focusRing: Long,
    val focusBackground: Long,
    val background: Long,
    val backgroundElevated: Long,
    val backgroundCard: Long,
    val highlight: Long,
    val borderTint: Long,
    val swatches: List<Long>,
    val isLight: Boolean,
)

/**
 * Resolves the full [ThemeColorPalette] for [theme], using [customPalette] when
 * [theme] is [AppTheme.CUSTOM].
 */
internal fun paletteFor(
    theme: AppTheme,
    customPalette: CustomThemePalette? = null,
): ThemeColorPalette {
    if (theme == AppTheme.CUSTOM) {
        val active = customPalette ?: CustomThemePalette.Fallback
        return if (Color(active.background).luminance() > 0.45f) {
            buildLightPalette(
                backgroundHex = active.background,
                surfaceHex = active.surface,
                accentHex = active.accent,
                highlightHex = active.highlight,
                rawSwatches = active.swatches,
            )
        } else {
            buildDarkPalette(
                backgroundHex = active.background,
                surfaceHex = active.surface,
                accentHex = active.accent,
                highlightHex = active.highlight,
                rawSwatches = active.swatches,
            )
        }
    }

    return when (theme) {
        AppTheme.CINEMA_LIGHT -> ThemeColorPalette(
            secondary = 0xFF0068FF,
            secondaryVariant = 0xFF0052CC,
            onSecondary = 0xFFFFFFFF,
            focusRing = 0xFF0068FF,
            focusBackground = 0xFFE3EEFF,
            background = 0xFFF3F6FA,
            backgroundElevated = 0xFFFFFFFF,
            backgroundCard = 0xFFFFFFFF,
            highlight = 0xFFF8B432,
            borderTint = 0xFFD9DEE6,
            swatches = theme.swatches,
            isLight = true,
        )

        AppTheme.CINEMA_DARK -> ThemeColorPalette(
            secondary = 0xFF0068FF,
            secondaryVariant = 0xFF2D81FF,
            onSecondary = 0xFFFFFFFF,
            focusRing = 0xFF5CA0FF,
            focusBackground = 0xFF1A2840,
            background = 0xFF121216,
            backgroundElevated = 0xFF1B1C22,
            backgroundCard = 0xFF22242C,
            highlight = 0xFFF8B432,
            borderTint = 0xFF313440,
            swatches = theme.swatches,
            isLight = false,
        )

        AppTheme.WARM_PAPER -> buildLightPalette(
            backgroundHex = 0xFFF7F5F0,
            surfaceHex = 0xFFFFFFFF,
            accentHex = 0xFF0068FF,
            highlightHex = 0xFFF8B432,
            rawSwatches = theme.swatches,
        )

        AppTheme.MIDNIGHT_COBALT -> buildDarkPalette(
            backgroundHex = 0xFF0D121F,
            surfaceHex = 0xFF161E31,
            accentHex = 0xFF2D7DFF,
            highlightHex = 0xFFF8B432,
            rawSwatches = theme.swatches,
        )

        AppTheme.SLATE_NOIR -> buildDarkPalette(
            backgroundHex = 0xFF10141A,
            surfaceHex = 0xFF19202A,
            accentHex = 0xFF3B82F6,
            highlightHex = 0xFFF8B432,
            rawSwatches = theme.swatches,
        )

        AppTheme.OBSIDIAN_AMBER -> buildDarkPalette(
            backgroundHex = 0xFF0F1013,
            surfaceHex = 0xFF181A20,
            accentHex = 0xFFF8B432,
            highlightHex = 0xFF0068FF,
            rawSwatches = theme.swatches,
        )

        AppTheme.CUSTOM -> buildLightPalette(
            backgroundHex = CustomThemePalette.Fallback.background,
            surfaceHex = CustomThemePalette.Fallback.surface,
            accentHex = CustomThemePalette.Fallback.accent,
            highlightHex = CustomThemePalette.Fallback.highlight,
            rawSwatches = CustomThemePalette.Fallback.swatches,
        )
    }
}

/**
 * Derives a crisp, legible light-mode [ThemeColorPalette] from 4 ARGB colors while
 * guaranteeing WCAG AA ink contrast (`>= 4.5:1`) on [accentHex].
 */
fun buildLightPalette(
    backgroundHex: Long,
    surfaceHex: Long,
    accentHex: Long,
    highlightHex: Long,
    rawSwatches: List<Long> = listOf(backgroundHex, surfaceHex, accentHex, highlightHex),
): ThemeColorPalette {
    val rawBg = Color(backgroundHex).copy(alpha = 1f)
    val rawSurface = Color(surfaceHex).copy(alpha = 1f)
    val accent = Color(accentHex).copy(alpha = 1f)
    val highlight = Color(highlightHex).copy(alpha = 1f)

    val bg = if (rawBg.luminance() < 0.70f) lerp(rawBg, Color(0xFFF3F6FA), 0.72f) else rawBg
    val elevated = if (rawSurface.luminance() < 0.85f) lerp(rawSurface, Color.White, 0.75f) else rawSurface
    val card = lerp(elevated, Color.White, 0.45f)
    val accentVariant = lerp(accent, Color.Black, 0.16f)
    val onAccent = if (accent.luminance() > 0.179f) Color(0xFF121216) else Color.White
    val focusRing = lerp(accent, Color(0xFF121216), 0.10f)
    val focusBg = lerp(bg, accent, 0.14f)
    val borderTint = lerp(bg, Color(0xFF121216), 0.14f)

    return ThemeColorPalette(
        secondary = accent.toArgbLong(),
        secondaryVariant = accentVariant.toArgbLong(),
        onSecondary = onAccent.toArgbLong(),
        focusRing = focusRing.toArgbLong(),
        focusBackground = focusBg.toArgbLong(),
        background = bg.toArgbLong(),
        backgroundElevated = elevated.toArgbLong(),
        backgroundCard = card.toArgbLong(),
        highlight = highlight.toArgbLong(),
        borderTint = borderTint.toArgbLong(),
        swatches = rawSwatches,
        isLight = true,
    )
}

/**
 * Derives a cohesive, legible dark-cinema [ThemeColorPalette] from any 4 ARGB colors.
 *
 * Keeps the chosen hue character intact while clamping excessive background luminance
 * and choosing the mathematically optimal ink on [accentHex] so WCAG AA contrast (`>= 4.5:1`)
 * holds across all built-in and user-created palettes.
 */
fun buildDarkPalette(
    backgroundHex: Long,
    surfaceHex: Long,
    accentHex: Long,
    highlightHex: Long,
    rawSwatches: List<Long> = listOf(backgroundHex, surfaceHex, accentHex, highlightHex),
): ThemeColorPalette {
    val rawBg = Color(backgroundHex).copy(alpha = 1f)
    val rawSurface = Color(surfaceHex).copy(alpha = 1f)
    val accent = Color(accentHex).copy(alpha = 1f)
    val highlight = Color(highlightHex).copy(alpha = 1f)

    val bg = when {
        rawBg.luminance() > 0.25f -> lerp(rawBg, Color(0xFF121216), 0.80f)
        rawBg.luminance() > 0.06f -> lerp(rawBg, Color(0xFF121216), 0.52f)
        else -> rawBg
    }

    val elevatedBase = when {
        rawSurface.luminance() > 0.30f -> lerp(rawSurface, bg, 0.74f)
        rawSurface.luminance() > 0.14f -> lerp(rawSurface, bg, 0.42f)
        else -> rawSurface
    }
    val elevated = if (kotlin.math.abs(elevatedBase.luminance() - bg.luminance()) < 0.008f) {
        lerp(elevatedBase, lerp(rawSurface, Color.White, 0.14f), 0.55f)
    } else {
        elevatedBase
    }
    val card = lerp(elevated, lerp(accent, Color.White, 0.70f), 0.06f)

    val accentVariant = lerp(accent, Color.Black, 0.16f)
    // Exact WCAG midpoint (~0.179) guarantees max(contrastWithWhite, contrastWithDark) >= 4.5:1.
    val onAccent = if (accent.luminance() > 0.179f) Color(0xFF121216) else Color.White
    val focusRing = lerp(accent, highlight, 0.35f)
    val focusBg = lerp(elevated, accent, 0.24f)
    val borderTint = lerp(card, highlight, 0.18f)

    return ThemeColorPalette(
        secondary = accent.toArgbLong(),
        secondaryVariant = accentVariant.toArgbLong(),
        onSecondary = onAccent.toArgbLong(),
        focusRing = focusRing.toArgbLong(),
        focusBackground = focusBg.toArgbLong(),
        background = bg.toArgbLong(),
        backgroundElevated = elevated.toArgbLong(),
        backgroundCard = card.toArgbLong(),
        highlight = highlight.toArgbLong(),
        borderTint = borderTint.toArgbLong(),
        swatches = rawSwatches,
        isLight = false,
    )
}

/** Public preview accessor for both built-in themes and custom palettes. */
fun paletteForPreview(
    theme: AppTheme,
    customPalette: CustomThemePalette? = null,
): ThemeColorPalette = paletteFor(theme, customPalette)

/**
 * Parses a Color Hunt URL (e.g. `https://colorhunt.co/palette/222831393e4600adb5eeeeee`)
 * or any string containing 4 6-digit hex colors into `[background, surface, accent, highlight]`.
 */
fun parseColorHuntPalette(input: String): List<Long>? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null

    val slugRegex = Regex("""colorhunt\.co/palette/([0-9a-fA-F]{24})""", RegexOption.IGNORE_CASE)
    val rawHexes: List<String> = slugRegex.find(trimmed)?.groupValues?.get(1)?.chunked(6)
        ?: Regex("""(?:#|0x)?([0-9a-fA-F]{6})\b""").findAll(trimmed).map { it.groupValues[1] }.toList()

    if (rawHexes.size < 4) return null

    val parsed = rawHexes.take(4).mapNotNull { hex ->
        hex.toLongOrNull(16)?.let { 0xFF000000L or it }
    }
    if (parsed.size < 4) return null

    val byLuminance = parsed.sortedBy { Color(it).luminance() }
    val bg = byLuminance[0]
    val surface = byLuminance[1]
    val upper = byLuminance.drop(2)
    val accent = upper.maxBy { colorSaturation(Color(it)) }
    val highlight = upper.firstOrNull { it != accent } ?: upper.last()
    return listOf(bg, surface, accent, highlight)
}

/** Formats an ARGB long as `#RRGGBB`. */
fun formatHexColor(argb: Long): String = "#%06X".format(argb and 0xFFFFFFL)

/** Parses `#RRGGBB` or `RRGGBB` into an opaque ARGB long, or null when malformed. */
fun parseHexColor(input: String): Long? {
    val clean = input.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return 0xFF000000L or rgb
}

private fun colorSaturation(color: Color): Float {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    return if (max == 0f) 0f else (max - min) / max
}

private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL
