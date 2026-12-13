package com.example.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.example.ui.theme.LiquidGlassMode

/**
 * Calibrated physical refraction parameters for Apple iOS 26 Liquid Glass
 * Snell-Descartes convex bezel lensing (IOR ~1.50).
 */
@Immutable
data class LiquidGlassOpticalParams(
    val refractPx: Float,
    val bezelPx: Float,
    val magnification: Float,
    val dispersionPx: Float,
    val rimStrength: Float,
    val enabled: Boolean
)

/**
 * Maps active [LiquidGlassMode], refraction toggle, active drag/press state, and
 * Accessibility [reduceTransparency] into physical GPU shader parameters.
 */
fun liquidGlassOpticalParams(
    mode: LiquidGlassMode,
    refractionEnabled: Boolean,
    isDragging: Boolean = false,
    reduceTransparency: Boolean = false
): LiquidGlassOpticalParams {
    if (!refractionEnabled || reduceTransparency) {
        return LiquidGlassOpticalParams(
            refractPx = 0f,
            bezelPx = 0f,
            magnification = 1.0f,
            dispersionPx = 0f,
            rimStrength = 0f,
            enabled = false
        )
    }

    val dragBoost = if (isDragging) 1.22f else 1.0f
    return when (mode) {
        LiquidGlassMode.CLEAR -> LiquidGlassOpticalParams(
            refractPx = 28f * dragBoost,
            bezelPx = 30f,
            magnification = if (isDragging) 1.065f else 1.045f,
            dispersionPx = 2.4f * dragBoost,
            rimStrength = 0.95f,
            enabled = true
        )

        LiquidGlassMode.REGULAR -> LiquidGlassOpticalParams(
            refractPx = 20f * dragBoost,
            bezelPx = 26f,
            magnification = if (isDragging) 1.05f else 1.032f,
            dispersionPx = 1.6f * dragBoost,
            rimStrength = 0.82f,
            enabled = true
        )

        LiquidGlassMode.TINTED -> LiquidGlassOpticalParams(
            refractPx = 11f * dragBoost,
            bezelPx = 20f,
            magnification = if (isDragging) 1.025f else 1.015f,
            dispersionPx = 0.85f * dragBoost,
            rimStrength = 0.62f,
            enabled = true
        )
    }
}

/**
 * Android 13+ (API 33+) AGSL RuntimeShader implementing real-time Snell-Descartes
 * convex squircle bezel refraction, subtle center optical magnification, RGB chromatic
 * edge dispersion, and dual-directional Fresnel specular catchlight & caustic rim.
 */
const val LIQUID_GLASS_SNELL_AGSL: String = """
uniform shader composable;
uniform float2 resolution;
uniform float cornerRadius;
uniform float refractPx;
uniform float bezelPx;
uniform float magnification;
uniform float dispersionPx;
uniform float rimStrength;
uniform float isDark;

float roundedBoxSdf(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r, r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 res = max(resolution, float2(2.0, 2.0));
    float2 center = res * 0.5;
    float2 halfSize = res * 0.5;
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 d = fragCoord - center;

    float sdf = roundedBoxSdf(d, halfSize, r);
    if (sdf > 1.0) {
        return composable.eval(fragCoord);
    }

    float inset = max(0.0, -sdf);
    float bezel = max(2.0, min(bezelPx, min(halfSize.x, halfSize.y)));

    // Convex squircle bezel profile h(u) = (1 - (1 - u)^4)^(1/4)
    float u = clamp(inset / bezel, 0.001, 1.0);
    float t = 1.0 - u;
    float slope = clamp((t * t * t) / pow(max(0.04, 1.0 - pow(t, 4.0)), 0.72), 0.0, 2.2);
    float bend = slope * refractPx * 0.56;

    // Outward unit normal via central SDF finite difference
    float eps = 1.0;
    float gx = roundedBoxSdf(d + float2(eps, 0.0), halfSize, r) - roundedBoxSdf(d - float2(eps, 0.0), halfSize, r);
    float gy = roundedBoxSdf(d + float2(0.0, eps), halfSize, r) - roundedBoxSdf(d - float2(0.0, eps), halfSize, r);
    float2 grad = float2(gx, gy);
    float gradLen = length(grad);
    float2 n = gradLen > 0.0001 ? (grad / gradLen) : float2(0.0, -1.0);

    // Subtle interior lens magnification + inward Snell-Descartes bezel bend
    float invMag = 1.0 / max(1.0, magnification);
    float2 samplePos = center + d * invMag - n * bend;
    float2 minBound = float2(0.5, 0.5);
    float2 maxBound = res - float2(0.5, 0.5);
    samplePos = clamp(samplePos, minBound, maxBound);

    // Chromatic RGB dispersion concentrated along high-curvature bezel rim
    float edgeDisp = dispersionPx * clamp(slope * 0.65, 0.0, 1.0);
    float2 dispVec = float2(edgeDisp, edgeDisp * 0.35);
    float2 pR = clamp(samplePos - dispVec, minBound, maxBound);
    float2 pG = samplePos;
    float2 pB = clamp(samplePos + dispVec, minBound, maxBound);

    half4 colR = composable.eval(pR);
    half4 colG = composable.eval(pG);
    half4 colB = composable.eval(pB);

    half4 refracted = half4(colR.r, colG.g, colB.b, colG.a);

    // Dual Fresnel Specular Rim: top-left catchlight + bottom-right caustic bounce
    float rimMask = smoothstep(bezel * 0.55, 0.0, inset) * smoothstep(1.0, -0.5, sdf);
    float topLight = pow(max(0.0, dot(n, normalize(float2(-0.55, -0.84)))), 1.65) * rimMask;
    float botLight = pow(max(0.0, dot(n, normalize(float2(0.50, 0.86)))), 2.0) * rimMask;

    float rimGain = rimStrength * (isDark > 0.5 ? 0.24 : 0.32);
    half3 topTint = half3(1.0, 1.0, 1.0) * half(topLight * rimGain);
    half3 botTint = (isDark > 0.5 ? half3(0.62, 0.84, 1.0) : half3(0.88, 0.94, 1.0)) * half(botLight * rimGain * 0.72);

    half alphaMask = clamp(refracted.a, half(0.0), half(1.0));
    half3 finalRgb = clamp(refracted.rgb + (topTint + botTint) * alphaMask, half(0.0), half(1.0));
    return half4(finalRgb, refracted.a);
}
"""

/**
 * Applies the real-time GPU AGSL optical refraction RenderEffect on Android 13+ (API 33+)
 * with automatic graceful no-op fallback on API 24-32, Robolectric JVM tests, or when
 * [refractionEnabled] is false / [reduceTransparency] is enabled.
 */
fun Modifier.liquidGlassOpticalRefraction(
    glassMode: LiquidGlassMode,
    refractionEnabled: Boolean,
    isDark: Boolean,
    cornerRadiusPx: Float = 999f,
    isDragging: Boolean = false,
    reduceTransparency: Boolean = false
): Modifier = composed {
    val params = remember(glassMode, refractionEnabled, isDragging, reduceTransparency) {
        liquidGlassOpticalParams(
            mode = glassMode,
            refractionEnabled = refractionEnabled,
            isDragging = isDragging,
            reduceTransparency = reduceTransparency
        )
    }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !params.enabled) {
        return@composed this
    }

    val runtimeShader = remember {
        runCatching { RuntimeShader(LIQUID_GLASS_SNELL_AGSL) }.getOrNull()
    } ?: return@composed this

    var componentSize by remember { mutableStateOf(IntSize.Zero) }

    this
        .onSizeChanged { newSize ->
            if (newSize != componentSize) {
                componentSize = newSize
            }
        }
        .graphicsLayer {
            val w = if (size.width >= 2f) size.width else componentSize.width.toFloat()
            val h = if (size.height >= 2f) size.height else componentSize.height.toFloat()
            if (w >= 2f && h >= 2f) {
                val effect = runCatching {
                    runtimeShader.setFloatUniform("resolution", w, h)
                    runtimeShader.setFloatUniform("cornerRadius", cornerRadiusPx.coerceAtLeast(1f))
                    runtimeShader.setFloatUniform("refractPx", params.refractPx)
                    runtimeShader.setFloatUniform("bezelPx", params.bezelPx)
                    runtimeShader.setFloatUniform("magnification", params.magnification)
                    runtimeShader.setFloatUniform("dispersionPx", params.dispersionPx)
                    runtimeShader.setFloatUniform("rimStrength", params.rimStrength)
                    runtimeShader.setFloatUniform("isDark", if (isDark) 1f else 0f)
                    AndroidRenderEffect
                        .createRuntimeShaderEffect(runtimeShader, "composable")
                        .asComposeRenderEffect()
                }.getOrNull()
                if (effect != null) {
                    renderEffect = effect
                }
            }
        }
}
