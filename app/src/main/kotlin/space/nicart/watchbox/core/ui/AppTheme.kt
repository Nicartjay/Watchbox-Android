package space.nicart.watchbox.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.Serializable

/**
 * Curated 4-color dark cinema palettes sourced from Color Hunt's Popular collection,
 * plus [CUSTOM] for user-created palettes.
 *
 * Each preset carries its 4 signature [swatches] (`background`, `surface`, `accent`, `highlight`)
 * so the whole UI — canvas, cards, borders, accents, and secondary highlights — transforms
 * coherently rather than swapping a single accent color.
 */
enum class AppTheme(
    val label: String,
    val sourceSlug: String?,
    val swatches: List<Long>,
) {
    MONOCHROME(
        label = "Obsidian",
        sourceSlug = null,
        swatches = listOf(0xFF0D0D0D, 0xFF1D1D1D, 0xFFF2F2F2, 0xFF9EA4AE),
    ),
    CYBER_TEAL(
        label = "Teal Slate",
        sourceSlug = "222831393e4600adb5eeeeee",
        swatches = listOf(0xFF222831, 0xFF393E46, 0xFF00ADB5, 0xFFEEEEEE),
    ),
    MIDNIGHT_NEON(
        label = "Midnight Rose",
        sourceSlug = "1a1a2e16213e0f3460e94560",
        swatches = listOf(0xFF1A1A2E, 0xFF16213E, 0xFFE94560, 0xFF5386E4),
    ),
    DEEP_FOREST(
        label = "Moody Forest",
        sourceSlug = "091413285a48408a71b0e4cc",
        swatches = listOf(0xFF091413, 0xFF285A48, 0xFF408A71, 0xFFB0E4CC),
    ),
    SUNSET_NAVY(
        label = "Sunset Navy",
        sourceSlug = "0000000b192c1e3e62ff6500",
        swatches = listOf(0xFF0B192C, 0xFF1E3E62, 0xFFFF6500, 0xFFFFB26B),
    ),
    ARCTIC_OCEAN(
        label = "Arctic Ocean",
        sourceSlug = "1b262c0f4c753282b8bbe1fa",
        swatches = listOf(0xFF1B262C, 0xFF0F4C75, 0xFF3282B8, 0xFFBBE1FA),
    ),
    ABYSS_SAGE(
        label = "Abyss Sage",
        sourceSlug = "040d12183d3d5c837493b1a6",
        swatches = listOf(0xFF040D12, 0xFF183D3D, 0xFF5C8374, 0xFF93B1A6),
    ),
    ROYAL_BERRY(
        label = "Royal Berry",
        sourceSlug = "2b2e4a53354a903749e84545",
        swatches = listOf(0xFF2B2E4A, 0xFF53354A, 0xFFE84545, 0xFFD97990),
    ),
    EARTHY_VINTAGE(
        label = "Vintage Moss",
        sourceSlug = "2c36393f4e4fa27b5cdcd7c9",
        swatches = listOf(0xFF2C3639, 0xFF3F4E4F, 0xFFA27B5C, 0xFFDCD7C9),
    ),
    GOLD_NAVY(
        label = "Noir Gold",
        sourceSlug = "10375c1a2a3aeb8317f3c623",
        swatches = listOf(0xFF0D2137, 0xFF163554, 0xFFF3C623, 0xFFEB8317),
    ),
    TERRACOTTA(
        label = "Terracotta",
        sourceSlug = "1919192d4263c84b31ecdbba",
        swatches = listOf(0xFF191919, 0xFF2D4263, 0xFFC84B31, 0xFFECDBBA),
    ),
    CUSTOM(
        label = "Custom",
        sourceSlug = null,
        swatches = listOf(0xFF121622, 0xFF1E2638, 0xFF6C63FF, 0xFF38BDF8),
    ),
    ;

    companion object {
        val Default = MONOCHROME

        /** Curated built-in presets shown in the palette gallery (excludes the [CUSTOM] sentinel). */
        val presets: List<AppTheme>
            get() = entries.filter { it != CUSTOM }

        fun fromName(name: String?): AppTheme {
            if (name.isNullOrBlank()) return Default
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return it }
            // Preserve user choices saved under the previous single-accent enum names.
            return when (name.uppercase()) {
                "WHITE" -> MONOCHROME
                "CRIMSON", "ROSE" -> MIDNIGHT_NEON
                "OCEAN" -> ARCTIC_OCEAN
                "VIOLET" -> ROYAL_BERRY
                "EMERALD" -> DEEP_FOREST
                "AMBER" -> GOLD_NAVY
                else -> Default
            }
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
            background = 0xFF121622,
            surface = 0xFF1E2638,
            accent = 0xFF6C63FF,
            highlight = 0xFF38BDF8,
        )
    }
}

/**
 * Resolved color slots driving [wbThemeTokens] and Material3's `darkColorScheme`.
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
        return buildDarkPalette(
            backgroundHex = active.background,
            surfaceHex = active.surface,
            accentHex = active.accent,
            highlightHex = active.highlight,
            rawSwatches = active.swatches,
        )
    }

    return when (theme) {
        AppTheme.MONOCHROME -> ThemeColorPalette(
            secondary = 0xFFF5F5F5,
            secondaryVariant = 0xFFD9DCE0,
            onSecondary = 0xFF111111,
            focusRing = 0xFFFFFFFF,
            focusBackground = 0xFF2B2D30,
            background = 0xFF0A0A0B,
            backgroundElevated = 0xFF161719,
            backgroundCard = 0xFF1F2124,
            highlight = 0xFFAAB2BD,
            borderTint = 0xFF32363C,
            swatches = theme.swatches,
        )

        AppTheme.CYBER_TEAL -> buildDarkPalette(
            backgroundHex = 0xFF14181E,
            surfaceHex = 0xFF222831,
            accentHex = 0xFF00ADB5,
            highlightHex = 0xFFEEEEEE,
            rawSwatches = theme.swatches,
        )

        AppTheme.MIDNIGHT_NEON -> buildDarkPalette(
            backgroundHex = 0xFF0E1020,
            surfaceHex = 0xFF1A1A2E,
            accentHex = 0xFFE94560,
            highlightHex = 0xFF5386E4,
            rawSwatches = theme.swatches,
        )

        AppTheme.DEEP_FOREST -> buildDarkPalette(
            backgroundHex = 0xFF081211,
            surfaceHex = 0xFF132923,
            accentHex = 0xFF408A71,
            highlightHex = 0xFFB0E4CC,
            rawSwatches = theme.swatches,
        )

        AppTheme.SUNSET_NAVY -> buildDarkPalette(
            backgroundHex = 0xFF070F1B,
            surfaceHex = 0xFF0E213A,
            accentHex = 0xFFFF6500,
            highlightHex = 0xFFFFB26B,
            rawSwatches = theme.swatches,
        )

        AppTheme.ARCTIC_OCEAN -> buildDarkPalette(
            backgroundHex = 0xFF0C151B,
            surfaceHex = 0xFF162834,
            accentHex = 0xFF3282B8,
            highlightHex = 0xFFBBE1FA,
            rawSwatches = theme.swatches,
        )

        AppTheme.ABYSS_SAGE -> buildDarkPalette(
            backgroundHex = 0xFF040D12,
            surfaceHex = 0xFF112A2B,
            accentHex = 0xFF5C8374,
            highlightHex = 0xFF93B1A6,
            rawSwatches = theme.swatches,
        )

        AppTheme.ROYAL_BERRY -> buildDarkPalette(
            backgroundHex = 0xFF141524,
            surfaceHex = 0xFF26233A,
            accentHex = 0xFFE84545,
            highlightHex = 0xFFD97990,
            rawSwatches = theme.swatches,
        )

        AppTheme.EARTHY_VINTAGE -> buildDarkPalette(
            backgroundHex = 0xFF141A1C,
            surfaceHex = 0xFF242E30,
            accentHex = 0xFFA27B5C,
            highlightHex = 0xFFDCD7C9,
            rawSwatches = theme.swatches,
        )

        AppTheme.GOLD_NAVY -> buildDarkPalette(
            backgroundHex = 0xFF091625,
            surfaceHex = 0xFF112842,
            accentHex = 0xFFF3C623,
            highlightHex = 0xFFEB8317,
            rawSwatches = theme.swatches,
        )

        AppTheme.TERRACOTTA -> buildDarkPalette(
            backgroundHex = 0xFF111216,
            surfaceHex = 0xFF1E283A,
            accentHex = 0xFFC84B31,
            highlightHex = 0xFFECDBBA,
            rawSwatches = theme.swatches,
        )

        AppTheme.CUSTOM -> buildDarkPalette(
            backgroundHex = CustomThemePalette.Fallback.background,
            surfaceHex = CustomThemePalette.Fallback.surface,
            accentHex = CustomThemePalette.Fallback.accent,
            highlightHex = CustomThemePalette.Fallback.highlight,
            rawSwatches = CustomThemePalette.Fallback.swatches,
        )
    }
}

/**
 * Derives a cohesive, legible dark-cinema [ThemeColorPalette] from any 4 ARGB colors.
 *
 * Keeps the user's chosen hue character intact while clamping excessive background luminance
 * so dark-mode text legibility and OLED contrast are never broken by bright custom inputs.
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

    // Keep the app canvas dark and atmospheric even if a user picks a lighter swatch.
    val bg = when {
        rawBg.luminance() > 0.25f -> lerp(rawBg, Color(0xFF090B0E), 0.78f)
        rawBg.luminance() > 0.08f -> lerp(rawBg, Color(0xFF080A0D), 0.45f)
        else -> rawBg
    }

    val elevatedBase = when {
        rawSurface.luminance() > 0.30f -> lerp(rawSurface, bg, 0.72f)
        rawSurface.luminance() > 0.14f -> lerp(rawSurface, bg, 0.36f)
        else -> rawSurface
    }
    // Guarantee visible layered depth between canvas, surface, and cards.
    val elevated = if (kotlin.math.abs(elevatedBase.luminance() - bg.luminance()) < 0.012f) {
        lerp(bg, Color.White, 0.07f)
    } else {
        elevatedBase
    }
    val card = lerp(elevated, lerp(accent, Color.White, 0.65f), 0.08f)

    val accentVariant = lerp(accent, Color.Black, 0.18f)
    val onAccent = if (accent.luminance() > 0.40f) Color(0xFF101114) else Color.White
    val focusRing = lerp(accent, highlight, 0.35f)
    val focusBg = lerp(elevated, accent, 0.28f)
    val borderTint = lerp(card, highlight, 0.22f)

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
 *
 * Colors are assigned by luminance and saturation so pasting any Color Hunt palette URL works
 * immediately as a cohesive dark theme.
 */
fun parseColorHuntPalette(input: String): List<Long>? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null

    // 1. Color Hunt URL slug: 24 contiguous hex characters after /palette/
    val slugRegex = Regex("""colorhunt\.co/palette/([0-9a-fA-F]{24})""", RegexOption.IGNORE_CASE)
    val rawHexes: List<String> = slugRegex.find(trimmed)?.groupValues?.get(1)?.chunked(6)
        ?: Regex("""(?:#|0x)?([0-9a-fA-F]{6})\b""").findAll(trimmed).map { it.groupValues[1] }.toList()

    if (rawHexes.size < 4) return null

    val parsed = rawHexes.take(4).mapNotNull { hex ->
        hex.toLongOrNull(16)?.let { 0xFF000000L or it }
    }
    if (parsed.size < 4) return null

    // Sort darkest to lightest so dark tones become canvas/surface and vivid tones become accent/highlight.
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
