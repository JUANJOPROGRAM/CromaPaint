// Lo que llega del asistente: eventos del servicio y texto con formato sencillo. Sin nada de Android.
package com.juanjoprogram.cromapaint.core

import java.text.Normalizer
import org.json.JSONException
import org.json.JSONObject

/** Una mezcla calculada por el motor de la app: [title] es lo que se buscaba, si tiene nombre. */
class AskMix(val title: String?, val name: String, val hex: String, val items: List<Pair<String, Int>>)

sealed interface AskEvent {
    class Text(val text: String) : AskEvent
    class Mixed(val mix: AskMix) : AskEvent
    data object End : AskEvent
}

/** Una línea del servicio. Lo que no se conozca o venga mal se ignora. */
fun readEvent(line: String): AskEvent? = try {
    val json = JSONObject(line)
    val mix = json.optJSONObject("mix")
    when {
        mix != null -> {
            val items = mix.getJSONArray("items")
            AskEvent.Mixed(
                AskMix(
                    if (mix.isNull("title")) null else mix.getString("title"), mix.getString("name"),
                    mix.getString("hex").also { if (!Regex("#[0-9a-fA-F]{6}").matches(it)) throw JSONException("color") },
                    List(items.length()) { i -> items.getJSONArray(i).let { it.getString(0) to it.getInt(1).coerceIn(1, 10) } },
                ),
            )
        }
        json.has("text") -> AskEvent.Text(json.getString("text"))
        json.optBoolean("end") -> AskEvent.End
        else -> null
    }
} catch (_: JSONException) {
    null
}

sealed interface Passage {
    data class Title(val text: String) : Passage
    data class Paragraph(val text: String) : Passage
    /** Lista con puntos o, si [ordered], con números. */
    data class Items(val ordered: Boolean, val rows: List<String>) : Passage
}

private val TITLE = Regex("^#{1,6}\\s+(.+)$")
private val ONLY_MARKS = Regex("^#{1,6}$")
private val BULLET = Regex("^[-•*]\\s+(.*)$")
private val NUMBER = Regex("^\\d+[.)]\\s+(.*)$")

/** Títulos, listas y párrafos. Sirve también con el texto a medio llegar. */
fun readPassages(text: String): List<Passage> {
    val blocks = ArrayList<Passage>()
    for (raw in text.split('\n')) {
        val row = raw.trim()
        if (row.isEmpty() || ONLY_MARKS.matches(row)) continue
        val title = TITLE.find(row)
        val bullet = BULLET.find(row)
        val item = bullet ?: NUMBER.find(row)
        when {
            title != null -> blocks += Passage.Title(title.groupValues[1].replace("**", ""))
            item != null -> {
                val ordered = bullet == null
                val last = blocks.lastOrNull()
                if (last is Passage.Items && last.ordered == ordered) blocks[blocks.lastIndex] = last.copy(rows = last.rows + item.groupValues[1])
                else blocks += Passage.Items(ordered, listOf(item.groupValues[1]))
            }
            else -> blocks += Passage.Paragraph(row)
        }
    }
    return blocks
}

/** Sin tildes ni mayúsculas, y con la misma longitud que el original. */
fun plain(text: String): String = buildString {
    for (c in text) append(Normalizer.normalize(c.lowercaseChar().toString(), Normalizer.Form.NFD)[0])
}

/** Dónde se nombra cada color: posición y muestra. Los nombres largos ganan: «rojo violeta» no es rojo. */
class ColorWords(colors: List<Pair<String, String>>) {
    private val hexes = colors.associate { plain(it.first) to it.second }
    private val finder = Regex(
        "(?<![a-z])(?:" + hexes.keys.sortedByDescending { it.length }.joinToString("|") { it.replace(" ", "[ -]") } + ")(?![a-z])",
    )

    fun find(text: String): List<Pair<Int, String>> =
        finder.findAll(plain(text)).map { it.range.first to hexes.getValue(it.value.replace('-', ' ')) }.toList()
}
