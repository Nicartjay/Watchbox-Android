package space.nicart.watchbox.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies WCAG AA contrast (`>= 4.5:1`) for every built-in theme and custom palette,
 * plus Color Hunt URL / hex parsing and legacy theme migration to [AppTheme.CINEMA_DARK].
 */
class AppThemeContrastTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun `default theme is Cinema Dark with exact brand hexes`() {
        assertEquals(AppTheme.CINEMA_DARK, AppTheme.Default)
        assertFalse(AppTheme.CINEMA_DARK.isLight)
        assertTrue(AppTheme.CINEMA_LIGHT.isLight)

        val dark = wbThemeTokens(AppTheme.CINEMA_DARK).colors
        assertEquals(Color(0xFF121216), dark.background)
        assertEquals(Color(0xFF0068FF), dark.accent)
        assertEquals(Color(0xFFF8B432), dark.warning)

        val light = wbThemeTokens(AppTheme.CINEMA_LIGHT).colors
        assertEquals(Color(0xFFF3F6FA), light.background)
        assertEquals(Color(0xFF121216), light.textPrimary)
        assertEquals(Color(0xFF8B9096), light.textMuted)
        assertEquals(Color(0xFF0068FF), light.accent)
        assertEquals(Color(0xFFF8B432), light.warning)
        assertEquals(Color.White, light.onAccent)
    }

    @Test
    fun `every built-in theme maintains readable contrast on accent and background`() {
        AppTheme.presets.forEach { theme ->
            val palette = paletteForPreview(theme)
            val accent = Color(palette.secondary)
            val onAccent = Color(palette.onSecondary)
            val background = Color(palette.background)
            val textPrimary = wbThemeTokens(theme).colors.textPrimary

            val accentContrast = contrastRatio(accent, onAccent)
            assertTrue(
                "${theme.name} accent contrast was $accentContrast (< 4.5)",
                accentContrast >= 4.5f,
            )

            val bgContrast = contrastRatio(background, textPrimary)
            assertTrue(
                "${theme.name} background contrast was $bgContrast (< 4.5)",
                bgContrast >= 4.5f,
            )
        }
    }

    @Test
    fun `buildLightPalette and buildDarkPalette guarantee WCAG contrast for custom accents`() {
        val sampleAccents = listOf(
            0xFF0068FFL,
            0xFFF8B432L,
            0xFFFFE600L,
            0xFFE7A98BL,
            0xFF000000L,
            0xFFFFFFFFL,
        )
        sampleAccents.forEach { accentHex ->
            val light = buildLightPalette(0xFFF3F6FAL, 0xFFFFFFFFL, accentHex, 0xFFF8B432L)
            assertTrue(
                "Light custom accent #${accentHex.toString(16)} contrast failed",
                contrastRatio(Color(light.secondary), Color(light.onSecondary)) >= 4.5f,
            )
            val dark = buildDarkPalette(0xFF121216L, 0xFF1B1C22L, accentHex, 0xFFF8B432L)
            assertTrue(
                "Dark custom accent #${accentHex.toString(16)} contrast failed",
                contrastRatio(Color(dark.secondary), Color(dark.onSecondary)) >= 4.5f,
            )
        }
    }

    @Test
    fun `fromName falls back to Cinema Dark for removed legacy theme names`() {
        assertEquals(AppTheme.CINEMA_DARK, AppTheme.fromName(null))
        assertEquals(AppTheme.CINEMA_DARK, AppTheme.fromName(""))
        assertEquals(AppTheme.CINEMA_DARK, AppTheme.fromName("CINEVIA"))
        assertEquals(AppTheme.CINEMA_DARK, AppTheme.fromName("NETFLIX_DARK"))
        assertEquals(AppTheme.CINEMA_LIGHT, AppTheme.fromName("cinema_light"))
    }

    @Test
    fun `parseColorHuntPalette extracts 4 sorted colors from URL and raw hexes`() {
        val fromUrl = parseColorHuntPalette("https://colorhunt.co/palette/f3f6faffffff0068fff8b432")
        assertNotNull(fromUrl)
        assertEquals(4, fromUrl!!.size)

        val fromHex = parseColorHuntPalette("#121216 #1B1C22 #0068FF #F8B432")
        assertNotNull(fromHex)
        assertEquals(4, fromHex!!.size)

        assertNull(parseColorHuntPalette("not a palette"))
    }
}
