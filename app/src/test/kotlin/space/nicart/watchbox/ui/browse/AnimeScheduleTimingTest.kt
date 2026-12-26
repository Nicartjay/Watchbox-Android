package space.nicart.watchbox.ui.browse

import org.junit.Assert.assertEquals
import org.junit.Test

class AnimeScheduleTimingTest {

    @Test
    fun `formatScheduleRelativeTime formats upcoming, airing now, and past slots cleanly`() {
        val now = 1_700_000_000_000L
        val min = 60_000L
        val hr = 60 * min

        // Upcoming minutes
        val in15m = formatScheduleRelativeTime(now + 15 * min, now)
        assertEquals("in 15m", in15m.label)
        assertEquals(ScheduleSlotTiming.UPCOMING, in15m.timing)

        // Upcoming hours + minutes
        val in2h30m = formatScheduleRelativeTime(now + 2 * hr + 30 * min, now)
        assertEquals("in 2h 30m", in2h30m.label)
        assertEquals(ScheduleSlotTiming.UPCOMING, in2h30m.timing)

        // Upcoming days + hours
        val in2d5h = formatScheduleRelativeTime(now + 53 * hr, now)
        assertEquals("in 2d 5h", in2d5h.label)
        assertEquals(ScheduleSlotTiming.UPCOMING, in2d5h.timing)

        // Currently airing (within 25-minute episode window)
        val live = formatScheduleRelativeTime(now - 10 * min, now)
        assertEquals("Now", live.label)
        assertEquals(ScheduleSlotTiming.AIRING_NOW, live.timing)

        // Already aired
        val past45m = formatScheduleRelativeTime(now - 45 * min, now)
        assertEquals("45m ago", past45m.label)
        assertEquals(ScheduleSlotTiming.PAST, past45m.timing)

        val past3h = formatScheduleRelativeTime(now - 3 * hr, now)
        assertEquals("3h ago", past3h.label)
        assertEquals(ScheduleSlotTiming.PAST, past3h.timing)
    }

    @Test
    fun `scheduleNowMarkerIndex places NOW divider right before first upcoming slot`() {
        val now = 10_000L
        assertEquals(2, scheduleNowMarkerIndex(listOf(5_000L, 9_000L, 12_000L, 15_000L), now))
        assertEquals(0, scheduleNowMarkerIndex(listOf(11_000L, 15_000L), now))
        assertEquals(2, scheduleNowMarkerIndex(listOf(4_000L, 8_000L), now))
    }
}
