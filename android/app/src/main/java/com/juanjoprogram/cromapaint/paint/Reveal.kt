// La foto se pinta a brochazos sobre un lienzo en blanco (copia de reveal.js): cinco pasadas anchas de lado a
// lado. Cada cerda es una línea que usa la foto como color, así que solo se dibuja lo que avanza la brocha.
package com.juanjoprogram.cromapaint.paint

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

const val REVEAL_MS = 1500
private const val ROWS = 5
private const val BRISTLES = 34

private fun ease(t: Float) = if (t < 0.5f) 2 * t * t else 1 - (2 - 2 * t) * (2 - 2 * t) / 2

class Reveal(photo: Bitmap) {
    private val scale = min(1f, 1000f / max(photo.width, photo.height))
    private val w = (photo.width * scale).roundToInt().coerceAtLeast(1)
    private val h = (photo.height * scale).roundToInt().coerceAtLeast(1)
    /** El lienzo que se va pintando. */
    val sheet: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFBFAF5.toInt()) }
    private val canvas = Canvas(sheet)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        shader = BitmapShader(
            if (scale < 1f) Bitmap.createScaledBitmap(photo, w, h, true) else photo,
            Shader.TileMode.CLAMP, Shader.TileMode.CLAMP,
        )
    }
    private val path = Path()
    private val wide = h.toFloat() / ROWS * 1.5f // las pasadas se pisan: al final no queda blanco
    private val tilt = h * 0.05f
    private val lag = FloatArray(ROWS * BRISTLES) { Random.nextFloat().let { it * it } * 0.16f }
    private val thick = FloatArray(ROWS * BRISTLES) { 0.7f + Random.nextFloat() * 0.9f }
    private val sway = FloatArray(ROWS * BRISTLES) { Random.nextFloat() * 6.28f }
    private val done = FloatArray(ROWS * BRISTLES)

    /** Parte hecha, de 0 a 1. Sobrevive a un giro de pantalla. */
    var progress = 0f
        private set
    /** Cambia con cada fotograma: quien dibuja lo lee. */
    var frame by mutableIntStateOf(0)
        private set
    /** Punta del pincel, en píxeles de la foto. */
    var brush by mutableStateOf<Spot?>(null)
        private set

    private var px = 0f
    private var py = 0f

    /** Punto de una cerda: [t] de 0 a 1 a lo ancho, con los extremos fuera del cuadro. */
    private fun point(row: Int, n: Int, t: Float) {
        val go = if (row % 2 == 1) 1 - t else t
        px = (go * 1.3f - 0.15f) * w
        py = (row + 0.5f) / ROWS * h + (n.toFloat() / (BRISTLES - 1) - 0.5f) * wide + (0.5f - go) * tilt * 2 +
            sin(go * 5 + row) * h * 0.012f + sin(go * 9 + sway[row * BRISTLES + n]) * h * 0.003f
    }

    /** Avanza hasta [p], de 0 a 1. */
    fun draw(p: Float) {
        progress = p.coerceIn(0f, 1f)
        var tip: Spot? = null
        for (row in 0 until ROWS) {
            // Cada pasada empieza un poco antes de que acabe la anterior.
            val own = (progress * (ROWS * 0.8f + 0.2f) - row * 0.8f).coerceIn(0f, 1f)
            if (own <= 0f) continue
            for (n in 0 until BRISTLES) {
                val i = row * BRISTLES + n
                val to = if (own >= 1f) 1f else max(ease(own) * 1.05f - lag[i], 0f)
                if (to <= done[i]) continue
                paint.strokeWidth = wide / BRISTLES * 1.7f * thick[i]
                path.rewind()
                point(row, n, done[i])
                path.moveTo(px, py)
                val pieces = ceil((to - done[i]) * 24).toInt().coerceAtLeast(1)
                for (k in 1..pieces) {
                    point(row, n, done[i] + (to - done[i]) * k / pieces)
                    path.lineTo(px, py)
                }
                canvas.drawPath(path, paint)
                done[i] = to
            }
            if (own < 1f) {
                point(row, BRISTLES / 2, ease(own))
                tip = Spot(px / scale, py / scale)
            }
        }
        brush = tip
        frame++
    }
}
