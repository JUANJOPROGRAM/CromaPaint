// Lienzo donde la pintura se mezcla, con las mismas reglas que wet.js en la web.
// Fresco: el pincel y el lienzo intercambian pintura; el pincel arrastra la de abajo y se va ensuciando.
// Seco: lo de abajo no se mueve; cada pasada añade una capa que deja ver la anterior.
package com.juanjoprogram.cromapaint.paint

import android.graphics.Bitmap
import android.graphics.Rect
import com.juanjoprogram.cromapaint.core.Portion
import com.juanjoprogram.cromapaint.core.glaze
import com.juanjoprogram.cromapaint.core.mix
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val W = 480
private const val H = 360
private const val SHARES = 96
private const val FILMS = 24
private const val COATS = 128
private const val THICKEST = 4f

/** Pintura que carga una cerda, frente a 1 de un punto del lienzo. */
private const val LOADED = 8f
private const val CLEAN = 0.6f

/** Radios del pincel en píxeles del lienzo. */
val BRUSHES = listOf("Fino" to 14, "Medio" to 26, "Ancho" to 42)

/** Pintura que se intercambia en fresco y grosor de cada pasada en seco. */
class Pressure(val name: String, val flow: Float, val coat: Float)

val PRESSURES = listOf(Pressure("Suave", 0.05f, 0.1f), Pressure("Media", 0.13f, 0.25f), Pressure("Fuerte", 0.34f, 0.7f))

/** Lo que hay alrededor de un punto. [share]: qué parte es la pintura de encima. */
class CanvasSpot(val color: Int, val film: Float, val share: Float, val coat: Float, val onBase: Boolean)

/** Colores de cada situación posible, calculados una vez. */
class WetTables(val wet: IntArray, val onWhite: IntArray, val onBase: IntArray)

private fun argb(hex: String): Int = android.graphics.Color.parseColor(hex)

fun wetTables(under: String, over: String, white: String): WetTables {
    val wet = IntArray(FILMS * SHARES) { n ->
        val f = (n % SHARES) / (SHARES - 1.0)
        // Una capa fina sobre blanco se mezcla con él: si no, saldría fosforescente.
        val empty = 1 - (n / SHARES) / (FILMS - 1.0)
        val thin = empty * empty
        argb(mix(listOf(Portion(white, thin), Portion(under, (1 - thin) * (1 - f)), Portion(over, (1 - thin) * f))))
    }
    fun thick(k: Int) = (k / (COATS - 1.0)).let { it * it * THICKEST }
    return WetTables(
        wet,
        IntArray(COATS) { k -> exp(-3 * thick(k)).let { argb(mix(listOf(Portion(white, it), Portion(over, 1 - it)))) } },
        IntArray(COATS) { k -> argb(glaze(under, over, thick(k))) },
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
            data[y * size + x] = min((1 - d * d) * 1.6f, 1f) * (0.25f + 1.1f * hair * hair)
        }
    }
}

class WetCanvas {
    val width = W
    val height = H
    val bitmap: Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    private val stamps = BRUSHES.map { Stamp(it.second) }
    private val pixels = IntArray(W * H)
    private var tables: WetTables? = null

    private val film = FloatArray(W * H)
    private val share = FloatArray(W * H)
    private val coat = FloatArray(W * H)
    private val before = FloatArray(W * H)
    private val pass = FloatArray(W * H)

    private var stamp = stamps[1]
    private var press = PRESSURES[1]
    private var clean = false
    private var dipped = true
    private var held = FloatArray(0)
    private var mine = FloatArray(0)

    /** Fresco o seco. Cambiarlo empieza un lienzo nuevo. */
    var wet = true
        set(value) {
            if (field == value) return
            field = value
            clear()
            sample(0, 1, 1, false)
        }

    // El color de abajo ocupa el centro, con el borde algo irregular.
    private val covered = BooleanArray(W * H) { i ->
        val x = i % W
        val y = i / W
        val wobbleX = 4 * sin(y / 17f) + 2 * sin(y / 5f)
        val wobbleY = 4 * sin(x / 23f) + 2 * sin(x / 7f)
        abs(x - W / 2) < W * 0.33f + wobbleX && abs(y - H / 2) < H * 0.33f + wobbleY
    }

    init {
        clear()
        sample(0, 1, 1, false)
    }

    fun use(next: WetTables) {
        tables = next
        paint(Rect(0, 0, W, H))
    }

    fun clear() {
        for (i in film.indices) film[i] = if (covered[i]) 1f else 0f
        share.fill(0f)
        coat.fill(0f)
        paint(Rect(0, 0, W, H))
    }

    /** Empieza una pasada. [clean]: pincel sin pintura, solo mezcla lo que hay (en fresco). */
    fun begin(brush: Int, pressure: Int, clean: Boolean) {
        stamp = stamps[brush]
        press = PRESSURES[pressure]
        this.clean = clean && wet
        dipped = !this.clean
        held = FloatArray(stamp.data.size) { if (this.clean) 0f else LOADED }
        mine = FloatArray(stamp.data.size) { if (this.clean) 0f else 1f }
        coat.copyInto(before)
        pass.fill(0f)
    }

    /** Toque suelto. */
    fun dab(x: Float, y: Float, force: Float = 1f) = paint(touch(x, y, force))

    /** Pinta un tramo y solo actualiza la zona tocada. */
    fun stroke(x0: Float, y0: Float, x1: Float, y1: Float, force: Float = 1f) {
        val count = max(1, (hypot(x1 - x0, y1 - y0) / (stamp.radius / 5f)).roundToInt())
        val dirty = Rect()
        for (k in 1..count) {
            val f = k.toFloat() / count
            dirty.union(touch(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, force))
        }
        paint(dirty)
    }

    /** Pincelada de muestra: cruza del blanco al color de abajo. */
    fun sample(offset: Int, brush: Int, pressure: Int, clean: Boolean) {
        begin(brush, pressure, clean)
        var px = 0f
        var py = 0f
        for (i in 0..40) {
            val f = i / 40f
            val x = 40 + 400 * f
            val y = H * 0.62f + offset - 90 * f + 22 * sin(f * 7)
            if (i > 0) stroke(px, py, x, y)
            px = x
            py = y
        }
    }

    private fun touch(cx: Float, cy: Float, force: Float): Rect {
        val s = stamp
        val left = cx.roundToInt() - s.radius
        val top = cy.roundToInt() - s.radius
        val area = Rect(max(left, 0), max(top, 0), min(left + s.size, W), min(top + s.size, H))
        if (area.left >= area.right || area.top >= area.bottom) return Rect()
        val capacity = if (clean) CLEAN else LOADED
        if (!dipped) {
            // El pincel limpio se empapa donde se apoya: así reparte la pintura sin llevársela.
            dipped = true
            for (y in area.top until area.bottom) for (x in area.left until area.right) {
                val c = (y - top) * s.size + (x - left)
                held[c] = capacity * film[y * W + x]
                mine[c] = share[y * W + x]
            }
        }
        val flow = press.flow * force
        for (y in area.top until area.bottom) {
            for (x in area.left until area.right) {
                val c = (y - top) * s.size + (x - left)
                val d = s.data[c]
                if (d == 0f) continue
                val i = y * W + x
                if (!wet) {
                    pass[i] += min(d * 0.16f, 1f) * (1 - pass[i])
                    coat[i] = min(max(coat[i], before[i] + pass[i] * press.coat * force), THICKEST)
                    continue
                }
                val a = min(d * flow, 0.9f)
                val taken = a * film[i]
                val given = a * held[c] / capacity
                val stays = film[i] - taken
                val keeps = held[c] - given
                val was = share[i]
                if (stays + given > 1e-6f) share[i] = (stays * was + given * mine[c]) / (stays + given)
                if (keeps + taken > 1e-6f) mine[c] = (keeps * mine[c] + taken * was) / (keeps + taken)
                film[i] = min(stays + given, 1f)
                held[c] = keeps + taken
                if (!clean) {
                    // El pincel sigue soltando pintura de su interior.
                    val fresh = 0.01f * capacity
                    mine[c] = (held[c] * mine[c] + fresh) / (held[c] + fresh)
                    held[c] = min(held[c] + fresh, capacity)
                }
            }
        }
        return area
    }

    private fun colorAt(t: WetTables, i: Int): Int = if (wet) {
        t.wet[(film[i] * (FILMS - 1)).roundToInt() * SHARES + (share[i].coerceIn(0f, 1f) * (SHARES - 1)).roundToInt()]
    } else {
        (if (covered[i]) t.onBase else t.onWhite)[(sqrt(coat[i] / THICKEST) * (COATS - 1)).roundToInt()]
    }

    private fun paint(area: Rect) {
        val t = tables ?: return
        if (area.isEmpty) return
        for (y in area.top until area.bottom) for (x in area.left until area.right) pixels[y * W + x] = colorAt(t, y * W + x)
        bitmap.setPixels(pixels, area.top * W + area.left, W, area.left, area.top, area.width(), area.height())
    }

    fun look(cx: Float, cy: Float): CanvasSpot? {
        val t = tables ?: return null
        val area = Rect(max(cx.roundToInt() - 6, 0), max(cy.roundToInt() - 6, 0), min(cx.roundToInt() + 7, W), min(cy.roundToInt() + 7, H))
        if (area.left >= area.right || area.top >= area.bottom) return null
        var r = 0
        var g = 0
        var b = 0
        var films = 0f
        var shares = 0f
        var coats = 0f
        var base = 0
        for (y in area.top until area.bottom) for (x in area.left until area.right) {
            val i = y * W + x
            val c = colorAt(t, i)
            r += (c shr 16) and 255
            g += (c shr 8) and 255
            b += c and 255
            films += film[i]
            shares += share[i] * film[i]
            coats += coat[i]
            if (covered[i]) base++
        }
        val n = area.width() * area.height()
        return CanvasSpot(
            android.graphics.Color.rgb(r / n, g / n, b / n),
            films / n, if (films > 0f) shares / films else 0f, coats / n, base * 2 > n,
        )
    }
}
