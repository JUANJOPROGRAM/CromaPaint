package com.juanjoprogram.cromapaint.core

import java.io.File
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Compara el motor de Kotlin con los valores del motor web (referencia/golden.js). */
class GoldenTest {
    private val golden = JSONObject(javaClass.getResource("/golden.json")!!.readText())
    private val json = File("src/main/assets/content.json").readText()
    private val content = parseContent(json)
    private val wheel = Wheel(content.wheel)

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }

    private fun assertHex(label: String, expected: String, actual: String) {
        assertTrue("$label: formato $actual", actual.matches(Regex("#[0-9a-f]{6}")))
        val e = channels(expected)
        val a = channels(actual)
        assertTrue("$label: esperado $expected, obtenido $actual", (0 until 3).all { abs(e[it] - a[it]) <= 1 })
    }

    private fun assertNumber(label: String, expected: Double, actual: Double) =
        assertEquals(label, expected, actual, 1e-3)

    @Test
    fun color() {
        val cases = golden.getJSONArray("color").objects()
        assertTrue(cases.isNotEmpty())
        for (c in cases) {
            val hex = c.getString("hex")
            val lab = hexToLab(hex)
            for (i in 0 until 3) assertNumber("lab $hex", c.getJSONArray("lab").getDouble(i), lab[i])
            assertNumber("position $hex", c.getDouble("position"), wheel.position(hex))
            assertHex("complement $hex", c.getString("complement"), wheel.complement(hex))
            assertEquals("name $hex", c.getString("name"), describe(hex, wheel))
            assertEquals("ink $hex", c.getString("ink"), inkFor(hex))
        }
    }

    @Test
    fun mixes() {
        val cases = golden.getJSONArray("mix").objects()
        assertTrue(cases.isNotEmpty())
        for (c in cases) {
            val paints = c.getJSONArray("paints").objects().map { Portion(it.getString("hex"), it.getDouble("parts")) }
            assertHex("mix $paints", c.getString("hex"), mix(paints))
        }
    }

    @Test
    fun glazes() {
        val cases = golden.getJSONArray("glaze").objects()
        assertTrue(cases.isNotEmpty())
        for (c in cases) {
            val actual = glaze(c.getString("base"), c.getString("top"), c.getDouble("thickness"))
            assertHex("glaze $c", c.getString("hex"), actual)
        }
    }

    @Test
    fun recipes() {
        val cases = golden.getJSONArray("recipe").objects()
        assertTrue(cases.isNotEmpty())
        for (c in cases) {
            val basic = c.getBoolean("basic")
            val r = recipe(c.getString("target"), content.paints.filter { !basic || it.basic }, 3)
            val label = "receta ${c.getString("target")} basic=$basic"
            assertHex(label, c.getString("hex"), r.hex)
            assertNumber(label, c.getDouble("error"), r.error)
            val items = c.getJSONArray("items")
            val expected = (0 until items.length()).map { items.getJSONArray(it).getString(0) to items.getJSONArray(it).getInt(1) }
            assertEquals(label, expected, r.items.map { it.first.id to it.second })
        }
    }

    /** Copia de referencia/sample.js: cielo, prado, casa naranja y sombra. */
    private fun samplePhoto(width: Int, height: Int) = IntArray(width * height) { i ->
        val x = i % width
        val y = i / width
        var c = if (y < 62) intArrayOf(110 + y, 165 + (y shr 1), 215) else intArrayOf(70 + ((x * 7 + y * 3) % 20), 125, 60)
        if (x > 100 && x < 135 && y > 45 && y < 85) c = intArrayOf(226, 112, 40)
        if (x > 30 && x < 52 && y > 85 && y < 112) c = intArrayOf(32, 46, 38)
        (255 shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
    }

    @Test
    fun guide() {
        val g = golden.getJSONObject("guide")
        val width = g.getInt("width")
        val height = g.getInt("height")
        assertEquals(160, width)
        assertEquals(120, height)
        val photo = samplePhoto(width, height)
        val a = analyze(photo, width, height, wheel, content)

        assertEquals(g.getString("harmony"), a.harmony.id)
        assertEquals(g.getString("temperature"), a.temperature)
        assertEquals(g.getString("contrast"), a.contrast)

        val palette = g.getJSONArray("palette").objects()
        assertEquals(palette.size, a.palette.size)
        palette.zip(a.palette).forEach { (e, c) ->
            assertHex("paleta", e.getString("hex"), c.hex)
            assertNumber("share ${c.hex}", e.getDouble("share"), c.share)
            assertEquals(e.getString("name"), c.name)
            assertHex("complement ${c.hex}", e.getString("complement"), c.complement)
            assertHex("underpaint ${c.hex}", e.getString("underpaint"), underpaint(c))
        }
        assertHex("dominant", g.getString("dominant"), a.dominant.hex)
        assertHex("accent", g.getString("accent"), a.accent.hex)
        assertHex("shadow", g.getString("shadow"), a.shadow.hex)

        val how = g.getJSONArray("how")
        assertEquals(how.length(), a.steps.size)
        a.steps.forEachIndexed { i, step -> assertEquals(step.id, how.getJSONArray(i).strings(), step.how) }

        val points = listOf(10 to 10, 80 to 60, 120 to 95, 40 to 100, 118 to 30)
        val views = g.getJSONObject("views")
        assertTrue(views.length() > 0)
        for (view in views.keys()) {
            val out = renderView(a, view)
            assertEquals(photo.size, out.size)
            val expected = views.getJSONArray(view)
            assertEquals(points.size, expected.length())
            points.forEachIndexed { i, (x, y) ->
                val pixel = out[y * width + x]
                assertEquals("$view alfa", 255, pixel ushr 24)
                val e = expected.getJSONArray(i)
                for (c in 0 until 3) {
                    val value = (pixel shr (16 - 8 * c)) and 255
                    assertTrue("$view ($x,$y) canal $c: ${e.getInt(c)} / $value", abs(e.getInt(c) - value) <= 1)
                }
            }
        }
        assertTrue(renderView(a, "original").contentEquals(photo))
    }

    @Test
    fun contentIsReadWhole() {
        val root = JSONObject(json)
        for ((key, size) in listOf(
            "wheel" to content.wheel.size,
            "harmonies" to content.harmonies.size,
            "paints" to content.paints.size,
            "mixPresets" to content.mixPresets.size,
            "lessons" to content.lessons.size,
        )) assertEquals(key, root.getJSONArray(key).length(), size)
        root.getJSONArray("lessons").objects().zip(content.lessons).forEach { (raw, lesson) ->
            assertEquals(lesson.id, raw.getJSONArray("blocks").length(), lesson.blocks.size)
        }
    }

    @Test
    fun unknownFieldsAndBlocksAreTolerated() {
        val root = JSONObject(json).put("nuevo", "x")
        root.getJSONArray("lessons").getJSONObject(0)
            .put("extra", 1)
            .put("blocks", JSONArray("""[{"novedad":["a"]},{"demo":"otro","mas":{"x":1}}]"""))
        val blocks = parseContent(root.toString()).lessons[0].blocks
        assertEquals(Block(), blocks[0])
        assertNull(blocks[0].colors)
        assertEquals("otro", blocks[1].demo)
    }
}
