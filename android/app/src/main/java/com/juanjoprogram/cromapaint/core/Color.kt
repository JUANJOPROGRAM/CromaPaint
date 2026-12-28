// Motor de color de CromaPaint (copia de color.js). Kotlin puro, sin clases de Android.
// Cada color se convierte en una curva de reflectancia y se mezcla con Kubelka-Munk.
package com.juanjoprogram.cromapaint.core

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

const val SAMPLES = 31 // 400, 410 ... 700 nm

data class Paint(
    val id: String,
    val name: String,
    val hex: String,
    val strength: Double = 1.0,
    val basic: Boolean = false,
    val note: String = "",
)

data class Portion(val hex: String, val parts: Double, val strength: Double = 1.0)

data class WheelColor(
    val id: String,
    val name: String,
    val hex: String,
    val kind: String = "",
    val temp: String = "",
    val made: String = "",
)

data class Lch(val light: Double, val chroma: Double, val hue: Double)

data class Recipe(val items: List<Pair<Paint, Int>>, val hex: String, val error: Double)

private val D65 = doubleArrayOf(
    82.75, 91.49, 93.43, 86.68, 104.86, 117.01, 117.81, 114.86, 115.92, 108.81, 109.35, 107.8,
    104.79, 107.69, 104.41, 104.05, 100.0, 96.33, 95.79, 88.69, 90.01, 89.6, 87.7, 83.29, 83.7, 80.03, 80.21,
    82.28, 78.28, 69.72, 71.61,
)
private val WHITE = doubleArrayOf(0.4124564 + 0.3575761 + 0.1804375, 1.0, 0.0193339 + 0.119192 + 0.9503041)
private val XYZ_TO_RGB = arrayOf(
    doubleArrayOf(3.2404542, -1.5371385, -0.4985314),
    doubleArrayOf(-0.969266, 1.8760108, 0.041556),
    doubleArrayOf(0.0556434, -0.2040259, 1.0572252),
)

private fun lobe(x: Double, center: Double, left: Double, right: Double): Double =
    exp(-0.5 * ((x - center) / (if (x < center) left else right)).pow(2))

/** Matriz 3 x SAMPLES de reflectancia a RGB lineal. El blanco perfecto da 1, 1, 1. */
private val TO_RGB: Array<DoubleArray> = run {
    // Aproximación analítica del observador CIE 1931 (Wyman, Sloan y Shirley, 2013).
    val rows = Array(3) { DoubleArray(SAMPLES) }
    for (i in 0 until SAMPLES) {
        val nm = 400.0 + i * 10
        rows[0][i] = D65[i] * (1.056 * lobe(nm, 599.8, 37.9, 31.0) + 0.362 * lobe(nm, 442.0, 16.0, 26.7) - 0.065 * lobe(nm, 501.1, 20.4, 26.2))
        rows[1][i] = D65[i] * (0.821 * lobe(nm, 568.8, 46.9, 40.5) + 0.286 * lobe(nm, 530.9, 16.3, 31.1))
        rows[2][i] = D65[i] * (1.217 * lobe(nm, 437.0, 11.8, 36.0) + 0.681 * lobe(nm, 459.0, 26.0, 13.8))
    }
    rows.forEachIndexed { c, row ->
        val total = row.sum()
        for (i in row.indices) row[i] = (row[i] / total) * WHITE[c]
    }
    Array(3) { r ->
        val m = XYZ_TO_RGB[r]
        DoubleArray(SAMPLES) { i -> m[0] * rows[0][i] + m[1] * rows[1][i] + m[2] * rows[2][i] }
    }
}

/** Igual que Math.round de JS: el .5 va hacia +infinito. */
internal fun jsRound(v: Double): Int = floor(v + 0.5).toInt()

private fun clamp(v: Double, lo: Double = 0.0, hi: Double = 1.0): Double = min(max(v, lo), hi)
private fun toLinear(v: Double): Double = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
private fun toGamma(v: Double): Double = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055

internal fun channels(hex: String): IntArray = IntArray(3) { hex.substring(1 + it * 2, 3 + it * 2).toInt(16) }

/** '#rrggbb' a RGB lineal 0..1. */
fun hexToLinear(hex: String): DoubleArray {
    val c = channels(hex)
    return DoubleArray(3) { toLinear(c[it] / 255.0) }
}

fun bytesToHex(r: Int, g: Int, b: Int): String =
    "#" + intArrayOf(r, g, b).joinToString("") { it.toString(16).padStart(2, '0') }

fun linearToHex(rgb: DoubleArray): String {
    val c = IntArray(3) { jsRound(clamp(toGamma(clamp(rgb[it]))) * 255) }
    return bytesToHex(c[0], c[1], c[2])
}

private fun luminance(rgb: DoubleArray): Double = 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]

// ---------------------------------------------------------------- OKLab

fun linearToLab(rgb: DoubleArray): DoubleArray {
    val (r, g, b) = rgb
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    return doubleArrayOf(
        0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
        1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
        0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
    )
}

fun labToLinear(lab: DoubleArray): DoubleArray {
    val (L, a, b) = lab
    val l = (L + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val m = (L - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val s = (L - 0.0894841775 * a - 1.291485548 * b).pow(3)
    return doubleArrayOf(
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
        -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
    )
}

fun hexToLab(hex: String): DoubleArray = linearToLab(hexToLinear(hex))
fun labToHex(lab: DoubleArray): String = linearToHex(labToLinear(lab))

fun labDistance(p: DoubleArray, q: DoubleArray): Double {
    val x = p[0] - q[0]
    val y = p[1] - q[1]
    val z = p[2] - q[2]
    return 100 * sqrt(x * x + y * y + z * z)
}

/** Diferencia visible: menos de 2 casi no se nota; más de 10 es claramente otro color. */
fun difference(a: String, b: String): Double = labDistance(hexToLab(a), hexToLab(b))

/** Claridad 0..1, intensidad (croma) y tono en grados. */
fun hexToLch(hex: String): Lch {
    val (L, a, b) = hexToLab(hex)
    return Lch(L, hypot(a, b), ((atan2(b, a) * 180) / PI + 360) % 360)
}

/** Texto legible encima de un color. */
fun inkFor(hex: String): String = if (hexToLab(hex)[0] > 0.66) "#111111" else "#ffffff"

// ---------------------------------------------------------------- Reflectancia y Kubelka-Munk

/** Resuelve A x = b por Gauss con pivote; modifica sus argumentos. */
private fun solve(A: Array<DoubleArray>, b: DoubleArray): DoubleArray {
    val n = b.size
    for (c in 0 until n) {
        var pivot = c
        for (r in c + 1 until n) if (abs(A[r][c]) > abs(A[pivot][c])) pivot = r
        val row = A[c]; A[c] = A[pivot]; A[pivot] = row
        val value = b[c]; b[c] = b[pivot]; b[pivot] = value
        for (r in c + 1 until n) {
            val f = A[r][c] / A[c][c]
            if (f == 0.0 || f.isNaN()) continue
            for (k in c until n) A[r][k] -= f * A[c][k]
            b[r] -= f * b[c]
        }
    }
    for (r in n - 1 downTo 0) {
        for (k in r + 1 until n) b[r] -= A[r][k] * b[k]
        b[r] /= A[r][r]
    }
    return b
}

private val curves = ConcurrentHashMap<String, DoubleArray>()

/** Curva de reflectancia más suave que da ese color (método LHTSS de Scott Burns). */
fun reflectance(hex: String): DoubleArray {
    curves[hex]?.let { return it.copyOf() }
    // Ningún pigmento refleja todo ni absorbe todo.
    val linear = hexToLinear(hex)
    val target = DoubleArray(3) { clamp(linear[it], 0.004, 0.97) }
    val n = SAMPLES
    val start = clamp(2 * luminance(target) - 1, -0.98, 0.98)
    val z = DoubleArray(n) { 0.5 * ln((1 + start) / (1 - start)) } // atanh
    val multipliers = DoubleArray(3)
    for (round in 0 until 60) {
        val A = Array(n + 3) { DoubleArray(n + 3) }
        val F = DoubleArray(n + 3)
        for (c in 0 until 3) F[n + c] = target[c]
        for (i in 0 until n) {
            val th = tanh(z[i])
            val d1 = (1 - th * th) / 2
            val d2 = -(1 - th * th) * th
            val pull = TO_RGB[0][i] * multipliers[0] + TO_RGB[1][i] * multipliers[1] + TO_RGB[2][i] * multipliers[2]
            var slope = 0.0
            if (i > 0) { slope += 2 * (z[i] - z[i - 1]); A[i][i] += 2.0; A[i][i - 1] = -2.0 }
            if (i < n - 1) { slope += 2 * (z[i] - z[i + 1]); A[i][i] += 2.0; A[i][i + 1] = -2.0 }
            A[i][i] += d2 * pull
            F[i] = -(slope + d1 * pull)
            for (c in 0 until 3) {
                A[i][n + c] = d1 * TO_RGB[c][i]
                A[n + c][i] = d1 * TO_RGB[c][i]
                F[n + c] -= (TO_RGB[c][i] * (th + 1)) / 2
            }
        }
        val step = solve(A, F)
        var largest = 0.0
        for (i in 0 until n) largest = max(largest, abs(step[i]))
        val damp = if (largest > 1) 1 / largest else 1.0
        for (i in 0 until n) z[i] += step[i] * damp
        for (c in 0 until 3) multipliers[c] += step[n + c] * damp
        if (largest < 1e-8) break
    }
    val curve = DoubleArray(n) { clamp((tanh(z[it]) + 1) / 2, 0.0005, 0.9995) }
    if (curves.size > 600) curves.clear()
    curves[hex] = curve
    return curve.copyOf()
}

fun curveToLinear(curve: DoubleArray): DoubleArray = DoubleArray(3) { c ->
    var sum = 0.0
    for (i in 0 until SAMPLES) sum += TO_RGB[c][i] * curve[i]
    sum
}

private fun absorption(R: Double): Double = ((1 - R) * (1 - R)) / (2 * R) // K/S
private fun fromAbsorption(q: Double): Double = 1 + q - sqrt(q * q + 2 * q)

/** Peso en la mezcla: la raíz de la luminosidad modera lo que dominan los oscuros. */
private fun weight(hex: String, parts: Double, strength: Double): Double =
    parts * strength * sqrt(max(luminance(hexToLinear(hex)), 0.004))

/** Mezcla en la paleta (húmedo). */
fun mix(paints: List<Portion>): String {
    val used = paints.filter { it.parts > 0 }
    if (used.isEmpty()) return "#ffffff"
    if (used.all { it.hex == used[0].hex }) return used[0].hex
    val weights = used.map { weight(it.hex, it.parts, it.strength) }
    val total = weights.fold(0.0) { a, b -> a + b }
    val q = DoubleArray(SAMPLES)
    used.forEachIndexed { k, paint ->
        val curve = reflectance(paint.hex)
        for (i in 0 until SAMPLES) q[i] += (absorption(curve[i]) * weights[k]) / total
    }
    return linearToHex(curveToLinear(DoubleArray(SAMPLES) { fromAbsorption(q[it]) }))
}

/** Una capa sobre otra ya seca. thickness: 0 nada, ~0,5 veladura, 4 o más cubre del todo. */
fun glaze(base: String, top: String, thickness: Double): String {
    if (thickness <= 0) return base
    val under = reflectance(base)
    val over = reflectance(top)
    return linearToHex(curveToLinear(DoubleArray(SAMPLES) { i ->
        val a = 1 + absorption(over[i])
        val b = sqrt(a * a - 1)
        val coth = 1 / tanh(max(b * thickness, 1e-6))
        (1 - under[i] * (a - b * coth)) / (a - under[i] + b * coth)
    }))
}

// ---------------------------------------------------------------- Círculo cromático de pintor

/** colors: los 12 del círculo, en orden, empezando por el amarillo. */
class Wheel(val colors: List<WheelColor>) {
    private val labs = colors.map { hexToLab(it.hex) }
    private val hues = colors.map { hexToLch(it.hex).hue }
    private val n = colors.size

    fun wrap(v: Double): Double = ((v % n) + n) % n

    /** Lugar 0..12 de un color en el círculo, según su tono. */
    fun position(hex: String): Double {
        val hue = hexToLch(hex).hue
        for (i in 0 until n) {
            val span = (hues[i] - hues[(i + 1) % n] + 360) % 360
            val into = (hues[i] - hue + 360) % 360
            if (into <= span) return wrap(i + into / span)
        }
        return 0.0
    }

    /** Color puro en un lugar cualquiera del círculo. */
    fun at(pos: Double): String {
        val p = wrap(pos)
        val i = floor(p).toInt()
        val f = p - i
        if (f < 1e-6) return colors[i].hex
        return labToHex(DoubleArray(3) { c -> labs[i][c] + (labs[(i + 1) % n][c] - labs[i][c]) * f })
    }

    fun nearest(hex: String): WheelColor = colors[jsRound(position(hex)) % n]

    fun complement(hex: String): String = at(position(hex) + n / 2.0)

    /** Distancia más corta entre dos lugares, 0..6. */
    fun gap(a: Double, b: Double): Double {
        val d = abs(wrap(a) - wrap(b))
        return min(d, n - d)
    }
}

private val GREYS = mapOf(
    "amarillo" to "gris amarillento",
    "amarillo-naranja" to "gris cálido",
    "naranja" to "gris cálido",
    "rojo-naranja" to "gris rojizo",
    "rojo" to "gris rojizo",
    "rojo-violeta" to "gris rosado",
    "violeta" to "gris violáceo",
    "azul-violeta" to "gris violáceo",
    "azul" to "gris azulado",
    "azul-verde" to "gris azulado",
    "verde" to "gris verdoso",
    "amarillo-verde" to "gris oliva",
)

/** Nombre sencillo en español de cualquier color. */
fun describe(hex: String, wheel: Wheel): String {
    val (light, chroma, hue) = hexToLch(hex)
    if (light < 0.2) return "casi negro"
    if (chroma < 0.025) {
        return if (light > 0.94) "blanco" else if (light > 0.75) "gris claro" else if (light > 0.45) "gris" else "gris oscuro"
    }
    val warm = hue > 20 && hue < 105
    if (warm && chroma < 0.12 && light < 0.62) {
        return if (light < 0.36) "marrón oscuro" else if (chroma < 0.05) "gris cálido" else "marrón"
    }
    if (warm && chroma < 0.1) return if (light > 0.85) "crema" else "ocre claro"
    val near = wheel.nearest(hex)
    if (chroma < 0.06) return GREYS[near.id] ?: "gris"
    val name = near.name.lowercase()
    return when {
        light > 0.82 && chroma < 0.13 -> "$name pálido"
        light < 0.36 -> "$name oscuro"
        chroma < 0.1 -> "$name apagado"
        else -> name
    }
}

// ---------------------------------------------------------------- Recetas

private val PARTS = intArrayOf(1, 2, 3, 4, 6, 8, 12)
private tailrec fun divisor(a: Int, b: Int): Int = if (b != 0) divisor(b, a % b) else a

private val LONG = intArrayOf(1, 2, 3, 4, 6, 8, 12, 20, 32)

/** La receta de la pantalla. Con pocos tubos, un tono claro necesita mucho más blanco y a veces los cuatro. */
fun paintRecipe(target: String, paints: List<Paint>, basic: Boolean): Recipe {
    val best = recipe(target, paints)
    if (best.error <= 4 || !basic) return best
    val longer = recipe(target, paints, 4, LONG)
    return if (longer.error < best.error - 1) longer else best
}

/** Receta en partes enteras que más se acerca a un color; error es la diferencia visible. */
fun recipe(target: String, paints: List<Paint>, maxPaints: Int = 3, amounts: IntArray = PARTS): Recipe {
    require(paints.isNotEmpty() && maxPaints > 0) { "Hace falta al menos una pintura" }
    val goal = hexToLab(target)
    val n = paints.size
    val curvesQ = paints.map { p ->
        val curve = reflectance(p.hex)
        DoubleArray(SAMPLES) { absorption(curve[it]) }
    }
    val unit = paints.map { weight(it.hex, 1.0, it.strength) }
    var bestScore = Double.POSITIVE_INFINITY
    var bestError = 0.0
    var bestChosen = IntArray(0)
    var bestParts = IntArray(0)
    var bestRgb = DoubleArray(3)
    val q = DoubleArray(SAMPLES)

    fun test(chosen: IntArray, parts: IntArray) {
        if (parts.reduce(::divisor) != 1) return
        var total = 0.0
        q.fill(0.0)
        chosen.forEachIndexed { k, p ->
            val w = parts[k] * unit[p]
            total += w
            for (i in 0 until SAMPLES) q[i] += curvesQ[p][i] * w
        }
        val rgb = DoubleArray(3)
        for (i in 0 until SAMPLES) {
            val R = fromAbsorption(q[i] / total)
            for (c in 0 until 3) rgb[c] += TO_RGB[c][i] * R
        }
        val error = labDistance(linearToLab(DoubleArray(3) { clamp(rgb[it]) }), goal)
        // Entre dos recetas casi iguales gana la más sencilla.
        val score = error + chosen.size * 0.5 + parts.sum() * 0.03
        if (score < bestScore) {
            bestScore = score
            bestError = error
            bestChosen = chosen.copyOf()
            bestParts = parts.copyOf()
            bestRgb = rgb
        }
    }

    fun fill(chosen: IntArray, parts: IntArray, filled: Int) {
        if (filled == chosen.size) {
            test(chosen, parts)
            return
        }
        for (p in amounts) {
            parts[filled] = p
            fill(chosen, parts, filled + 1)
        }
    }

    fun choose(start: Int, chosen: IntArray) {
        if (chosen.isNotEmpty()) fill(chosen, IntArray(chosen.size), 0)
        if (chosen.size == maxPaints) return
        for (i in start until n) choose(i + 1, chosen + i)
    }
    choose(0, IntArray(0))

    return Recipe(
        items = bestChosen.indices.map { paints[bestChosen[it]] to bestParts[it] }.sortedByDescending { it.second },
        hex = if (bestChosen.size == 1) paints[bestChosen[0]].hex else linearToHex(bestRgb),
        error = bestError,
    )
}
