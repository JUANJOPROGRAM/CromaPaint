// Acerca y mueve el cuadro dentro de su ventana (copia de zoom.js). Solo cambia la transformación de la capa:
// no se redibuja ningún mapa de bits. Medidas en píxeles de pantalla.
package com.juanjoprogram.cromapaint.paint

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max
import kotlin.math.min

const val MAX_ZOOM = 5f

/** Lo que se ve: aumento y desplazamiento. */
class View(val z: Float, val x: Float, val y: Float)

class Zoom {
    var z by mutableFloatStateOf(1f)
        private set
    private var x = 0f
    private var y = 0f
    /** Lo que se está dibujando; va detrás de [z] mientras dura un deslizamiento. */
    var shownZ by mutableFloatStateOf(1f)
        private set
    var shownX by mutableFloatStateOf(0f)
        private set
    var shownY by mutableFloatStateOf(0f)
        private set
    /** Cambia cada vez que se pide un deslizamiento. */
    var glides by mutableIntStateOf(0)
        private set
    var reduce = false

    private var room = 0f
    var width = 0f
        private set
    var height = 0f
        private set

    /** Margen a cada lado del cuadro cuando está entero. */
    val left get() = (room - width) / 2

    val target get() = View(z, x, y)

    fun show(view: View) {
        shownZ = view.z
        shownX = view.x
        shownY = view.y
    }

    /** Medidas de la ventana y del cuadro sin acercar. */
    fun layout(room: Float, width: Float, height: Float) {
        if (room == this.room && width == this.width && height == this.height) return
        this.room = room
        this.width = width
        this.height = height
        if (z > 1f) put(z, x, y) else put(1f, 0f, 0f)
    }

    private fun put(nz: Float, nx: Float, ny: Float, glide: Boolean = false) {
        if (width <= 0f || height <= 0f) return
        var next = nz.coerceIn(1f, MAX_ZOOM)
        if (next < 1.02f) next = 1f
        // Sin huecos: el cuadro llena la ventana, o se centra si aún es más estrecho que ella.
        x = if (width * next <= room) (width - width * next) / 2 else nx.coerceIn(room - width * next - left, -left)
        y = ny.coerceIn(height - height * next, 0f)
        z = next
        if (glide && !reduce) glides++ else show(target)
    }

    /** Acerca dejando quieto el punto de la ventana que hay bajo los dedos. */
    fun at(wx: Float, wy: Float, next: Float, glide: Boolean = false) {
        val f = next.coerceIn(1f, MAX_ZOOM) / z
        val px = wx - left
        put(z * f, px - (px - x) * f, wy - (wy - y) * f, glide)
    }

    fun step(factor: Float) = at(room / 2, height / 2, z * factor, true)

    fun pan(dx: Float, dy: Float) = put(z, x + dx, y + dy)

    fun reset(glide: Boolean = true) = put(1f, 0f, 0f, glide)

    /** Encuadra una caja dada en partes del cuadro, de 0 a 1. */
    fun fit(l: Float, t: Float, r: Float, b: Float) {
        val next = min(room * 0.62f / max((r - l) * width, 1f), height * 0.62f / max((b - t) * height, 1f)).coerceIn(1f, 4f)
        put(next, width / 2 - (l + r) / 2 * width * next, height / 2 - (t + b) / 2 * height * next, true)
    }

    /** ¿Se ve ese punto, dado de 0 a 1? [margin] en píxeles. */
    fun sees(u: Float, v: Float, margin: Float): Boolean {
        val px = u * width * z + x + left
        val py = v * height * z + y
        return px > margin && py > margin && px < room - margin && py < height - margin
    }

    /** De un punto de la ventana a partes del cuadro, según lo que se está viendo. */
    fun u(wx: Float) = (wx - left - shownX) / (width * shownZ)
    fun v(wy: Float) = (wy - shownY) / (height * shownZ)

    /** Y al revés: dónde cae en la ventana un punto del cuadro. */
    fun windowX(u: Float) = left + shownX + u * width * shownZ
    fun windowY(v: Float) = shownY + v * height * shownZ
}
