// Lienzo que se pinta por capas (copia de painter.js). La pintura ya está calculada: cada pincelada solo
// descubre su trozo componiendo imágenes, así que la mano no recorre píxeles uno a uno.
package com.juanjoprogram.cromapaint.paint

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import com.juanjoprogram.cromapaint.core.Isle
import com.juanjoprogram.cromapaint.core.Region
import com.juanjoprogram.cromapaint.core.Stage
import com.juanjoprogram.cromapaint.core.Stages
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FULL = 0.7 // Con esta parte cubierta, el trozo se completa solo.
private const val CELL = 5 // La cuenta de lo pintado se lleva en una rejilla.

/** Huella de cada útil: grosor, número de cerdas y cuánto cubre una pasada. */
private class Brush(val size: Float, val hairs: Int, val alpha: Float, val soft: Float)

private val TOOLS = mapOf(
    "oleo" to Brush(1f, 15, 0.72f, 0.5f),
    "acrilico" to Brush(1f, 11, 0.85f, 0.7f),
    "acuarela" to Brush(1.15f, 0, 0.5f, 0.5f),
    "lapices" to Brush(0.6f, 9, 0.6f, 0.12f),
    "rotuladores" to Brush(0.75f, 0, 0.95f, 0.95f),
)

class Spot(val x: Float, val y: Float)

/** Una capa y lo que ya se ha pintado de ella. */
class Layer(val stage: Stage, width: Int, height: Int) {
    val done = BooleanArray(stage.wells.size)
    /** Trozos ya pintados, en el orden de [Stage.isles]. */
    val painted = BooleanArray(stage.isles.size)
    internal val across = (width + CELL - 1) / CELL
    internal val down = (height + CELL - 1) / CELL
    internal val cells = ByteArray(across * down)
    internal val total = IntArray(stage.isles.size)
    internal val touched = BooleanArray(cells.size)
    internal val covered = IntArray(stage.isles.size)

    init {
        for (y in 0 until down) for (x in 0 until across) {
            val own = stage.isle[min(y * CELL + 2, height - 1) * width + min(x * CELL + 2, width - 1)]
            cells[y * across + x] = own
            val id = own.toInt() and 255
            if (id > 0) total[id - 1]++
        }
        // Una línea muy fina puede no caer en la rejilla: cuenta por su punto central.
        stage.isles.forEachIndexed { n, isle ->
            if (total[n] == 0) {
                cells[isle.y / CELL * across + isle.x / CELL] = (n + 1).toByte()
                total[n] = 1
            }
        }
    }
}

private class Zone(val bitmap: Bitmap, val left: Int, val top: Int)

private class Job(val n: Int, val zone: Zone, val path: List<Spot>, val marks: FloatArray, val length: Float, val radius: Float, val ms: Int) {
    var start = -1L
    var at = 0
    var last = path[0]
}

class Painter(val width: Int, val height: Int) {
    /** Lo que se ve: el cuadro y el rayado de lo que falta. */
    val work: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val hatch: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(work)
    private val hatching = Canvas(hatch)
    /** Velo claro sobre lo que no toca, con el contorno de lo que sí. */
    val veil: Bitmap by lazy { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }
    private var mask: Bitmap? = null

    var onChange: () -> Unit = {}
    var onZone: (Int) -> Unit = {}
    /** Un trozo del color queda listo. */
    var onIsle: (Int) -> Unit = {}
    /** Dónde va el pincel cuando pinta solo; null al terminar. */
    var onBrush: (Spot?, String) -> Unit = { _, _ -> }

    var stages: Stages? = null
        private set
    var layers: List<Layer> = emptyList()
        private set
    private var at = 0
    private var brush = TOOLS.getValue("oleo")
    private val jobs = mutableListOf<Job>()
    private var marked = -1

    // Solo se guardan las imágenes de la capa que se ve.
    private val images = HashMap<Int, Bitmap>()
    private val zones = HashMap<Int, Zone>()
    private var scratch: Bitmap? = null

    private val radius = max(width, height) * 0.045f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.BLACK
    }
    private val erase = Paint(line).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val inside = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }
    private val fade = Paint(Paint.FILTER_BITMAP_FLAG)
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val out = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    /** Rayas del propio color, para que se vea qué pintura va ahí. */
    private fun stripes(hex: String): Paint {
        val size = max(8, (max(width, height) / 62f).roundToInt())
        val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val g = Canvas(tile)
        g.drawColor(Color.argb(219, 255, 255, 255))
        val own = Color.parseColor(hex)
        val pale = 0.299 * Color.red(own) + 0.587 * Color.green(own) + 0.114 * Color.blue(own) > 185
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (pale) Color.rgb((Color.red(own) * 0.74).roundToInt(), (Color.green(own) * 0.74).roundToInt(), (Color.blue(own) * 0.74).roundToInt()) else own
            strokeWidth = size / 3.2f
        }
        for (o in intArrayOf(-size, 0, size)) g.drawLine(o - size.toFloat(), size * 2f, o + size * 2f, -size.toFloat(), stroke)
        return Paint().apply {
            shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
    }

    val layer: Layer get() = layers[at]
    val complete: Boolean get() = layer.done.all { it }
    val filling: Boolean get() = jobs.isNotEmpty()

    fun load(next: Stages) {
        stop()
        release()
        stages = next
        brush = TOOLS.getValue(next.technique)
        layers = next.phases.map { Layer(it, width, height) }
        at = 0
    }

    /** Suelta las imágenes que no se ven. Se vuelven a hacer si se necesitan. */
    fun release() {
        images.values.forEach { it.recycle() }
        images.clear()
        dropZones()
        scratch?.recycle()
        scratch = null
        mask?.recycle()
        mask = null
    }

    private fun dropZones() {
        zones.values.forEach { it.bitmap.recycle() }
        zones.clear()
    }

    /** Cuadro antes de la capa n; con n = 5, terminado. */
    private fun image(n: Int): Bitmap = images.getOrPut(n) {
        val own = stages!!
        Bitmap.createBitmap(if (n == 0) own.drawing else own.phases[n - 1].image, width, height, Bitmap.Config.ARGB_8888)
    }

    /** La pintura de un pocillo, transparente fuera de su zona. */
    private fun zone(n: Int): Zone = zones.getOrPut(n) { cut(layer.stage.owner, n + 1, layer.stage.wells[n]) }

    /** Recorta de la capa lo que tenga ese número en el mapa, con el borde en degradado. */
    private fun cut(map: ByteArray, id: Int, box: Region): Zone {
        val reach = 2 // la pintura se funde un poco con la de al lado
        val left = max(box.left - reach, 0)
        val top = max(box.top - reach, 0)
        val w = min(box.right + reach, width - 1) - left + 1
        val h = min(box.bottom + reach, height - 1) - top + 1
        val own = id.toByte()
        val part = cover(left, top, w, h) { map[it] == own }
        val image = layer.stage.image
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            var i = (y + top) * width + left
            for (x in 0 until w) {
                val o = y * w + x
                if (part[o] > 0) {
                    val alpha = if (map[i] == own) 255 else (part[o] - 2) * 16
                    // Color sin premultiplicar: de eso se encarga el propio Bitmap.
                    if (alpha > 0) pixels[o] = (image[i] and 0xFFFFFF) or (alpha shl 24)
                }
                i++
            }
        }
        return Zone(Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888), left, top)
    }

    /** De los 25 píxeles que rodean a cada uno, cuántos cumplen. Da bordes suaves en vez de escalones. */
    private inline fun cover(left: Int, top: Int, w: Int, h: Int, test: (Int) -> Boolean): ByteArray {
        val one = ByteArray(w * h)
        val row = ByteArray(w * h)
        val out = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) if (test((y + top) * width + left + x)) one[y * w + x] = 1
        // Fuera de la caja se repite el último píxel: el borde del cuadro no se desvanece.
        for (y in 0 until h) {
            val at = y * w
            var sum = one[at] * 3 + one[at + min(1, w - 1)] + one[at + min(2, w - 1)]
            for (x in 0 until w) {
                row[at + x] = sum.toByte()
                sum += one[at + min(x + 3, w - 1)] - one[at + max(x - 2, 0)]
            }
        }
        for (x in 0 until w) {
            var sum = row[x] * 3 + row[min(1, h - 1) * w + x] + row[min(2, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum.toByte()
                sum += row[min(y + 3, h - 1) * w + x] - row[max(y - 2, 0) * w + x]
            }
        }
        return out
    }

    fun show(index: Int) {
        stop()
        if (at != index) dropZones()
        at = index
        images.keys.filter { it != index }.forEach { images.remove(it)?.recycle() }
        canvas.drawBitmap(image(index), 0f, 0f, null)
        layer.done.forEachIndexed { n, done -> if (done) stamp(n) else forget(n) }
        exact()
        onChange()
    }

    /** El cuadro terminado, entero. */
    fun finish() {
        stop()
        dropZones()
        canvas.drawBitmap(image(layers.size), 0f, 0f, null)
        onChange()
    }

    private fun stamp(n: Int, alpha: Int = 255) {
        val zone = zone(n)
        fade.alpha = alpha
        canvas.drawBitmap(zone.bitmap, zone.left.toFloat(), zone.top.toFloat(), fade)
    }

    private fun forget(n: Int) {
        val layer = layer
        layer.stage.isles.forEachIndexed { k, isle -> if (isle.well == n) { layer.painted[k] = false; layer.covered[k] = 0 } }
        for (i in layer.cells.indices) {
            val id = (layer.cells[i].toInt() and 255) - 1
            if (id >= 0 && layer.stage.isles[id].well == n) layer.touched[i] = false
        }
    }

    /** Trozos de un color que faltan por pintar. */
    fun left(n: Int): List<Isle> =
        if (layer.done.getOrElse(n) { true }) emptyList()
        else layer.stage.isles.filterIndexed { k, isle -> isle.well == n && !layer.painted[k] }

    /** Señala un color: raya sus trozos y apaga lo demás. Se dibuja una vez; después solo se borra. */
    fun mark(n: Int?) {
        hatch.eraseColor(Color.TRANSPARENT)
        marked = -1
        val shape = shade(n)
        if (shape != null) {
            hatching.drawBitmap(shape, 0f, 0f, null)
            hatching.drawRect(0f, 0f, width.toFloat(), height.toFloat(), stripes(layer.stage.wells[n!!].hex))
            marked = n
        }
        onChange()
    }

    /** Pone el velo y devuelve la silueta de lo que falta, o null si no falta nada. */
    private fun shade(n: Int?): Bitmap? {
        veil.eraseColor(Color.TRANSPARENT)
        val missing = if (n == null) emptyList() else left(n)
        if (missing.isEmpty()) return null
        val wanted = BooleanArray(layer.stage.isles.size + 1)
        layer.stage.isles.forEachIndexed { k, isle -> if (isle in missing) wanted[k + 1] = true }
        val isle = layer.stage.isle
        val part = cover(0, 0, width, height) { wanted[isle[it].toInt() and 255] }
        val pixels = IntArray(width * height)
        for (i in pixels.indices) if (part[i] > 6) pixels[i] = (min((part[i] - 6) * 20, 255) shl 24) or 0x141414
        val shape = mask ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { mask = it }
        shape.setPixels(pixels, 0, width, 0, 0, width, height)
        val g = Canvas(veil)
        g.drawColor(Color.argb(168, 236, 236, 236))
        val thick = max(2f, max(width, height) / 420f)
        // Filtrado: los desplazamientos caen entre píxeles.
        for (k in 0 until 8) g.drawBitmap(shape, cos(k * 0.7854f) * thick, sin(k * 0.7854f) * thick, smooth)
        g.drawBitmap(shape, 0f, 0f, out)
        return shape
    }

    fun wellAt(x: Float, y: Float): Int {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        if (xi !in 0 until width || yi !in 0 until height) return -1
        return layer.stage.owner[yi * width + xi] - 1
    }

    private fun pathOf(points: List<Spot>, dx: Float, dy: Float) = Path().apply {
        moveTo(points[0].x + dx, points[0].y + dy)
        for (i in 1 until points.size) lineTo(points[i].x + dx, points[i].y + dy)
        if (points.size == 1) lineTo(points[0].x + dx + 0.01f, points[0].y + dy)
    }

    /** Una pasada de pincel por varios puntos; no se sale de la zona del color. */
    private fun dab(points: List<Spot>, size: Float, zone: Zone) {
        val pad = size + 2
        val left = floor(points.minOf { it.x } - pad).toInt()
        val top = floor(points.minOf { it.y } - pad).toInt()
        val w = ceil(points.maxOf { it.x } + pad).toInt() - left
        val h = ceil(points.maxOf { it.y } + pad).toInt() - top
        var stroke = scratch
        if (stroke == null || stroke.width < w || stroke.height < h) {
            val next = Bitmap.createBitmap(max(w, stroke?.width ?: 1), max(h, stroke?.height ?: 1), Bitmap.Config.ARGB_8888)
            stroke?.recycle()
            stroke = next
            scratch = next
        }
        val g = Canvas(stroke)
        g.clipRect(0, 0, w, h)
        g.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        g.translate(-left.toFloat(), -top.toFloat())
        fun draw(thick: Float, alpha: Float, dx: Float = 0f, dy: Float = 0f) {
            line.strokeWidth = thick
            line.alpha = (alpha * 255).roundToInt()
            g.drawPath(pathOf(points, dx, dy), line)
        }
        draw(size * 1.7f, brush.alpha * brush.soft)
        val first = points.first()
        val end = points.last()
        val long = hypot(end.x - first.x, end.y - first.y).takeIf { it > 0f } ?: 1f
        val nx = -(end.y - first.y) / long
        val ny = (end.x - first.x) / long
        for (k in 0 until brush.hairs) {
            // Cerdas repartidas de lado a lado, unas más cargadas que otras.
            val off = ((k + 0.5f) / brush.hairs * 2 - 1) * size * 0.92f
            val load = sin(k * 2.4f).let { it * it }
            draw(size * 2.1f / brush.hairs, brush.alpha * (0.55f + 0.45f * load), nx * off, ny * off)
        }
        // SRC_IN solo actúa donde cae la imagen: fuera de ella se borra aparte.
        g.save()
        g.clipOutRect(zone.left, zone.top, zone.left + zone.bitmap.width, zone.top + zone.bitmap.height)
        g.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        g.restore()
        g.drawBitmap(zone.bitmap, zone.left.toFloat(), zone.top.toFloat(), inside)
        canvas.drawBitmap(stroke, Rect(0, 0, w, h), Rect(left, top, left + w, top + h), null)
        erase.strokeWidth = size * 1.8f
        hatching.drawPath(pathOf(points, 0f, 0f), erase)
    }

    private fun count(points: List<Spot>, size: Float, n: Int) {
        val layer = layer
        val reach = (size * 0.9f) * (size * 0.9f)
        points.forEachIndexed { s, b ->
            val a = points[max(s - 1, 0)]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val long = (dx * dx + dy * dy).takeIf { it > 0f } ?: 1f
            val x1 = min(layer.across - 1, floor((max(a.x, b.x) + size) / CELL).toInt())
            val y1 = min(layer.down - 1, floor((max(a.y, b.y) + size) / CELL).toInt())
            for (y in max(0, floor((min(a.y, b.y) - size) / CELL).toInt())..y1) {
                for (x in max(0, floor((min(a.x, b.x) - size) / CELL).toInt())..x1) {
                    val i = y * layer.across + x
                    val id = (layer.cells[i].toInt() and 255) - 1
                    if (id < 0 || layer.touched[i] || layer.stage.isles[id].well != n) continue
                    val px = x * CELL + 2 - a.x
                    val py = y * CELL + 2 - a.y
                    val t = ((px * dx + py * dy) / long).coerceIn(0f, 1f)
                    val qx = px - dx * t
                    val qy = py - dy * t
                    if (qx * qx + qy * qy < reach) { layer.touched[i] = true; layer.covered[id]++ }
                }
            }
        }
    }

    /** Pincelada de la mano. [fine]: con el cuadro acercado, el pincel es más fino. */
    fun stroke(points: List<Spot>, n: Int, fine: Float = 1f) {
        val layer = layer
        if (n !in layer.done.indices || layer.done[n] || points.isEmpty()) return
        val size = radius * brush.size * fine
        dab(points, size, zone(n))
        count(points, size, n)
        layer.stage.isles.forEachIndexed { k, isle ->
            if (isle.well != n || layer.painted[k] || layer.covered[k] < layer.total[k] * FULL) return@forEachIndexed
            layer.painted[k] = true
            press(cut(layer.stage.isle, k + 1, isle))
            shade(n)
            onIsle(n)
        }
        settle(n)
        onChange()
    }

    /** Deja un trozo exacto y sin rayas. */
    private fun press(zone: Zone) {
        canvas.drawBitmap(zone.bitmap, zone.left.toFloat(), zone.top.toFloat(), null)
        hatching.drawBitmap(zone.bitmap, zone.left.toFloat(), zone.top.toFloat(), out)
    }

    /** Con todos sus trozos listos, el color se da por hecho y se completan las motas. */
    private fun settle(n: Int) {
        val layer = layer
        if (layer.done[n] || left(n).isNotEmpty()) return
        layer.done[n] = true
        stamp(n)
        exact()
        onZone(n)
    }

    /** Con la capa entera pintada se pone la imagen calculada: así las uniones quedan perfectas. */
    private fun exact() {
        if (complete && jobs.isEmpty()) canvas.drawBitmap(image(at + 1), 0f, 0f, null)
    }

    /** Número del trozo señalado en un punto, o 0. */
    fun isleAt(x: Float, y: Float): Int {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        if (xi !in 0 until width || yi !in 0 until height) return 0
        return (layer.stage.isle[yi * width + xi].toInt() and 255)
    }

    /** Pinta solo un trozo. */
    fun fillIsle(id: Int, from: Spot? = null, ms: Int = 620) {
        val layer = layer
        val isle = layer.stage.isles.getOrNull(id - 1) ?: return
        if (layer.painted[id - 1] || layer.done[isle.well]) return
        layer.painted[id - 1] = true
        onIsle(isle.well)
        sweep(isle.well, cut(layer.stage.isle, id, isle), isle, from, ms)
    }

    /** Completa un color entero. Con 0 ms, de golpe. */
    fun fill(n: Int, from: Spot? = null, ms: Int = 900) {
        val layer = layer
        if (n !in layer.done.indices || layer.done[n]) return
        layer.done[n] = true
        onZone(n)
        sweep(n, zone(n), layer.stage.wells[n], from, ms)
    }

    /** Pasadas de pincel en zigzag, que empiezan por el lado de la mano. */
    private fun sweep(n: Int, zone: Zone, box: Region, from: Spot?, ms: Int) {
        if (ms <= 0) {
            press(zone)
            settle(n)
            exact()
            onChange()
            return
        }
        val w = (box.right - box.left).toFloat()
        val h = (box.bottom - box.top).toFloat()
        val size = maxOf(min(w, h) / 5, max(w, h) / 13, 6f)
        val rows = max(2, ceil((h + w * 0.3f) / (size * 1.45f)).toInt())
        val path = ArrayList<Spot>()
        // Pasadas inclinadas, como mueve la mano una persona diestra.
        for (k in 0..rows) {
            val y = box.top + k.toFloat() / rows * (h + w * 0.3f)
            val a = Spot(box.left.toFloat(), y)
            val b = Spot(box.right.toFloat(), y - w * 0.3f)
            if (k % 2 == 1) { path.add(b); path.add(a) } else { path.add(a); path.add(b) }
        }
        if (from != null && from.y > box.top + h / 2) path.reverse()
        var length = 0f
        val marks = FloatArray(path.size) { i ->
            if (i > 0) length += hypot(path[i].x - path[i - 1].x, path[i].y - path[i - 1].y)
            length
        }
        jobs.add(Job(n, zone, path, marks, length, size, ms))
        onChange()
    }

    /** Un fotograma de las zonas que se están pintando solas. [now] en milisegundos. */
    fun tick(now: Long) {
        if (jobs.isEmpty()) return
        val lead = jobs.first()
        val over = ArrayList<Job>()
        for (job in jobs) {
            if (job.start < 0) job.start = now
            val f = min((now - job.start).toFloat() / job.ms, 1f)
            if (f < 0.86f) {
                val t = f / 0.86f
                val goal = job.length * if (t < 0.5f) 2 * t * t else 1 - (2 - 2 * t) * (2 - 2 * t) / 2
                val points = arrayListOf(job.last)
                while (job.at + 1 < job.marks.size && job.marks[job.at + 1] <= goal) points.add(job.path[++job.at])
                val a = job.path[job.at]
                val b = job.path.getOrNull(job.at + 1) ?: a
                val next = job.marks.getOrNull(job.at + 1) ?: (goal + 1)
                val span = next - job.marks[job.at]
                val part = if (span > 0f) (goal - job.marks[job.at]) / span else 0f
                job.last = Spot(a.x + (b.x - a.x) * part, a.y + (b.y - a.y) * part)
                points.add(job.last)
                dab(points, job.radius, job.zone)
                if (job === lead) onBrush(job.last, layer.stage.wells[job.n].hex)
                continue
            }
            // Remate: la zona queda exacta con un fundido corto.
            if (f >= 1f) {
                press(job.zone)
                over.add(job)
            } else {
                fade.alpha = 89
                canvas.drawBitmap(job.zone.bitmap, job.zone.left.toFloat(), job.zone.top.toFloat(), fade)
            }
        }
        jobs.removeAll(over)
        over.forEach { settle(it.n) }
        if (over.isNotEmpty()) exact()
        if (jobs.isEmpty()) onBrush(null, "")
        onChange()
    }

    /** Termina de golpe lo que estuviera pintándose. */
    fun stop() {
        if (jobs.isEmpty()) return
        val pending = jobs.toList()
        jobs.clear()
        for (job in pending) {
            press(job.zone)
            if (left(job.n).isEmpty()) { layer.done[job.n] = true; stamp(job.n) }
        }
        exact()
        onBrush(null, "")
        onChange()
    }

    fun clear() {
        stop()
        layer.done.fill(false)
        show(at)
    }

    fun clearAll() {
        stop()
        layers.forEach { it.done.fill(false) }
    }

    /** Todas las capas hechas. */
    fun completeAll() {
        jobs.clear()
        onBrush(null, "")
        layers.forEach { it.done.fill(true); it.painted.fill(true) }
    }
}
