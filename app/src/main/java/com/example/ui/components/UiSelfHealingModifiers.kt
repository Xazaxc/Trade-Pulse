package com.example.ui.components

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AutonomousUiSelfHealingEngine
import com.example.domain.UiNodeGeometrySample
import com.example.domain.UiScreenRole
import com.example.domain.UiTextLayoutSample
import com.example.ui.theme.TradePulseTheme

/**
 * Passive, zero-recomposition Compose UI sensor modifier.
 *
 * Captures rendered bounding boxes, parent-relative centering geometry, row alignment baselines,
 * touch target sizes, and viewport bounds into [AutonomousUiSelfHealingEngine] WITHOUT triggering
 * any Compose state updates during foreground rendering. Also applies any verified post-exit
 * vertical precision correction for [rowBaselineGroup].
 */
fun Modifier.uiSelfHealProbe(
    screenId: String,
    nodeId: String,
    groupId: String = "",
    rowBaselineGroup: String = "",
    role: UiScreenRole = UiScreenRole.DATA_DENSE_FEED,
    expectCenteredInParent: Boolean = false,
    isInteractive: Boolean = false
): Modifier = composed {
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val profile = TradePulseTheme.uiSelfHeal
    val verticalCorrectionDp = if (rowBaselineGroup.isNotBlank()) {
        profile.verticalOffsetFor(screenId, rowBaselineGroup)
    } else 0f

    val baseModifier = if (verticalCorrectionDp != 0f) {
        this.offset(y = verticalCorrectionDp.dp)
    } else {
        this
    }

    baseModifier.onGloballyPositioned { coords ->
        runCatching {
            if (!coords.isAttached) return@onGloballyPositioned
            val pxDensity = density.density.coerceAtLeast(0.5f)
            val bounds = coords.boundsInRoot()
            val parentBounds = coords.parentLayoutCoordinates?.takeIf { it.isAttached }?.boundsInRoot()
            AutonomousUiSelfHealingEngine.recordNodeGeometry(
                UiNodeGeometrySample(
                    screenId = screenId,
                    nodeId = nodeId,
                    groupId = groupId,
                    rowBaselineGroup = rowBaselineGroup,
                    role = role,
                    leftDp = bounds.left / pxDensity,
                    topDp = bounds.top / pxDensity,
                    rightDp = bounds.right / pxDensity,
                    bottomDp = bounds.bottom / pxDensity,
                    parentLeftDp = parentBounds?.left?.div(pxDensity) ?: Float.NaN,
                    parentTopDp = parentBounds?.top?.div(pxDensity) ?: Float.NaN,
                    parentRightDp = parentBounds?.right?.div(pxDensity) ?: Float.NaN,
                    parentBottomDp = parentBounds?.bottom?.div(pxDensity) ?: Float.NaN,
                    viewportWidthDp = config.screenWidthDp.toFloat(),
                    viewportHeightDp = config.screenHeightDp.toFloat(),
                    expectCenteredInParent = expectCenteredInParent,
                    isInteractive = isInteractive
                )
            )
        }
    }
}

/**
 * Passive `onTextLayout` callback builder that reports real text overflow / truncation metrics
 * to [AutonomousUiSelfHealingEngine] without causing foreground recompositions.
 */
fun reportSelfHealTextLayout(
    screenId: String,
    nodeId: String,
    role: UiScreenRole = UiScreenRole.DATA_DENSE_FEED,
    maxLines: Int = 1,
    result: TextLayoutResult
) {
    runCatching {
        AutonomousUiSelfHealingEngine.recordTextLayout(
            UiTextLayoutSample(
                screenId = screenId,
                nodeId = nodeId,
                role = role,
                hasVisualOverflow = result.hasVisualOverflow,
                didOverflowWidth = result.didOverflowWidth,
                didOverflowHeight = result.didOverflowHeight,
                lineCount = result.lineCount,
                maxLines = maxLines,
                textLength = result.layoutInput.text.length
            )
        )
    }
}

/**
 * Self-fitting single-line text composable that automatically scales down typography when
 * the container width, DPI, or OS accessibility font scale would otherwise cause truncation (`...`).
 * Uses zero SubcomposeLayout / BoxWithConstraints so parent rows never throw intrinsic exceptions.
 */
@Composable
fun AutoFitSingleLineText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    minFontSize: androidx.compose.ui.unit.TextUnit = 10.sp,
    color: androidx.compose.ui.graphics.Color = style.color,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    screenId: String = "responsive_autofit",
    nodeId: String = ""
) {
    val startSizeSp = style.fontSize.let {
        if (it == androidx.compose.ui.unit.TextUnit.Unspecified) 14f else it.value
    }
    val minSizeSp = minFontSize.value.coerceIn(7.5f, startSizeSp)
    var fontSizeSp by androidx.compose.runtime.remember(text, startSizeSp) {
        androidx.compose.runtime.mutableFloatStateOf(startSizeSp)
    }
    androidx.compose.material3.Text(
        text = text,
        color = color,
        textAlign = textAlign,
        modifier = modifier,
        style = style.copy(
            fontSize = androidx.compose.ui.unit.TextUnit(fontSizeSp, androidx.compose.ui.unit.TextUnitType.Sp)
        ),
        maxLines = 1,
        softWrap = false,
        overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
        onTextLayout = { res ->
            if ((res.didOverflowWidth || res.hasVisualOverflow) && fontSizeSp > minSizeSp + 0.25f) {
                val step = ((fontSizeSp - minSizeSp) * 0.28f).coerceIn(0.6f, 2.5f)
                fontSizeSp = (fontSizeSp - step).coerceAtLeast(minSizeSp)
            } else if (nodeId.isNotBlank()) {
                reportSelfHealTextLayout(
                    screenId = screenId,
                    nodeId = nodeId,
                    role = UiScreenRole.PORTFOLIO_ANALYTICS,
                    maxLines = 1,
                    result = res
                )
            }
        }
    )
}

/**
 * Crash-proof equal-height horizontal Bento row implemented directly with Compose [Layout].
 * Measures children cleanly without EVER calling `IntrinsicSize.Min` / `minIntrinsicHeight`,
 * making it 100% safe around `BoxWithConstraints`, `SubcomposeLayout`, or dynamic children across
 * portrait, landscape phones, foldables, and tablets.
 */
@Composable
fun EqualHeightBentoRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: androidx.compose.ui.unit.Dp = 10.dp,
    weights: List<Float>? = null,
    content: @Composable () -> Unit
) {
    androidx.compose.ui.layout.Layout(
        modifier = modifier,
        content = content
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        }
        val count = measurables.size
        val spacingPx = horizontalSpacing.roundToPx().coerceAtLeast(0)
        val totalSpacing = spacingPx * (count - 1).coerceAtLeast(0)
        val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val availableWidth = (maxW - totalSpacing).coerceAtLeast(count)

        val resolvedWeights = if (weights != null && weights.size == count) {
            weights.map { it.coerceAtLeast(0.1f) }
        } else {
            List(count) { 1f }
        }
        val weightSum = resolvedWeights.sum().coerceAtLeast(0.1f)

        val childWidths = IntArray(count) { idx ->
            ((availableWidth.toFloat() * (resolvedWeights[idx] / weightSum)).toInt()).coerceAtLeast(1)
        }
        // Safely probe intrinsic heights without crashing if any child contains a SubcomposeLayout.
        // Compose strictly forbids calling measure() more than once on the same Measurable.
        var maxIntrinsicH = 0
        var intrinsicsSafe = true
        for (idx in 0 until count) {
            val h = runCatching { measurables[idx].maxIntrinsicHeight(childWidths[idx]) }.getOrNull()
            if (h != null && h in 1 until androidx.compose.ui.unit.Constraints.Infinity) {
                if (h > maxIntrinsicH) maxIntrinsicH = h
            } else {
                intrinsicsSafe = false
            }
        }

        val placeables = if (intrinsicsSafe && maxIntrinsicH > 0) {
            val targetH = maxIntrinsicH.coerceIn(constraints.minHeight, constraints.maxHeight)
            measurables.mapIndexed { idx, measurable ->
                val w = childWidths[idx]
                measurable.measure(
                    androidx.compose.ui.unit.Constraints(
                        minWidth = w,
                        maxWidth = w,
                        minHeight = targetH,
                        maxHeight = targetH
                    )
                )
            }
        } else {
            measurables.mapIndexed { idx, measurable ->
                val w = childWidths[idx]
                measurable.measure(
                    androidx.compose.ui.unit.Constraints(
                        minWidth = w,
                        maxWidth = w,
                        minHeight = 0,
                        maxHeight = constraints.maxHeight
                    )
                )
            }
        }

        val layoutHeight = placeables.maxOfOrNull { it.height }
            ?.coerceIn(constraints.minHeight, constraints.maxHeight)
            ?: constraints.minHeight

        layout(maxW.coerceAtLeast(constraints.minWidth), layoutHeight) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x = x, y = 0)
                x += placeable.width + spacingPx
            }
        }
    }
}

