// Taller: de una foto a un dibujo que se pinta en cinco capas y acaba siendo la foto (copia de studio.js).
// El análisis se hace en pequeño; los bordes y los detalles salen de la imagen grande. Píxeles ARGB.
package com.juanjoprogram.cromapaint.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

val PHASES = listOf("base", "color", "sombras", "luces", "detalles")

private val PAPERS = mapOf(
    "lienzo" to intArrayOf(246, 242, 232),
    "hoja" to intArrayOf(253, 253, 251),
    "grueso" to intArrayOf(250, 247, 240),
)

/**
 * Cómo deja la pintura cada técnica. opaque: la base es el color contrario; si no, una capa clara del propio.
 * cover: cuánto tapa cada capa. streak: marcas del pincel. grain: poro del soporte. rim: borde de la aguada.
 */
class Look(val opaque: Boolean, val cover: DoubleArray, val streak: Double, val grain: Double, val rim: Double, val pitch: Double)

val TECHNIQUES: Map<String, Look> = linkedMapOf(
    "oleo" to Look(true, doubleArrayOf(0.95, 0.93, 0.94, 0.97, 1.0), 0.09, 0.03, 0.0, 1.5),
    "acrilico" to Look(true, doubleArrayOf(0.97, 0.96, 0.96, 0.98, 1.0), 0.05, 0.03, 0.0, 1.15),
    "acuarela" to Look(false, doubleArrayOf(0.95, 0.9, 0.88, 0.94, 1.0), 0.0, 0.09, 0.12, 1.0),
    "lapices" to Look(false, doubleArrayOf(0.8, 0.82, 0.86, 0.92, 1.0), 0.12, 0.14, 0.0, 2.1),
    "rotuladores" to Look(false, doubleArrayOf(1.0, 0.97, 0.95, 0.98, 1.0), 0.03, 0.01, 0.0, 0.42),
)

/** Una parte de una receta. [id] solo lo llevan las pinturas de verdad. */
data class Ingredient(val hex: String, val name: String, val parts: Int, val id: String = "")

/** Un trozo del cuadro: tamaño, caja y el punto más metido dentro, donde va su número. */
open class Region {
    var count = 0
    var x = 0
    var y = 0
    var left = 0
    var top = 0
    var right = 0
    var bottom = 0
}

/** Un trozo suelto de un color. */
class Isle(val well: Int) : Region()

/** Un pocillo: su color y la zona de la imagen que se pinta con él. */
class Well(val zone: Int, val of: String) : Region() {
    var hex = ""
    var name = ""
    /** Solo en las sombras: el color y su contrario, lo que da esa mezcla y cuánto se aleja. */
    var formula: List<Ingredient>? = null
    var mixed = ""
    var error = 0.0
}

/**
 * [image] es el cuadro al terminar la capa; [owner] dice de qué pocillo (1, 2...) es cada píxel y 0 no se pinta.
 * [isle] dice de qué trozo señalado es (1, 2...); las motas quedan en 0 y se completan solas.
 */
class Stage(val id: String, val image: IntArray, val owner: ByteArray, val wells: List<Well>, val isle: ByteArray, val isles: List<Isle>)

class Stages(val technique: String, val surface: String, val drawing: IntArray, val phases: List<Stage>)

/** Un color de la paleta. Se completa con la media de su zona en la imagen grande. */
class Zone(var hex: String, var name: String, var lab: DoubleArray, val neutral: Boolean, val complement: String) {
    var rgb = channels(hex)
    var light = 0.0
    var share = 0.0
}

/** Lo que no depende de la técnica: zonas nítidas, versión sin detalle y color medio de cada zona. */
class StudioSource(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    val labels: ByteArray,
    val mid: IntArray,
    val palette: List<Zone>,
    val zones: List<Int>,
    val wheel: Wheel,
    val accentChroma: Double,
)

class Picture(val pixels: IntArray, val width: Int, val height: Int)

private fun argb(r: Int, g: Int, b: Int): Int = (255 shl 24) or (r shl 16) or (g shl 8) or b
private fun red(p: Int) = (p shr 16) and 255
private fun green(p: Int) = (p shr 8) and 255
private fun blue(p: Int) = p and 255
private fun byte(v: Double) = Math.rint(v).toInt().coerceIn(0, 255)
private fun luma(r: Int, g: Int, b: Int) = (0.299 * r + 0.587 * g + 0.114 * b) / 255
private fun luma(p: Int) = luma(red(p), green(p), blue(p))
private fun packed(hex: String) = channels(hex).let { argb(it[0], it[1], it[2]) }
private fun gapOf(p: Int, q: Int) = abs(red(p) - red(q)) + abs(green(p) - green(q)) + abs(blue(p) - blue(q))

/** Reduce una imagen promediando bloques, para que el análisis no dependa de su tamaño. */
fun shrink(pixels: IntArray, width: Int, height: Int, limit: Int): Picture {
    val scale = min(1.0, limit.toDouble() / max(width, height))
    if (scale == 1.0) return Picture(pixels, width, height)
    val w = max(1, jsRound(width * scale))
    val h = max(1, jsRound(height * scale))
    val out = IntArray(w * h)
    for (y in 0 until h) {
        val y0 = y * height / h
        val y1 = max(y0 + 1, (y + 1) * height / h)
        for (x in 0 until w) {
            val x0 = x * width / w
            val x1 = max(x0 + 1, (x + 1) * width / w)
            var r = 0
            var g = 0
            var b = 0
            for (v in y0 until y1) for (u in x0 until x1) {
                val p = pixels[v * width + u]
                r += red(p); g += green(p); b += blue(p)
            }
            val n = ((y1 - y0) * (x1 - x0)).toDouble()
            out[y * w + x] = argb(byte(r / n), byte(g / n), byte(b / n))
        }
    }
    return Picture(out, w, h)
}

/** Cada píxel a su color de la paleta, sin motas sueltas. */
private fun labelZones(soft: FloatArray, width: Int, height: Int, palette: List<Zone>): ByteArray {
    val count = width * height
    var labels = ByteArray(count)
    fun nearest(j: Int, allowed: List<Int>): Int {
        var best = allowed[0]
        var distance = Double.POSITIVE_INFINITY
        for (k in allowed) {
            val d = near(soft, j, palette[k].lab)
            if (d < distance) { distance = d; best = k }
        }
        return best
    }
    val all = palette.indices.toList()
    for (i in 0 until count) labels[i] = nearest(i * 3, all).toByte()
    // Dos pasadas de mayoría 5 x 5: los bordes quedan como un dibujo y no como ruido.
    val votes = IntArray(palette.size)
    repeat(2) {
        val next = ByteArray(count)
        for (y in 0 until height) for (x in 0 until width) {
            votes.fill(0)
            for (v in max(y - 2, 0)..min(y + 2, height - 1)) {
                for (u in max(x - 2, 0)..min(x + 2, width - 1)) votes[labels[v * width + u].toInt()]++
            }
            var best = labels[y * width + x].toInt()
            for (k in votes.indices) if (votes[k] > votes[best]) best = k
            next[y * width + x] = best.toByte()
        }
        labels = next
    }
    val sizes = IntArray(palette.size)
    for (k in labels) sizes[k.toInt()]++
    val kept = all.filter { sizes[it] >= count * 0.005 }
    if (kept.isNotEmpty() && kept.size < all.size) {
        for (i in 0 until count) if (sizes[labels[i].toInt()] < count * 0.005) labels[i] = nearest(i * 3, kept).toByte()
    }
    return labels
}

/** Mide cada trozo de un mapa. */
private fun measure(owner: ByteArray, wells: List<Region>, width: Int, height: Int) {
    val depth = IntArray(owner.size)
    val deep = IntArray(wells.size)
    for (well in wells) { well.left = width; well.top = height }
    var i = 0
    for (y in 0 until height) for (x in 0 until width) {
        val own = owner[i]
        if (own.toInt() != 0) {
            depth[i] = 1 + min(
                if (x > 0 && owner[i - 1] == own) depth[i - 1] else 0,
                if (y > 0 && owner[i - width] == own) depth[i - width] else 0,
            )
        }
        i++
    }
    i = owner.size - 1
    for (y in height - 1 downTo 0) for (x in width - 1 downTo 0) {
        val own = owner[i]
        if (own.toInt() != 0) {
            depth[i] = min(
                depth[i],
                1 + min(
                    if (x < width - 1 && owner[i + 1] == own) depth[i + 1] else 0,
                    if (y < height - 1 && owner[i + width] == own) depth[i + width] else 0,
                ),
            )
            val n = own - 1
            val well = wells[n]
            well.count++
            if (depth[i] > deep[n]) { deep[n] = depth[i]; well.x = x; well.y = y }
            if (x < well.left) well.left = x
            if (x > well.right) well.right = x
            if (y < well.top) well.top = y
            if (y > well.bottom) well.bottom = y
        }
        i--
    }
}

/**
 * Trozos sueltos que hay que pintar de cada color. Las motas no cuentan: se completan solas, porque buscarlas
 * una a una cansa y confunde. Como mucho ocho por color.
 */
private fun findIsles(owner: ByteArray, count: Int, width: Int, height: Int): Pair<ByteArray, List<Isle>> {
    val raw = IntArray(owner.size)
    val stack = IntArray(owner.size)
    class Found(val id: Int, val well: Int, val size: Int)
    val all = ArrayList<Found>()
    for (start in owner.indices) {
        val own = owner[start]
        if (own.toInt() == 0 || raw[start] != 0) continue
        val id = all.size + 1
        var top = 0
        var size = 0
        stack[top++] = start
        raw[start] = id
        fun visit(j: Int) {
            if (j >= 0 && j < owner.size && raw[j] == 0 && owner[j] == own) { raw[j] = id; stack[top++] = j }
        }
        while (top > 0) {
            val i = stack[--top]
            val x = i % width
            size++
            if (x > 0) visit(i - 1)
            if (x < width - 1) visit(i + 1)
            visit(i - width)
            visit(i + width)
        }
        all.add(Found(id, own - 1, size))
    }
    val isles = ArrayList<Isle>()
    val place = IntArray(all.size + 1)
    val byWell = all.groupBy { it.well }
    for (well in 0 until count) {
        byWell[well].orEmpty().sortedByDescending { it.size }.take(8)
            .filterIndexed { n, a -> n == 0 || a.size >= owner.size * 0.0012 }
            .forEach { isles.add(Isle(well)); place[it.id] = isles.size }
    }
    val isle = ByteArray(owner.size) { place[raw[it]].toByte() }
    measure(isle, isles, width, height)
    return isle to isles
}

/** Redondea los bordes: cada píxel de frontera pasa a la zona que manda a su alrededor. */
private fun roundZones(labels: ByteArray, width: Int, height: Int): ByteArray {
    val out = labels.copyOf()
    val votes = IntArray(256)
    for (y in 2 until height - 2) for (x in 2 until width - 2) {
        val i = y * width + x
        val own = labels[i]
        if (labels[i - 1] == own && labels[i + 1] == own && labels[i - width] == own && labels[i + width] == own) continue
        var best = own.toInt() and 255
        for (v in -2..2) for (j in i + v * width - 2 until i + v * width + 3) {
            val k = labels[j].toInt() and 255
            if (++votes[k] > votes[best]) best = k
        }
        for (v in -2..2) for (j in i + v * width - 2 until i + v * width + 3) votes[labels[j].toInt() and 255] = 0
        out[i] = best.toByte()
    }
    return out
}

/** Suaviza la imagen solo en las fronteras de [map], para que al ampliarla no salgan escalones. */
private fun softenEdges(image: IntArray, map: ByteArray, width: Int, height: Int) {
    var near = IntArray(1024)
    var size = 0
    for (y in 1 until height - 1) for (x in 1 until width - 1) {
        val i = y * width + x
        val own = map[i]
        if (map[i - 1] != own || map[i + 1] != own || map[i - width] != own || map[i + width] != own) {
            if (size == near.size) near = near.copyOf(size * 2)
            near[size++] = i
        }
    }
    val fresh = IntArray(size)
    repeat(2) {
        for (n in 0 until size) {
            val i = near[n]
            var color = 0xFF shl 24
            for (shift in intArrayOf(16, 8, 0)) {
                fun c(j: Int) = (image[j] shr shift) and 255
                val sum = c(i) * 4 + (c(i - 1) + c(i + 1) + c(i - width) + c(i + width)) * 2 +
                    c(i - width - 1) + c(i - width + 1) + c(i + width - 1) + c(i + width + 1)
                color = color or (byte(sum / 16.0) shl shift)
            }
            fresh[n] = color
        }
        for (n in 0 until size) image[near[n]] = fresh[n]
    }
}

/** [analysis] es el de la imagen reducida; [full], la grande que se va a pintar. */
fun prepareStudio(analysis: Analysis, full: Picture, wheel: Wheel): StudioSource {
    val width = full.width
    val height = full.height
    val w = analysis.width
    val h = analysis.height
    val count = width * height
    val palette = extractPalette(analysis.soft, 14).map { c ->
        val neutral = hexToLch(c.hex).chroma < NEUTRAL
        Zone(c.hex, describe(c.hex, wheel), c.lab.toDoubleArray(), neutral, if (neutral) wheel.colors[2].hex else wheel.complement(c.hex))
    }
    val small = labelZones(analysis.soft, w, h, palette)
    val bytes = FloatArray(w * h * 3)
    for (i in 0 until w * h) for (c in 0 until 3) bytes[i * 3 + c] = ((analysis.pixels[i] shr (16 - 8 * c)) and 255).toFloat()
    val blurred = soften(bytes, w, h, max(1, jsRound(max(w, h) / 170.0)))

    // Ampliación guiada: cada píxel grande elige entre las zonas vecinas la que más se le parece,
    // y promedia solo dentro de ella. Así el color no se derrama al cruzar un borde.
    var labels = ByteArray(count)
    val mid = IntArray(count)
    val corners = IntArray(4)
    val weights = DoubleArray(4)
    var i = 0
    for (y in 0 until height) {
        val fy = min(max((y + 0.5) * h / height - 0.5, 0.0), h - 1.0)
        val y0 = fy.toInt()
        val y1 = min(y0 + 1, h - 1)
        for (x in 0 until width) {
            val fx = min(max((x + 0.5) * w / width - 0.5, 0.0), w - 1.0)
            val x0 = fx.toInt()
            val x1 = min(x0 + 1, w - 1)
            corners[0] = y0 * w + x0; corners[1] = y0 * w + x1; corners[2] = y1 * w + x0; corners[3] = y1 * w + x1
            var own = small[corners[0]]
            if (small[corners[1]] != own || small[corners[2]] != own || small[corners[3]] != own) {
                var distance = Int.MAX_VALUE
                val p = full.pixels[i]
                for (corner in corners) {
                    val q = palette[small[corner].toInt()].rgb
                    val r = red(p) - q[0]
                    val g = green(p) - q[1]
                    val b = blue(p) - q[2]
                    val far = r * r + g * g + b * b
                    if (far < distance) { distance = far; own = small[corner] }
                }
            }
            labels[i] = own
            i++
        }
    }
    labels = roundZones(labels, width, height)
    i = 0
    for (y in 0 until height) {
        val fy = min(max((y + 0.5) * h / height - 0.5, 0.0), h - 1.0)
        val y0 = fy.toInt()
        val y1 = min(y0 + 1, h - 1)
        val ty = fy - y0
        for (x in 0 until width) {
            val fx = min(max((x + 0.5) * w / width - 0.5, 0.0), w - 1.0)
            val x0 = fx.toInt()
            val x1 = min(x0 + 1, w - 1)
            val tx = fx - x0
            corners[0] = y0 * w + x0; corners[1] = y0 * w + x1; corners[2] = y1 * w + x0; corners[3] = y1 * w + x1
            var own = labels[i]
            // Tras redondear, puede no quedar cerca ningún punto de su zona: vale el más próximo.
            if (corners.all { small[it] != own }) own = small[corners[0]]
            weights[0] = (1 - tx) * (1 - ty); weights[1] = tx * (1 - ty); weights[2] = (1 - tx) * ty; weights[3] = tx * ty
            var sum = 0.0
            var r = 0.0
            var g = 0.0
            var b = 0.0
            for (k in 0 until 4) {
                val corner = corners[k]
                if (small[corner] != own) continue
                val weight = weights[k] + 1e-4
                sum += weight
                r += blurred[corner * 3] * weight
                g += blurred[corner * 3 + 1] * weight
                b += blurred[corner * 3 + 2] * weight
            }
            mid[i] = argb(byte(r / sum), byte(g / sum), byte(b / sum))
            i++
        }
    }
    val sums = Array(palette.size) { LongArray(4) }
    for (n in 0 until count) {
        val s = sums[labels[n].toInt()]
        s[0] += red(mid[n]).toLong(); s[1] += green(mid[n]).toLong(); s[2] += blue(mid[n]).toLong(); s[3]++
    }
    val zones = palette.indices.filter { sums[it][3] > 0 }
    for (k in zones) {
        val c = palette[k]
        c.rgb = IntArray(3) { jsRound(sums[k][it].toDouble() / sums[k][3]) }
        c.hex = bytesToHex(c.rgb[0], c.rgb[1], c.rgb[2])
        c.lab = hexToLab(c.hex)
        c.name = describe(c.hex, wheel)
        c.light = luma(c.rgb[0], c.rgb[1], c.rgb[2])
        c.share = sums[k][3].toDouble() / count
    }
    return StudioSource(width, height, full.pixels, labels, mid, palette, zones, wheel, hexToLch(analysis.accent.hex).chroma)
}

/** Partes del color y de su contrario que más se acercan a una sombra. */
private fun shadeFormula(well: Well, color: Zone, wheel: Wheel) {
    var parts = 0 to 0
    var mixed = ""
    var error = Double.POSITIVE_INFINITY
    for (p in listOf(8 to 1, 6 to 1, 4 to 1, 3 to 1, 2 to 1, 3 to 2, 1 to 1)) {
        val hex = mix(listOf(Portion(color.hex, p.first.toDouble()), Portion(color.complement, p.second.toDouble())))
        val e = difference(hex, well.hex)
        if (e < error) { parts = p; mixed = hex; error = e }
    }
    // Si el contrario no lleva hasta esa sombra, mejor la receta con pinturas reales.
    if (error > 9) return
    well.mixed = mixed
    well.error = error
    well.formula = listOf(
        Ingredient(color.hex, color.name, parts.first),
        Ingredient(color.complement, describe(color.complement, wheel), parts.second),
    )
}

// Ruido de valor, continuo y siempre igual: el poro del papel no debe bailar.
private const val NOISE = 128
private val noise = FloatArray(NOISE * NOISE).also { out ->
    var seed = 7L
    for (i in out.indices) {
        seed = seed * 16807 % 2147483647
        out[i] = (seed / 2147483647.0).toFloat()
    }
}
private val smooth = FloatArray(NOISE * NOISE).also { out ->
    for (y in 0 until NOISE) for (x in 0 until NOISE) {
        var sum = 0.0
        for (v in -2..2) for (u in -2..2) sum += noise[((y + v) and 127) * NOISE + ((x + u) and 127)]
        out[y * NOISE + x] = ((sum / 25 - 0.5) * 3 + 0.5).toFloat()
    }
}

/**
 * Las cinco capas para una técnica y un soporte. [Stages.drawing] es el dibujo de partida.
 * [check] se llama entre capas para poder cancelar.
 */
fun buildStages(studio: StudioSource, technique: String, surface: String, check: () -> Unit = {}): Stages {
    val width = studio.width
    val height = studio.height
    val pixels = studio.pixels
    val labels = studio.labels
    val mid = studio.mid
    val palette = studio.palette
    val zones = studio.zones
    val wheel = studio.wheel
    val count = width * height
    val look = TECHNIQUES.getValue(technique)
    val paper = PAPERS.getValue(surface)
    val unit = max(width, height) / 900.0 // la textura mide lo mismo en cualquier tamaño

    // Marca del pincel, entre -1 y 1, y poro del soporte, entre 0 y 1.
    val pore = ByteArray(count)
    val mark = ByteArray(count)
    val turns = Array(palette.size) { k ->
        val angle = when (technique) {
            "lapices" -> 0.85 + (k % 3) * 0.12
            "rotuladores" -> 0.5
            else -> k * 1.1 + 0.4
        }
        doubleArrayOf(cos(angle), sin(angle))
    }
    val canvasWeave = surface == "lienzo"
    var i = 0
    for (y in 0 until height) {
        val v = y / unit
        for (x in 0 until width) {
            val u = x / unit
            val fiber = if (surface == "grueso") {
                smooth[((v / 1.6).toInt() and 127) * NOISE + ((u / 1.6).toInt() and 127)]
            } else {
                noise[(y and 127) * NOISE + (x and 127)]
            }.toDouble()
            var grain = fiber
            if (canvasWeave) {
                val across = if ((v / 3.7).toInt() and 1 == 1) 1 else -1
                val down = if ((u / 3.7).toInt() and 1 == 1) 1 else -1
                val weave = 0.5 + 0.25 * (sin(u * 1.7) * across + sin(v * 1.7) * down)
                grain = weave * 0.8 + fiber * 0.2
            }
            pore[i] = (min(max(grain, 0.0), 1.0) * 255).toInt().toByte()
            if (look.streak != 0.0) {
                val (cos, sin) = turns[labels[i].toInt()]
                val across = -u * sin + v * cos
                val along = u * cos + v * sin
                mark[i] = (127 * (0.6 * sin(across * look.pitch + 1.6 * sin(along * 0.04)) + 0.4 * sin(across * look.pitch * 0.37 + along * 0.02)))
                    .toInt().toByte()
            }
            i++
        }
    }
    check()
    fun poreAt(n: Int) = (pore[n].toInt() and 255) / 255.0

    // Distancia corta al borde de la zona, para el cerco de la acuarela y las líneas del dibujo.
    val border = ByteArray(count)
    i = 0
    for (y in 0 until height) for (x in 0 until width) {
        val own = labels[i]
        if ((x + 1 < width && labels[i + 1] != own) || (y + 1 < height && labels[i + width] != own)) {
            border[i] = 2
        } else if ((x > 1 && labels[i - 2] != own) || (x + 3 < width && labels[i + 3] != own) ||
            (y > 1 && labels[i - 2 * width] != own) || (y + 3 < height && labels[i + 3 * width] != own)
        ) {
            border[i] = 1
        }
        i++
    }

    val drawing = IntArray(count) { n ->
        // Lo que en la foto es más oscuro que su entorno se dibuja como línea.
        val line = min(max((luma(mid[n]) - luma(pixels[n]) - 0.05) * 5, 0.0), 0.62)
        // La línea de la frontera se reparte entre vecinos para que no salga dentada.
        fun isLine(j: Int) = if (j in 0 until count && border[j].toInt() == 2) 1 else 0
        val soft = isLine(n) * 4 + (isLine(n - 1) + isLine(n + 1) + isLine(n - width) + isLine(n + width)) * 2 +
            isLine(n - width - 1) + isLine(n - width + 1) + isLine(n + width - 1) + isLine(n + width + 1)
        val keep = (1 - max(line, 0.42 * min(soft / 9.0, 1.0))) * (1 - poreAt(n) * 0.05)
        argb(byte(paper[0] * keep), byte(paper[1] * keep), byte(paper[2] * keep))
    }

    var under = drawing
    fun layer(
        id: String,
        belongs: (Int) -> Int,
        paint: (Int, Int) -> Int,
        describeWell: ((Well, Zone) -> Unit)?,
        limit: Int,
    ): Stage {
        check()
        val n = PHASES.indexOf(id)
        val owner = ByteArray(count)
        val found = IntArray(palette.size)
        for (at in 0 until count) {
            val k = belongs(at)
            if (k >= 0) { owner[at] = (k + 1).toByte(); found[k]++ }
        }
        var used = zones.filter { found[it] >= max(count * 0.002, 1.0) }.sortedByDescending { found[it] }.take(limit)
        if (used.isEmpty()) {
            // Imagen casi lisa: se pinta la zona mayor para que la capa no quede vacía.
            used = listOf(zones.reduce { a, b -> if (palette[b].share > palette[a].share) b else a })
            for (at in 0 until count) owner[at] = (labels[at] + 1).toByte()
        }
        // Las zonas demasiado pequeñas se unen a la que más se les parece.
        val place = IntArray(palette.size + 1)
        palette.forEachIndexed { k, c ->
            val home = if (k in used) k else used.reduce { a, b ->
                if (difference(palette[b].hex, c.hex) < difference(palette[a].hex, c.hex)) b else a
            }
            place[k + 1] = used.indexOf(home) + 1
        }
        val image = under.copyOf()
        val sums = Array(used.size) { LongArray(3) }
        val cover = look.cover[n]
        // Cada capa tapa más textura que la anterior; la última apenas la deja ver.
        val strength = doubleArrayOf(1.0, 0.8, 0.6, 0.45, 0.22)[n]
        val last = n == PHASES.lastIndex
        for (at in 0 until count) {
            val own = place[owner[at].toInt()]
            owner[at] = own.toByte()
            if (own == 0 && !last) continue
            val color = paint(labels[at].toInt(), at)
            if (own != 0) {
                val s = sums[own - 1]
                s[0] += red(color).toLong(); s[1] += green(color).toLong(); s[2] += blue(color).toLong()
            }
            val grain = poreAt(at) - 0.5
            val rim = if (border[at].toInt() != 0) look.rim else 0.0
            val gain = 1 + strength * (look.streak * (mark[at] / 127.0) * 0.5 + look.grain * grain - rim)
            val part = if (last) 1.0 else min(1.0, cover - look.grain * grain * strength * 2)
            val below = under[at]
            image[at] = argb(
                byte(red(below) * (1 - part) + red(color) * gain * part),
                byte(green(below) * (1 - part) + green(color) * gain * part),
                byte(blue(below) * (1 - part) + blue(color) * gain * part),
            )
        }
        if (!last) softenEdges(image, owner, width, height)
        val wells = used.map { Well(it, palette[it].name) }
        measure(owner, wells, width, height)
        wells.forEachIndexed { k, well ->
            val size = max(well.count, 1).toDouble()
            val mean = IntArray(3) { min(jsRound(sums[k][it] / size), 255) }
            well.hex = bytesToHex(mean[0], mean[1], mean[2])
            well.name = describe(well.hex, wheel)
            describeWell?.invoke(well, palette[well.zone])
        }
        under = image
        val kept = wells.filter { it.count > 0 }
        val (isle, isles) = findIsles(owner, kept.size, width, height)
        return Stage(id, image, owner, kept, isle, isles)
    }

    val start = IntArray(palette.size) { k ->
        val c = palette[k]
        if (look.opaque) {
            packed(underpaint(Swatch(c.hex, c.lab.toList(), c.share, complement = c.complement)))
        } else {
            val (l, a, b) = c.lab
            packed(labToHex(doubleArrayOf(l + (0.95 - l) * 0.6, a * 0.5, b * 0.5)))
        }
    }
    val flat = IntArray(palette.size) { val c = palette[it].rgb; argb(c[0], c[1], c[2]) }
    fun lightAt(n: Int) = luma(mid[n])

    // Color más cercano de la paleta, con memoria: los detalles repiten mucho los mismos tonos.
    val table = ByteArray(32768)
    fun nearest(p: Int): Int {
        val r = red(p)
        val g = green(p)
        val b = blue(p)
        val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
        if (table[key].toInt() == 0) {
            val exact = linearToLab(hexToLinear(bytesToHex((r and 248) + 4, (g and 248) + 4, (b and 248) + 4)))
            val lab = floatArrayOf(exact[0].toFloat(), exact[1].toFloat(), exact[2].toFloat())
            val best = zones.reduce { a, k -> if (near(lab, 0, palette[k].lab) < near(lab, 0, palette[a].lab)) k else a }
            table[key] = (1 + best).toByte()
        }
        return table[key] - 1
    }

    val phases = listOf(
        layer("base", { labels[it].toInt() }, { k, _ -> start[k] }, null, 14),
        layer("color", { labels[it].toInt() }, { k, _ -> flat[k] }, null, 14),
        layer(
            "sombras",
            { n -> val k = labels[n].toInt(); if (lightAt(n) < palette[k].light - 0.025) k else -1 },
            { _, n -> mid[n] },
            { well, c -> shadeFormula(well, c, wheel) },
            10,
        ),
        layer(
            "luces",
            { n ->
                val k = labels[n].toInt()
                val c = palette[k]
                when {
                    lightAt(n) > c.light + 0.02 -> k
                    // También lo más vivo de la imagen, aunque no sea lo más claro.
                    studio.accentChroma > 0.05 && gapOf(mid[n], flat[k]) > 24 && lightAt(n) >= c.light - 0.025 -> k
                    else -> -1
                }
            },
            { _, n -> mid[n] },
            null,
            10,
        ),
        layer("detalles", { n -> if (gapOf(pixels[n], mid[n]) > 40) nearest(pixels[n]) else -1 }, { _, n -> pixels[n] }, null, 9),
    )
    return Stages(technique, surface, drawing, phases)
}

/** Lleva una receta de pinturas al material elegido. Devuelve lo que se mezcla y una nota. */
fun translateRecipe(items: List<Ingredient>, technique: Technique, water: String): Pair<List<Ingredient>, String> {
    if (technique.opaque || items.none { it.id.isNotEmpty() }) return items to ""
    val plain = items.map { it.copy(name = it.name.substringBefore(' ')) }
    val white = plain.firstOrNull { it.id == "blanco" }
    if (technique.id == "acuarela") {
        return plain.map { if (it === white) it.copy(name = "agua", hex = water) else it } to ""
    }
    val rest = plain.filter { it !== white }
    if (white == null || rest.isEmpty()) return plain to ""
    val soft = white.parts.toDouble() / plain.sumOf { it.parts } > 0.6
    val note = when {
        technique.id == "lapices" -> if (soft) ". Aprieta muy poco: el papel hace de blanco" else ". Deja ver algo de papel"
        else -> if (soft) ". Usa la versión más clara de cada tono" else ". Usa tonos medios"
    }
    return rest to note
}
