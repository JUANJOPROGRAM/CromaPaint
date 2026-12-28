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

    private var roomX = 0f
    private var roomY = 0f
    /** Dónde cae el cuadro entero dentro de su ventana: no tiene por qué estar en el centro. */
    var left = 0f
        private set
    var top = 0f
        private set
    var width = 0f
        private set
    var height = 0f
        private set

    val target get() = View(z, x, y)

    /** Lo que tapan los mandos por arriba y por abajo: ahí no se encuadra nada. */
    private var coverTop = 0f
    private var coverBottom = 0f

    fun cover(top: Float, bottom: Float) {
        coverTop = top
        coverBottom = bottom
    }

    fun show(view: View) {
        shownZ = view.z
        shownX = view.x
        shownY = view.y
    }

    /** Medidas de la ventana y sitio del cuadro sin acercar. */
    fun layout(roomX: Float, roomY: Float, left: Float, top: Float, width: Float, height: Float) {
        if (roomX == this.roomX && roomY == this.roomY && left == this.left && top == this.top &&
            width == this.width && height == this.height
        ) return
        this.roomX = roomX
        this.roomY = roomY
        this.left = left
        this.top = top
        this.width = width
        this.height = height
        if (z > 1f) put(z, x, y) else put(1f, 0f, 0f)
    }

    /** Sin huecos: el cuadro llena la ventana, o se centra si aún es más pequeño que ella. */
    private fun settle(free: Float, size: Float, z: Float, room: Float, start: Float): Float {
        val near = -start
        val far = room - size * z - start
        return if (size * z <= room) ((size - size * z) / 2).coerceIn(near, far) else free.coerceIn(far, near)
    }

    private fun put(nz: Float, nx: Float, ny: Float, glide: Boolean = false) {
        if (width <= 0f || height <= 0f) return
        var next = nz.coerceIn(1f, MAX_ZOOM)
        if (next < 1.02f) next = 1f
        x = if (next == 1f) 0f else settle(nx, width, next, roomX, left)
        y = if (next == 1f) 0f else settle(ny, height, next, roomY, top)
        z = next
        if (glide && !reduce) glides++ else show(target)
    }

    /** Acerca dejando quieto el punto de la ventana que hay bajo los dedos. */
    fun at(wx: Float, wy: Float, next: Float, glide: Boolean = false) {
        val f = next.coerceIn(1f, MAX_ZOOM) / z
        val px = wx - left
        val py = wy - top
        put(z * f, px - (px - x) * f, py - (py - y) * f, glide)
    }

    fun step(factor: Float) = at(roomX / 2, roomY / 2, z * factor, true)

    fun pan(dx: Float, dy: Float) = put(z, x + dx, y + dy)

    fun reset(glide: Boolean = true) = put(1f, 0f, 0f, glide)

    /** Encuadra una caja dada en partes del cuadro, de 0 a 1. */
    fun fit(l: Float, t: Float, r: Float, b: Float) {
        val free = roomY - coverTop - coverBottom
        val next = min(roomX * 0.62f / max((r - l) * width, 1f), free * 0.62f / max((b - t) * height, 1f)).coerceIn(1f, 4f)
        put(next, roomX / 2 - left - (l + r) / 2 * width * next, coverTop + free / 2 - top - (t + b) / 2 * height * next, true)
    }

    /** ¿Se ve ese punto, dado de 0 a 1? [margin] en píxeles. */
    fun sees(u: Float, v: Float, margin: Float): Boolean {
        val px = u * width * z + x + left
        val py = v * height * z + y + top
        return px > margin && py > coverTop + margin && px < roomX - margin && py < roomY - coverBottom - margin
    }

    /** De un punto de la ventana a partes del cuadro, según lo que se está viendo. */
    fun u(wx: Float) = (wx - left - shownX) / (width * shownZ)
    fun v(wy: Float) = (wy - top - shownY) / (height * shownZ)

    /** Y al revés: dónde cae en la ventana un punto del cuadro. */
    fun windowX(u: Float) = left + shownX + u * width * shownZ
    fun windowY(v: Float) = top + shownY + v * height * shownZ
}
