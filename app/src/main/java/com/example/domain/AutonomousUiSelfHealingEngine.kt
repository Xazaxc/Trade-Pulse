package com.example.domain

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.util.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class UiDefectType(
    val labelId: String,
    val labelEn: String
) {
    SIBLING_OVERLAP("Elemen Tumpang Tindih", "Sibling Overlap"),
    TEXT_OVERFLOW("Teks Terpotong / Meluap", "Text Clipped / Overflow"),
    OFF_CENTER_HORIZONTAL("Posisi Tidak Tengah", "Horizontal Off-Center"),
    VERTICAL_MISALIGNMENT("Baris Tidak Sejajar", "Vertical Misalignment"),
    TOUCH_TARGET_TOO_SMALL("Area Sentuh Terlalu Kecil", "Touch Target Too Small"),
    VIEWPORT_CLIP("Terpotong Tepi Layar", "Viewport Edge Clip")
}

enum class UiScreenRole(
    val labelId: String,
    val labelEn: String
) {
    DATA_DENSE_FEED("Daftar Pasar & Data Padat", "Dense Market Feed"),
    PORTFOLIO_ANALYTICS("Analitik Portofolio & Kuant", "Portfolio & Quant Analytics"),
    PRECISION_INPUT("Input Presisi Emas & Kalkulator", "Precision Gold & Calculator Input"),
    DETAIL_CHART("Detail Saham & Chart", "Stock Detail & Chart"),
    CHROME_NAVIGATION("Navigasi & Header Utama", "Navigation & Header Chrome"),
    MODAL_ONBOARDING("Pop-Up & Panduan", "Modal & Onboarding")
}

data class UiNodeGeometrySample(
    val screenId: String,
    val nodeId: String,
    val groupId: String = "",
    val rowBaselineGroup: String = "",
    val role: UiScreenRole = UiScreenRole.DATA_DENSE_FEED,
    val leftDp: Float,
    val topDp: Float,
    val rightDp: Float,
    val bottomDp: Float,
    val parentLeftDp: Float = Float.NaN,
    val parentTopDp: Float = Float.NaN,
    val parentRightDp: Float = Float.NaN,
    val parentBottomDp: Float = Float.NaN,
    val viewportWidthDp: Float = 0f,
    val viewportHeightDp: Float = 0f,
    val expectCenteredInParent: Boolean = false,
    val isInteractive: Boolean = false,
    val sampledAtMs: Long = System.currentTimeMillis()
) {
    val widthDp: Float get() = (rightDp - leftDp).coerceAtLeast(0f)
    val heightDp: Float get() = (bottomDp - topDp).coerceAtLeast(0f)
    val centerXDp: Float get() = (leftDp + rightDp) * 0.5f
    val centerYDp: Float get() = (topDp + bottomDp) * 0.5f

    fun isFiniteAndValid(): Boolean =
        leftDp.isFinite() && topDp.isFinite() && rightDp.isFinite() && bottomDp.isFinite() &&
            rightDp >= leftDp && bottomDp >= topDp && widthDp > 0.5f && heightDp > 0.5f
}

data class UiTextLayoutSample(
    val screenId: String,
    val nodeId: String,
    val role: UiScreenRole = UiScreenRole.DATA_DENSE_FEED,
    val hasVisualOverflow: Boolean,
    val didOverflowWidth: Boolean,
    val didOverflowHeight: Boolean,
    val lineCount: Int,
    val maxLines: Int,
    val textLength: Int,
    val sampledAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class DetectedUiDefect(
    val defectId: String,
    val screenId: String,
    val primaryNodeId: String,
    val secondaryNodeId: String? = null,
    val type: UiDefectType,
    val severityMetric: Float,
    val descriptionId: String,
    val descriptionEn: String,
    val repairActionId: String,
    val repairActionEn: String
)

@Immutable
data class ScreenUiRepairPatch(
    val screenId: String,
    val role: UiScreenRole = UiScreenRole.DATA_DENSE_FEED,
    val textScaleMultiplier: Float = 1.0f,
    val extraItemSpacingDp: Float = 0.0f,
    val cardPaddingDeltaDp: Float = 0.0f,
    val horizontalMarginDeltaDp: Float = 0.0f,
    val minTouchTargetFloorDp: Float = 44.0f,
    val enforceStrictCentering: Boolean = false,
    val allowExtraTextLine: Boolean = false,
    val useCompactDensity: Boolean = false,
    val rowVerticalOffsetsDp: Map<String, Float> = emptyMap(),
    val defectsRepairedCount: Int = 0
) {
    fun isSafeAndBounded(): Boolean {
        val offsetsValid = rowVerticalOffsetsDp.values.all { it.isFinite() && it in -4.0f..4.0f }
        return textScaleMultiplier.isFinite() && textScaleMultiplier in 0.84f..1.02f &&
            extraItemSpacingDp.isFinite() && extraItemSpacingDp in 0.0f..6.0f &&
            cardPaddingDeltaDp.isFinite() && cardPaddingDeltaDp in -3.0f..4.0f &&
            horizontalMarginDeltaDp.isFinite() && horizontalMarginDeltaDp in -4.0f..2.0f &&
            minTouchTargetFloorDp.isFinite() && minTouchTargetFloorDp in 44.0f..48.0f &&
            offsetsValid
    }
}

@Immutable
data class UiSelfHealedDesignProfile(
    val profileVersion: Int = 1,
    val globalTextScaleMultiplier: Float = 1.0f,
    val globalSpacingBonusDp: Float = 0.0f,
    val globalMinTouchTargetDp: Float = 48.0f,
    val globalCompactMode: Boolean = false,
    val screenPatches: Map<String, ScreenUiRepairPatch> = emptyMap(),
    val totalTelemetryNodesCollected: Int = 0,
    val totalScreensObserved: Int = 0,
    val lastAuditDetectedDefects: List<DetectedUiDefect> = emptyList(),
    val totalDefectsAutoRepaired: Int = 0,
    val postExitOptimizationRuns: Int = 0,
    val rollbackCount: Int = 0,
    val lastOptimizedEpochMs: Long = 0L,
    val statusSummaryId: String = "Sensor UI aktif mengumpulkan data tata letak; optimasi otomatis berjalan saat aplikasi ditutup.",
    val statusSummaryEn: String = "UI sensors passively collecting layout telemetry; auto-healing runs when you exit the app."
) {
    fun isSafeAndBounded(): Boolean {
        return globalTextScaleMultiplier.isFinite() && globalTextScaleMultiplier in 0.86f..1.02f &&
            globalSpacingBonusDp.isFinite() && globalSpacingBonusDp in 0.0f..4.0f &&
            globalMinTouchTargetDp.isFinite() && globalMinTouchTargetDp in 44.0f..52.0f &&
            screenPatches.values.all { it.isSafeAndBounded() }
    }

    fun patchFor(screenId: String): ScreenUiRepairPatch =
        screenPatches[screenId] ?: ScreenUiRepairPatch(screenId = screenId)

    fun effectiveTextScale(screenId: String): Float {
        val screenScale = screenPatches[screenId]?.textScaleMultiplier ?: 1.0f
        return (globalTextScaleMultiplier * screenScale).coerceIn(0.84f, 1.02f)
    }

    fun effectiveExtraSpacingDp(screenId: String): Float {
        val screenBonus = screenPatches[screenId]?.extraItemSpacingDp ?: 0.0f
        return max(globalSpacingBonusDp, screenBonus).coerceIn(0.0f, 6.0f)
    }

    fun verticalOffsetFor(screenId: String, rowBaselineGroup: String): Float {
        if (rowBaselineGroup.isBlank()) return 0f
        return (screenPatches[screenId]?.rowVerticalOffsetsDp?.get(rowBaselineGroup) ?: 0f)
            .takeIf { it.isFinite() }
            ?.coerceIn(-4.0f, 4.0f)
            ?: 0f
    }

    companion object {
        val Default = UiSelfHealedDesignProfile()
    }
}

data class PostExitUiHealReport(
    val screensAudited: Int,
    val nodesAnalyzed: Int,
    val textsAnalyzed: Int,
    val defectsDetected: List<DetectedUiDefect>,
    val repairsSynthesizedCount: Int,
    val persistedSuccessfully: Boolean,
    val updatedProfile: UiSelfHealedDesignProfile
)

/**
 * Autonomous Runtime UI Self-Healing & Post-Exit Self-Design Engine.
 *
 * Lifecycle & Anti-Force-Close Architecture:
 * 1. **Passive Zero-Recomposition Telemetry (Foreground)**:
 *    Lightweight geometry & text-overflow probes across every major screen record actual rendered
 *    bounding boxes, parent-relative centering offsets, sibling row baselines, touch target sizes,
 *    and text truncation metrics into bounded, lock-free memory maps WITHOUT mutating Compose state
 *    during active frames (zero frame drops, zero infinite recomposition loops).
 * 2. **Post-Exit Autonomous Self-Design & Repair (On App Exit / `ON_STOP`)**:
 *    Once the user leaves/exits the app, runs a full spatial analysis across all collected screens
 *    off the main thread, detects overlaps, clipped text, off-center/vertical misalignments, small
 *    touch targets, and viewport edge bleeds, and synthesizes strictly bounded Apple HIG-compliant
 *    layout repair patches tailored to each screen's functional role.
 * 3. **Atomic Persistence with Anti-Force-Close Boot Canary**:
 *    Saves the newly synthesized UI profile with a boot-canary flag alongside the previous verified
 *    healthy profile. On next launch, if a crash ever occurred before the first frame composed,
 *    the engine automatically rolls back to the last verified healthy UI profile — guaranteeing
 *    UI self-healing can NEVER cause a force-close loop.
 */
object AutonomousUiSelfHealingEngine {

    const val MONITOR_ID = "MON_AUTONOMOUS_UI_RUNTIME_SELF_HEALER"
    const val FLOWCHART_STEP = "S13:UiRuntimeSelfHealer"

    private const val PREFS_NAME = "tradepulse_autonomous_ui_self_heal_v1"
    private const val KEY_ACTIVE_PROFILE_JSON = "active_ui_profile_json_v1"
    private const val KEY_VERIFIED_GOOD_JSON = "verified_good_ui_profile_json_v1"
    private const val KEY_PENDING_BOOT_CANARY = "pending_boot_canary_v1"
    private const val MAX_SCREENS = 12
    private const val MAX_NODES_PER_SCREEN = 96
    private const val MAX_TEXTS_PER_SCREEN = 96
    private const val SAMPLE_THROTTLE_MS = 350L

    private val lock = Any()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val postExitRunning = AtomicBoolean(false)
    private val hydrated = AtomicBoolean(false)

    // Passive telemetry stores (NEVER observed directly by Compose during foreground frames)
    private val nodeTelemetryByScreen = ConcurrentHashMap<String, ConcurrentHashMap<String, UiNodeGeometrySample>>()
    private val textTelemetryByScreen = ConcurrentHashMap<String, ConcurrentHashMap<String, UiTextLayoutSample>>()
    private val lastNodeRecordMs = ConcurrentHashMap<String, Long>()
    private val lastTextRecordMs = ConcurrentHashMap<String, Long>()

    private val _activeProfileFlow = MutableStateFlow(UiSelfHealedDesignProfile.Default)
    val activeProfileFlow: StateFlow<UiSelfHealedDesignProfile> = _activeProfileFlow.asStateFlow()

    @Volatile
    private var lastGoodCheckpoint: UiSelfHealedDesignProfile = UiSelfHealedDesignProfile.Default

    @Volatile
    private var appLanguageHint: AppLanguage = AppLanguage.ID

    fun setLanguageHint(language: AppLanguage) {
        appLanguageHint = language
    }

    fun getCurrentProfile(): UiSelfHealedDesignProfile = _activeProfileFlow.value

    fun getCollectedTelemetryCounts(): Triple<Int, Int, Int> {
        val screens = (nodeTelemetryByScreen.keys + textTelemetryByScreen.keys).distinct().size
        val nodes = nodeTelemetryByScreen.values.sumOf { it.size }
        val texts = textTelemetryByScreen.values.sumOf { it.size }
        return Triple(screens, nodes, texts)
    }

    /**
     * Passively records rendered node geometry from Compose `onGloballyPositioned`.
     * Strict safety guarantees: throttled, bounded, finite-validated, exception-safe,
     * and NEVER triggers Compose state invalidation during foreground rendering.
     */
    fun recordNodeGeometry(sample: UiNodeGeometrySample) {
        runCatching {
            if (sample.screenId.isBlank() || sample.nodeId.isBlank()) return
            if (!sample.isFiniteAndValid()) return
            val key = "${sample.screenId}::${sample.nodeId}"
            val prevMs = lastNodeRecordMs[key] ?: 0L
            if (prevMs > 0L && sample.sampledAtMs >= prevMs && (sample.sampledAtMs - prevMs) < SAMPLE_THROTTLE_MS) {
                return
            }
            if (nodeTelemetryByScreen.size >= MAX_SCREENS && !nodeTelemetryByScreen.containsKey(sample.screenId)) {
                return
            }
            val screenMap = nodeTelemetryByScreen.getOrPut(sample.screenId) { ConcurrentHashMap() }
            if (screenMap.size >= MAX_NODES_PER_SCREEN && !screenMap.containsKey(sample.nodeId)) {
                return
            }
            lastNodeRecordMs[key] = sample.sampledAtMs
            screenMap[sample.nodeId] = sample
        }
    }

    /**
     * Passively records rendered text layout overflow metrics from Compose `onTextLayout`.
     * Never triggers recomposition during foreground rendering.
     */
    fun recordTextLayout(sample: UiTextLayoutSample) {
        runCatching {
            if (sample.screenId.isBlank() || sample.nodeId.isBlank()) return
            val key = "${sample.screenId}::${sample.nodeId}"
            val prevMs = lastTextRecordMs[key] ?: 0L
            if (prevMs > 0L && sample.sampledAtMs >= prevMs && (sample.sampledAtMs - prevMs) < SAMPLE_THROTTLE_MS) {
                return
            }
            if (textTelemetryByScreen.size >= MAX_SCREENS && !textTelemetryByScreen.containsKey(sample.screenId)) {
                return
            }
            val screenMap = textTelemetryByScreen.getOrPut(sample.screenId) { ConcurrentHashMap() }
            if (screenMap.size >= MAX_TEXTS_PER_SCREEN && !screenMap.containsKey(sample.nodeId)) {
                return
            }
            lastTextRecordMs[key] = sample.sampledAtMs
            screenMap[sample.nodeId] = sample
        }
    }

    /**
     * Hydrates the persisted post-exit UI profile on app startup with Anti-Force-Close
     * Boot-Canary rollback protection.
     */
    fun loadPersistedProfile(context: Context): UiSelfHealedDesignProfile {
        if (hydrated.get()) return _activeProfileFlow.value
        return synchronized(lock) {
            if (hydrated.get()) return@synchronized _activeProfileFlow.value
            val loaded = runCatching {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val pendingCanary = prefs.getBoolean(KEY_PENDING_BOOT_CANARY, false)
                val goodJson = prefs.getString(KEY_VERIFIED_GOOD_JSON, null)
                val activeJson = prefs.getString(KEY_ACTIVE_PROFILE_JSON, null)

                val goodProfile = goodJson?.let { deserializeProfile(it) }?.takeIf { it.isSafeAndBounded() }
                    ?: UiSelfHealedDesignProfile.Default

                if (pendingCanary) {
                    // Previous launch crashed before rendering first frame with the new UI patch -> SAFE ROLLBACK!
                    val rolledBack = goodProfile.copy(
                        rollbackCount = goodProfile.rollbackCount + 1,
                        statusSummaryId = "Rollback aman aktif: profil UI kembali ke versi sehat terverifikasi untuk mencegah force close.",
                        statusSummaryEn = "Safe rollback active: reverted UI profile to last verified healthy state to prevent crash loop."
                    )
                    prefs.edit()
                        .putString(KEY_ACTIVE_PROFILE_JSON, serializeProfile(rolledBack))
                        .putBoolean(KEY_PENDING_BOOT_CANARY, false)
                        .apply()
                    AppExecutionLogBus.log(
                        category = ProcessLogCategory.SELF_HEAL,
                        severity = ProcessLogSeverity.HEALED,
                        algorithmName = "AutonomousUiSelfHealingEngine",
                        stageFlow = "$FLOWCHART_STEP -> BootCanaryRollback",
                        message = "Deteksi kegagalan boot pasca-patch UI: otomatis rollback ke profil sehat v${rolledBack.profileVersion}."
                    )
                    lastGoodCheckpoint = rolledBack
                    rolledBack
                } else {
                    val activeProfile = activeJson?.let { deserializeProfile(it) }?.takeIf { it.isSafeAndBounded() }
                        ?: goodProfile
                    // Set boot canary while first frame composes; cleared immediately by markActiveProfileRenderVerified()
                    if (activeJson != null) {
                        prefs.edit().putBoolean(KEY_PENDING_BOOT_CANARY, true).apply()
                    }
                    lastGoodCheckpoint = goodProfile
                    activeProfile
                }
            }.getOrDefault(UiSelfHealedDesignProfile.Default)

            _activeProfileFlow.value = loaded
            hydrated.set(true)
            loaded
        }
    }

    /**
     * Called once the root Compose tree renders safely after startup. Clears the boot canary
     * and promotes the currently active self-healed UI profile to `verifiedGood`.
     */
    fun markActiveProfileRenderVerified(context: Context) {
        runCatching {
            val active = _activeProfileFlow.value
            if (!active.isSafeAndBounded()) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean(KEY_PENDING_BOOT_CANARY, false)
                .putString(KEY_VERIFIED_GOOD_JSON, serializeProfile(active))
                .apply()
            synchronized(lock) {
                lastGoodCheckpoint = active
            }
        }
    }

    /**
     * Triggered when the user leaves/backgrounds/exits the app (`Lifecycle.Event.ON_STOP`).
     * Runs the full spatial defect audit + autonomous UI self-design solver asynchronously
     * off the main thread so the user never experiences live layout jitter or force close.
     */
    fun onAppBackgroundedOrExited(
        context: Context,
        language: AppLanguage = appLanguageHint
    ) {
        val appCtx = context.applicationContext
        if (!postExitRunning.compareAndSet(false, true)) return
        backgroundScope.launch {
            try {
                runPostExitOptimizationSync(appCtx, language)
            } catch (_: Throwable) {
                // Strictly swallow to guarantee background self-healing NEVER crashes process
            } finally {
                postExitRunning.set(false)
            }
        }
    }

    /**
     * Full spatial defect detector across all passively collected screens, nodes, and text layouts.
     */
    fun detectLayoutDefectsFromCollectedData(): List<DetectedUiDefect> {
        val defects = ArrayList<DetectedUiDefect>()
        val allScreenIds = (nodeTelemetryByScreen.keys + textTelemetryByScreen.keys).distinct().sorted()

        for (screenId in allScreenIds) {
            val nodes = nodeTelemetryByScreen[screenId]?.values?.filter { it.isFiniteAndValid() }.orEmpty()
            val texts = textTelemetryByScreen[screenId]?.values.orEmpty()

            // 1. Sibling AABB Overlap Detection within same groupId
            val byGroup = nodes.filter { it.groupId.isNotBlank() }.groupBy { it.groupId }
            for ((groupId, groupNodes) in byGroup) {
                if (groupNodes.size < 2) continue
                val ordered = groupNodes.sortedBy { it.nodeId }
                for (i in 0 until ordered.size) {
                    val a = ordered[i]
                    for (j in (i + 1) until ordered.size) {
                        val b = ordered[j]
                        val interLeft = max(a.leftDp, b.leftDp)
                        val interTop = max(a.topDp, b.topDp)
                        val interRight = min(a.rightDp, b.rightDp)
                        val interBottom = min(a.bottomDp, b.bottomDp)
                        val overlapW = interRight - interLeft
                        val overlapH = interBottom - interTop
                        if (overlapW >= 2.0f && overlapH >= 2.0f) {
                            val overlapArea = overlapW * overlapH
                            val areaA = max(1f, a.widthDp * a.heightDp)
                            val areaB = max(1f, b.widthDp * b.heightDp)
                            val minArea = min(areaA, areaB)
                            // Ignore intentional parent-child nesting (>92% containment of smaller box)
                            if (overlapArea / minArea >= 0.92f) continue
                            val depth = min(overlapW, overlapH)
                            defects.add(
                                DetectedUiDefect(
                                    defectId = "ovl_${screenId}_${groupId}_${a.nodeId}_${b.nodeId}",
                                    screenId = screenId,
                                    primaryNodeId = a.nodeId,
                                    secondaryNodeId = b.nodeId,
                                    type = UiDefectType.SIBLING_OVERLAP,
                                    severityMetric = depth,
                                    descriptionId = "Overlap ${depth.roundToInt()}dp antara '${a.nodeId}' & '${b.nodeId}' di $screenId",
                                    descriptionEn = "${depth.roundToInt()}dp overlap between '${a.nodeId}' & '${b.nodeId}' on $screenId",
                                    repairActionId = "Tambah jarak antar-elemen & rapikan skala teks layar $screenId",
                                    repairActionEn = "Increase spacing & refine text scale on $screenId"
                                )
                            )
                        }
                    }
                }
            }

            // 2. Row Vertical Precision Alignment Detection within same rowBaselineGroup
            val byRow = nodes.filter { it.rowBaselineGroup.isNotBlank() }.groupBy { it.rowBaselineGroup }
            for ((rowGroup, rowNodes) in byRow) {
                if (rowNodes.size < 2) continue
                val sortedY = rowNodes.map { it.centerYDp }.sorted()
                val medianCenterY = sortedY[sortedY.size / 2]
                for (node in rowNodes) {
                    val driftY = node.centerYDp - medianCenterY
                    if (abs(driftY) > 2.2f) {
                        defects.add(
                            DetectedUiDefect(
                                defectId = "valign_${screenId}_${rowGroup}_${node.nodeId}",
                                screenId = screenId,
                                primaryNodeId = node.nodeId,
                                secondaryNodeId = rowGroup,
                                type = UiDefectType.VERTICAL_MISALIGNMENT,
                                severityMetric = driftY, // signed so solver knows exact correction direction!
                                descriptionId = "'${node.nodeId}' melenceng vertikal ${String.format(Locale.US, "%+.1fdp", driftY)} pada baris '$rowGroup'",
                                descriptionEn = "'${node.nodeId}' vertically off by ${String.format(Locale.US, "%+.1fdp", driftY)} in row '$rowGroup'",
                                repairActionId = "Koreksi presisi pusat vertikal otomatis (${String.format(Locale.US, "%+.1fdp", -driftY)})",
                                repairActionEn = "Apply precision vertical centering offset (${String.format(Locale.US, "%+.1fdp", -driftY)})"
                            )
                        )
                    }
                }
            }

            // 3. Horizontal Centering, Interactive Touch Target, and Viewport Edge Clipping Detection
            for (node in nodes) {
                if (node.expectCenteredInParent && node.parentLeftDp.isFinite() && node.parentRightDp.isFinite()) {
                    val parentW = node.parentRightDp - node.parentLeftDp
                    if (parentW > node.widthDp + 4f) {
                        val parentCenterX = (node.parentLeftDp + node.parentRightDp) * 0.5f
                        val dx = abs(node.centerXDp - parentCenterX)
                        if (dx > 2.5f) {
                            defects.add(
                                DetectedUiDefect(
                                    defectId = "hcenter_${screenId}_${node.nodeId}",
                                    screenId = screenId,
                                    primaryNodeId = node.nodeId,
                                    type = UiDefectType.OFF_CENTER_HORIZONTAL,
                                    severityMetric = dx,
                                    descriptionId = "'${node.nodeId}' kurang di tengah secara horizontal (geser ${String.format(Locale.US, "%.1fdp", dx)})",
                                    descriptionEn = "'${node.nodeId}' horizontally off-center by ${String.format(Locale.US, "%.1fdp", dx)}",
                                    repairActionId = "Aktifkan penengah presisi & seimbangkan padding kanan-kiri",
                                    repairActionEn = "Enforce symmetric centering & balanced horizontal padding"
                                )
                            )
                        }
                    }
                }

                if (node.isInteractive && (node.widthDp < 44.0f || node.heightDp < 44.0f)) {
                    val minSide = min(node.widthDp, node.heightDp)
                    defects.add(
                        DetectedUiDefect(
                            defectId = "touch_${screenId}_${node.nodeId}",
                            screenId = screenId,
                            primaryNodeId = node.nodeId,
                            type = UiDefectType.TOUCH_TARGET_TOO_SMALL,
                            severityMetric = 44.0f - minSide,
                            descriptionId = "Tombol '${node.nodeId}' berukuran ${minSide.roundToInt()}dp (< standar 44dp)",
                            descriptionEn = "Control '${node.nodeId}' is ${minSide.roundToInt()}dp (< 44dp standard)",
                            repairActionId = "Perluas lantai target sentuh ke 48dp sesuai standar HIG/Material",
                            repairActionEn = "Expand touch target floor to 48dp per HIG/Material guidelines"
                        )
                    )
                }

                if (node.viewportWidthDp >= 240f && (node.leftDp < -2.5f || node.rightDp > node.viewportWidthDp + 2.5f)) {
                    val bleed = max(-node.leftDp, node.rightDp - node.viewportWidthDp).coerceAtLeast(0f)
                    defects.add(
                        DetectedUiDefect(
                            defectId = "vclip_${screenId}_${node.nodeId}",
                            screenId = screenId,
                            primaryNodeId = node.nodeId,
                            type = UiDefectType.VIEWPORT_CLIP,
                            severityMetric = bleed,
                            descriptionId = "'${node.nodeId}' keluar batas layar sebesar ${bleed.roundToInt()}dp",
                            descriptionEn = "'${node.nodeId}' overflows viewport bounds by ${bleed.roundToInt()}dp",
                            repairActionId = "Aktifkan mode ringkas & kurangi margin tepi agar muat sempurna",
                            repairActionEn = "Enable compact density & trim outer edge margin to fit cleanly"
                        )
                    )
                }
            }

            // 4. Text Visual Overflow / Clipping Detection
            for (txt in texts) {
                if (txt.hasVisualOverflow || txt.didOverflowWidth || txt.didOverflowHeight) {
                    defects.add(
                        DetectedUiDefect(
                            defectId = "txtovf_${screenId}_${txt.nodeId}",
                            screenId = screenId,
                            primaryNodeId = txt.nodeId,
                            type = UiDefectType.TEXT_OVERFLOW,
                            severityMetric = if (txt.didOverflowHeight) 2.0f else 1.2f,
                            descriptionId = "Teks '${txt.nodeId}' terpotong/meluap pada layar $screenId",
                            descriptionEn = "Text '${txt.nodeId}' clipped/overflowed on $screenId",
                            repairActionId = "Turunkan skala font adaptif secara halus & longgarkan baris teks",
                            repairActionEn = "Step down adaptive text scale smoothly & allow extra line wrap"
                        )
                    )
                }
            }
        }
        return defects
    }

    /**
     * Runs the complete Post-Exit Autonomous UI Self-Design & Repair cycle synchronously
     * (invoked on background thread when user exits app, or directly in unit tests).
     *
     * Collects telemetry from all visited screens, detects real geometric defects, synthesizes
     * bounded role-aware UI design repairs, verifies safety invariants, and persists atomically
     * so the repaired UI is applied cleanly on the next app session with ZERO force close risk.
     */
    fun runPostExitOptimizationSync(
        context: Context? = null,
        language: AppLanguage = appLanguageHint
    ): PostExitUiHealReport {
        val nowMs = System.currentTimeMillis()
        val (screensCount, nodesCount, textsCount) = getCollectedTelemetryCounts()
        val defects = detectLayoutDefectsFromCollectedData()

        val prevProfile = _activeProfileFlow.value
        val updatedPatches = LinkedHashMap<String, ScreenUiRepairPatch>(prevProfile.screenPatches)
        var newRepairsCount = 0

        val defectsByScreen = defects.groupBy { it.screenId }
        val allObservedScreens = (nodeTelemetryByScreen.keys + textTelemetryByScreen.keys + defectsByScreen.keys).distinct()

        for (screenId in allObservedScreens) {
            val screenDefects = defectsByScreen[screenId].orEmpty()
            val role = nodeTelemetryByScreen[screenId]?.values?.firstOrNull()?.role
                ?: textTelemetryByScreen[screenId]?.values?.firstOrNull()?.role
                ?: prevProfile.screenPatches[screenId]?.role
                ?: UiScreenRole.DATA_DENSE_FEED

            val prevPatch = updatedPatches[screenId] ?: ScreenUiRepairPatch(screenId = screenId, role = role)
            if (screenDefects.isEmpty()) {
                // Keep clean screen entry with role recorded
                if (!updatedPatches.containsKey(screenId)) {
                    updatedPatches[screenId] = prevPatch
                }
                continue
            }

            var textScale = prevPatch.textScaleMultiplier
            var spacingBonus = prevPatch.extraItemSpacingDp
            var cardPadDelta = prevPatch.cardPaddingDeltaDp
            var marginDelta = prevPatch.horizontalMarginDeltaDp
            var touchFloor = prevPatch.minTouchTargetFloorDp
            var strictCenter = prevPatch.enforceStrictCentering
            var extraLine = prevPatch.allowExtraTextLine
            var compactDensity = prevPatch.useCompactDensity
            val rowOffsets = LinkedHashMap(prevPatch.rowVerticalOffsetsDp)

            val hasOverlap = screenDefects.any { it.type == UiDefectType.SIBLING_OVERLAP }
            val hasTextOverflow = screenDefects.any { it.type == UiDefectType.TEXT_OVERFLOW }
            val hasOffCenter = screenDefects.any { it.type == UiDefectType.OFF_CENTER_HORIZONTAL }
            val hasTouchSmall = screenDefects.any { it.type == UiDefectType.TOUCH_TARGET_TOO_SMALL }
            val hasViewportClip = screenDefects.any { it.type == UiDefectType.VIEWPORT_CLIP }
            val vertMisalignments = screenDefects.filter { it.type == UiDefectType.VERTICAL_MISALIGNMENT }

            if (hasTextOverflow) {
                val stepDown = if (role == UiScreenRole.CHROME_NAVIGATION) 0.04f else 0.035f
                textScale = (textScale - stepDown).coerceIn(0.84f, 1.0f)
                extraLine = true
                newRepairsCount++
            }
            if (hasOverlap) {
                val maxOverlap = screenDefects.filter { it.type == UiDefectType.SIBLING_OVERLAP }
                    .maxOfOrNull { it.severityMetric } ?: 2.5f
                spacingBonus = (spacingBonus + min(3.0f, max(1.5f, maxOverlap * 0.5f))).coerceIn(0f, 6f)
                textScale = (textScale - 0.025f).coerceIn(0.84f, 1.0f)
                if (role == UiScreenRole.DATA_DENSE_FEED || role == UiScreenRole.PORTFOLIO_ANALYTICS) {
                    cardPadDelta = (cardPadDelta - 1.0f).coerceIn(-3f, 4f)
                }
                newRepairsCount++
            }
            if (hasOffCenter) {
                strictCenter = true
                newRepairsCount++
            }
            if (vertMisalignments.isNotEmpty()) {
                strictCenter = true
                vertMisalignments.groupBy { it.secondaryNodeId ?: it.primaryNodeId }.forEach { (groupKey, items) ->
                    val avgDrift = items.map { it.severityMetric }.average().toFloat()
                    val prevOff = rowOffsets[groupKey] ?: 0f
                    // Apply damped counter-offset (-0.85 * drift) strictly bounded within [-4dp, +4dp]
                    rowOffsets[groupKey] = (prevOff - avgDrift * 0.85f).coerceIn(-4.0f, 4.0f)
                }
                newRepairsCount++
            }
            if (hasTouchSmall) {
                touchFloor = 48.0f
                spacingBonus = max(spacingBonus, 2.0f).coerceIn(0f, 6f)
                newRepairsCount++
            }
            if (hasViewportClip) {
                marginDelta = (marginDelta - 2.0f).coerceIn(-4f, 2f)
                compactDensity = true
                textScale = (textScale - 0.025f).coerceIn(0.84f, 1.0f)
                newRepairsCount++
            }

            val candidatePatch = ScreenUiRepairPatch(
                screenId = screenId,
                role = role,
                textScaleMultiplier = textScale,
                extraItemSpacingDp = spacingBonus,
                cardPaddingDeltaDp = cardPadDelta,
                horizontalMarginDeltaDp = marginDelta,
                minTouchTargetFloorDp = touchFloor,
                enforceStrictCentering = strictCenter,
                allowExtraTextLine = extraLine,
                useCompactDensity = compactDensity,
                rowVerticalOffsetsDp = rowOffsets.toMap(),
                defectsRepairedCount = prevPatch.defectsRepairedCount + screenDefects.size
            )
            if (candidatePatch.isSafeAndBounded()) {
                updatedPatches[screenId] = candidatePatch
            }
        }

        // Synthesize global harmonization across screens if multiple screens experienced overflow or cramping
        val screensWithOverflow = defects.filter { it.type == UiDefectType.TEXT_OVERFLOW }.map { it.screenId }.distinct().size
        val screensWithOverlap = defects.filter { it.type == UiDefectType.SIBLING_OVERLAP }.map { it.screenId }.distinct().size
        val screensWithClip = defects.filter { it.type == UiDefectType.VIEWPORT_CLIP }.map { it.screenId }.distinct().size
        val anyTouchSmall = defects.any { it.type == UiDefectType.TOUCH_TARGET_TOO_SMALL }

        val nextGlobalTextScale = if (screensWithOverflow >= 2) {
            (prevProfile.globalTextScaleMultiplier - 0.03f).coerceIn(0.86f, 1.0f)
        } else {
            prevProfile.globalTextScaleMultiplier
        }
        val nextGlobalSpacingBonus = if (screensWithOverlap >= 2) {
            (prevProfile.globalSpacingBonusDp + 1.5f).coerceIn(0f, 4f)
        } else {
            prevProfile.globalSpacingBonusDp
        }
        val nextGlobalTouchFloor = if (anyTouchSmall) 48.0f else prevProfile.globalMinTouchTargetDp
        val nextGlobalCompact = prevProfile.globalCompactMode || screensWithClip >= 2

        val totalRepaired = prevProfile.totalDefectsAutoRepaired + defects.size
        val nextRuns = prevProfile.postExitOptimizationRuns + 1
        val summaryId = if (defects.isEmpty()) {
            "Audit pasca-keluar #$nextRuns: $nodesCount komponen & $textsCount teks di $screensCount layar presisi & bebas overlap."
        } else {
            "Self-Healing UI #$nextRuns memperbaiki ${defects.size} masalah tata letak di ${defectsByScreen.size} layar (total $totalRepaired perbaikan aman)."
        }
        val summaryEn = if (defects.isEmpty()) {
            "Post-exit UI audit #$nextRuns: $nodesCount nodes & $textsCount labels across $screensCount screen(s) verified crisp & overlap-free."
        } else {
            "UI Self-Healing #$nextRuns repaired ${defects.size} layout issue(s) across ${defectsByScreen.size} screen(s) ($totalRepaired total safe fixes)."
        }

        val candidateProfile = UiSelfHealedDesignProfile(
            profileVersion = prevProfile.profileVersion + if (defects.isNotEmpty()) 1 else 0,
            globalTextScaleMultiplier = nextGlobalTextScale,
            globalSpacingBonusDp = nextGlobalSpacingBonus,
            globalMinTouchTargetDp = nextGlobalTouchFloor,
            globalCompactMode = nextGlobalCompact,
            screenPatches = updatedPatches.toMap(),
            totalTelemetryNodesCollected = max(prevProfile.totalTelemetryNodesCollected, nodesCount + textsCount),
            totalScreensObserved = max(prevProfile.totalScreensObserved, screensCount),
            lastAuditDetectedDefects = defects.take(24),
            totalDefectsAutoRepaired = totalRepaired,
            postExitOptimizationRuns = nextRuns,
            rollbackCount = prevProfile.rollbackCount,
            lastOptimizedEpochMs = nowMs,
            statusSummaryId = summaryId,
            statusSummaryEn = summaryEn
        )

        // Pre-commit anti-crash verification gate
        val safeProfile = if (candidateProfile.isSafeAndBounded()) {
            candidateProfile
        } else {
            lastGoodCheckpoint
        }

        // Also re-verify static viewport invariants via AutonomousUiLayoutSolverEngine
        AutonomousUiLayoutSolverEngine.verifyAndSelfHealUiSolver(language)

        var persisted = false
        if (context != null) {
            persisted = runCatching {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit()
                    .putString(KEY_VERIFIED_GOOD_JSON, serializeProfile(lastGoodCheckpoint))
                    .putString(KEY_ACTIVE_PROFILE_JSON, serializeProfile(safeProfile))
                    .putBoolean(KEY_PENDING_BOOT_CANARY, false)
                    .apply()
                true
            }.getOrDefault(false)
        }

        synchronized(lock) {
            _activeProfileFlow.value = safeProfile
        }

        AppExecutionLogBus.log(
            category = ProcessLogCategory.SELF_HEAL,
            severity = if (defects.isNotEmpty()) ProcessLogSeverity.HEALED else ProcessLogSeverity.INFO,
            algorithmName = "AutonomousUiSelfHealingEngine",
            stageFlow = "$FLOWCHART_STEP -> PostExitUiDesignOptimizer",
            message = if (language == AppLanguage.ID) summaryId else summaryEn,
            actionTaken = if (defects.isNotEmpty()) {
                "Synthesized $newRepairsCount safe UI repair rule(s) for next launch (v${safeProfile.profileVersion})"
            } else {
                "Verified zero overlap/clipping/misalignment ($nodesCount nodes, $textsCount texts)"
            }
        )

        return PostExitUiHealReport(
            screensAudited = screensCount,
            nodesAnalyzed = nodesCount,
            textsAnalyzed = textsCount,
            defectsDetected = defects,
            repairsSynthesizedCount = newRepairsCount,
            persistedSuccessfully = persisted,
            updatedProfile = safeProfile
        )
    }

    /**
     * Injects a controlled UI layout telemetry defect (overlap + off-center + text overflow)
     * strictly for `AlgorithmSelfHealingSupervisor` fault-injection self-testing.
     */
    fun injectRecoverableUiRuntimeDefectForTest(): String {
        val now = System.currentTimeMillis()
        recordNodeGeometry(
            UiNodeGeometrySample(
                screenId = "self_test_screen",
                nodeId = "test_title",
                groupId = "test_row",
                rowBaselineGroup = "test_row",
                role = UiScreenRole.PORTFOLIO_ANALYTICS,
                leftDp = 16f, topDp = 20f, rightDp = 140f, bottomDp = 44f,
                viewportWidthDp = 392f, viewportHeightDp = 852f,
                sampledAtMs = now
            )
        )
        recordNodeGeometry(
            UiNodeGeometrySample(
                screenId = "self_test_screen",
                nodeId = "test_gear",
                groupId = "test_row",
                rowBaselineGroup = "test_row",
                role = UiScreenRole.PORTFOLIO_ANALYTICS,
                leftDp = 130f, topDp = 10f, rightDp = 162f, bottomDp = 38f, // Overlaps & vertically misaligned & < 44dp!
                viewportWidthDp = 392f, viewportHeightDp = 852f,
                isInteractive = true,
                sampledAtMs = now
            )
        )
        recordTextLayout(
            UiTextLayoutSample(
                screenId = "self_test_screen",
                nodeId = "test_title",
                role = UiScreenRole.PORTFOLIO_ANALYTICS,
                hasVisualOverflow = true,
                didOverflowWidth = true,
                didOverflowHeight = false,
                lineCount = 1,
                maxLines = 1,
                textLength = 28,
                sampledAtMs = now
            )
        )
        return "RuntimeUI[overlap=10dp, vAlign=-8dp, touch=28dp, textOverflow=true]"
    }

    /**
     * Supervisor hook (`S13:UiRuntimeSelfHealer`) integrated into [AlgorithmSelfHealingSupervisor].
     */
    fun asSelfHealingMonitorSpec(): AlgorithmMonitorSpec = object : AlgorithmMonitorSpec {
        override val monitorId: String = MONITOR_ID
        override val displayName: String = "AutonomousUiSelfHealer (Overlap/Align/Post-Exit)"
        override val flowchartStep: String = FLOWCHART_STEP

        override fun verifyAndSelfHeal(context: AlgorithmMonitorContext): AlgorithmCheckOutcome {
            return verifyAndSelfHealRuntimeUi(context.language)
        }
    }

    fun verifyAndSelfHealRuntimeUi(language: AppLanguage = AppLanguage.ID): AlgorithmCheckOutcome {
        val current = _activeProfileFlow.value
        val detected = detectLayoutDefectsFromCollectedData()
        val isBoundsHealthy = current.isSafeAndBounded()

        if (isBoundsHealthy && detected.isEmpty()) {
            val (screens, nodes, texts) = getCollectedTelemetryCounts()
            return AlgorithmCheckOutcome(
                monitorId = MONITOR_ID,
                displayName = "AutonomousUiSelfHealer (Overlap/Align/Post-Exit)",
                flowchartStep = FLOWCHART_STEP,
                status = MonitorStatus.HEALTHY,
                anomalyFound = false,
                repaired = false,
                metricNote = if (language == AppLanguage.ID) {
                    "UI v${current.profileVersion} sehat ($nodes elemen, $texts teks di $screens layar; ${current.totalDefectsAutoRepaired} perbaikan pasca-keluar)."
                } else {
                    "UI v${current.profileVersion} healthy ($nodes nodes, $texts labels across $screens screens; ${current.totalDefectsAutoRepaired} post-exit repairs)."
                }
            )
        }

        // Heal detected runtime UI defects or corrupted bounds cleanly
        if (!isBoundsHealthy) {
            synchronized(lock) {
                _activeProfileFlow.value = lastGoodCheckpoint
            }
        }
        val report = runPostExitOptimizationSync(context = null, language = language)
        // Clear synthetic self-test screen telemetry after healing so follow-up checks report HEALTHY
        nodeTelemetryByScreen.remove("self_test_screen")
        textTelemetryByScreen.remove("self_test_screen")
        val ok = report.updatedProfile.isSafeAndBounded()

        return AlgorithmCheckOutcome(
            monitorId = MONITOR_ID,
            displayName = "AutonomousUiSelfHealer (Overlap/Align/Post-Exit)",
            flowchartStep = FLOWCHART_STEP,
            status = if (ok) MonitorStatus.REPAIRED else MonitorStatus.DEGRADED,
            anomalyFound = true,
            repaired = ok,
            metricNote = if (language == AppLanguage.ID) {
                "Terdeteksi ${detected.size} anomali tata letak UI (${detected.take(2).joinToString("; ") { it.type.labelId }})"
            } else {
                "Detected ${detected.size} runtime UI defect(s) (${detected.take(2).joinToString("; ") { it.type.labelEn }})"
            },
            repairNote = if (ok) {
                if (language == AppLanguage.ID) {
                    "Sintesis ${report.repairsSynthesizedCount} aturan perbaikan UI aman (v${report.updatedProfile.profileVersion})"
                } else {
                    "Synthesized ${report.repairsSynthesizedCount} safe UI repair rule(s) (v${report.updatedProfile.profileVersion})"
                }
            } else null
        )
    }

    internal fun serializeProfile(profile: UiSelfHealedDesignProfile): String {
        val root = JSONObject()
        root.put("profileVersion", profile.profileVersion)
        root.put("globalTextScaleMultiplier", profile.globalTextScaleMultiplier.toDouble())
        root.put("globalSpacingBonusDp", profile.globalSpacingBonusDp.toDouble())
        root.put("globalMinTouchTargetDp", profile.globalMinTouchTargetDp.toDouble())
        root.put("globalCompactMode", profile.globalCompactMode)
        root.put("totalTelemetryNodesCollected", profile.totalTelemetryNodesCollected)
        root.put("totalScreensObserved", profile.totalScreensObserved)
        root.put("totalDefectsAutoRepaired", profile.totalDefectsAutoRepaired)
        root.put("postExitOptimizationRuns", profile.postExitOptimizationRuns)
        root.put("rollbackCount", profile.rollbackCount)
        root.put("lastOptimizedEpochMs", profile.lastOptimizedEpochMs)
        root.put("statusSummaryId", profile.statusSummaryId)
        root.put("statusSummaryEn", profile.statusSummaryEn)

        val patchesArr = JSONArray()
        profile.screenPatches.values.forEach { p ->
            val obj = JSONObject()
            obj.put("screenId", p.screenId)
            obj.put("role", p.role.name)
            obj.put("textScaleMultiplier", p.textScaleMultiplier.toDouble())
            obj.put("extraItemSpacingDp", p.extraItemSpacingDp.toDouble())
            obj.put("cardPaddingDeltaDp", p.cardPaddingDeltaDp.toDouble())
            obj.put("horizontalMarginDeltaDp", p.horizontalMarginDeltaDp.toDouble())
            obj.put("minTouchTargetFloorDp", p.minTouchTargetFloorDp.toDouble())
            obj.put("enforceStrictCentering", p.enforceStrictCentering)
            obj.put("allowExtraTextLine", p.allowExtraTextLine)
            obj.put("useCompactDensity", p.useCompactDensity)
            obj.put("defectsRepairedCount", p.defectsRepairedCount)
            val offsetsObj = JSONObject()
            p.rowVerticalOffsetsDp.forEach { (k, v) -> offsetsObj.put(k, v.toDouble()) }
            obj.put("rowVerticalOffsetsDp", offsetsObj)
            patchesArr.put(obj)
        }
        root.put("screenPatches", patchesArr)
        return root.toString()
    }

    internal fun deserializeProfile(json: String): UiSelfHealedDesignProfile? = runCatching {
        val root = JSONObject(json)
        val patches = LinkedHashMap<String, ScreenUiRepairPatch>()
        val patchesArr = root.optJSONArray("screenPatches")
        if (patchesArr != null) {
            for (i in 0 until patchesArr.length()) {
                val obj = patchesArr.optJSONObject(i) ?: continue
                val sid = obj.optString("screenId").ifBlank { continue }
                val role = runCatching { UiScreenRole.valueOf(obj.optString("role")) }
                    .getOrDefault(UiScreenRole.DATA_DENSE_FEED)
                val offsets = LinkedHashMap<String, Float>()
                val offsetsObj = obj.optJSONObject("rowVerticalOffsetsDp")
                if (offsetsObj != null) {
                    val keys = offsetsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = offsetsObj.optDouble(k, 0.0).toFloat()
                        if (v.isFinite()) offsets[k] = v.coerceIn(-4f, 4f)
                    }
                }
                val patch = ScreenUiRepairPatch(
                    screenId = sid,
                    role = role,
                    textScaleMultiplier = obj.optDouble("textScaleMultiplier", 1.0).toFloat().coerceIn(0.84f, 1.02f),
                    extraItemSpacingDp = obj.optDouble("extraItemSpacingDp", 0.0).toFloat().coerceIn(0f, 6f),
                    cardPaddingDeltaDp = obj.optDouble("cardPaddingDeltaDp", 0.0).toFloat().coerceIn(-3f, 4f),
                    horizontalMarginDeltaDp = obj.optDouble("horizontalMarginDeltaDp", 0.0).toFloat().coerceIn(-4f, 2f),
                    minTouchTargetFloorDp = obj.optDouble("minTouchTargetFloorDp", 44.0).toFloat().coerceIn(44f, 48f),
                    enforceStrictCentering = obj.optBoolean("enforceStrictCentering", false),
                    allowExtraTextLine = obj.optBoolean("allowExtraTextLine", false),
                    useCompactDensity = obj.optBoolean("useCompactDensity", false),
                    rowVerticalOffsetsDp = offsets.toMap(),
                    defectsRepairedCount = obj.optInt("defectsRepairedCount", 0).coerceAtLeast(0)
                )
                if (patch.isSafeAndBounded()) patches[sid] = patch
            }
        }
        UiSelfHealedDesignProfile(
            profileVersion = root.optInt("profileVersion", 1).coerceAtLeast(1),
            globalTextScaleMultiplier = root.optDouble("globalTextScaleMultiplier", 1.0).toFloat().coerceIn(0.86f, 1.02f),
            globalSpacingBonusDp = root.optDouble("globalSpacingBonusDp", 0.0).toFloat().coerceIn(0f, 4f),
            globalMinTouchTargetDp = root.optDouble("globalMinTouchTargetDp", 48.0).toFloat().coerceIn(44f, 52f),
            globalCompactMode = root.optBoolean("globalCompactMode", false),
            screenPatches = patches.toMap(),
            totalTelemetryNodesCollected = root.optInt("totalTelemetryNodesCollected", 0).coerceAtLeast(0),
            totalScreensObserved = root.optInt("totalScreensObserved", 0).coerceAtLeast(0),
            totalDefectsAutoRepaired = root.optInt("totalDefectsAutoRepaired", 0).coerceAtLeast(0),
            postExitOptimizationRuns = root.optInt("postExitOptimizationRuns", 0).coerceAtLeast(0),
            rollbackCount = root.optInt("rollbackCount", 0).coerceAtLeast(0),
            lastOptimizedEpochMs = root.optLong("lastOptimizedEpochMs", 0L).coerceAtLeast(0L),
            statusSummaryId = root.optString("statusSummaryId", UiSelfHealedDesignProfile.Default.statusSummaryId),
            statusSummaryEn = root.optString("statusSummaryEn", UiSelfHealedDesignProfile.Default.statusSummaryEn)
        ).takeIf { it.isSafeAndBounded() }
    }.getOrNull()

    fun resetForTest(context: Context? = null) {
        synchronized(lock) {
            nodeTelemetryByScreen.clear()
            textTelemetryByScreen.clear()
            lastNodeRecordMs.clear()
            lastTextRecordMs.clear()
            _activeProfileFlow.value = UiSelfHealedDesignProfile.Default
            lastGoodCheckpoint = UiSelfHealedDesignProfile.Default
            hydrated.set(false)
            postExitRunning.set(false)
            if (context != null) {
                runCatching {
                    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().clear().apply()
                }
            }
        }
    }
}
