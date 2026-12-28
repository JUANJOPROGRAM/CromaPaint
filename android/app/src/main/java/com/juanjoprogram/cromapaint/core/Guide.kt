// De una imagen a una guía de pintura (copia de guide.js). Los píxeles son ARGB, como Bitmap.getPixels.
package com.juanjoprogram.cromapaint.core

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class Swatch(
    val hex: String,
    val lab: List<Double>,
    val share: Double,
    val name: String = "",
    val neutral: Boolean = false,
    val complement: String = "",
)

/** Armonía detectada: id y lugar del círculo donde empieza. */
data class Harmony(val id: String, val root: Double)

data class GuideStep(val id: String, val title: String, val view: String, val why: String, val how: List<String>)

data class Analysis(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    val lab: FloatArray,
    val soft: FloatArray,
    val palette: List<Swatch>,
    val dominant: Swatch,
    val accent: Swatch,
    val shadow: Swatch,
    val harmony: Harmony,
    val temperature: String,
    val contrast: String,
    val steps: List<GuideStep>,
    val dark: Double,
    val levels: List<Double>,
)

private val linear = DoubleArray(256) { hexToLinear(bytesToHex(it, it, it))[0] }

/** Píxeles a OKLab, tres números por píxel. Lo transparente cuenta como blanco. */
fun toLabPixels(pixels: IntArray): FloatArray {
    val out = FloatArray(pixels.size * 3)
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = (p ushr 24) / 255.0
        fun over(v: Int) = linear[jsRound(v * a + 255 * (1 - a))]
        val lab = linearToLab(doubleArrayOf(over((p shr 16) and 255), over((p shr 8) and 255), over(p and 255)))
        for (c in 0 until 3) out[i * 3 + c] = lab[c].toFloat()
    }
    return out
}

/** Desenfoque de caja separable: quita el detalle para ver manchas. */
fun soften(lab: FloatArray, width: Int, height: Int, radius: Int): FloatArray {
    var source = lab
    for (horizontal in booleanArrayOf(true, false, true, false)) {
        val from = source
        val target = FloatArray(from.size)
        val length = if (horizontal) width else height
        val lines = if (horizontal) height else width
        val stride = (if (horizontal) 1 else width) * 3
        val jump = (if (horizontal) width else 1) * 3
        for (line in 0 until lines) {
            for (c in 0 until 3) {
                val start = line * jump + c
                fun read(i: Int): Double = from[start + min(max(i, 0), length - 1) * stride].toDouble()
                var sum = 0.0
                for (i in -radius..radius) sum += read(i)
                for (i in 0 until length) {
                    target[start + i * stride] = (sum / (2 * radius + 1)).toFloat()
                    sum += read(i + radius + 1) - read(i - radius)
                }
            }
        }
        source = target
    }
    return source
}

internal fun near(lab: FloatArray, j: Int, center: DoubleArray): Double {
    val x = lab[j] - center[0]
    val y = lab[j + 1] - center[1]
    val z = lab[j + 2] - center[2]
    // El tono pesa más que la claridad: una casa naranja no debe fundirse con su tejado rojo.
    return x * x + 4 * (y * y + z * z)
}

/** Colores principales, de más a menos superficie. Siempre da lo mismo con la misma imagen. */
fun extractPalette(lab: FloatArray, count: Int = 9): List<Swatch> {
    val pixels = lab.size / 3
    val every = max(1, pixels / 12000)
    val sample = IntArray((pixels + every - 1) / every) { it * every * 3 }
    val mean = DoubleArray(3) { c -> sample.fold(0.0) { sum, j -> sum + lab[j + c] } / sample.size }
    // Primer centro, el más cercano a la media; los demás, el más alejado de los que ya hay.
    var centers = mutableListOf(mean)
    val closest = DoubleArray(sample.size) { near(lab, sample[it], mean) }
    while (centers.size < count) {
        var far = 0
        for (i in closest.indices) if (closest[i] > closest[far]) far = i
        if (closest[far] < 0.0009) break
        val next = DoubleArray(3) { lab[sample[far] + it].toDouble() }
        centers.add(next)
        for (i in sample.indices) closest[i] = min(closest[i], near(lab, sample[i], next))
    }
    var sizes = IntArray(0)
    for (round in 0 until 16) {
        val sums = Array(centers.size) { DoubleArray(4) }
        for (j in sample) {
            var best = 0
            var distance = Double.POSITIVE_INFINITY
            for (k in centers.indices) {
                val d = near(lab, j, centers[k])
                if (d < distance) { distance = d; best = k }
            }
            val s = sums[best]
            s[0] += lab[j].toDouble(); s[1] += lab[j + 1].toDouble(); s[2] += lab[j + 2].toDouble(); s[3] += 1.0
        }
        centers = centers.mapIndexed { k, center ->
            if (sums[k][3] != 0.0) DoubleArray(3) { c -> sums[k][c] / sums[k][3] } else center
        }.toMutableList()
        sizes = IntArray(sums.size) { sums[it][3].toInt() }
    }
    // Dos manchas casi iguales son una sola mezcla.
    val merged = mutableListOf<Pair<DoubleArray, Double>>()
    centers.mapIndexed { k, center -> center to sizes[k].toDouble() / sample.size }
        .filter { it.second > 0.004 }
        .sortedByDescending { it.second }
        .forEach { c ->
            val twin = merged.indexOfFirst { labDistance(it.first, c.first) < 5 }
            if (twin >= 0) merged[twin] = merged[twin].first to merged[twin].second + c.second else merged.add(c)
        }
    return merged.map { (center, share) -> Swatch(labToHex(center), center.toList(), share) }
}

/** Qué armonía explica mejor los colores vivos de una paleta. */
fun detectHarmony(palette: List<Swatch>, wheel: Wheel, harmonies: List<HarmonyRule>): Harmony {
    class Vivid(val pos: Double, val weight: Double, val chroma: Double)
    val vivid = palette.map {
        val chroma = hexToLch(it.hex).chroma
        Vivid(wheel.position(it.hex), it.share * min(chroma, 0.2), chroma)
    }.filter { it.chroma > 0.035 }
    val total = vivid.fold(0.0) { sum, c -> sum + c.weight }
    if (total < 0.012) return Harmony("neutra", 0.0)
    var bestCost = Double.POSITIVE_INFINITY
    var best = Harmony("neutra", 0.0)
    for (rule in harmonies) {
        for (base in vivid) {
            var cost = 0.0
            val used = HashSet<Int>()
            for (c in vivid) {
                val gaps = rule.offsets.map { wheel.gap(c.pos, base.pos + it) }
                var arm = 0
                for (i in gaps.indices) if (gaps[i] < gaps[arm]) arm = i
                if (c.weight / total > 0.05) used.add(arm)
                cost += (c.weight / total) * min(gaps[arm], 3.0)
            }
            // Una armonía con brazos vacíos no es esa armonía; y ante la duda, la más simple.
            cost += (rule.offsets.size - used.size) * 0.8 + rule.offsets.size * 0.12
            if (cost < bestCost) {
                bestCost = cost
                best = Harmony(rule.id, base.pos)
            }
        }
    }
    return best
}

/** Por debajo de esta intensidad el tono no significa nada. */
internal const val NEUTRAL = 0.025

private val placeholder = Regex("\\{(\\w+)\\}")

/** Lee la imagen y prepara todo lo que necesitan los pasos y las vistas. */
fun analyze(pixels: IntArray, width: Int, height: Int, wheel: Wheel, content: Content): Analysis {
    val lab = toLabPixels(pixels)
    val soft = soften(lab, width, height, max(1, jsRound(max(width, height) / 110.0)))
    val palette = extractPalette(soft).map { c ->
        val neutral = hexToLch(c.hex).chroma < NEUTRAL
        c.copy(
            name = describe(c.hex, wheel),
            neutral = neutral,
            complement = if (neutral) wheel.colors[2].hex else wheel.complement(c.hex),
        )
    }
    val lights = FloatArray(lab.size / 3) { soft[it * 3] }.apply { sort() }
    fun at(f: Double): Double = lights[floor((lights.size - 1) * f).toInt()].toDouble()
    val range = at(0.97) - at(0.03)
    fun chroma(c: Swatch) = hexToLch(c.hex).chroma
    // Dos azules de un cielo cuentan juntos: manda la familia, no la mancha suelta.
    fun family(c: Swatch): Double = palette.filter { o ->
        if (c.neutral || o.neutral) c.neutral == o.neutral
        else wheel.gap(wheel.position(c.hex), wheel.position(o.hex)) < 1.2
    }.fold(0.0) { sum, o -> sum + o.share }
    val dominant = palette.reduce { a, b -> if (family(b) > family(a) + 1e-9) b else a }
    // Lo más vivo que ocupa poco.
    fun score(c: Swatch) = chroma(c) * (1 - min(c.share, 0.8))
    val accent = palette.reduce { a, b -> if (score(b) > score(a)) b else a }
    val limit = at(0.4)
    val darks = palette.filter { it.lab[0] <= limit }
    val shadow = darks.ifEmpty { palette }.reduce { a, b -> if (b.share > a.share) b else a }
    var warm = 0.0
    var cold = 0.0
    for (c in palette) {
        val hue = hexToLch(c.hex).hue
        val w = c.share * chroma(c)
        if (hue > 340 || hue < 112) warm += w else cold += w
    }
    val temperature = if (warm > cold * 1.8) "calida" else if (cold > warm * 1.8) "fria" else "equilibrada"
    val contrast = if (range > 0.6) "alto" else if (range > 0.35) "medio" else "bajo"
    val harmony = detectHarmony(palette, wheel, content.harmonies)
    fun opposite(c: Swatch) = wheel.nearest(c.complement).name.lowercase()
    val guide = content.guide
    val words = mutableMapOf(
        "dominante" to dominant.name,
        "complementario" to opposite(dominant),
        "armonia" to guide.harmonyText.getValue(harmony.id),
        "temperatura" to guide.temperatureText.getValue(temperature),
        "contraste" to guide.contrastText.getValue(contrast),
        "sombra" to "la sombra de color ${shadow.name}",
        "sombraComplementario" to opposite(shadow),
        "acento" to accent.name,
        "acentoComplementario" to opposite(accent),
    )
    fun pick(neutral: Boolean, key: String) = (if (neutral) guide.neutralText else guide.colorText).getValue(key)
    words["base"] = pick(dominant.neutral, "base")
    words["oscurecer"] = pick(shadow.neutral, "oscurecer")
    words["vivo"] = pick(accent.neutral, "vivo")
    words["pareja"] = pick(accent.neutral, "pareja")
    // Dos pasadas: las frases elegidas llevan a su vez nombres de colores.
    fun fill(text: String) = placeholder.replace(text) { words[it.groupValues[1]] ?: it.value }
    val steps = guide.steps.map { step -> step.copy(how = step.how.map { fill(fill(it)) }) }
    return Analysis(
        width, height, pixels, lab, soft, palette, dominant, accent, shadow, harmony, temperature, contrast,
        steps, at(0.35), listOf(0.2, 0.45, 0.7, 0.9).map(::at),
    )
}

private fun labColor(lab: DoubleArray): Int {
    val (r, g, b) = channels(labToHex(lab))
    return argb(r, g, b)
}

private fun argb(r: Int, g: Int, b: Int): Int = (255 shl 24) or (r shl 16) or (g shl 8) or b

/** Color de la base bajo una mancha: su opuesto, apagado y algo más claro. */
fun underpaint(color: Swatch): String {
    val (_, a, b) = hexToLab(color.complement)
    val light = min(max(color.lab[0] * 0.75 + 0.2, 0.35), 0.88)
    return labToHex(doubleArrayOf(light, a * 0.6, b * 0.6))
}

/** Píxeles de una vista: original, values, underpaint, masses, shadows, accents. */
fun renderView(analysis: Analysis, view: String): IntArray {
    val pixels = analysis.pixels
    if (view == "original") return pixels.copyOf()
    val lab = analysis.lab
    val soft = analysis.soft
    val palette = analysis.palette
    val out = IntArray(pixels.size)
    val greys = listOf(0.24, 0.42, 0.6, 0.78, 0.95).map { labColor(doubleArrayOf(it, 0.0, 0.0)) }
    val centers = palette.map { it.lab.toDoubleArray() }
    val flat = centers.map { labColor(it) }
    val under = palette.map { labColor(hexToLab(underpaint(it))) }
    val accentLch = hexToLch(analysis.accent.hex)
    for (i in pixels.indices) {
        val j = i * 3
        out[i] = when (view) {
            "values" -> {
                var level = 0
                while (level < 4 && soft[j] > analysis.levels[level]) level++
                greys[level]
            }
            "masses", "underpaint" -> {
                var best = 0
                var distance = Double.POSITIVE_INFINITY
                for (k in centers.indices) {
                    val d = near(soft, j, centers[k])
                    if (d < distance) { distance = d; best = k }
                }
                (if (view == "masses") flat else under)[best]
            }
            else -> {
                val keep = if (view == "shadows") {
                    soft[j] <= analysis.dark
                } else {
                    val a = soft[j + 1].toDouble()
                    val b = soft[j + 2].toDouble()
                    val hue = ((atan2(b, a) * 180) / PI + 360) % 360
                    val turn = abs(hue - accentLch.hue)
                    min(turn, 360 - turn) < 28 && hypot(a, b) > accentLch.chroma * 0.6
                }
                // Lo que no toca en este paso queda en gris claro, como un dibujo.
                if (keep) pixels[i] or (255 shl 24) else greyOf(0.72 + lab[j] * 0.22)
            }
        }
    }
    return out
}

private val greyCache = ConcurrentHashMap<Int, Int>()

private fun greyOf(L: Double): Int {
    val key = jsRound(L * 255)
    return greyCache.getOrPut(key) { labColor(doubleArrayOf(key / 255.0, 0.0, 0.0)) }
}
