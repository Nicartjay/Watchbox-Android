package space.nicart.watchbox.ui.navigation

import kotlin.test.Test
import kotlin.test.assertEquals

class NavBarStyleTest {

    @Test
    fun `contains all eleven navigation bar styles`() {
        assertEquals(11, NavBarStyle.entries.size)
        assertEquals(NavBarStyle.CENTER_FAB, NavBarStyle.Default)
    }

    @Test
    fun `fromName round-trips every style case-insensitively`() {
        NavBarStyle.entries.forEach { style ->
            assertEquals(style, NavBarStyle.fromName(style.name))
            assertEquals(style, NavBarStyle.fromName(style.name.lowercase()))
        }
    }

    @Test
    fun `fromName falls back to Center FAB for null blank or unknown values`() {
        assertEquals(NavBarStyle.CENTER_FAB, NavBarStyle.fromName(null))
        assertEquals(NavBarStyle.CENTER_FAB, NavBarStyle.fromName(""))
        assertEquals(NavBarStyle.CENTER_FAB, NavBarStyle.fromName("   "))
        assertEquals(NavBarStyle.CENTER_FAB, NavBarStyle.fromName("UNKNOWN_STYLE"))
    }
}
