package com.example.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.TimeZone

/**
 * Live exchange trading hours override parsed directly from Yahoo Finance v8 `meta.currentTradingPeriod`
 * so unexpected NYSE/NASDAQ/IDX early closes, delayed opens, or schedule shifts apply immediately.
 */
data class LiveExchangePeriodOverride(
    val exchangeKey: String, // "US" or "IDX"
    val exchangeDateKey: Int, // YYYYMMDD in exchange's local timezone
    val timezoneId: String,
    val preStartMinute: Int,
    val openStartMinute: Int,
    val regularCloseMinute: Int,
    val postEndMinute: Int,
    val hasMarketClosedOverride: Boolean = false,
    val sourceLabel: String = "Yahoo Finance Live Schedule",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

enum class FedNoticeCategory(val badgeId: String, val badgeEn: String) {
    FOMC_DECISION("Jadwal FOMC", "FOMC Schedule"),
    FED_EMERGENCY("Pemberitahuan The Fed", "Fed Notice"),
    EXCHANGE_SCHEDULE("Perubahan Jam Bursa", "Exchange Hours"),
    RATE_POLICY("Kebijakan Suku Bunga", "Rate Policy")
}

data class FedScheduleAnnouncement(
    val id: String,
    val title: String,
    val publishedEpochMillis: Long,
    val source: String,
    val url: String,
    val category: FedNoticeCategory,
    val isUrgentScheduleChange: Boolean = false
)

data class FomcMeetingEvent(
    val startDateYmd: Int,
    val decisionDateYmd: Int,
    val year: Int,
    val decisionMonth: Int, // Calendar.JANUARY .. Calendar.DECEMBER
    val decisionDay: Int,
    val labelId: String,
    val labelEn: String,
    val hasPressConferenceAndSep: Boolean = true
)

data class NextFomcStatus(
    val event: FomcMeetingEvent,
    val decisionEpochMillis: Long,
    val isTodayMeetingWindow: Boolean,
    val isDecisionDayToday: Boolean,
    val minutesUntilDecision: Int,
    val daysUntilDecision: Int
) {
    fun formattedDecisionDate(isId: Boolean): String {
        val monthsId = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        val monthsEn = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val monthName = if (isId) monthsId[event.decisionMonth] else monthsEn[event.decisionMonth]
        return "${event.decisionDay} $monthName ${event.year} • 14:00 ET"
    }
}

/**
 * Official Federal Reserve FOMC 2-day Meeting & 14:00 ET Rate Decision Calendar (2025 - 2027).
 * Paired with live Federal Reserve RSS press-release & exchange schedule feed monitoring.
 */
object FederalReserveFomcCalendar {

    private val scheduledMeetings: List<FomcMeetingEvent> = listOf(
        // 2025
        fomc(2025, Calendar.JANUARY, 28, 29, sep = false),
        fomc(2025, Calendar.MARCH, 18, 19, sep = true),
        fomc(2025, Calendar.MAY, 6, 7, sep = false),
        fomc(2025, Calendar.JUNE, 17, 18, sep = true),
        fomc(2025, Calendar.JULY, 29, 30, sep = false),
        fomc(2025, Calendar.SEPTEMBER, 16, 17, sep = true),
        fomc(2025, Calendar.OCTOBER, 28, 29, sep = false),
        fomc(2025, Calendar.DECEMBER, 9, 10, sep = true),
        // 2026 Official Published FOMC Schedule
        fomc(2026, Calendar.JANUARY, 27, 28, sep = false),
        fomc(2026, Calendar.MARCH, 17, 18, sep = true),
        fomc(2026, Calendar.APRIL, 28, 29, sep = false),
        fomc(2026, Calendar.JUNE, 16, 17, sep = true),
        fomc(2026, Calendar.JULY, 28, 29, sep = false),
        fomc(2026, Calendar.SEPTEMBER, 15, 16, sep = true),
        fomc(2026, Calendar.OCTOBER, 27, 28, sep = false),
        fomc(2026, Calendar.DECEMBER, 8, 9, sep = true),
        // 2027 Official Published FOMC Schedule
        fomc(2027, Calendar.JANUARY, 26, 27, sep = false),
        fomc(2027, Calendar.MARCH, 16, 17, sep = true),
        fomc(2027, Calendar.APRIL, 27, 28, sep = false),
        fomc(2027, Calendar.JUNE, 8, 9, sep = true),
        fomc(2027, Calendar.JULY, 27, 28, sep = false),
        fomc(2027, Calendar.SEPTEMBER, 14, 15, sep = true),
        fomc(2027, Calendar.OCTOBER, 26, 27, sep = false),
        fomc(2027, Calendar.DECEMBER, 7, 8, sep = true)
    )

    private fun fomc(
        year: Int,
        month: Int,
        startDay: Int,
        endDay: Int,
        sep: Boolean
    ): FomcMeetingEvent {
        val m = month + 1
        val startYmd = year * 10_000 + m * 100 + startDay
        val endYmd = year * 10_000 + m * 100 + endDay
        return FomcMeetingEvent(
            startDateYmd = startYmd,
            decisionDateYmd = endYmd,
            year = year,
            decisionMonth = month,
            decisionDay = endDay,
            labelId = if (sep) "Rapat FOMC & Proyeksi Ekonomi The Fed" else "Keputusan Suku Bunga FOMC The Fed",
            labelEn = if (sep) "FOMC Rate Decision & Economic Projections" else "FOMC Rate Decision & Statement",
            hasPressConferenceAndSep = sep
        )
    }

    fun getAllScheduledMeetings(): List<FomcMeetingEvent> = scheduledMeetings

    fun getNextFomcEvent(nowMillis: Long = System.currentTimeMillis()): NextFomcStatus? {
        val tzEt = TimeZone.getTimeZone("America/New_York")
        val nowEt = Calendar.getInstance(tzEt).apply { timeInMillis = nowMillis }
        val todayYmd = nowEt.get(Calendar.YEAR) * 10_000 +
            (nowEt.get(Calendar.MONTH) + 1) * 100 +
            nowEt.get(Calendar.DAY_OF_MONTH)

        val todayMidnight = (nowEt.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (meeting in scheduledMeetings) {
            val decisionCal = Calendar.getInstance(tzEt).apply {
                set(Calendar.YEAR, meeting.year)
                set(Calendar.MONTH, meeting.decisionMonth)
                set(Calendar.DAY_OF_MONTH, meeting.decisionDay)
                set(Calendar.HOUR_OF_DAY, 14)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            // Keep visible on Decision Day until regular US post-market closes (20:00 ET)
            val cutoffCal = (decisionCal.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 20) }
            if (nowMillis <= cutoffCal.timeInMillis) {
                val decisionMidnight = (decisionCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val daysUntil = ((decisionMidnight.timeInMillis - todayMidnight.timeInMillis) / 86_400_000L)
                    .toInt()
                    .coerceAtLeast(0)
                val minsUntil = ((decisionCal.timeInMillis - nowMillis) / 60_000L)
                    .toInt()
                    .coerceAtLeast(0)
                return NextFomcStatus(
                    event = meeting,
                    decisionEpochMillis = decisionCal.timeInMillis,
                    isTodayMeetingWindow = todayYmd in meeting.startDateYmd..meeting.decisionDateYmd,
                    isDecisionDayToday = todayYmd == meeting.decisionDateYmd,
                    minutesUntilDecision = minsUntil,
                    daysUntilDecision = daysUntil
                )
            }
        }
        return null
    }
}

data class MarketScheduleSnapshot(
    val usOverride: LiveExchangePeriodOverride? = null,
    val idxOverride: LiveExchangePeriodOverride? = null,
    val liveAdvisories: List<FedScheduleAnnouncement> = emptyList(),
    val lastSyncedMillis: Long = 0L
)

/**
 * Thread-safe reactive store bridging live Yahoo Finance `currentTradingPeriod` exchange hours
 * and Federal Reserve / exchange schedule advisories directly to UI clocks & sheets.
 */
object LiveMarketScheduleTracker {

    private val _snapshot = MutableStateFlow(MarketScheduleSnapshot())
    val snapshot: StateFlow<MarketScheduleSnapshot> = _snapshot.asStateFlow()

    val current: MarketScheduleSnapshot
        get() = _snapshot.value

    fun recordExchangeOverride(override: LiveExchangePeriodOverride) {
        val prev = _snapshot.value
        val next = when (override.exchangeKey) {
            "US" -> prev.copy(
                usOverride = override,
                lastSyncedMillis = maxOf(prev.lastSyncedMillis, override.updatedAtMillis)
            )
            "IDX" -> prev.copy(
                idxOverride = override,
                lastSyncedMillis = maxOf(prev.lastSyncedMillis, override.updatedAtMillis)
            )
            else -> prev
        }
        _snapshot.value = next
    }

    fun updateLiveAdvisories(
        advisories: List<FedScheduleAnnouncement>,
        syncedAtMillis: Long = System.currentTimeMillis()
    ) {
        val prev = _snapshot.value
        _snapshot.value = prev.copy(
            liveAdvisories = advisories,
            lastSyncedMillis = maxOf(prev.lastSyncedMillis, syncedAtMillis)
        )
    }

    fun clearForTests() {
        _snapshot.value = MarketScheduleSnapshot()
    }
}
