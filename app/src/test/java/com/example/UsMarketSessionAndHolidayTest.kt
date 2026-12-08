package com.example

import com.example.data.SymbolResolver
import com.example.ui.components.MarketSessionHelper
import com.example.ui.components.MarketSessionPhase
import com.example.ui.components.UsMarketHolidayCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class UsMarketSessionAndHolidayTest {

    private val spxAsset = SymbolResolver.POPULAR_ASSETS_INDEX.first { it.symbol == "SPX" }

    private fun etMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun usHolidayCalendar_computes2026HolidaysAndEarlyClose() {
        val holidays2026 = UsMarketHolidayCalendar.getHolidaysForYear(2026)

        // Good Friday 2026 = April 3, 2026
        assertTrue(holidays2026.any { !it.isEarlyClose && it.month == Calendar.APRIL && it.day == 3 })
        // Thanksgiving 2026 = Nov 26, 2026 (4th Thursday)
        assertTrue(holidays2026.any { !it.isEarlyClose && it.month == Calendar.NOVEMBER && it.day == 26 })
        // Black Friday Early Close 2026 = Nov 27, 2026
        assertTrue(holidays2026.any { it.isEarlyClose && it.month == Calendar.NOVEMBER && it.day == 27 })
        // Christmas Day 2026 = Dec 25, 2026 (Friday)
        assertTrue(holidays2026.any { !it.isEarlyClose && it.month == Calendar.DECEMBER && it.day == 25 })
    }

    @Test
    fun marketSessionHelper_resolvesAllTradingViewPhases() {
        // Regular Monday 2026-11-23 at different New York hours:
        // 05:04 ET -> PRE_MARKET (4h 26m until 09:30 open)
        val pre = MarketSessionHelper.getSessionStatus(spxAsset, etMillis(2026, Calendar.NOVEMBER, 23, 5, 4))
        assertEquals(MarketSessionPhase.PRE_MARKET, pre.phase)
        assertNotNull(pre.upcomingHoliday)
        assertEquals(Calendar.NOVEMBER, pre.upcomingHoliday?.month)
        assertEquals(26, pre.upcomingHoliday?.day)
        assertEquals(3, pre.daysUntilUpcomingHoliday)
        assertTrue(pre.messageEn.contains("4 hours and 26 minutes"))

        // 10:15 ET -> OPEN
        val open = MarketSessionHelper.getSessionStatus(spxAsset, etMillis(2026, Calendar.NOVEMBER, 23, 10, 15))
        assertEquals(MarketSessionPhase.OPEN, open.phase)

        // 17:30 ET -> POST_MARKET
        val post = MarketSessionHelper.getSessionStatus(spxAsset, etMillis(2026, Calendar.NOVEMBER, 23, 17, 30))
        assertEquals(MarketSessionPhase.POST_MARKET, post.phase)

        // 22:00 ET Monday -> OVERNIGHT (US extended overnight session)
        val overnight = MarketSessionHelper.getSessionStatus(spxAsset, etMillis(2026, Calendar.NOVEMBER, 23, 22, 0))
        assertEquals(MarketSessionPhase.OVERNIGHT, overnight.phase)

        // Saturday 12:00 ET -> CLOSED (Gray moon)
        val closed = MarketSessionHelper.getSessionStatus(spxAsset, etMillis(2026, Calendar.NOVEMBER, 28, 12, 0))
        assertEquals(MarketSessionPhase.CLOSED, closed.phase)

        // Thanksgiving Day 2026-11-26 at 11:00 ET -> HOLIDAY
        val holiday = MarketSessionHelper.getSessionStatus(spxAsset, etMillis(2026, Calendar.NOVEMBER, 26, 11, 0))
        assertEquals(MarketSessionPhase.HOLIDAY, holiday.phase)
        assertNotNull(holiday.activeHoliday)

        // Black Friday Early Close 2026-11-27 at 14:00 ET -> POST_MARKET (closes early at 13:00 ET)
        val blackFridayPost = MarketSessionHelper.getSessionStatus(spxAsset, etMillis(2026, Calendar.NOVEMBER, 27, 14, 0))
        assertEquals(MarketSessionPhase.POST_MARKET, blackFridayPost.phase)
        assertNotNull(blackFridayPost.earlyCloseToday)
    }

    @Test
    fun fomcCalendarAndLiveOverride_updateNextMeetingAndStatusNotice() {
        val schedule = com.example.data.MarketScheduleSnapshot(
            usOverride = com.example.data.LiveExchangePeriodOverride(
                exchangeKey = "US",
                exchangeDateKey = 20261123,
                timezoneId = "America/New_York",
                preStartMinute = 4 * 60,
                openStartMinute = 9 * 60 + 30,
                regularCloseMinute = 16 * 60,
                postEndMinute = 20 * 60,
                updatedAtMillis = etMillis(2026, Calendar.NOVEMBER, 23, 4, 30)
            ),
            lastSyncedMillis = etMillis(2026, Calendar.NOVEMBER, 23, 4, 30)
        )
        val status = MarketSessionHelper.getSessionStatus(
            spxAsset,
            nowMillis = etMillis(2026, Calendar.NOVEMBER, 23, 5, 4),
            scheduleSnapshot = schedule
        )
        assertEquals(MarketSessionPhase.PRE_MARKET, status.phase)
        assertNotNull(status.activePeriodOverride)
        assertTrue(status.scheduleLastSyncedMillis > 0L)
        assertNotNull(status.nextFomcStatus)
        assertTrue((status.nextFomcStatus?.daysUntilDecision ?: 999) <= 30)
        assertNotNull(status.us235Status)
        assertTrue(status.us235Status?.is235Active == true)
    }

    @Test
    fun newsDriven235Schedule_detectsExchangeHeadlinesAndSurfacesInSessionStatus() {
        val sampleHeadlines = listOf(
            com.example.data.MarketHeadline(
                id = "reuters_235_test",
                title = "NYSE and Nasdaq expand US stock trading to 23/5 overnight weekday schedule after SEC approval",
                source = "Reuters",
                publishedTimeLabel = "Just now",
                url = "https://example.com/us-23-5-schedule"
            )
        )
        com.example.data.LiveMarketScheduleTracker.inspectHeadlinesFor235Schedule(
            headlines = sampleHeadlines,
            nowMillis = etMillis(2026, Calendar.NOVEMBER, 23, 22, 15)
        )
        val liveSnapshot = com.example.data.LiveMarketScheduleTracker.snapshot.value
        val detected235 = liveSnapshot.us235Status
        assertTrue(detected235.is235Active)
        assertNotNull(detected235.matchedHeadlineTitle)
        assertEquals("Reuters", detected235.matchedHeadlineSource)

        val overnightStatus = MarketSessionHelper.getSessionStatus(
            asset = spxAsset,
            nowMillis = etMillis(2026, Calendar.NOVEMBER, 23, 22, 15),
            scheduleSnapshot = liveSnapshot
        )
        assertEquals(MarketSessionPhase.OVERNIGHT, overnightStatus.phase)
        assertTrue(overnightStatus.titleId.contains("23/5"))
        assertEquals("Reuters", overnightStatus.us235Status?.matchedHeadlineSource)
    }
}
