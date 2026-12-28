// Consultas sobre el contenido: colores por nombre interno, anillos del círculo y mezclas.
package com.juanjoprogram.cromapaint

import com.juanjoprogram.cromapaint.core.Content
import com.juanjoprogram.cromapaint.core.Paint
import com.juanjoprogram.cromapaint.core.Portion
import com.juanjoprogram.cromapaint.core.Wheel
import com.juanjoprogram.cromapaint.core.mix
import com.juanjoprogram.cromapaint.core.reflectance

data class Pigment(val id: String, val name: String, val hex: String, val strength: Double = 1.0)

val RING_NAMES = listOf("puro", "con blanco", "apagado", "con negro")

class ColorBook(val content: Content) {
    val wheel = Wheel(content.wheel)
    val wheelPigments = content.wheel.map { Pigment(it.id, it.name, it.hex) }
    val white = Pigment("blanco", "Blanco", content.white)
    val black = Pigment("negro", "Negro", content.black)

    /** Lo que se puede añadir en la paleta: los 12 del círculo, blanco y negro. */
    val choices = wheelPigments + white + black

    private val byId = (choices + content.paints.map { Pigment(it.id, it.name, it.hex, it.strength) })
        .associateBy { it.id }

    operator fun get(id: String): Pigment = byId[id] ?: white

    val basicPaints: List<Paint> = content.paints.filter { it.basic }
    val allPaints: List<Paint> = content.paints

    fun mixOf(items: List<Pair<String, Int>>): String =
        mix(items.map { (id, parts) -> get(id).let { Portion(it.hex, parts.toDouble(), it.strength) } })

    /** De fuera a dentro: puro, con blanco, apagado (con su complementario) y con negro. */
    fun rings(): List<List<String>> = content.wheel.indices.map { i ->
        val id = content.wheel[i].id
        val opposite = content.wheel[(i + 6) % 12].id
        listOf(
            content.wheel[i].hex,
            mixOf(listOf(id to 1, "blanco" to 2)),
            mixOf(listOf(id to 2, opposite to 1)),
            mixOf(listOf(id to 3, "negro" to 1)),
        )
    }

    /** Calcula las curvas de todos los colores conocidos para que luego mezclar sea inmediato. */
    fun warm() = byId.values.forEach { reflectance(it.hex) }
}
