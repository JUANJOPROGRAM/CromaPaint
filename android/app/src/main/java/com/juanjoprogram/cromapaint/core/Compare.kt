// Comparar dos mezclas. Las mismas reglas y frases que compare.js en la web.
package com.juanjoprogram.cromapaint.core

import kotlin.math.abs

/** Partes de cada color de partida. Lo que se añade va de 0 a 10. */
const val BASE_PARTS = 10
val COMPARE_STEPS = listOf(0, 1, 2, 3, 5, 7, 10)
private const val MOST = 40

/** Una mezcla: color de partida, lo que se añade y sus nombres en minúsculas. */
data class Side(val base: String, val add: String, val name: String, val baseName: String)
data class Blend(val hex: String, val parts: Double, val missed: Boolean = false)

fun blend(base: String, add: String, parts: Double): String =
    mix(listOf(Portion(base, BASE_PARTS.toDouble()), Portion(add, parts)))

private fun light(hex: String) = hexToLab(hex)[0]

/** Partes de [add], de décima en décima, que dejan [base] lo más cerca posible de esa claridad, y lo que falta. */
fun matchLight(base: String, add: String, goal: Double): Pair<Double, Double> {
    var parts = 0.0
    var off = Double.MAX_VALUE
    for (n in 0..MOST * 10) {
        val now = abs(light(blend(base, add, n / 10.0)) - goal)
        if (now < off - 1e-9) {
            parts = n / 10.0
            off = now
        }
    }
    return parts to off
}

/** Con [sameLight], la segunda se ajusta hasta igualar la claridad de la primera. */
fun compare(a: Side, b: Side, parts: Int, sameLight: Boolean): Pair<Blend, Blend> {
    val first = Blend(blend(a.base, a.add, parts.toDouble()), parts.toDouble())
    val (n, off) = if (sameLight) matchLight(b.base, b.add, light(first.hex)) else parts.toDouble() to 0.0
    return first to Blend(blend(b.base, b.add, n), n, off > 0.03)
}

/** Se aclara (1), se oscurece (-1) o queda igual (0). */
fun shift(base: String, hex: String): Int {
    val d = light(hex) - light(base)
    return if (d > 0.02) 1 else if (d < -0.02) -1 else 0
}

/** Frases de «Qué cambia». goal: oscurecer, aclarar, apagar o libre. */
fun verdict(wheel: Wheel, goal: String, a: Side, b: Side, mixed: Pair<Blend, Blend>, parts: Int, sameLight: Boolean): List<String> {
    if (parts == 0) return listOf("Todavía no has añadido nada. **Mueve el control** para empezar.")
    fun own(s: Side) = if (goal == "libre") "${s.baseName} con ${s.name}" else "con ${s.name}"
    fun say(s: Side) = "**${own(s).replaceFirstChar { it.uppercase() }}**"
    val lines = mutableListOf<String>()
    if (sameLight && mixed.second.missed) lines += "${say(b)} no llega a la misma claridad: esto es lo más cerca que queda."
    if (difference(mixed.first.hex, mixed.second.hex) < 3) {
        lines += "**Casi no se distinguen**: aquí da igual cuál uses."
    } else {
        val p = hexToLch(mixed.first.hex)
        val q = hexToLch(mixed.second.hex)
        if (abs(p.light - q.light) > 0.03) {
            val (dark, pale) = if (p.light < q.light) a to b else b to a
            lines += if (goal == "aclarar") "${say(pale)} queda más claro." else "${say(dark)} queda más oscuro."
        } else {
            lines += "Los dos quedan **igual de claros**: la diferencia está en el tono."
        }
        if (abs(p.chroma - q.chroma) > 0.012) {
            val (vivid, dull) = if (p.chroma > q.chroma) a to b else b to a
            lines += "${say(vivid)} conserva más color; ${own(dull)} queda más gris."
        } else {
            lines += "Los dos quedan **igual de vivos**."
        }
    }
    for ((s, hex) in listOf(a to mixed.first.hex, b to mixed.second.hex)) {
        val turn = shift(s.base, hex)
        if (goal == "oscurecer" && turn >= 0) {
            lines += "${say(s)} **no se oscurece**${if (turn != 0) ": se aclara" else ""}, porque ${s.name} no es más oscuro."
        }
        if (goal == "aclarar" && turn <= 0) lines += "${say(s)} **no se aclara**, porque ${s.name} no es bastante claro."
        val to = wheel.nearest(hex)
        if (hexToLch(hex).chroma > 0.03 && wheel.gap(wheel.position(s.base), wheel.position(hex)) >= 1 && wheel.nearest(s.base).id != to.id) {
            lines += "${say(s)}: el tono se va hacia el **${to.name.lowercase()}**."
        }
    }
    return lines
}
