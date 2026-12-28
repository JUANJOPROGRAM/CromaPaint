// Lienzo de dos capas (como la web): cada píxel guarda cuánta pintura de encima tiene (0..1).
package com.juanjoprogram.cromapaint.paint

import android.graphics.Bitmap
import android.graphics.Rect
import com.juanjoprogram.cromapaint.Pigment
import com.juanjoprogram.cromapaint.core.Portion
import com.juanjoprogram.cromapaint.core.glaze
import com.juanjoprogram.cromapaint.core.mix
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TABLE = 64
private const val W = 480
private const val H = 360

/** Radios del pincel en píxeles del lienzo. */
val BRUSHES = listOf("Fino" to 14, "Medio" to 26, "Ancho" to 42)

/** Colores para cada cantidad de pintura: sobre el blanco y sobre la base. */
class LayerTables(val onWhite: IntArray, val onBase: IntArray)

private fun argb(hex: String): Int = android.graphics.Color.parseColor(hex)

fun layerTables(under: Pigment, over: Pigment, white: String, wet: Boolean): LayerTables {
    fun table(color: (Double) -> String) = IntArray(TABLE) { argb(color(it / (TABLE - 1.0))) }
    return LayerTables(
        // Sobre blanco se mezcla: una capa fina sobre blanco no debe salir fosforescente.
        table { t -> mix(listOf(Portion(white, (1 - t) * (1 - t)), Portion(over.hex, 1 - (1 - t) * (1 - t)))) },
        table { t ->
            if (wet) mix(listOf(Portion(under.hex, 1 - 0.85 * t), Portion(over.hex, 0.85 * t)))
            else glaze(under.hex, over.hex, t * t * 5)
        },
    )
}

/** Huella del pincel: borde suave y cerdas. Siempre la misma para cada tamaño. */
private class Stamp(val radius: Int) {
    val size = radius * 2 + 1
    val data = FloatArray(size * size)

    init {
        var seed = radius * 7919L
        val row = (size + 3) / 4 + 2
        val grain = FloatArray(row * row) {
            seed = (seed * 16807) % 2147483647
            seed / 2147483647f
        }
        fun at(x: Int, y: Int) = grain[y * row + x]
        for (y in 0 until size) for (x in 0 until size) {
            val d = hypot((x - radius).toFloat(), (y - radius).toFloat()) / radius
            if (d >= 1f) continue
            // Ruido suavizado: cerdas sin cuadrícula.
            val i = x / 4
            val j = y / 4
            val u = x / 4f - i
            val v = y / 4f - j
            val hair = (at(i, j) * (1 - u) + at(i + 1, j) * u) * (1 - v) + (at(i, j + 1) * (1 - u) + at(i + 1, j + 1) * u) * v
            data[y * size + x] = min((1 - d * d) * 1.6f, 1f) * (0.15f + 1.1f * hair * hair)
        }
    }
}

class LayerCanvas {
    val width = W
    val height = H
    val bitmap: Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    val amount = FloatArray(W * H)
    private val pixels = IntArray(W * H)
    private var tables: LayerTables? = null
    private val stamps = BRUSHES.map { Stamp(it.second) }

    // El color de abajo ocupa el centro, con el borde algo irregular.
    private val covered = BooleanArray(W * H) { i ->
        val x = i % W
        val y = i / W
        val wobbleX = 4 * sin(y / 17f) + 2 * sin(y / 5f)
        val wobbleY = 4 * sin(x / 23f) + 2 * sin(x / 7f)
        abs(x - W / 2) < W * 0.33f + wobbleX && abs(y - H / 2) < H * 0.33f + wobbleY
    }

    init {
        sample(0, 1)
    }

    fun use(next: LayerTables) {
        tables = next
        paint(Rect(0, 0, W, H))
    }

    fun clear() {
        amount.fill(0f)
        paint(Rect(0, 0, W, H))
    }

    /** Toque suelto. */
    fun dab(x: Float, y: Float, brush: Int, flow: Float = 0.3f) = paint(stamp(x, y, stamps[brush], flow))

    /** Pinta un tramo y solo actualiza la zona tocada. */
    fun stroke(x0: Float, y0: Float, x1: Float, y1: Float, brush: Int, flow: Float = 0.13f) {
        val stamp = stamps[brush]
        val count = max(1, (hypot(x1 - x0, y1 - y0) / (stamp.radius / 5f)).roundToInt())
        val dirty = Rect()
        for (k in 1..count) {
            val f = k.toFloat() / count
            dirty.union(stamp(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, stamp, flow))
        }
        paint(dirty)
    }

    /** Pincelada de muestra: cruza del blanco al color de abajo. */
    fun sample(offset: Int, brush: Int) {
        var px = 0f
        var py = 0f
        for (i in 0..40) {
            val f = i / 40f
            val x = 40 + 400 * f
            val y = H * 0.62f + offset - 90 * f + 22 * sin(f * 7)
            if (i > 0) stroke(px, py, x, y, brush, 0.16f - 0.09f * f)
            px = x
            py = y
        }
    }

    private fun stamp(cx: Float, cy: Float, stamp: Stamp, flow: Float): Rect {
        val left = cx.roundToInt() - stamp.radius
        val top = cy.roundToInt() - stamp.radius
        val area = Rect(max(left, 0), max(top, 0), min(left + stamp.size, W), min(top + stamp.size, H))
        if (area.left >= area.right || area.top >= area.bottom) return Rect()
        for (y in area.top until area.bottom) {
            for (x in area.left until area.right) {
                val a = stamp.data[(y - top) * stamp.size + (x - left)]
                if (a == 0f) continue
                val i = y * W + x
                amount[i] += min(a * flow, 1f) * (1 - amount[i])
            }
        }
        return area
    }

    private fun paint(area: Rect) {
        val t = tables ?: return
        if (area.isEmpty) return
        for (y in area.top until area.bottom) {
            for (x in area.left until area.right) {
                val i = y * W + x
                val k = (amount[i] * (TABLE - 1)).roundToInt()
                pixels[i] = if (covered[i]) t.onBase[k] else t.onWhite[k]
            }
        }
        bitmap.setPixels(pixels, area.top * W + area.left, W, area.left, area.top, area.width(), area.height())
    }
}
