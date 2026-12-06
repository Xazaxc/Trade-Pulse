package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom-drawn Apple SF Symbols–inspired mechanical cogwheel ("roda gerigi ala Apple").
 * Uses a single continuous PathFillType.EvenOdd silhouette (8 symmetric tapered teeth + inner bore)
 * so the central cutout is genuinely transparent on top of any Liquid Glass or grouped surface.
 */
@Composable
fun AppleSettingsGearIcon(
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier
            .size(size)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Image
            }
    } else {
        modifier.size(size)
    }

    Canvas(modifier = semanticsModifier) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val minDim = minOf(w, h)

        val outerR = minDim * 0.46f
        val rootR = minDim * 0.34f
        val boreR = minDim * 0.165f
        val teethCount = 8
        val stepRad = (2.0 * PI) / teethCount
        // Precision iOS gearshape angular widths (tapered crown, gentle rounded valley)
        val halfRoot = stepRad * 0.21
        val halfTip = stepRad * 0.125

        val gearPath = Path().apply {
            fillType = PathFillType.EvenOdd
            for (i in 0 until teethCount) {
                val baseAngle = -PI / 2.0 + i * stepRad
                val a1 = baseAngle - halfRoot
                val a2 = baseAngle - halfTip
                val a3 = baseAngle + halfTip
                val a4 = baseAngle + halfRoot
                val nextBase = -PI / 2.0 + (i + 1) * stepRad
                val valleyMid = (a4 + (nextBase - halfRoot)) * 0.5

                val p1 = Offset(cx + (rootR * cos(a1)).toFloat(), cy + (rootR * sin(a1)).toFloat())
                val p2 = Offset(cx + (outerR * cos(a2)).toFloat(), cy + (outerR * sin(a2)).toFloat())
                val p3 = Offset(cx + (outerR * cos(a3)).toFloat(), cy + (outerR * sin(a3)).toFloat())
                val p4 = Offset(cx + (rootR * cos(a4)).toFloat(), cy + (rootR * sin(a4)).toFloat())
                val valleyNext = Offset(
                    cx + (rootR * cos(nextBase - halfRoot)).toFloat(),
                    cy + (rootR * sin(nextBase - halfRoot)).toFloat()
                )
                val valleyCtrl = Offset(
                    cx + ((rootR * 0.94f) * cos(valleyMid)).toFloat(),
                    cy + ((rootR * 0.94f) * sin(valleyMid)).toFloat()
                )
                val crownCtrl = Offset(
                    cx + ((outerR * 1.035f) * cos(baseAngle)).toFloat(),
                    cy + ((outerR * 1.035f) * sin(baseAngle)).toFloat()
                )

                if (i == 0) {
                    moveTo(p1.x, p1.y)
                }
                lineTo(p2.x, p2.y)
                quadraticTo(crownCtrl.x, crownCtrl.y, p3.x, p3.y)
                lineTo(p4.x, p4.y)
                quadraticTo(valleyCtrl.x, valleyCtrl.y, valleyNext.x, valleyNext.y)
            }
            close()

            // Inner bore cutout
            addOval(
                Rect(
                    left = cx - boreR,
                    top = cy - boreR,
                    right = cx + boreR,
                    bottom = cy + boreR
                )
            )
        }

        drawPath(path = gearPath, color = tint)

        // Subtle inner precision chamfer ring like Apple SF Symbols hierarchical gear
        drawCircle(
            color = tint.copy(alpha = 0.35f),
            radius = minDim * 0.255f,
            center = Offset(cx, cy),
            style = Stroke(width = (minDim * 0.032f).coerceAtLeast(0.75f))
        )
    }
}

/**
 * Lightweight Apple SF Symbols `chevron.backward` glyph with crisp rounded stroke caps
 * for standard iOS Navigation Bar back controls.
 */
@Composable
fun AppleChevronLeftIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    strokeWidthDp: Dp = 2.2.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.66f, h * 0.18f)
            lineTo(w * 0.32f, h * 0.50f)
            lineTo(w * 0.66f, h * 0.82f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = strokeWidthDp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/**
 * Lightweight Apple SF Symbols `chevron.right` glyph with crisp rounded stroke caps.
 */
@Composable
fun AppleChevronRightIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    strokeWidthDp: Dp = 2.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.34f, h * 0.20f)
            lineTo(w * 0.68f, h * 0.50f)
            lineTo(w * 0.34f, h * 0.80f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = strokeWidthDp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/**
 * SF Symbols–inspired precision gauge glyph for Sentiment / Fear & Greed header accents.
 */
@Composable
fun AppleGaugeIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (minOf(w, h) * 0.11f).coerceAtLeast(1.5f)
        val arcPad = stroke
        drawArc(
            color = tint.copy(alpha = 0.28f),
            startAngle = 145f,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(arcPad, arcPad),
            size = Size(w - arcPad * 2f, h - arcPad * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawArc(
            color = tint,
            startAngle = 145f,
            sweepAngle = 170f,
            useCenter = false,
            topLeft = Offset(arcPad, arcPad),
            size = Size(w - arcPad * 2f, h - arcPad * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        val cx = w / 2f
        val cy = h * 0.56f
        val needleRad = -35.0 * PI / 180.0
        val needleLen = minOf(w, h) * 0.26f
        drawLine(
            color = tint,
            start = Offset(cx, cy),
            end = Offset(
                cx + (needleLen * cos(needleRad)).toFloat(),
                cy + (needleLen * sin(needleRad)).toFloat()
            ),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = tint,
            radius = stroke * 0.72f,
            center = Offset(cx, cy)
        )
    }
}

/**
 * Minimalist geometric layered bullion / commodity emblem in SF Symbols palette style.
 */
@Composable
fun AppleCommodityBarsIcon(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Top gold ingot
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(primaryColor, secondaryColor)),
            topLeft = Offset(w * 0.22f, h * 0.18f),
            size = Size(w * 0.56f, h * 0.25f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        // Bottom stacked ingots
        drawRoundRect(
            color = secondaryColor.copy(alpha = 0.90f),
            topLeft = Offset(w * 0.10f, h * 0.53f),
            size = Size(w * 0.37f, h * 0.27f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        drawRoundRect(
            color = primaryColor,
            topLeft = Offset(w * 0.53f, h * 0.53f),
            size = Size(w * 0.37f, h * 0.27f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
    }
}
