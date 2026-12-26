package space.nicart.watchbox.ui.detail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.nicart.watchbox.core.ui.AppTheme
import space.nicart.watchbox.core.ui.wbThemeTokens

class PosterPaletteTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun `light poster with vibrant accent adopts poster accent with WCAG contrast`() {
        val base = wbThemeTokens(AppTheme.CINEMA_LIGHT)
        val result = deriveDynamicDetailTheme(
            sampledColor = Color(0xFFF2ECE6),
            baseTokens = base,
            sampledAccent = Color(0xFFD9382E),
        )

        assertTrue(result.colors.isLight)
        assertEquals(Color(0xFF121216), result.colors.textPrimary)
        assertNotEquals(Color(0xFF0068FF), result.colors.accent)
        assertEquals(result.colors.accent, result.colors.heroPrimaryCta)
        assertTrue(contrastRatio(result.colors.heroPrimaryCta, result.colors.heroOnPrimaryCta) >= 4.5f)
        assertEquals(Color(0xFFF8B432), result.colors.warning)
    }

    @Test
    fun `dark poster with vibrant accent adopts poster accent with WCAG contrast`() {
        val base = wbThemeTokens(AppTheme.CINEMA_LIGHT)
        val result = deriveDynamicDetailTheme(
            sampledColor = Color(0xFF0D2545),
            baseTokens = base,
            sampledAccent = Color(0xFFE53935),
        )

        assertFalse(result.colors.isLight)
        assertEquals(Color(0xFFF5F7FA), result.colors.textPrimary)
        assertNotEquals(Color(0xFF0068FF), result.colors.accent)
        assertEquals(result.colors.accent, result.colors.heroPrimaryCta)
        assertTrue(contrastRatio(result.colors.heroPrimaryCta, result.colors.heroOnPrimaryCta) >= 4.5f)
        assertEquals(Color(0xFFF8B432), result.colors.warning)
    }

    @Test
    fun `desaturated poster without accent falls back cleanly to Basic Blue`() {
        val base = wbThemeTokens(AppTheme.CINEMA_LIGHT)
        val lightResult = deriveDynamicDetailTheme(Color(0xFFF2ECE6), base, sampledAccent = null)
        val darkResult = deriveDynamicDetailTheme(Color(0xFF101318), base, sampledAccent = null)

        assertEquals(Color(0xFF0068FF), lightResult.colors.accent)
        assertEquals(Color(0xFF0068FF), darkResult.colors.accent)
        assertEquals(Color.White, lightResult.colors.heroOnPrimaryCta)
        assertEquals(Color.White, darkResult.colors.heroOnPrimaryCta)
    }
}
