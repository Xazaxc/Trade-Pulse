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
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        var fontSizeSp by androidx.compose.runtime.remember(text, startSizeSp, maxWidth) {
            androidx.compose.runtime.mutableFloatStateOf(startSizeSp)
        }
        androidx.compose.material3.Text(
            text = text,
            color = color,
            textAlign = textAlign,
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
}

