package com.juanjoprogram.cromapaint.ui.glass

import com.juanjoprogram.cromapaint.ui.Ui
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt

/**
 * Nivel del cristal para todo lo que haya debajo: 0 muy opaco, 50 equilibrado, 100 muy translúcido.
 * Se cambia con CompositionLocalProvider(LocalGlassClarity provides nivel) { ... }
 */
val LocalGlassClarity = compositionLocalOf { 50f }

/** Ajustes del cristal en un nivel. [blur] en dp; [tone] es la claridad del velo: 0 negro, 1 blanco. */
data class GlassMaterial(val blur: Float, val veil: Float, val dim: Float, val power: Float, val tone: Float) {
    companion object {
        // Tres puntos de referencia; entre ellos se pasa de forma continua.
        private val Opaque = GlassMaterial(blur = 14f, veil = 0.88f, dim = 0.72f, power = 0.6f, tone = 0.27f)
        private val Balanced = GlassMaterial(blur = 3f, veil = 0.17f, dim = 0.62f, power = 1f, tone = 0.27f)
        // El más translúcido lleva un velo blanco suave, medido en el cristal de iOS.
        private val Clear = GlassMaterial(blur = 0.5f, veil = 0.15f, dim = 0.57f, power = 1.1f, tone = 1f)

        // En claro el velo es blanco y no se apaga nada; desenfoque y fuerza, los mismos.
        private val LightOpaque = Opaque.copy(veil = 0.90f, tone = 0.98f, dim = 0f)
        private val LightBalanced = Balanced.copy(veil = 0.58f, tone = 1f, dim = 0f)
        private val LightClear = Clear.copy(veil = 0.36f, tone = 1f, dim = 0f)

        fun at(clarity: Float, light: Boolean = Ui.light): GlassMaterial {
            val level = clarity.coerceIn(0f, 100f) / 50f
            val opaque = if (light) LightOpaque else Opaque
            val balanced = if (light) LightBalanced else Balanced
            val clear = if (light) LightClear else Clear
            return if (level < 1f) mix(opaque, balanced, level) else mix(balanced, clear, level - 1f)
        }

        /** Sin lente hace falta algo más de velo para que se lea. */
        internal fun fallbackVeil(material: GlassMaterial) = (0.4f + 0.6f * material.veil).coerceAtMost(0.95f)

        private fun mix(a: GlassMaterial, b: GlassMaterial, f: Float) = GlassMaterial(
            blur = lerp(a.blur, b.blur, f),
            veil = lerp(a.veil, b.veil, f),
            dim = lerp(a.dim, b.dim, f),
            power = lerp(a.power, b.power, f),
            tone = lerp(a.tone, b.tone, f),
        )
    }
}

/** Copia viva de lo que hay detrás del cristal. */
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** En el contenido que se verá a través. El cristal debe ser su hermano, nunca su hijo. */
fun Modifier.glassSource(backdrop: GlassBackdrop): Modifier = this
    .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
    .drawWithContent {
        // Antes de Android 12 no hay desenfoque: no hace falta la copia.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            drawContent()
        } else {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
        }
    }

private const val PANEL_SHADER = """
uniform shader content;
uniform float2 extent;
uniform float radius;
uniform float edge;
uniform float bend;
uniform float dp;
uniform float dim;
uniform float veil;
uniform float veilTone;

// xy: hacia fuera; z: distancia al borde, negativa dentro.
float3 rounded(float2 q) {
    float2 a = abs(q) - (extent - radius);
    float2 side = float2(q.x < 0.0 ? -1.0 : 1.0, q.y < 0.0 ? -1.0 : 1.0);
    if (a.x > 0.0 && a.y > 0.0) {
        float len = max(length(a), 0.001);
        return float3(a / len * side, len - radius);
    }
    if (a.x > a.y) return float3(side.x, 0.0, a.x - radius);
    return float3(0.0, side.y, a.y - radius);
}

// Tonos del rojo al violeta, cada uno desviado un poco más que el anterior.
half3 refracted(float2 p, float2 normal, float push, float spread) {
    if (push * spread < 0.4) return content.eval(p - normal * push).rgb;
    half3 sum = half3(0.0);
    half3 total = half3(0.0);
    for (int i = 0; i < 14; i++) {
        float f = (float(i) + 0.5) / 14.0;
        half3 light = content.eval(p - normal * push * (1.0 + spread * (f * 2.0 - 1.0))).rgb;
        half3 tone = half3(max(1.0 - 2.0 * f, 0.0), 1.0 - abs(2.0 * f - 1.0), max(2.0 * f - 1.0, 0.0));
        sum += light * tone;
        total += tone;
    }
    return sum / total;
}

half4 main(float2 p) {
    float3 shape = rounded(p - extent);
    float t = clamp(1.0 + shape.z / edge, 0.0, 1.0);
    half3 color = refracted(p, shape.xy, bend * (1.0 - sqrt(1.0 - t * t)), 0.30);
    half grey = dot(color, half3(0.299, 0.587, 0.114));
    color = mix(half3(grey), color, 1.35);
    // Lo oscuro se ve casi tal cual; lo muy claro se apaga para que se lea lo de encima.
    color *= 1.0 - dim * grey;
    color = mix(color, half3(veilTone, veilTone, veilTone + 0.02), veil);
    float light = abs(dot(shape.xy, normalize(float2(-0.55, -0.84))));
    color += half3(smoothstep(-1.1 * dp, -0.2 * dp, shape.z) * (0.05 + 0.20 * light * light * light));
    return half4(clamp(color, 0.0, 1.0), 1.0);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class PanelShader {
    private val shader = RuntimeShader(PANEL_SHADER)
    private var key: List<Any>? = null
    private var effect: RenderEffect? = null

    /** El mismo mientras no cambien las medidas: así Android no recalcula el cristal si nada se mueve. */
    fun effect(size: Size, radius: Float, material: GlassMaterial, dp: Float): RenderEffect {
        val next = listOf(size, radius, material, dp)
        effect?.let { if (next == key) return it }
        key = next
        shader.setFloatUniform("extent", size.width / 2, size.height / 2)
        shader.setFloatUniform("radius", radius)
        // Más ancha que el radio, la lente se partiría en las diagonales.
        shader.setFloatUniform("edge", (22 * dp).coerceAtMost(radius))
        shader.setFloatUniform("bend", 44 * dp * material.power)
        shader.setFloatUniform("dp", dp)
        shader.setFloatUniform("dim", material.dim)
        shader.setFloatUniform("veil", material.veil)
        shader.setFloatUniform("veilTone", material.tone)
        val blur = material.blur * dp
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader, "content"),
            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP),
        ).also { effect = it }
    }
}

/**
 * Cristal líquido como fondo de cualquier control. [behind] es el color de fondo de la pantalla.
 * Android 13+: lente completa. 12: solo desenfoque. Anteriores: fondo casi opaco.
 */
@Composable
fun Modifier.liquidGlass(
    backdrop: GlassBackdrop,
    cornerRadius: Dp,
    behind: Color,
    fallback: Color = Ui.glassFallback,
    clarity: Float = LocalGlassClarity.current,
): Modifier {
    val glass = rememberGraphicsLayer()
    val shader = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) PanelShader() else null }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val material = remember(clarity, Ui.light) { GlassMaterial.at(clarity) }
    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(RoundedCornerShape(cornerRadius))
        .drawBehind {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                // Los paneles con mucho texto (nivel bajo) van opacos del todo.
                drawRect(fallback.copy(alpha = if (clarity < 20f) 1f else 0.96f))
                return@drawBehind
            }
            val lens = shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            glass.renderEffect = if (lens) {
                val radius = cornerRadius.toPx().coerceIn(1f, (size.minDimension / 2).coerceAtLeast(1f))
                shader.effect(size, radius, material, 1.dp.toPx())
            } else {
                (6 + material.blur).dp.toPx().let { RenderEffect.createBlurEffect(it, it, Shader.TileMode.CLAMP) }
            }.asComposeRenderEffect()
            glass.clip = true
            glass.record(size = IntSize(size.width.roundToInt(), size.height.roundToInt())) {
                drawRect(behind)
                translate(backdrop.origin.x - origin.x, backdrop.origin.y - origin.y) { drawLayer(backdrop.layer) }
            }
            drawLayer(glass)
            if (!lens) drawRect(fallback.copy(alpha = GlassMaterial.fallbackVeil(material)))
        }
}
