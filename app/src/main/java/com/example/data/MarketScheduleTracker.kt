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
    US_23_5_EXTENDED("Bursa AS 23/5 Jam", "US 23/5 Trading"),
    RATE_POLICY("Kebijakan Suku Bunga", "Rate Policy")
}

data class Us235ScheduleStatus(
    val is235Active: Boolean = true,
    val scheduleWindowId: String = "Minggu 20:00 – Jumat 20:00 ET (23 Jam / 5 Hari, jeda kliring 1 jam)",
    val scheduleWindowEn: String = "Sunday 20:00 – Friday 20:00 ET (23 Hours / 5 Days, 1h clearing pause)",
    val exchangeScope: String = "NYSE Arca • Nasdaq • Cboe EDGX (23/5 Extended & Overnight ATS)",
    val matchedHeadlineTitle: String? = null,
    val matchedHeadlineSource: String? = null,
    val matchedHeadlineUrl: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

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
    val us235Status: Us235ScheduleStatus = Us235ScheduleStatus(),
    val lastSyncedMillis: Long = 0L
)

/**
 * Thread-safe reactive store bridging live Yahoo Finance `currentTradingPeriod` exchange hours,
 * US 23/5 extended/overnight schedule status, and Federal Reserve / exchange schedule news
 * advisories directly to UI clocks & sheets.
 */
object LiveMarketScheduleTracker {

    private val us235Keywords = listOf(
        "23/5", "23-hour", "23 hour", "23 jam", "24/5", "24-hour trading",
        "overnight trading", "nyse arca 22", "nasdaq 24", "extended hours",
        "round-the-clock", "perdagangan 23 jam", "sesi 23/5"
    )

    private val _snapshot = MutableStateFlow(MarketScheduleSnapshot())
    val snapshot: StateFlow<MarketScheduleSnapshot> = _snapshot.asStateFlow()

    val current: MarketScheduleSnapshot
        get() = _snapshot.value

    fun is235ScheduleHeadline(title: String): Boolean {
        val lower = title.lowercase()
        if (us235Keywords.any { lower.contains(it) }) return true
        val hasExchange = lower.contains("nyse") || lower.contains("nasdaq") || lower.contains("cboe") ||
            lower.contains("sec") || lower.contains("wall street") || lower.contains("saham as") || lower.contains("us stock")
        val hasExtended = lower.contains("overnight") || lower.contains("23") || lower.contains("24") ||
            lower.contains("nonstop") || lower.contains("extended trading") || lower.contains("jam perdagangan")
        return hasExchange && hasExtended
    }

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
        val matched235 = advisories.firstOrNull {
            it.category == FedNoticeCategory.US_23_5_EXTENDED || is235ScheduleHeadline(it.title)
        }
        val next235 = if (matched235 != null) {
            prev.us235Status.copy(
                is235Active = true,
                matchedHeadlineTitle = matched235.title,
                matchedHeadlineSource = matched235.source,
                matchedHeadlineUrl = matched235.url,
                updatedAtMillis = syncedAtMillis
            )
        } else {
            prev.us235Status
        }
        _snapshot.value = prev.copy(
            liveAdvisories = advisories,
            us235Status = next235,
            lastSyncedMillis = maxOf(prev.lastSyncedMillis, syncedAtMillis)
        )
    }

    /**
     * Scans live market headlines from RSS / news feeds so any breaking news on NYSE / Nasdaq / SEC
     * 23/5 trading hours immediately updates the US 23/5 schedule status & live advisories list.
     */
    fun inspectHeadlinesFor235Schedule(
        headlines: List<MarketHeadline>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (headlines.isEmpty()) return
        val matched = headlines.firstOrNull { is235ScheduleHeadline(it.title) } ?: return
        val prev = _snapshot.value
        val pubMs = if (matched.publishedEpochSec > 0L) matched.publishedEpochSec * 1000L else nowMillis
        val announcement = FedScheduleAnnouncement(
            id = matched.id.ifBlank { "us_23_5_${matched.title.hashCode()}" },
            title = matched.title.trim(),
            publishedEpochMillis = pubMs,
            source = matched.source.ifBlank { "US Exchange News" },
            url = matched.url,
            category = FedNoticeCategory.US_23_5_EXTENDED,
            isUrgentScheduleChange = true
        )
        val mergedAdvisories = (listOf(announcement) + prev.liveAdvisories)
            .distinctBy { it.title.lowercase().take(70) }
            .take(5)
        _snapshot.value = prev.copy(
            liveAdvisories = mergedAdvisories,
            us235Status = prev.us235Status.copy(
                is235Active = true,
                matchedHeadlineTitle = matched.title.trim(),
                matchedHeadlineSource = matched.source.ifBlank { "US Exchange News" },
                matchedHeadlineUrl = matched.url,
                updatedAtMillis = nowMillis
            ),
            lastSyncedMillis = maxOf(prev.lastSyncedMillis, nowMillis)
        )
    }

    fun clearForTests() {
        _snapshot.value = MarketScheduleSnapshot()
    }
}

