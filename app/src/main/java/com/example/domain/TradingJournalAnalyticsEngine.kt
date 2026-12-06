package com.example.domain

import kotlin.math.abs

enum class TradePsychologyTag(val labelId: String, val labelEn: String, val isDisciplined: Boolean) {
    DISCIPLINED("Disiplin", "Disciplined", true),
    CONFIDENT("Yakin Terukur", "Confident", true),
    HESITANT("Ragu-Ragu", "Hesitant", false),
    FOMO("FOMO", "FOMO", false),
    FEAR("Takut / Panik", "Fear / Panic", false),
    REVENGE("Balas Dendam", "Revenge Trade", false);

    companion object {
        fun fromRaw(raw: String?): TradePsychologyTag {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DISCIPLINED
        }
    }
}

data class JournalEntryRecord(
    val id: String,
    val symbol: String,
    val tvSymbol: String,
    val direction: String, // "LONG" or "SHORT"
    val entryPrice: Double,
    val exitPrice: Double?,
    val quantity: Double,
    val pnlPercent: Double,
    val entryReason: String,
    val exitReason: String?,
    val psychologyTag: TradePsychologyTag,
    val appSignalAtEntry: String, // "STRONG_BUY", "WAIT_AND_SEE", "AVOID", "UNKNOWN"
    val appScoreAtEntry: Int,
    val followedAppSignal: Boolean,
    val status: String, // "OPEN" or "CLOSED"
    val createdAtMillis: Long
)

data class PsychologyBreakdownItem(
    val tag: TradePsychologyTag,
    val tradeCount: Int,
    val winRatePct: Double,
    val avgPnlPct: Double
)

data class TradingJournalAnalyticsReport(
    val totalTrades: Int,
    val openTrades: Int,
    val closedTrades: Int,
    val overallWinRatePct: Double,
    val avgPnlPct: Double,
    val profitFactor: Double,
    val followedSignalWinRatePct: Double,
    val followedSignalAvgPnlPct: Double,
    val followedSignalCount: Int,
    val overrideSignalWinRatePct: Double,
    val overrideSignalAvgPnlPct: Double,
    val overrideSignalCount: Int,
    val disciplineScore: Int, // 0..100
    val psychologyBreakdown: List<PsychologyBreakdownItem>,
    val coachingInsightId: String,
    val coachingInsightEn: String
)

/**
 * Evaluates user trading journal entries and reconciles real execution outcomes against
 * the app's technical signals and user psychology tags to improve decision quality over time.
 */
object TradingJournalAnalyticsEngine {

    fun computePnlPercent(direction: String, entryPrice: Double, exitPrice: Double): Double {
        if (!entryPrice.isFinite() || !exitPrice.isFinite() || entryPrice <= 0.0 || exitPrice <= 0.0) return 0.0
        val raw = if (direction.equals("SHORT", ignoreCase = true)) {
            ((entryPrice - exitPrice) / entryPrice) * 100.0
        } else {
            ((exitPrice - entryPrice) / entryPrice) * 100.0
        }
        return raw.coerceIn(-999.0, 9999.0)
    }

    fun checkSignalAlignment(direction: String, appSignal: String): Boolean {
        val dir = direction.uppercase()
        val sig = appSignal.uppercase()
        return when {
            dir == "LONG" && sig == "STRONG_BUY" -> true
            dir == "SHORT" && sig == "AVOID" -> true
            else -> false
        }
    }

    fun evaluate(entries: List<JournalEntryRecord>): TradingJournalAnalyticsReport {
        val openList = entries.filter { it.status.equals("OPEN", ignoreCase = true) }
        val closed = entries.filter { it.status.equals("CLOSED", ignoreCase = true) }

        if (closed.isEmpty()) {
            return TradingJournalAnalyticsReport(
                totalTrades = entries.size,
                openTrades = openList.size,
                closedTrades = 0,
                overallWinRatePct = 0.0,
                avgPnlPct = 0.0,
                profitFactor = 0.0,
                followedSignalWinRatePct = 0.0,
                followedSignalAvgPnlPct = 0.0,
                followedSignalCount = 0,
                overrideSignalWinRatePct = 0.0,
                overrideSignalAvgPnlPct = 0.0,
                overrideSignalCount = 0,
                disciplineScore = if (entries.isEmpty()) 50 else computeDisciplineScore(entries),
                psychologyBreakdown = emptyList(),
                coachingInsightId = if (openList.isEmpty()) {
                    "Catat transaksi pertamamu beserta alasan entry dan kondisi emosi agar sistem dapat mengevaluasi akurasi keputusanmu."
                } else {
                    "Kamu punya ${openList.size} posisi terbuka di jurnal. Tutup transaksi saat exit untuk melihat akurasi sinyal & evaluasi psikologi."
                },
                coachingInsightEn = if (openList.isEmpty()) {
                    "Log your first trade with entry rationale and emotion tag so the engine can audit your decision accuracy."
                } else {
                    "You have ${openList.size} open journal trade(s). Close a trade on exit to unlock signal reconciliation and psychology analytics."
                }
            )
        }

        val wins = closed.count { it.pnlPercent > 0.0 }
        val overallWinRate = (wins.toDouble() / closed.size) * 100.0
        val avgPnl = closed.map { it.pnlPercent }.average()
        val grossProfit = closed.filter { it.pnlPercent > 0.0 }.sumOf { it.pnlPercent }
        val grossLoss = abs(closed.filter { it.pnlPercent < 0.0 }.sumOf { it.pnlPercent })
        val profitFactor = when {
            grossLoss > 1e-6 -> (grossProfit / grossLoss).coerceAtMost(9.99)
            grossProfit > 0.0 -> 3.50
            else -> 0.0
        }

        val followed = closed.filter { it.followedAppSignal }
        val overridden = closed.filter { !it.followedAppSignal }

        val followedWr = if (followed.isNotEmpty()) (followed.count { it.pnlPercent > 0.0 }.toDouble() / followed.size) * 100.0 else 0.0
        val followedAvg = if (followed.isNotEmpty()) followed.map { it.pnlPercent }.average() else 0.0
        val overrideWr = if (overridden.isNotEmpty()) (overridden.count { it.pnlPercent > 0.0 }.toDouble() / overridden.size) * 100.0 else 0.0
        val overrideAvg = if (overridden.isNotEmpty()) overridden.map { it.pnlPercent }.average() else 0.0

        val breakdown = closed
            .groupBy { it.psychologyTag }
            .map { (tag, list) ->
                val tagWr = (list.count { it.pnlPercent > 0.0 }.toDouble() / list.size) * 100.0
                PsychologyBreakdownItem(
                    tag = tag,
                    tradeCount = list.size,
                    winRatePct = tagWr,
                    avgPnlPct = list.map { it.pnlPercent }.average()
                )
            }
            .sortedByDescending { it.tradeCount }

        val disciplineScore = computeDisciplineScore(entries)
        val worstEmotion = breakdown.filter { !it.tag.isDisciplined }.minByOrNull { it.avgPnlPct }
        val bestEmotion = breakdown.maxByOrNull { it.avgPnlPct }

        val insightId = buildString {
            if (followed.isNotEmpty() && overridden.isNotEmpty()) {
                if (followedWr >= overrideWr) {
                    append("Mengikuti sinyal teknikal aplikasi meningkatkan Win Rate menjadi ${fmt1(followedWr)}% vs ${fmt1(overrideWr)}% saat melawan sinyal. ")
                } else {
                    append("Keputusan manualmu mencatat Win Rate ${fmt1(overrideWr)}% vs ${fmt1(followedWr)}% saat mengikuti sinyal; tinjau setup terbaikmu. ")
                }
            }
            if (worstEmotion != null && worstEmotion.avgPnlPct < 0.0) {
                append("Bias termahal: '${worstEmotion.tag.labelId}' (rata-rata ${fmt1(worstEmotion.avgPnlPct)}%). ")
            }
            if (bestEmotion != null && bestEmotion.avgPnlPct > 0.0) {
                append("Performa terbaik muncul saat '${bestEmotion.tag.labelId}' (+${fmt1(bestEmotion.avgPnlPct)}%).")
            }
        }.ifBlank {
            "Skor disiplin $disciplineScore/100 dari ${closed.size} trade tertutup dengan Win Rate ${fmt1(overallWinRate)}%."
        }

        val insightEn = buildString {
            if (followed.isNotEmpty() && overridden.isNotEmpty()) {
                if (followedWr >= overrideWr) {
                    append("Following app technical signals achieved ${fmt1(followedWr)}% win rate vs ${fmt1(overrideWr)}% when overriding signals. ")
                } else {
                    append("Discretionary overrides logged ${fmt1(overrideWr)}% win rate vs ${fmt1(followedWr)}% on signal alignment. ")
                }
            }
            if (worstEmotion != null && worstEmotion.avgPnlPct < 0.0) {
                append("Costliest bias: '${worstEmotion.tag.labelEn}' (avg ${fmt1(worstEmotion.avgPnlPct)}%). ")
            }
            if (bestEmotion != null && bestEmotion.avgPnlPct > 0.0) {
                append("Best edge occurred when '${bestEmotion.tag.labelEn}' (+${fmt1(bestEmotion.avgPnlPct)}%).")
            }
        }.ifBlank {
            "Discipline score $disciplineScore/100 across ${closed.size} closed trades (${fmt1(overallWinRate)}% win rate)."
        }

        return TradingJournalAnalyticsReport(
            totalTrades = entries.size,
            openTrades = openList.size,
            closedTrades = closed.size,
            overallWinRatePct = overallWinRate,
            avgPnlPct = avgPnl,
            profitFactor = profitFactor,
            followedSignalWinRatePct = followedWr,
            followedSignalAvgPnlPct = followedAvg,
            followedSignalCount = followed.size,
            overrideSignalWinRatePct = overrideWr,
            overrideSignalAvgPnlPct = overrideAvg,
            overrideSignalCount = overridden.size,
            disciplineScore = disciplineScore,
            psychologyBreakdown = breakdown,
            coachingInsightId = insightId,
            coachingInsightEn = insightEn
        )
    }

    private fun computeDisciplineScore(entries: List<JournalEntryRecord>): Int {
        if (entries.isEmpty()) return 50
        val disciplinedRatio = entries.count { it.psychologyTag.isDisciplined }.toDouble() / entries.size
        val signalAlignRatio = entries.count { it.followedAppSignal }.toDouble() / entries.size
        val reasonQuality = entries.count { it.entryReason.trim().length >= 12 }.toDouble() / entries.size
        return ((disciplinedRatio * 55.0) + (signalAlignRatio * 25.0) + (reasonQuality * 20.0))
            .toInt()
            .coerceIn(0, 100)
    }

    private fun fmt1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
}
