package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AssetCategory
import com.example.data.ChartTimeframe
import com.example.data.FedNoticeCategory
import com.example.data.FedScheduleAnnouncement
import com.example.data.FederalReserveFomcCalendar
import com.example.data.LiveExchangePeriodOverride
import com.example.data.LiveMarketScheduleTracker
import com.example.data.MarketScheduleSnapshot
import com.example.data.NextFomcStatus
import com.example.data.ResolvedAsset
import com.example.ui.theme.TabularMonoTextStyle
import com.example.ui.theme.TradePulseTheme
import com.example.util.AppLanguage
import com.example.util.rememberTactileHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * TradingView-aligned market trading session states from Pre-Market through Open, Post-Market,
 * Closed (Gray Moon), and Official Exchange Holiday.
 */
enum class MarketSessionPhase {
    PRE_MARKET,
    OPEN,
    POST_MARKET,
    OVERNIGHT,
    CLOSED,
    HOLIDAY
}

data class UsMarketHoliday(
    val year: Int,
    val month: Int, // Calendar.JANUARY .. Calendar.DECEMBER
    val day: Int,
    val nameId: String,
    val nameEn: String,
    val isEarlyClose: Boolean = false,
    val earlyCloseHourEt: Int = 13
) {
    fun dateKey(): Int = year * 10_000 + (month + 1) * 100 + day

    fun formattedDate(language: AppLanguage): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dowName = if (language == AppLanguage.ID) {
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "Sen"
                Calendar.TUESDAY -> "Sel"
                Calendar.WEDNESDAY -> "Rab"
                Calendar.THURSDAY -> "Kam"
                Calendar.FRIDAY -> "Jum"
                Calendar.SATURDAY -> "Sab"
                else -> "Min"
            }
        } else {
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "Mon"
                Calendar.TUESDAY -> "Tue"
                Calendar.WEDNESDAY -> "Wed"
                Calendar.THURSDAY -> "Thu"
                Calendar.FRIDAY -> "Fri"
                Calendar.SATURDAY -> "Sat"
                else -> "Sun"
            }
        }
        val monthShort = if (language == AppLanguage.ID) {
            arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")[month]
        } else {
            arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")[month]
        }
        return "$dowName, $day $monthShort $year"
    }
}

data class MarketSessionStatus(
    val phase: MarketSessionPhase,
    val titleId: String,
    val titleEn: String,
    val badgeShortId: String,
    val badgeShortEn: String,
    val messageId: String,
    val messageEn: String,
    val dayOfWeekShortId: String,
    val dayOfWeekShortEn: String,
    val exchangeTimezoneLabel: String,
    val minuteOfDay: Int,
    val hasExtendedHoursTimeline: Boolean,
    val preStartMinute: Int = 240,  // 04:00
    val openStartMinute: Int = 570, // 09:30
    val postStartMinute: Int = 960, // 16:00
    val postEndMinute: Int = 1200,  // 20:00
    val activeHoliday: UsMarketHoliday? = null,
    val earlyCloseToday: UsMarketHoliday? = null,
    val upcomingHoliday: UsMarketHoliday? = null,
    val daysUntilUpcomingHoliday: Int? = null,
    val upcomingHolidaysList: List<UsMarketHoliday> = emptyList(),
    val nextFomcStatus: NextFomcStatus? = null,
    val liveAdvisories: List<FedScheduleAnnouncement> = emptyList(),
    val activePeriodOverride: LiveExchangePeriodOverride? = null,
    val us235Status: com.example.data.Us235ScheduleStatus? = null,
    val scheduleLastSyncedMillis: Long = 0L
)

/**
 * Emits a live updating wall-clock timestamp so market session phases (Pre-market -> Open ->
 * Post-market -> Closed) and countdown minutes update smoothly in real time without re-navigation.
 */
@Composable
fun rememberLiveMarketClockMillis(intervalMillis: Long = 15_000L): Long {
    val clock by produceState(initialValue = System.currentTimeMillis(), key1 = intervalMillis) {
        while (true) {
            delay(intervalMillis)
            value = System.currentTimeMillis()
        }
    }
    return clock
}

/**
 * Official NYSE & NASDAQ US Market Holiday Calendar (computed dynamically for any year).
 * Includes full market closures and official 13:00 ET Early Closes (e.g., Black Friday, Christmas Eve, July 3).
 */
object UsMarketHolidayCalendar {

    fun getHolidaysForYear(year: Int): List<UsMarketHoliday> {
        val list = mutableListOf<UsMarketHoliday>()

        // 1. New Year's Day (Jan 1, observed if Sat->Fri previous year or Sun->Mon)
        list += observedFixedHoliday(year, Calendar.JANUARY, 1, "Tahun Baru", "New Year's Day")

        // 2. Martin Luther King Jr. Day (3rd Monday in January)
        list += nthWeekdayHoliday(year, Calendar.JANUARY, Calendar.MONDAY, 3, "Hari Martin Luther King Jr.", "Martin Luther King Jr. Day")

        // 3. Presidents' Day / Washington's Birthday (3rd Monday in February)
        list += nthWeekdayHoliday(year, Calendar.FEBRUARY, Calendar.MONDAY, 3, "Hari Presiden (Washington)", "Washington's Birthday")

        // 4. Good Friday (Friday before Easter Sunday)
        val easter = computeGregorianEaster(year)
        val goodFriday = (easter.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -2) }
        list += UsMarketHoliday(
            year = goodFriday.get(Calendar.YEAR),
            month = goodFriday.get(Calendar.MONTH),
            day = goodFriday.get(Calendar.DAY_OF_MONTH),
            nameId = "Wafat Isa Almasih (Good Friday)",
            nameEn = "Good Friday"
        )

        // 5. Memorial Day (Last Monday in May)
        list += lastWeekdayHoliday(year, Calendar.MAY, Calendar.MONDAY, "Hari Pahlawan (Memorial Day)", "Memorial Day")

        // 6. Juneteenth National Independence Day (June 19, observed)
        list += observedFixedHoliday(year, Calendar.JUNE, 19, "Hari Kemerdekaan Juneteenth", "Juneteenth National Independence Day")

        // 7. Independence Day (July 4, observed) + Early Close July 3 if weekday & not holiday
        val july4Observed = observedFixedHoliday(year, Calendar.JULY, 4, "Hari Kemerdekaan AS", "Independence Day")
        list += july4Observed
        if (isWeekday(year, Calendar.JULY, 3) && !(july4Observed.month == Calendar.JULY && july4Observed.day == 3)) {
            list += UsMarketHoliday(
                year = year,
                month = Calendar.JULY,
                day = 3,
                nameId = "Tutup Awal Bursa AS (13:00 ET)",
                nameEn = "Independence Eve Early Close (13:00 ET)",
                isEarlyClose = true
            )
        }

        // 8. Labor Day (1st Monday in September)
        list += nthWeekdayHoliday(year, Calendar.SEPTEMBER, Calendar.MONDAY, 1, "Hari Buruh AS (Labor Day)", "Labor Day")

        // 9. Thanksgiving Day (4th Thursday in November) + Black Friday Early Close
        val thanksgiving = nthWeekdayHoliday(year, Calendar.NOVEMBER, Calendar.THURSDAY, 4, "Hari Thanksgiving", "Thanksgiving Day")
        list += thanksgiving
        val blackFriday = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(year, thanksgiving.month, thanksgiving.day, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        list += UsMarketHoliday(
            year = blackFriday.get(Calendar.YEAR),
            month = blackFriday.get(Calendar.MONTH),
            day = blackFriday.get(Calendar.DAY_OF_MONTH),
            nameId = "Tutup Awal Black Friday (13:00 ET)",
            nameEn = "Black Friday Early Close (13:00 ET)",
            isEarlyClose = true
        )

        // 10. Christmas Day (Dec 25, observed) + Early Close Dec 24 if Mon-Thu
        val christmasObserved = observedFixedHoliday(year, Calendar.DECEMBER, 25, "Hari Raya Natal", "Christmas Day")
        list += christmasObserved
        val dec24Dow = dayOfWeek(year, Calendar.DECEMBER, 24)
        if (dec24Dow in Calendar.MONDAY..Calendar.THURSDAY &&
            !(christmasObserved.month == Calendar.DECEMBER && christmasObserved.day == 24)
        ) {
            list += UsMarketHoliday(
                year = year,
                month = Calendar.DECEMBER,
                day = 24,
                nameId = "Tutup Awal Malam Natal (13:00 ET)",
                nameEn = "Christmas Eve Early Close (13:00 ET)",
                isEarlyClose = true
            )
        }

        return list.sortedBy { it.dateKey() }
    }

    fun findTodayHoliday(calEt: Calendar): UsMarketHoliday? {
        val y = calEt.get(Calendar.YEAR)
        val m = calEt.get(Calendar.MONTH)
        val d = calEt.get(Calendar.DAY_OF_MONTH)
        val all = getHolidaysForYear(y) + getHolidaysForYear(y + 1)
        return all.firstOrNull { !it.isEarlyClose && it.year == y && it.month == m && it.day == d }
    }

    fun findTodayEarlyClose(calEt: Calendar): UsMarketHoliday? {
        val y = calEt.get(Calendar.YEAR)
        val m = calEt.get(Calendar.MONTH)
        val d = calEt.get(Calendar.DAY_OF_MONTH)
        return getHolidaysForYear(y)
            .firstOrNull { it.isEarlyClose && it.year == y && it.month == m && it.day == d }
    }

    fun getUpcomingHolidays(calEt: Calendar, limit: Int = 5): List<Pair<UsMarketHoliday, Int>> {
        val y = calEt.get(Calendar.YEAR)
        val todayMidnight = (calEt.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val combined = (getHolidaysForYear(y) + getHolidaysForYear(y + 1))
            .distinctBy { it.dateKey() }
        return combined.mapNotNull { h ->
            val hCal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
                set(h.year, h.month, h.day, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffDays = ((hCal.timeInMillis - todayMidnight.timeInMillis) / 86_400_000L).toInt()
            if (diffDays >= 0) h to diffDays else null
        }.take(limit)
    }

    private fun observedFixedHoliday(
        year: Int,
        month: Int,
        day: Int,
        nameId: String,
        nameEn: String
    ): UsMarketHoliday {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(year, month, day, 12, 0, 0)
        }
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> cal.add(Calendar.DAY_OF_MONTH, -1)
            Calendar.SUNDAY -> cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return UsMarketHoliday(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH),
            day = cal.get(Calendar.DAY_OF_MONTH),
            nameId = nameId,
            nameEn = nameEn
        )
    }

    private fun nthWeekdayHoliday(
        year: Int,
        month: Int,
        targetDow: Int,
        nth: Int,
        nameId: String,
        nameEn: String
    ): UsMarketHoliday {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(year, month, 1, 12, 0, 0)
        }
        var count = 0
        while (true) {
            if (cal.get(Calendar.DAY_OF_WEEK) == targetDow) {
                count++
                if (count == nth) break
            }
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return UsMarketHoliday(year, month, cal.get(Calendar.DAY_OF_MONTH), nameId, nameEn)
    }

    private fun lastWeekdayHoliday(
        year: Int,
        month: Int,
        targetDow: Int,
        nameId: String,
        nameEn: String
    ): UsMarketHoliday {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(year, month, 1, 12, 0, 0)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        while (cal.get(Calendar.DAY_OF_WEEK) != targetDow) {
            cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return UsMarketHoliday(year, month, cal.get(Calendar.DAY_OF_MONTH), nameId, nameEn)
    }

    private fun isWeekday(year: Int, month: Int, day: Int): Boolean {
        val dow = dayOfWeek(year, month, day)
        return dow in Calendar.MONDAY..Calendar.FRIDAY
    }

    private fun dayOfWeek(year: Int, month: Int, day: Int): Int {
        return Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(year, month, day, 12, 0, 0)
        }.get(Calendar.DAY_OF_WEEK)
    }

    private fun computeGregorianEaster(year: Int): Calendar {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31 // 3=March, 4=April
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            set(year, month - 1, day, 12, 0, 0)
        }
    }
}

/**
 * Full real-time session & US holiday status resolver matching TradingView's official market clock.
 */
object MarketSessionHelper {

    @JvmOverloads
    fun getSessionStatus(
        asset: ResolvedAsset,
        nowMillis: Long = System.currentTimeMillis(),
        scheduleSnapshot: MarketScheduleSnapshot = LiveMarketScheduleTracker.current
    ): MarketSessionStatus {
        val sym = asset.symbol.uppercase()
        val isIdx = asset.category == AssetCategory.IDX_STOCK || sym == "IHSG"
        val isUs = asset.category == AssetCategory.US_STOCK || sym in setOf("SPX", "NDX", "DJI")
        val isCrypto = asset.category == AssetCategory.CRYPTO

        val etCal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York")).apply {
            timeInMillis = nowMillis
        }
        val etDateKey = etCal.get(Calendar.YEAR) * 10_000 +
            (etCal.get(Calendar.MONTH) + 1) * 100 +
            etCal.get(Calendar.DAY_OF_MONTH)

        val upcomingAll = UsMarketHolidayCalendar.getUpcomingHolidays(etCal, limit = 5)
        val nearestFullHoliday = upcomingAll.firstOrNull { !it.first.isEarlyClose && it.second > 0 }
            ?: upcomingAll.firstOrNull { !it.first.isEarlyClose }
        val nearestWithinNotice = upcomingAll.firstOrNull { it.second in 1..7 }
        val upcomingList = upcomingAll.map { it.first }
        val nextFomc = FederalReserveFomcCalendar.getNextFomcEvent(nowMillis)
        val advisories = scheduleSnapshot.liveAdvisories
        val syncedAt = scheduleSnapshot.lastSyncedMillis

        if (isCrypto) {
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMillis }
            val (dowId, dowEn) = dowShort(utcCal.get(Calendar.DAY_OF_WEEK))
            val min = utcCal.get(Calendar.HOUR_OF_DAY) * 60 + utcCal.get(Calendar.MINUTE)
            return MarketSessionStatus(
                phase = MarketSessionPhase.OPEN,
                titleId = "Pasar Buka 24/7",
                titleEn = "Market open 24/7",
                badgeShortId = "24/7 Buka",
                badgeShortEn = "24/7 Open",
                messageId = "Aset kripto diperdagangkan non-stop 24 jam sehari, 7 hari seminggu.",
                messageEn = "Crypto assets trade continuously 24 hours a day, 7 days a week.",
                dayOfWeekShortId = dowId,
                dayOfWeekShortEn = dowEn,
                exchangeTimezoneLabel = "Global UTC (24/7)",
                minuteOfDay = min,
                hasExtendedHoursTimeline = false,
                openStartMinute = 0,
                postStartMinute = 1440,
                upcomingHoliday = nearestWithinNotice?.first,
                daysUntilUpcomingHoliday = nearestWithinNotice?.second,
                upcomingHolidaysList = upcomingList,
                nextFomcStatus = nextFomc,
                liveAdvisories = advisories,
                scheduleLastSyncedMillis = syncedAt
            )
        }

        if (isIdx) {
            val wibCal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).apply { timeInMillis = nowMillis }
            val wibDateKey = wibCal.get(Calendar.YEAR) * 10_000 +
                (wibCal.get(Calendar.MONTH) + 1) * 100 +
                wibCal.get(Calendar.DAY_OF_MONTH)
            val liveIdxOverride = scheduleSnapshot.idxOverride?.takeIf { it.exchangeDateKey == wibDateKey }

            val dow = wibCal.get(Calendar.DAY_OF_WEEK)
            val (dowId, dowEn) = dowShort(dow)
            val min = wibCal.get(Calendar.HOUR_OF_DAY) * 60 + wibCal.get(Calendar.MINUTE)
            val isWeekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY

            val preStart = liveIdxOverride?.preStartMinute ?: 525   // 08:45 WIB
            val openStart = liveIdxOverride?.openStartMinute ?: 540 // 09:00 WIB
            val regClose = liveIdxOverride?.regularCloseMinute ?: 960 // 16:00 WIB
            val postEnd = liveIdxOverride?.postEndMinute ?: 975     // 16:15 WIB

            val phase = when {
                liveIdxOverride?.hasMarketClosedOverride == true -> MarketSessionPhase.HOLIDAY
                isWeekend -> MarketSessionPhase.CLOSED
                min in preStart until openStart -> MarketSessionPhase.PRE_MARKET
                min in openStart until regClose -> MarketSessionPhase.OPEN
                min in regClose until postEnd -> MarketSessionPhase.POST_MARKET
                else -> MarketSessionPhase.CLOSED
            }
            val (msgId, msgEn) = when (phase) {
                MarketSessionPhase.HOLIDAY -> {
                    "Bursa Efek Indonesia (IDX) tutup pada jadwal perdagangan hari ini." to
                        "Indonesia Stock Exchange (IDX) is closed for today's trading schedule."
                }
                MarketSessionPhase.PRE_MARKET -> {
                    val left = openStart - min
                    "Pra-pembukaan BEI aktif. Buka penuh dalam ${formatDuration(left, true)}." to
                        "IDX pre-opening active. It'll open fully in ${formatDuration(left, false)}."
                }
                MarketSessionPhase.OPEN -> {
                    val left = regClose - min
                    "Bursa Efek Indonesia sedang buka. Ditutup dalam ${formatDuration(left, true)}." to
                        "Indonesia Stock Exchange is open. Closes in ${formatDuration(left, false)}."
                }
                MarketSessionPhase.POST_MARKET -> {
                    val left = postEnd - min
                    "Sesi pasca-penutupan BEI berlangsung. Berakhir dalam ${formatDuration(left, true)}." to
                        "IDX post-closing session active. Ends in ${formatDuration(left, false)}."
                }
                else -> {
                    val minsUntilOpen = minutesUntilNextIdxOpen(wibCal, openStart)
                    "Bursa Efek Indonesia sedang tutup. Buka berikutnya dalam ${formatDuration(minsUntilOpen, true)}." to
                        "Indonesia Stock Exchange is closed. Opens next in ${formatDuration(minsUntilOpen, false)}."
                }
            }
            return MarketSessionStatus(
                phase = phase,
                titleId = phaseTitle(phase, true),
                titleEn = phaseTitle(phase, false),
                badgeShortId = phaseBadgeShort(phase, true),
                badgeShortEn = phaseBadgeShort(phase, false),
                messageId = msgId,
                messageEn = msgEn,
                dayOfWeekShortId = dowId,
                dayOfWeekShortEn = dowEn,
                exchangeTimezoneLabel = "Jakarta (UTC+7)",
                minuteOfDay = min,
                hasExtendedHoursTimeline = true,
                preStartMinute = preStart,
                openStartMinute = openStart,
                postStartMinute = regClose,
                postEndMinute = postEnd,
                upcomingHoliday = nearestWithinNotice?.first,
                daysUntilUpcomingHoliday = nearestWithinNotice?.second,
                upcomingHolidaysList = upcomingList,
                nextFomcStatus = nextFomc,
                liveAdvisories = advisories,
                activePeriodOverride = liveIdxOverride,
                scheduleLastSyncedMillis = syncedAt
            )
        }

        // US Stocks / US Major Indices / Global Futures & Commodities (using America/New_York clock)
        val tzEt = TimeZone.getTimeZone("America/New_York")
        val offsetHours = tzEt.getOffset(nowMillis) / 3_600_000
        val tzLabel = "New York (UTC${if (offsetHours >= 0) "+$offsetHours" else "$offsetHours"})"
        val dow = etCal.get(Calendar.DAY_OF_WEEK)
        val (dowId, dowEn) = dowShort(dow)
        val min = etCal.get(Calendar.HOUR_OF_DAY) * 60 + etCal.get(Calendar.MINUTE)
        val isWeekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
        val todayHoliday = UsMarketHolidayCalendar.findTodayHoliday(etCal)
        val earlyCloseToday = UsMarketHolidayCalendar.findTodayEarlyClose(etCal)
        val liveUsOverride = scheduleSnapshot.usOverride?.takeIf { it.exchangeDateKey == etDateKey }

        val preStartMin = liveUsOverride?.preStartMinute ?: 240
        val openStartMin = liveUsOverride?.openStartMinute ?: 570
        val defaultRegCloseMin = if (earlyCloseToday != null) 780 else 960 // 13:00 or 16:00 ET
        val regularCloseMin = liveUsOverride?.regularCloseMinute?.let { liveClose ->
            if (earlyCloseToday != null) minOf(liveClose, 780) else liveClose
        } ?: defaultRegCloseMin
        val defaultPostEndMin = if (earlyCloseToday != null) 1020 else 1200 // 17:00 or 20:00 ET
        val postEndMin = liveUsOverride?.postEndMinute?.let { livePost ->
            if (earlyCloseToday != null) minOf(livePost, 1020) else livePost.coerceAtLeast(regularCloseMin)
        } ?: defaultPostEndMin
        val hasLiveEarlyClose = earlyCloseToday != null || (liveUsOverride != null && regularCloseMin < 955 && regularCloseMin > openStartMin)

        val isWeekendClosed = when (dow) {
            Calendar.SATURDAY -> true
            Calendar.SUNDAY -> min < 1200
            Calendar.FRIDAY -> min >= 1200
            else -> false
        }

        if (isUs) {
            val phase = when {
                todayHoliday != null || liveUsOverride?.hasMarketClosedOverride == true -> MarketSessionPhase.HOLIDAY
                isWeekendClosed -> MarketSessionPhase.CLOSED
                min >= 1200 || min < preStartMin -> MarketSessionPhase.OVERNIGHT
                min in preStartMin until openStartMin -> MarketSessionPhase.PRE_MARKET
                min in openStartMin until regularCloseMin -> MarketSessionPhase.OPEN
                min in regularCloseMin until 1200 -> MarketSessionPhase.POST_MARKET
                else -> MarketSessionPhase.CLOSED
            }
            val (msgId, msgEn) = when (phase) {
                MarketSessionPhase.HOLIDAY -> {
                    if (todayHoliday != null) {
                        "Bursa Saham AS (NYSE/NASDAQ) tutup hari ini memperingati ${todayHoliday.nameId}. Dibuka kembali pada hari kerja berikutnya." to
                            "US Stock Market (NYSE/NASDAQ) is closed today for ${todayHoliday.nameEn}. Trading resumes next business day."
                    } else {
                        "Bursa Saham AS menyesuaikan jadwal tutup penuh hari ini sesuai pembaruan bursa terkini." to
                            "US Stock Market is closed today per live exchange schedule update."
                    }
                }
                MarketSessionPhase.OVERNIGHT -> {
                    "Malam. Perdagangan 23/5 overnight (sesi malam 23 jam / 5 hari) sedang berlangsung untuk saham & ETF AS." to
                        "Evening. 23/5 overnight trading session (23 hours / 5 days) is active for eligible US stocks & ETFs."
                }
                MarketSessionPhase.PRE_MARKET -> {
                    val left = openStartMin - min
                    "Pagi (Bursa AS 23/5). Pasar sedang dibuka untuk perdagangan pre-market. Buka penuh dalam ${formatDuration(left, true)}." to
                        "Morning (US 23/5). Market is open for pre-market trading. It'll open fully in ${formatDuration(left, false)}."
                }
                MarketSessionPhase.OPEN -> {
                    val left = regularCloseMin - min
                    val earlyTimeStr = formatMinutesHhMm(regularCloseMin)
                    val earlyNoteId = if (hasLiveEarlyClose) " (Tutup awal $earlyTimeStr ET)" else ""
                    val earlyNoteEn = if (hasLiveEarlyClose) " (Early close at $earlyTimeStr ET)" else ""
                    "Pasar reguler NYSE/NASDAQ (23/5) sedang buka$earlyNoteId. Ditutup dalam ${formatDuration(left, true)}." to
                        "US regular market session (23/5) is open$earlyNoteEn. Closes in ${formatDuration(left, false)}."
                }
                MarketSessionPhase.POST_MARKET -> {
                    val left = 1200 - min
                    "Malam (Bursa AS 23/5). Perdagangan pasca-pasar (after-hours) sedang berlangsung. Berakhir dalam ${formatDuration(left, true)}." to
                        "Evening (US 23/5). Extended post-market trading is active. Session ends in ${formatDuration(left, false)}."
                }
                MarketSessionPhase.CLOSED -> {
                    val minsUntilPre = minutesUntilNextUsPreMarket(etCal, preStartMin)
                    "Pasar AS 23/5 sedang tutup akhir pekan. Sesi pre-market berikutnya dimulai dalam ${formatDuration(minsUntilPre, true)}." to
                        "US 23/5 Market is closed for weekend. Next pre-market session starts in ${formatDuration(minsUntilPre, false)}."
                }
            }
            return MarketSessionStatus(
                phase = phase,
                titleId = phaseTitle(phase, true),
                titleEn = phaseTitle(phase, false),
                badgeShortId = phaseBadgeShort(phase, true),
                badgeShortEn = phaseBadgeShort(phase, false),
                messageId = msgId,
                messageEn = msgEn,
                dayOfWeekShortId = dowId,
                dayOfWeekShortEn = dowEn,
                exchangeTimezoneLabel = "$tzLabel • 23/5",
                minuteOfDay = min,
                hasExtendedHoursTimeline = true,
                preStartMinute = preStartMin,
                openStartMinute = openStartMin,
                postStartMinute = regularCloseMin,
                postEndMinute = postEndMin,
                activeHoliday = todayHoliday,
                earlyCloseToday = earlyCloseToday,
                upcomingHoliday = nearestWithinNotice?.first ?: nearestFullHoliday?.first,
                daysUntilUpcomingHoliday = nearestWithinNotice?.second ?: nearestFullHoliday?.second,
                upcomingHolidaysList = upcomingList,
                nextFomcStatus = nextFomc,
                liveAdvisories = advisories,
                activePeriodOverride = liveUsOverride,
                us235Status = scheduleSnapshot.us235Status,
                scheduleLastSyncedMillis = syncedAt
            )
        }

        // Global Futures / Commodities / Forex
        val hour = etCal.get(Calendar.HOUR_OF_DAY)
        val isHalted = when {
            todayHoliday != null && dow in Calendar.MONDAY..Calendar.FRIDAY && hour >= 13 -> true
            dow == Calendar.SATURDAY -> true
            dow == Calendar.FRIDAY -> hour >= 17
            dow == Calendar.SUNDAY -> hour < 18
            else -> hour == 17
        }
        val phase = when {
            todayHoliday != null -> MarketSessionPhase.HOLIDAY
            isHalted -> MarketSessionPhase.CLOSED
            else -> MarketSessionPhase.OPEN
        }
        val (msgId, msgEn) = when (phase) {
            MarketSessionPhase.HOLIDAY -> {
                "Jadwal perdagangan global disesuaikan karena libur bursa AS (${todayHoliday?.nameId})." to
                    "Global futures & commodities hours modified for US holiday (${todayHoliday?.nameEn})."
            }
            MarketSessionPhase.CLOSED -> {
                "Pasar berjangka & valas global sedang jeda settlement / akhir pekan." to
                    "Global futures & FX market is in daily settlement halt / weekend pause."
            }
            else -> {
                "Pasar berjangka & komoditas global sedang aktif diperdagangkan." to
                    "Global futures & commodities market is currently open."
            }
        }
        return MarketSessionStatus(
            phase = phase,
            titleId = phaseTitle(phase, true),
            titleEn = phaseTitle(phase, false),
            badgeShortId = phaseBadgeShort(phase, true),
            badgeShortEn = phaseBadgeShort(phase, false),
            messageId = msgId,
            messageEn = msgEn,
            dayOfWeekShortId = dowId,
            dayOfWeekShortEn = dowEn,
            exchangeTimezoneLabel = tzLabel,
            minuteOfDay = min,
            hasExtendedHoursTimeline = false,
            activeHoliday = todayHoliday,
            earlyCloseToday = earlyCloseToday,
            upcomingHoliday = nearestWithinNotice?.first ?: nearestFullHoliday?.first,
            daysUntilUpcomingHoliday = nearestWithinNotice?.second ?: nearestFullHoliday?.second,
            upcomingHolidaysList = upcomingList,
            nextFomcStatus = nextFomc,
            liveAdvisories = advisories,
            scheduleLastSyncedMillis = syncedAt
        )
    }

    @JvmOverloads
    fun isMarketClosedOrNight(
        asset: ResolvedAsset,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return getSessionStatus(asset, nowMillis).phase != MarketSessionPhase.OPEN
    }

    private fun phaseTitle(phase: MarketSessionPhase, isId: Boolean): String = when (phase) {
        MarketSessionPhase.PRE_MARKET -> "Pre-market"
        MarketSessionPhase.OPEN -> if (isId) "Pasar Buka" else "Market open"
        MarketSessionPhase.POST_MARKET -> "Post-market"
        MarketSessionPhase.OVERNIGHT -> if (isId) "Sesi Malam 23/5 (Overnight)" else "23/5 Overnight Session"
        MarketSessionPhase.CLOSED -> if (isId) "Pasar Tutup" else "Market closed"
        MarketSessionPhase.HOLIDAY -> if (isId) "Libur Bursa AS" else "US Market Holiday"
    }

    private fun phaseBadgeShort(phase: MarketSessionPhase, isId: Boolean): String = when (phase) {
        MarketSessionPhase.PRE_MARKET -> "Pre-market"
        MarketSessionPhase.OPEN -> if (isId) "Buka" else "Open"
        MarketSessionPhase.POST_MARKET -> "Post-market"
        MarketSessionPhase.OVERNIGHT -> "23/5 Malam"
        MarketSessionPhase.CLOSED -> if (isId) "Tutup" else "Closed"
        MarketSessionPhase.HOLIDAY -> if (isId) "Libur AS" else "Holiday"
    }

    private fun dowShort(dow: Int): Pair<String, String> = when (dow) {
        Calendar.MONDAY -> "SEN" to "MON"
        Calendar.TUESDAY -> "SEL" to "TUE"
        Calendar.WEDNESDAY -> "RAB" to "WED"
        Calendar.THURSDAY -> "KAM" to "THU"
        Calendar.FRIDAY -> "JUM" to "FRI"
        Calendar.SATURDAY -> "SAB" to "SAT"
        else -> "MIN" to "SUN"
    }

    private fun formatDuration(totalMinutes: Int, isId: Boolean): String {
        val safe = totalMinutes.coerceAtLeast(1)
        val days = safe / 1440
        val remHours = (safe % 1440) / 60
        val mins = safe % 60
        return when {
            days > 0 -> if (isId) "$days hari $remHours jam" else "$days days $remHours hours"
            remHours > 0 -> if (isId) "$remHours jam $mins menit" else "$remHours hours and $mins minutes"
            else -> if (isId) "$mins menit" else "$mins minutes"
        }
    }

    private fun minutesUntilNextIdxOpen(wibCal: Calendar, openMin: Int = 540): Int {
        val probe = wibCal.clone() as Calendar
        val currentMin = wibCal.get(Calendar.HOUR_OF_DAY) * 60 + wibCal.get(Calendar.MINUTE)
        var addedDays = 0
        if (currentMin >= openMin || wibCal.get(Calendar.DAY_OF_WEEK) in setOf(Calendar.SATURDAY, Calendar.SUNDAY)) {
            do {
                probe.add(Calendar.DAY_OF_MONTH, 1)
                addedDays++
            } while (probe.get(Calendar.DAY_OF_WEEK) in setOf(Calendar.SATURDAY, Calendar.SUNDAY) && addedDays < 7)
            return addedDays * 1440 + (openMin - currentMin)
        }
        return (openMin - currentMin).coerceAtLeast(1)
    }

    private fun minutesUntilNextUsPreMarket(etCal: Calendar, preStartMin: Int = 240): Int {
        val probe = etCal.clone() as Calendar
        val currentMin = etCal.get(Calendar.HOUR_OF_DAY) * 60 + etCal.get(Calendar.MINUTE)
        var addedDays = 0
        val todayClosedOrPast = currentMin >= preStartMin ||
            etCal.get(Calendar.DAY_OF_WEEK) in setOf(Calendar.SATURDAY, Calendar.SUNDAY) ||
            UsMarketHolidayCalendar.findTodayHoliday(etCal) != null
        if (todayClosedOrPast) {
            do {
                probe.add(Calendar.DAY_OF_MONTH, 1)
                addedDays++
            } while (
                (probe.get(Calendar.DAY_OF_WEEK) in setOf(Calendar.SATURDAY, Calendar.SUNDAY) ||
                    UsMarketHolidayCalendar.findTodayHoliday(probe) != null) && addedDays < 10
            )
            return addedDays * 1440 + (preStartMin - currentMin)
        }
        return (preStartMin - currentMin).coerceAtLeast(1)
    }
}

/**
 * Official TradingView-matched Market Session Icon rendered cleanly in pure RGB (borderless soft
 * circular pastel disc + crisp emblem, directly matching the TradingView mobile UI):
 * - PRE_MARKET: Soft warm cream circle with orange rising half-sun, baseline, & 5 crisp short rays
 * - OPEN: Soft mint-teal circle with emerald live dot & translucent halo
 * - POST_MARKET: Soft periwinkle-blue circle with royal-blue crescent moon & tiny star
 * - CLOSED: Soft gray circle with pure GRAY crescent moon shape (high contrast on light & dark)
 * - HOLIDAY: Soft crimson-rose circle with crisp red holiday calendar-pause glyph
 */
@Composable
fun TradingViewSessionLogo(
    phase: MarketSessionPhase,
    size: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val isDark = TradePulseTheme.colors.isDark

    Canvas(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    ) {
        val w = this.size.width
        val h = this.size.height
        val center = Offset(w * 0.5f, h * 0.5f)
        val radius = minOf(w, h) * 0.5f

        when (phase) {
            MarketSessionPhase.PRE_MARKET -> {
                // TradingView Pre-market circle: warm cream fill (no outer stroke) + orange rising half-sun & 5 short rays
                val bgRgb = if (isDark) Color(red = 62, green = 44, blue = 18) else Color(red = 254, green = 240, blue = 212)
                val sunRgb = if (isDark) Color(red = 251, green = 172, blue = 36) else Color(red = 238, green = 152, blue = 12)

                drawCircle(color = bgRgb, radius = radius, center = center)

                val horizonY = center.y + radius * 0.24f
                val sunR = radius * 0.28f
                // Clean baseline horizon
                drawLine(
                    color = sunRgb,
                    start = Offset(center.x - radius * 0.50f, horizonY),
                    end = Offset(center.x + radius * 0.50f, horizonY),
                    strokeWidth = (w * 0.082f).coerceAtLeast(1.4f),
                    cap = StrokeCap.Round
                )
                // Half-sun dome above baseline
                drawArc(
                    color = sunRgb,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(center.x - sunR, horizonY - sunR),
                    size = Size(sunR * 2f, sunR * 2f)
                )
                // 5 neat radiating short rays matching TradingView icon proportions
                val angles = listOf(-152.0, -121.0, -90.0, -59.0, -28.0)
                val innerRay = sunR * 1.46f
                val outerRay = radius * 0.62f
                angles.forEach { deg ->
                    val rad = deg * PI / 180.0
                    drawLine(
                        color = sunRgb,
                        start = Offset(
                            center.x + (innerRay * cos(rad)).toFloat(),
                            horizonY + (innerRay * sin(rad)).toFloat()
                        ),
                        end = Offset(
                            center.x + (outerRay * cos(rad)).toFloat(),
                            horizonY + (outerRay * sin(rad)).toFloat()
                        ),
                        strokeWidth = (w * 0.078f).coerceAtLeast(1.3f),
                        cap = StrokeCap.Round
                    )
                }
            }

            MarketSessionPhase.OPEN -> {
                val bgRgb = if (isDark) Color(red = 16, green = 54, blue = 42) else Color(red = 216, green = 247, blue = 235)
                val coreRgb = Color(red = 8, green = 153, blue = 129)
                val haloRgb = Color(red = 34, green = 197, blue = 148)

                drawCircle(color = bgRgb, radius = radius, center = center)
                drawCircle(
                    color = haloRgb.copy(alpha = 0.34f),
                    radius = radius * 0.50f,
                    center = center,
                    style = Stroke(width = (w * 0.085f).coerceAtLeast(1.3f))
                )
                drawCircle(
                    color = coreRgb,
                    radius = radius * 0.27f,
                    center = center
                )
            }

            MarketSessionPhase.POST_MARKET -> {
                val bgRgb = if (isDark) Color(red = 24, green = 38, blue = 74) else Color(red = 226, green = 236, blue = 255)
                val blueMoonRgb = if (isDark) Color(red = 96, green = 165, blue = 250) else Color(red = 41, green = 98, blue = 255)

                drawCircle(color = bgRgb, radius = radius, center = center)

                val moonR = radius * 0.44f
                val moonC = Offset(center.x - radius * 0.06f, center.y + radius * 0.04f)
                val cutoutR = moonR * 0.84f
                val cutoutC = Offset(moonC.x + moonR * 0.46f, moonC.y - moonR * 0.34f)
                val crescent = Path.combine(
                    PathOperation.Difference,
                    Path().apply { addOval(Rect(moonC.x - moonR, moonC.y - moonR, moonC.x + moonR, moonC.y + moonR)) },
                    Path().apply { addOval(Rect(cutoutC.x - cutoutR, cutoutC.y - cutoutR, cutoutC.x + cutoutR, cutoutC.y + cutoutR)) }
                )
                drawPath(path = crescent, color = blueMoonRgb)
                drawCircle(
                    color = blueMoonRgb,
                    radius = radius * 0.085f,
                    center = Offset(center.x + radius * 0.28f, center.y - radius * 0.24f)
                )
            }

            MarketSessionPhase.OVERNIGHT -> {
                val bgRgb = if (isDark) Color(red = 32, green = 24, blue = 64) else Color(red = 238, green = 232, blue = 255)
                val purpleRgb = if (isDark) Color(red = 196, green = 181, blue = 253) else Color(red = 109, green = 40, blue = 217)

                drawCircle(color = bgRgb, radius = radius, center = center)

                val moonR = radius * 0.44f
                val moonC = Offset(center.x - radius * 0.06f, center.y + radius * 0.04f)
                val cutoutR = moonR * 0.84f
                val cutoutC = Offset(moonC.x + moonR * 0.46f, moonC.y - moonR * 0.34f)
                val crescent = Path.combine(
                    PathOperation.Difference,
                    Path().apply { addOval(Rect(moonC.x - moonR, moonC.y - moonR, moonC.x + moonR, moonC.y + moonR)) },
                    Path().apply { addOval(Rect(cutoutC.x - cutoutR, cutoutC.y - cutoutR, cutoutC.x + cutoutR, cutoutC.y + cutoutR)) }
                )
                drawPath(path = crescent, color = purpleRgb)
                drawCircle(
                    color = purpleRgb,
                    radius = radius * 0.085f,
                    center = Offset(center.x + radius * 0.28f, center.y - radius * 0.24f)
                )
            }

            MarketSessionPhase.CLOSED -> {
                val bgRgb = if (isDark) Color(red = 36, green = 40, blue = 50) else Color(red = 235, green = 238, blue = 243)
                val moonTopRgb = if (isDark) Color(red = 178, green = 185, blue = 196) else Color(red = 118, green = 126, blue = 140)
                val moonBottomRgb = if (isDark) Color(red = 130, green = 138, blue = 152) else Color(red = 86, green = 94, blue = 108)

                drawCircle(color = bgRgb, radius = radius, center = center)

                val moonR = radius * 0.48f
                val moonC = Offset(center.x - radius * 0.05f, center.y + radius * 0.03f)
                val cutoutR = moonR * 0.82f
                val cutoutC = Offset(moonC.x + moonR * 0.48f, moonC.y - moonR * 0.34f)
                val crescent = Path.combine(
                    PathOperation.Difference,
                    Path().apply { addOval(Rect(moonC.x - moonR, moonC.y - moonR, moonC.x + moonR, moonC.y + moonR)) },
                    Path().apply { addOval(Rect(cutoutC.x - cutoutR, cutoutC.y - cutoutR, cutoutC.x + cutoutR, cutoutC.y + cutoutR)) }
                )
                drawPath(
                    path = crescent,
                    brush = Brush.linearGradient(
                        colors = listOf(moonTopRgb, moonBottomRgb),
                        start = Offset(moonC.x - moonR, moonC.y - moonR),
                        end = Offset(moonC.x + moonR, moonC.y + moonR)
                    )
                )
            }

            MarketSessionPhase.HOLIDAY -> {
                val bgRgb = if (isDark) Color(red = 68, green = 24, blue = 32) else Color(red = 254, green = 228, blue = 228)
                val redRgb = if (isDark) Color(red = 248, green = 113, blue = 113) else Color(red = 220, green = 38, blue = 38)

                drawCircle(color = bgRgb, radius = radius, center = center)

                val calW = radius * 0.84f
                val calH = radius * 0.76f
                val left = center.x - calW / 2f
                val top = center.y - calH / 2f + radius * 0.05f
                drawRoundRect(
                    color = redRgb,
                    topLeft = Offset(left, top),
                    size = Size(calW, calH),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    style = Stroke(width = (w * 0.075f).coerceAtLeast(1.3f))
                )
                drawLine(
                    color = redRgb,
                    start = Offset(center.x - calW * 0.25f, top - calH * 0.14f),
                    end = Offset(center.x - calW * 0.25f, top + calH * 0.12f),
                    strokeWidth = (w * 0.075f).coerceAtLeast(1.3f),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = redRgb,
                    start = Offset(center.x + calW * 0.25f, top - calH * 0.14f),
                    end = Offset(center.x + calW * 0.25f, top + calH * 0.12f),
                    strokeWidth = (w * 0.075f).coerceAtLeast(1.3f),
                    cap = StrokeCap.Round
                )
                val barTop = top + calH * 0.34f
                val barBottom = top + calH * 0.76f
                drawLine(
                    color = redRgb,
                    start = Offset(center.x - calW * 0.15f, barTop),
                    end = Offset(center.x - calW * 0.15f, barBottom),
                    strokeWidth = (w * 0.085f).coerceAtLeast(1.4f),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = redRgb,
                    start = Offset(center.x + calW * 0.15f, barTop),
                    end = Offset(center.x + calW * 0.15f, barBottom),
                    strokeWidth = (w * 0.085f).coerceAtLeast(1.4f),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Kept as clean backward-compatible wrapper rendering the updated Gray Moon / Session logo.
 */
@Composable
fun TradingViewMarketClosedMoonLogo(
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
    phase: MarketSessionPhase = MarketSessionPhase.CLOSED
) {
    TradingViewSessionLogo(
        phase = phase,
        size = size,
        modifier = modifier
    )
}

/**
 * Clean borderless Circular TradingView Market Status Button matching the TradingView mobile UI
 * screenshot (soft pastel circle + crisp session glyph, with an accessible minimum tap target).
 */
@Composable
fun TradingViewMarketStatusButton(
    status: MarketSessionStatus,
    language: AppLanguage,
    iconSize: Dp = 26.dp,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isId = language == AppLanguage.ID
    val cdText = if (isId) {
        "Status pasar: ${status.titleId}. Ketuk untuk melihat jadwal lengkap."
    } else {
        "Market status: ${status.titleEn}. Tap for schedule details."
    }

    Box(
        modifier = modifier
            .testTag("chart_market_status_badge")
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .semantics { contentDescription = cdText }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        TradingViewSessionLogo(
            phase = status.phase,
            size = iconSize
        )
    }
}

/**
 * Compact borderless circular/minimal session status badge kept for backward compatibility.
 */
@Composable
fun TradingViewMarketStatusPill(
    status: MarketSessionStatus,
    language: AppLanguage,
    compact: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    TradingViewMarketStatusButton(
        status = status,
        language = language,
        iconSize = if (compact) 24.dp else 28.dp,
        onClick = onClick,
        modifier = modifier
    )
}

/**
 * Interactive TradingView-style Market Status Popover Sheet matching TradingView's screenshot:
 * - Clean circular session logo + single-line colored session title ("Pre-market")
 * - Regular context copy + BOLD countdown action phrase ("It'll open fully in 4 hours and 26 minutes.")
 * - Multi-segment 24h bar ("MON") with needle + ONLY the two active boundary timestamps aligned
 *   directly beneath the active session segment
 * - "Exchange timezone: ..." caption
 * - Live synced Federal Reserve (FOMC) + Exchange Schedule Updates & US Market Holiday Schedule
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradingViewMarketStatusSheet(
    asset: ResolvedAsset,
    status: MarketSessionStatus,
    language: AppLanguage,
    onRefreshSchedule: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isId = language == AppLanguage.ID
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark
    val uriHandler = LocalUriHandler.current
    val haptics = rememberTactileHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val phaseTitleColor = when (status.phase) {
        MarketSessionPhase.PRE_MARKET -> Color(red = 232, green = 146, blue = 17)
        MarketSessionPhase.OPEN -> Color(red = 16, green = 185, blue = 129)
        MarketSessionPhase.POST_MARKET -> Color(red = 41, green = 98, blue = 255)
        MarketSessionPhase.OVERNIGHT -> Color(red = 139, green = 92, blue = 246)
        MarketSessionPhase.CLOSED -> if (isDark) Color(red = 156, green = 163, blue = 175) else Color(red = 100, green = 116, blue = 139)
        MarketSessionPhase.HOLIDAY -> Color(red = 239, green = 68, blue = 68)
    }

    val rawMessage = if (isId) status.messageId else status.messageEn
    val styledMessage = remember(rawMessage, tpColors.textPrimary) {
        buildTradingViewBoldCountdownMessage(rawMessage)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tpColors.cardBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. TradingView Popover Header: Circular Logo + Phase Title + Subtle Ticker Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TradingViewSessionLogo(phase = status.phase, size = 38.dp)
                Text(
                    text = if (isId) status.titleId else status.titleEn,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = phaseTitleColor
                    ),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.subtleSurface)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = asset.symbol,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textMuted
                        )
                    )
                }
            }

            // 2. TradingView Copy with Bold Countdown Phrase
            Text(
                text = styledMessage,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    color = tpColors.textPrimary
                )
            )

            // 3. TradingView Segmented 24h Session Bar + Aligned 2-Timestamp Active Segment Labels
            if (status.hasExtendedHoursTimeline) {
                val (activeSegStartMin, activeSegEndMin) = when (status.phase) {
                    MarketSessionPhase.PRE_MARKET -> status.preStartMinute to status.openStartMinute
                    MarketSessionPhase.OPEN -> status.openStartMinute to status.postStartMinute
                    MarketSessionPhase.POST_MARKET -> status.postStartMinute to status.postEndMinute
                    MarketSessionPhase.OVERNIGHT -> {
                        if (status.minuteOfDay >= 1200) 1200 to 1440 else 0 to status.preStartMinute
                    }
                    MarketSessionPhase.HOLIDAY -> status.openStartMinute to status.postStartMinute
                    MarketSessionPhase.CLOSED -> {
                        if (status.minuteOfDay >= status.postEndMinute) {
                            status.postEndMinute to 1440
                        } else {
                            0 to status.preStartMinute
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isId) status.dayOfWeekShortId else status.dayOfWeekShortEn,
                            style = TabularMonoTextStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = tpColors.textMuted
                            ),
                            modifier = Modifier.width(34.dp)
                        )
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val barH = 7.dp.toPx()
                            val barY = (h - barH) / 2f
                            val totalMins = 1440f

                            fun xFor(min: Int): Float = (min.toFloat() / totalMins).coerceIn(0f, 1f) * w

                            val gap = 2.5.dp.toPx()
                            val grayColor = if (isDark) Color(red = 55, green = 62, blue = 78) else Color(red = 224, green = 228, blue = 235)
                            val amberColor = Color(red = 245, green = 158, blue = 11)
                            val openTealColor = Color(red = 16, green = 185, blue = 129)
                            val postBlueColor = Color(red = 41, green = 98, blue = 255)

                            val segments = listOf(
                                Triple(0f, xFor(status.preStartMinute) - gap, grayColor),
                                Triple(xFor(status.preStartMinute), xFor(status.openStartMinute) - gap, if (status.phase == MarketSessionPhase.HOLIDAY) grayColor else amberColor),
                                Triple(xFor(status.openStartMinute), xFor(status.postStartMinute) - gap, if (status.phase == MarketSessionPhase.HOLIDAY) grayColor else openTealColor),
                                Triple(xFor(status.postStartMinute), xFor(status.postEndMinute) - gap, if (status.phase == MarketSessionPhase.HOLIDAY) grayColor else postBlueColor),
                                Triple(xFor(status.postEndMinute), w, grayColor)
                            )
                            segments.forEach { (startX, endX, col) ->
                                val segW = (endX - startX).coerceAtLeast(0f)
                                if (segW > 2f) {
                                    drawRoundRect(
                                        color = col,
                                        topLeft = Offset(startX, barY),
                                        size = Size(segW, barH),
                                        cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                                    )
                                }
                            }

                            // Current Exchange Time Marker Needle extending cleanly past track
                            val curX = xFor(status.minuteOfDay)
                            drawLine(
                                color = if (isDark) Color.White else Color(red = 24, green = 24, blue = 27),
                                start = Offset(curX, 2.dp.toPx()),
                                end = Offset(curX, h - 2.dp.toPx()),
                                strokeWidth = 1.8.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Active-phase boundary timestamps positioned directly beneath the active segment
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 44.dp)
                            .height(18.dp)
                    ) {
                        val density = LocalDensity.current
                        val barWidthPx = with(density) { maxWidth.toPx() }
                        val approxLabelW = with(density) { 40.dp.toPx() }
                        val minGapPx = with(density) { 46.dp.toPx() }

                        val rawStartX = (activeSegStartMin / 1440f).coerceIn(0f, 1f) * barWidthPx - approxLabelW * 0.5f
                        val rawEndX = (activeSegEndMin / 1440f).coerceIn(0f, 1f) * barWidthPx - approxLabelW * 0.5f
                        val maxOffsetPx = (barWidthPx - approxLabelW).coerceAtLeast(0f)

                        var startPx = rawStartX.coerceIn(0f, maxOffsetPx)
                        var endPx = rawEndX.coerceIn(0f, maxOffsetPx)
                        if (endPx - startPx < minGapPx) {
                            endPx = (startPx + minGapPx).coerceAtMost(maxOffsetPx)
                            if (endPx - startPx < minGapPx) {
                                startPx = (endPx - minGapPx).coerceAtLeast(0f)
                            }
                        }

                        Text(
                            text = formatMinutesHhMm(activeSegStartMin),
                            style = TabularMonoTextStyle.copy(fontSize = 12.sp, color = tpColors.textMuted),
                            modifier = Modifier.offset { IntOffset(startPx.roundToInt(), 0) }
                        )
                        Text(
                            text = formatMinutesHhMm(activeSegEndMin),
                            style = TabularMonoTextStyle.copy(fontSize = 12.sp, color = tpColors.textMuted),
                            modifier = Modifier.offset { IntOffset(endPx.roundToInt(), 0) }
                        )
                    }
                }
            }

            // 4. Clean "Exchange timezone: ..." Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = tpColors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isId) {
                        "Zona waktu bursa: ${status.exchangeTimezoneLabel}"
                    } else {
                        "Exchange timezone: ${status.exchangeTimezoneLabel}"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        color = tpColors.textMuted
                    )
                )
            }

            // 5. Auto-Synced The Fed (FOMC) & Exchange Schedule Updates
            HorizontalDivider(thickness = 0.6.dp, color = tpColors.hairline)

            LiveFedAndExchangeScheduleSection(
                status = status,
                isId = isId,
                onRefreshSchedule = onRefreshSchedule?.let { refreshFn ->
                    {
                        haptics.refreshTrigger()
                        refreshFn()
                    }
                },
                onOpenUrl = { url ->
                    if (url.startsWith("http")) {
                        runCatching { uriHandler.openUri(url) }
                    }
                }
            )

            // 6. Active / Upcoming US Holiday Notice Banner
            val alertHoliday = status.activeHoliday ?: status.earlyCloseToday ?: status.upcomingHoliday
            val alertDays = if (status.activeHoliday != null || status.earlyCloseToday != null) 0 else status.daysUntilUpcomingHoliday
            if (alertHoliday != null && alertDays != null && alertDays <= 14) {
                val isTodayAlert = alertDays == 0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isTodayAlert) tpColors.redSoft else tpColors.amberSoft,
                    border = BorderStroke(
                        0.9.dp,
                        if (isTodayAlert) Color(red = 239, green = 68, blue = 68).copy(alpha = 0.45f)
                        else Color(red = 245, green = 158, blue = 11).copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TradingViewSessionLogo(phase = MarketSessionPhase.HOLIDAY, size = 34.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            val badgeHeader = when {
                                status.activeHoliday != null -> if (isId) "Pemberitahuan Libur Bursa AS (Hari Ini)" else "US Exchange Holiday Notice (Today)"
                                status.earlyCloseToday != null -> if (isId) "Tutup Awal Bursa AS Hari Ini" else "US Market Early Close Today"
                                alertDays == 1 -> if (isId) "Besok: Jadwal Libur Bursa AS" else "Tomorrow: US Market Holiday Notice"
                                else -> if (isId) "Dalam $alertDays hari: Jadwal Bursa AS" else "In $alertDays days: US Market Notice"
                            }
                            Text(
                                text = badgeHeader,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTodayAlert) tpColors.redText else tpColors.amberText
                                )
                            )
                            Text(
                                text = "${if (isId) alertHoliday.nameId else alertHoliday.nameEn} • ${alertHoliday.formattedDate(language)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary
                                )
                            )
                        }
                    }
                }
            }

            // 7. US Exchange Holiday Schedule Section
            if (status.upcomingHolidaysList.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventBusy,
                        contentDescription = null,
                        tint = tpColors.blueAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isId) "Jadwal Libur Bursa Saham AS (NYSE/NASDAQ)" else "US Stock Exchange Holiday Schedule",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = tpColors.textPrimary
                        )
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    status.upcomingHolidaysList.forEach { holiday ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tpColors.subtleSurface
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isId) holiday.nameId else holiday.nameEn,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = tpColors.textPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = holiday.formattedDate(language),
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 11.sp,
                                            color = tpColors.textMuted
                                        )
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (holiday.isEarlyClose) tpColors.amberSoft else tpColors.redSoft)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = if (holiday.isEarlyClose) {
                                            if (isId) "Tutup 13:00 ET" else "13:00 ET Close"
                                        } else {
                                            if (isId) "Libur Tutup" else "Market Closed"
                                        },
                                        style = TabularMonoTextStyle.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (holiday.isEarlyClose) tpColors.amberText else tpColors.redText
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun LiveFedAndExchangeScheduleSection(
    status: MarketSessionStatus,
    isId: Boolean,
    onRefreshSchedule: (() -> Unit)?,
    onOpenUrl: (String) -> Unit
) {
    val tpColors = TradePulseTheme.colors
    val nextFomc = status.nextFomcStatus
    val liveOverride = status.activePeriodOverride
    val syncClock = remember(status.scheduleLastSyncedMillis) {
        if (status.scheduleLastSyncedMillis > 0L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(status.scheduleLastSyncedMillis))
        } else {
            null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalance,
                    contentDescription = null,
                    tint = tpColors.blueAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isId) "Jadwal The Fed (FOMC) & Pembaruan Bursa" else "The Fed (FOMC) & Live Exchange Schedule",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = tpColors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onRefreshSchedule != null || syncClock != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tpColors.blueSoft)
                        .then(
                            if (onRefreshSchedule != null) Modifier.clickable(onClick = onRefreshSchedule) else Modifier
                        )
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onRefreshSchedule != null) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = if (isId) "Perbarui jadwal The Fed & bursa" else "Sync Fed & exchange schedule",
                            tint = tpColors.blueAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = syncClock?.let {
                            if (isId) "Sinkron $it" else "Synced $it"
                        } ?: if (isId) "Sinkron Live" else "Live Sync",
                        style = TabularMonoTextStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = tpColors.blueOnSoft
                        )
                    )
                }
            }
        }

        // US 23/5 Extended & Overnight Trading Schedule Card (backed by live exchange news)
        val us235 = status.us235Status
        if (us235 != null && us235.is235Active) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tpColors.blueSoft.copy(alpha = if (tpColors.isDark) 0.55f else 0.75f),
                border = BorderStroke(0.8.dp, tpColors.blueAccent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("us_23_5_schedule_status_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) "Perdagangan Saham AS 23/5 (23 Jam / 5 Hari)" else "US Stock Market 23/5 Trading (23h / 5d)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = tpColors.textPrimary
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(tpColors.blueAccent)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "23/5 LIVE",
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            )
                        }
                    }
                    Text(
                        text = if (isId) us235.scheduleWindowId else us235.scheduleWindowEn,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tpColors.blueOnSoft
                        )
                    )
                    Text(
                        text = us235.exchangeScope,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            color = tpColors.textSecondary
                        )
                    )
                    if (!us235.matchedHeadlineTitle.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(tpColors.cardBg.copy(alpha = 0.72f))
                                .then(
                                    if (!us235.matchedHeadlineUrl.isNullOrBlank() && us235.matchedHeadlineUrl.startsWith("http")) {
                                        Modifier.clickable { onOpenUrl(us235.matchedHeadlineUrl) }
                                    } else Modifier
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isId) {
                                    "Berita Bursa (${us235.matchedHeadlineSource ?: "Live"}): ${us235.matchedHeadlineTitle}"
                                } else {
                                    "Exchange News (${us235.matchedHeadlineSource ?: "Live"}): ${us235.matchedHeadlineTitle}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Next FOMC Rate Decision Banner + Live Exchange Period Status
        if (nextFomc != null) {
            val isImminentFomc = nextFomc.isTodayMeetingWindow || nextFomc.daysUntilDecision <= 2
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isImminentFomc) tpColors.amberSoft else tpColors.subtleSurface,
                border = if (isImminentFomc) {
                    BorderStroke(0.8.dp, Color(red = 245, green = 158, blue = 11).copy(alpha = 0.45f))
                } else null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isId) nextFomc.event.labelId else nextFomc.event.labelEn,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (isImminentFomc) tpColors.amberText else tpColors.textPrimary
                            ),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(6.dp))
                        val tagText = when {
                            nextFomc.isDecisionDayToday -> if (isId) "HARI INI" else "TODAY"
                            nextFomc.isTodayMeetingWindow -> if (isId) "Rapat Berlangsung" else "Meeting Live"
                            nextFomc.daysUntilDecision == 1 -> if (isId) "Besok" else "Tomorrow"
                            else -> if (isId) "${nextFomc.daysUntilDecision} hari lagi" else "In ${nextFomc.daysUntilDecision}d"
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isImminentFomc) tpColors.cardBg else tpColors.blueSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = tagText,
                                style = TabularMonoTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isImminentFomc) tpColors.amberText else tpColors.blueOnSoft
                                )
                            )
                        }
                    }
                    Text(
                        text = nextFomc.formattedDecisionDate(isId),
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.sp,
                            color = tpColors.textMuted
                        )
                    )
                    if (liveOverride != null) {
                        Text(
                            text = if (isId) {
                                "Jam sesi aktif tersinkronisasi (${formatMinutesHhMm(liveOverride.openStartMinute)}–${formatMinutesHhMm(liveOverride.regularCloseMinute)}): ${liveOverride.sourceLabel}"
                            } else {
                                "Active exchange hours verified (${formatMinutesHhMm(liveOverride.openStartMinute)}–${formatMinutesHhMm(liveOverride.regularCloseMinute)}): ${liveOverride.sourceLabel}"
                            },
                            style = TabularMonoTextStyle.copy(
                                fontSize = 10.5.sp,
                                color = tpColors.greenText,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }

        // Live Federal Reserve RSS & Exchange Notice Feed (only genuine parsed announcements)
        if (status.liveAdvisories.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                status.liveAdvisories.take(3).forEach { notice ->
                    val urgent = notice.isUrgentScheduleChange
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (urgent) tpColors.amberSoft else tpColors.subtleSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = notice.url.startsWith("http")) {
                                onOpenUrl(notice.url)
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isId) notice.category.badgeId else notice.category.badgeEn,
                                    style = TabularMonoTextStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (urgent) tpColors.amberText else tpColors.blueAccent
                                    )
                                )
                                Text(
                                    text = notice.source,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        color = tpColors.textMuted
                                    ),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = notice.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tpColors.textPrimary,
                                    lineHeight = 16.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Formats TradingView status messages matching screenshot typography: normal descriptive intro
 * followed by bold countdown / transition timing ("It'll open fully in 4 hours and 26 minutes.").
 */
private fun buildTradingViewBoldCountdownMessage(message: String): AnnotatedString {
    val triggers = listOf(
        "It'll open",
        "Closes in",
        "Session ends",
        "Ends in",
        "Next pre-market",
        "Opens next",
        "Trading resumes",
        "Buka penuh dalam",
        "Ditutup dalam",
        "Berakhir dalam",
        "Sesi pre-market berikutnya",
        "Buka berikutnya dalam",
        "Dibuka kembali"
    )
    var splitIdx = -1
    for (trigger in triggers) {
        val idx = message.indexOf(trigger, ignoreCase = true)
        if (idx >= 0) {
            splitIdx = idx
            break
        }
    }
    return buildAnnotatedString {
        if (splitIdx > 0) {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append(message.substring(0, splitIdx))
            }
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) {
                append(message.substring(splitIdx))
            }
        } else {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append(message)
            }
        }
    }
}

private fun formatMinutesHhMm(minutes: Int): String {
    val safe = minutes.coerceIn(0, 1440)
    val h = safe / 60
    val m = safe % 60
    return String.format(java.util.Locale.US, "%02d:%02d", h, m)
}

@Composable
fun TradingViewMarketClosedBadge(
    language: AppLanguage,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    phase: MarketSessionPhase = MarketSessionPhase.CLOSED
) {
    val isDark = TradePulseTheme.colors.isDark
    val isId = language == AppLanguage.ID
    val pillBgRgb = if (isDark) {
        Color(red = 30, green = 34, blue = 44, alpha = 235)
    } else {
        Color(red = 241, green = 245, blue = 249, alpha = 242)
    }
    val pillBorderRgb = if (isDark) {
        Color(red = 86, green = 94, blue = 110)
    } else {
        Color(red = 203, green = 213, blue = 225)
    }
    val labelTextRgb = if (isDark) {
        Color(red = 203, green = 213, blue = 225)
    } else {
        Color(red = 71, green = 85, blue = 105)
    }

    Row(
        modifier = modifier
            .testTag("chart_market_closed_badge")
            .clip(CircleShape)
            .background(pillBgRgb)
            .border(0.85.dp, pillBorderRgb, CircleShape)
            .padding(
                start = if (compact) 5.dp else 7.dp,
                end = if (compact) 9.dp else 12.dp,
                top = 4.dp,
                bottom = 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        TradingViewSessionLogo(phase = phase, size = if (compact) 21.dp else 24.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (isId) "Pasar Tutup" else "Market Closed",
            style = TabularMonoTextStyle.copy(
                fontSize = if (compact) 11.5.sp else 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = labelTextRgb
            ),
            maxLines = 1
        )
    }
}

/**
 * iOS 26 Sliding & Draggable Liquid Glass Capsule Timeframe Selector (1D / 1W / 1M / 6M / 1Y / ALL).
 * Works cleanly in both portrait and landscape ("tampilan miring") and never resets to 6M.
 */
@Composable
fun LiquidGlassTimeframeBar(
    selectedTimeframe: ChartTimeframe,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    modifier: Modifier = Modifier
) {
    val entries = ChartTimeframe.entries
    val count = entries.size
    val haptics = rememberTactileHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tpColors = TradePulseTheme.colors
    val isDark = tpColors.isDark

    val currentIdx = entries.indexOf(selectedTimeframe).coerceAtLeast(0)
    val latestOnSelect by rememberUpdatedState(onSelectTimeframe)
    val latestSelectedIdx by rememberUpdatedState(currentIdx)

    val pillPos = remember { Animatable(currentIdx.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var dragPreviewIdx by remember { mutableIntStateOf(currentIdx) }

    LaunchedEffect(currentIdx) {
        if (!isDragging) {
            dragPreviewIdx = currentIdx
            pillPos.animateTo(
                targetValue = currentIdx.toFloat(),
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 220f)
            )
        }
    }

    val lensScale by animateFloatAsState(
        targetValue = if (isDragging) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "tf_liquid_lens_scale"
    )

    val outerRadius = 20.dp
    val outerShape = RoundedCornerShape(outerRadius)
    val lensRadius = 16.dp
    val lensShape = RoundedCornerShape(lensRadius)

    val containerBg = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(red = 26, green = 30, blue = 42, alpha = 242),
                Color(red = 15, green = 18, blue = 26, alpha = 238)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(red = 246, green = 249, blue = 254, alpha = 248),
                Color(red = 236, green = 242, blue = 251, alpha = 240)
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .height(40.dp)
            .clip(outerShape)
            .background(containerBg)
            .border(
                width = 0.85.dp,
                color = if (isDark) Color(red = 255, green = 255, blue = 255, alpha = 36) else Color(red = 208, green = 220, blue = 238),
                shape = outerShape
            )
            .padding(horizontal = 3.dp, vertical = 3.dp)
            .pointerInput(count) {
                val slop = viewConfiguration.touchSlop
                val cancelMarginPx = 18.dp.toPx()
                awaitEachGesture {
                    val slotWidthPx = (size.width.toFloat() / count.toFloat()).coerceAtLeast(1f)
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    val downTimeMs = down.uptimeMillis
                    val downSlotIdx = (startX / slotWidthPx).toInt().coerceIn(0, count - 1)
                    var dragged = false
                    var cancelled = false
                    var movedBeyondTap = false
                    var lastIdx = latestSelectedIdx
                    var lastStepChangeMs = downTimeMs

                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            val insideBounds =
                                ch.position.y >= -cancelMarginPx &&
                                    ch.position.y <= size.height + cancelMarginPx &&
                                    ch.position.x >= -cancelMarginPx &&
                                    ch.position.x <= size.width + cancelMarginPx

                            val releaseIdx = when {
                                cancelled || !insideBounds -> latestSelectedIdx
                                dragged -> lastIdx
                                !movedBeyondTap -> {
                                    val upSlotIdx = (ch.position.x / slotWidthPx).toInt().coerceIn(0, count - 1)
                                    if (upSlotIdx == downSlotIdx) upSlotIdx else latestSelectedIdx
                                }
                                else -> latestSelectedIdx
                            }

                            val shouldCommit = !cancelled && insideBounds && (
                                (dragged && releaseIdx != latestSelectedIdx) ||
                                    (!dragged && !movedBeyondTap && releaseIdx == downSlotIdx && releaseIdx != latestSelectedIdx)
                                )

                            isDragging = false
                            dragPreviewIdx = releaseIdx
                            if (shouldCommit) {
                                haptics.selectionTick()
                                latestOnSelect(entries[releaseIdx])
                            }
                            scope.launch {
                                pillPos.animateTo(
                                    targetValue = releaseIdx.toFloat(),
                                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 220f)
                                )
                            }
                            break
                        }

                        val dx = ch.position.x - startX
                        val dy = ch.position.y - startY
                        val heldMs = ch.uptimeMillis - downTimeMs

                        if (abs(dx) > slop * 1.1f || abs(dy) > slop * 1.1f) {
                            movedBeyondTap = true
                        }

                        if (!dragged && !cancelled && abs(dy) > slop * 1.15f && abs(dy) > abs(dx) * 1.15f) {
                            cancelled = true
                        }

                        if (!dragged && !cancelled &&
                            abs(dx) > slop * 1.85f &&
                            abs(dx) > abs(dy) * 1.55f &&
                            heldMs >= 110L
                        ) {
                            dragged = true
                            isDragging = true
                            lastIdx = latestSelectedIdx
                            haptics.bounceImpact()
                        }

                        if (dragged) {
                            ch.consume()
                            val rawSlot = ((ch.position.x / slotWidthPx) - 0.5f).coerceIn(0f, (count - 1).toFloat())
                            val currentVisual = pillPos.value
                            val dampedSlot = currentVisual + (rawSlot - currentVisual) * 0.24f
                            scope.launch { pillPos.snapTo(dampedSlot) }

                            val deltaFromActive = rawSlot - lastIdx.toFloat()
                            val canStep = (ch.uptimeMillis - lastStepChangeMs) >= 120L
                            val hovered = if (canStep) {
                                when {
                                    deltaFromActive > 0.72f -> (lastIdx + 1).coerceIn(0, count - 1)
                                    deltaFromActive < -0.72f -> (lastIdx - 1).coerceIn(0, count - 1)
                                    else -> lastIdx
                                }
                            } else {
                                lastIdx
                            }
                            if (hovered != lastIdx) {
                                lastIdx = hovered
                                lastStepChangeMs = ch.uptimeMillis
                                dragPreviewIdx = hovered
                                haptics.selectionTick()
                            }
                        }
                    }
                }
            }
    ) {
        val slotWidthDp = maxWidth / count
        val slotWidthPx = with(density) { slotWidthDp.toPx() }
        val activeIdx = if (isDragging) dragPreviewIdx else currentIdx

        // Sliding Liquid Glass Lens
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (pillPos.value * slotWidthPx).roundToInt(),
                        y = 0
                    )
                }
                .width(slotWidthDp)
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = lensScale
                    scaleY = lensScale
                }
                .shadow(
                    elevation = if (isDragging) 6.dp else 3.dp,
                    shape = lensShape,
                    ambientColor = tpColors.blueAccent.copy(alpha = 0.28f),
                    spotColor = tpColors.blueAccent.copy(alpha = 0.35f)
                )
                .clip(lensShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                Color(red = 38, green = 52, blue = 78, alpha = 248),
                                Color(red = 24, green = 34, blue = 52, alpha = 242)
                            )
                        } else {
                            listOf(
                                Color(red = 255, green = 255, blue = 255),
                                Color(red = 235, green = 244, blue = 255)
                            )
                        }
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(
                                Color(red = 96, green = 165, blue = 250, alpha = 140),
                                Color(red = 59, green = 130, blue = 246, alpha = 55)
                            )
                        } else {
                            listOf(
                                Color(red = 255, green = 255, blue = 255),
                                Color(red = 147, green = 197, blue = 253, alpha = 155)
                            )
                        }
                    ),
                    shape = lensShape
                )
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            entries.forEachIndexed { idx, tf ->
                val isSelected = idx == activeIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("chart_tf_${tf.label}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.label,
                        style = TabularMonoTextStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) {
                                if (isDark) Color(red = 96, green = 165, blue = 250) else tpColors.blueAccent
                            } else {
                                tpColors.textMuted
                            }
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
