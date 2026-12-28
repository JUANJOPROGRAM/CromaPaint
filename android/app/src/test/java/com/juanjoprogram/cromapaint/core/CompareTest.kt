package com.juanjoprogram.cromapaint.core

import java.io.File
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comparar da los mismos colores y las mismas frases que la web (compare.js). */
class CompareTest {
    private val wheel = Wheel(parseContent(File("src/main/assets/content.json").readText()).wheel)

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    private fun side(s: JSONObject) = Side(s.getString("base"), s.getString("add"), s.getString("name"), s.getString("baseName"))

    @Test
    fun igualQueEnLaWeb() {
        val cases = JSONArray(javaClass.getResource("/comparar.json")!!.readText()).objects()
        assertTrue(cases.size > 100)
        for (c in cases) {
            val (a, b) = c.getJSONArray("sides").objects().map(::side)
            val parts = c.getInt("parts")
            val same = c.getBoolean("same")
            val mixed = compare(a, b, parts, same)
            val label = "${c.getString("goal")} ${a.baseName}+${a.name} / ${b.baseName}+${b.name}, $parts, $same"
            c.getJSONArray("result").objects().zip(mixed.toList()).forEach { (e, r) ->
                val near = channels(e.getString("hex")).zip(channels(r.hex)).all { (x, y) -> abs(x - y) <= 1 }
                assertTrue("$label: ${e.getString("hex")} y ${r.hex}", near)
                assertEquals(label, e.getDouble("parts"), r.parts, 0.1001)
                assertEquals(label, e.getBoolean("missed"), r.missed)
            }
            val lines = c.getJSONArray("lines").let { l -> (0 until l.length()).map { l.getString(it) } }
            assertEquals(label, lines, verdict(wheel, c.getString("goal"), a, b, mixed, parts, same))
        }
    }
}
