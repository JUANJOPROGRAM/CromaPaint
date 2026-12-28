package com.juanjoprogram.cromapaint.core

import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las dos pruebas del taller de test/color.test.js, con los mismos límites. */
class StagesTest {
    private val content = parseContent(File("src/main/assets/content.json").readText())
    private val wheel = Wheel(content.wheel)

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b
    /** Redondeo de Uint8ClampedArray. */
    private fun byte(v: Double) = Math.rint(v).toInt().coerceIn(0, 255)
    private fun rgb(r: Double, g: Double, b: Double) = argb(byte(r), byte(g), byte(b))

    /** Cielo azul, prado verde, casa naranja y sombra oscura, como test/sample.js. */
    private fun samplePhoto() = Picture(IntArray(160 * 120) { i ->
        val x = i % 160
        val y = i / 160
        when {
            x in 31..51 && y in 86..111 -> argb(32, 46, 38)
            x in 101..134 && y in 46..84 -> argb(226, 112, 40)
            y < 62 -> argb(110 + y, 165 + (y shr 1), 215)
            else -> argb(70 + (x * 7 + y * 3) % 20, 125, 60)
        }
    }, 160, 120)

    /** Zonas, degradados, líneas finas y manchas pequeñas: lo que hace difícil una ilustración. */
    private fun complexPhoto() = Picture(IntArray(300 * 220) { i ->
        val x = i % 300
        val y = i / 300
        val r = hypot(x - 150.0, y - 110.0)
        when {
            hypot(x - 170.0, y - 90.0) < 7 -> argb(180, 20, 30)
            abs(r - 70) < 1.5 || (r < 70 && (x + y) % 23 == 0) -> argb(18, 14, 16)
            r < 70 -> rgb(235 - r, 190 - r * 0.9, 160 - r * 0.7)
            y < 90 -> rgb(90.0 + y, 30.0, 60 + y / 2.0)
            else -> rgb(40.0, 34 + y / 4.0, 90.0)
        }
    }, 300, 220)

    private fun studioOf(p: Picture): StudioSource {
        val small = shrink(p.pixels, p.width, p.height, 480)
        return prepareStudio(analyze(small.pixels, small.width, small.height, wheel, content), p, wheel)
    }

    private fun gapTo(image: IntArray, photo: IntArray): Double {
        var sum = 0L
        for (i in photo.indices) for (shift in intArrayOf(16, 8, 0)) sum += abs(((image[i] shr shift) and 255) - ((photo[i] shr shift) and 255))
        return sum.toDouble() / (photo.size * 3)
    }

    @Test
    fun elTallerReparteCadaPixelEnSusPocillos() {
        val smooth = Picture(IntArray(600) { argb(128, 128, 128, 128) }, 30, 20)
        for (p in listOf(samplePhoto(), smooth, complexPhoto())) {
            val result = buildStages(studioOf(p), "oleo", "lienzo")
            assertEquals(p.pixels.size, result.drawing.size)
            assertEquals(PHASES, result.phases.map { it.id })
            for (f in result.phases) {
                assertTrue(f.id, f.wells.isNotEmpty())
                val counted = IntArray(f.wells.size)
                f.owner.forEach { if (it > 0) counted[it - 1]++ }
                f.wells.forEachIndexed { n, w ->
                    assertEquals(counted[n], w.count)
                    assertTrue(w.hex, w.hex.matches(Regex("#[0-9a-f]{6}")))
                    assertTrue(w.name.isNotEmpty())
                    assertEquals("el número cae dentro de su zona", n + 1, f.owner[w.y * p.width + w.x].toInt())
                }
                val marked = IntArray(f.wells.size)
                f.isles.forEachIndexed { k, isle ->
                    marked[isle.well]++
                    assertEquals("el número cae dentro de su trozo", k + 1, f.isle[isle.y * p.width + isle.x].toInt() and 255)
                }
                assertTrue("cada color señala entre 1 y 8 trozos", marked.all { it in 1..8 })
                f.isle.forEachIndexed { i, raw ->
                    val id = raw.toInt() and 255
                    if (id > 0 && f.owner[i].toInt() != f.isles[id - 1].well + 1) throw AssertionError("un trozo se sale de su color")
                }
            }
            assertFalse("la base cubre todo", result.phases[0].owner.contains(0.toByte()))
        }
    }

    @Test
    fun elCuadroTerminadoEsFielALaImagenConCualquierTecnica() {
        val p = complexPhoto()
        val studio = studioOf(p)
        for (id in TECHNIQUES.keys) for (surface in listOf("lienzo", "hoja", "grueso")) {
            val gaps = buildStages(studio, id, surface).phases.map { gapTo(it.image, p.pixels) }
            val shown = gaps.joinToString { "%.1f".format(it) }
            println("$id/$surface: $shown")
            assertTrue("$id en $surface: $shown", gaps[4] < 4)
            for (n in 2 until 5) assertTrue("$id: cada capa acerca a la foto ($shown)", gaps[n] < gaps[n - 1])
        }
    }
}
