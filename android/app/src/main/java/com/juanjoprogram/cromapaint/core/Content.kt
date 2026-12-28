// Contenido de assets/content.json. Los campos o bloques nuevos que no se conozcan se ignoran.
package com.juanjoprogram.cromapaint.core

import org.json.JSONArray
import org.json.JSONObject

data class HarmonyRule(
    val id: String,
    val name: String = "",
    val offsets: List<Int> = emptyList(),
    val level: String = "",
    val short: String = "",
    val see: String = "",
    val mixed: String = "",
    val use: String = "",
    val angle: String = "",
)

data class Term(val term: String, val also: String = "", val text: String = "")

data class MixItem(val id: String, val parts: Int)

data class MixPreset(val name: String, val text: String = "", val items: List<MixItem> = emptyList())

data class LayerIntro(val wet: String = "", val dry: String = "")

/** Bloque de una lección: cada tipo usa unos campos y deja los demás vacíos. */
data class Block(
    val text: String? = null,
    val demo: String? = null,
    val tip: String? = null,
    val colors: List<String>? = null,
    val a: String? = null,
    val b: String? = null,
    val mode: String? = null,
    val id: String? = null,
    val color: String? = null,
    val center: String? = null,
    val left: String? = null,
    val right: String? = null,
    val kind: String? = null,
)

data class Quiz(val q: String, val options: List<String>, val answer: Int, val why: String = "")

data class Lesson(
    val id: String,
    val level: String = "",
    val minutes: Int = 0,
    val title: String = "",
    val summary: String = "",
    val blocks: List<Block> = emptyList(),
    val quiz: Quiz? = null,
)

data class GuideContent(
    val steps: List<GuideStep>,
    val colorText: Map<String, String>,
    val neutralText: Map<String, String>,
    val harmonyText: Map<String, String>,
    val temperatureText: Map<String, String>,
    val contrastText: Map<String, String>,
)

/** Título y frase de «Mira» y de «Listo»; las capas vienen de tecnicas.json. */
data class Cover(val name: String, val title: String, val text: String)

data class Surface(val id: String, val name: String, val text: String)

data class How(val title: String, val text: String)

/** Una capa con un material concreto: pasos, truco, error típico y porqué. */
data class Phase(
    val name: String,
    val title: String,
    val text: String,
    val done: String,
    val how: List<How>,
    val why: String,
    val tip: String,
    val mistake: String,
)

data class Technique(
    val id: String,
    val name: String,
    val text: String,
    val surfaces: List<String>,
    val need: List<String>,
    /** En el orden de [PHASES]. */
    val phases: List<Phase>,
) {
    /** La pintura tapa: la base es el color contrario y se mezcla con blanco. */
    val opaque get() = id == "oleo" || id == "acrilico"
}

data class Crafts(val surfaces: List<Surface>, val techniques: List<Technique>)

data class Content(
    val wheel: List<WheelColor>,
    val white: String,
    val black: String,
    val harmonies: List<HarmonyRule>,
    val paints: List<Paint>,
    val mixPresets: List<MixPreset>,
    val layerIntro: LayerIntro,
    val lessons: List<Lesson>,
    val glossary: List<Term>,
    val guide: GuideContent,
    val mira: Cover,
    val listo: Cover,
)

private fun <T> JSONArray.list(read: (JSONArray, Int) -> T): List<T> = (0 until length()).map { read(this, it) }
private fun <T> JSONObject.objects(key: String, read: (JSONObject) -> T): List<T> =
    getJSONArray(key).list { a, i -> read(a.getJSONObject(i)) }
private fun JSONArray.strings(): List<String> = list { a, i -> a.getString(i) }
private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key)
private fun JSONObject.texts(key: String): Map<String, String> {
    val o = getJSONObject(key)
    return o.keys().asSequence().associateWith { o.getString(it) }
}

private fun JSONObject.cover() = Cover(getString("name"), getString("title"), getString("text"))

/** assets/tecnicas.json: materiales, soportes y sus textos. */
fun parseCrafts(json: String): Crafts {
    val root = JSONObject(json)
    return Crafts(
        surfaces = root.objects("surfaces") { Surface(it.getString("id"), it.getString("name"), it.getString("text")) },
        techniques = root.objects("techniques") { t ->
            val phases = t.getJSONObject("phases")
            Technique(
                t.getString("id"), t.getString("name"), t.getString("text"),
                t.getJSONArray("surfaces").strings(), t.getJSONArray("need").strings(),
                PHASES.map { id ->
                    val p = phases.getJSONObject(id)
                    Phase(
                        p.getString("name"), p.getString("title"), p.getString("text"), p.getString("done"),
                        p.objects("how") { How(it.getString("title"), it.getString("text")) },
                        p.getString("why"), p.getString("tip"), p.getString("mistake"),
                    )
                },
            )
        },
    )
}

fun parseContent(json: String): Content {
    val root = JSONObject(json)
    val guide = root.getJSONObject("guide")
    val layers = root.getJSONObject("layerIntro")
    return Content(
        wheel = root.objects("wheel") {
            WheelColor(it.getString("id"), it.getString("name"), it.getString("hex"), it.optString("kind"), it.optString("temp"), it.optString("made"))
        },
        white = root.getString("white"),
        black = root.getString("black"),
        harmonies = root.objects("harmonies") { h ->
            HarmonyRule(
                h.getString("id"), h.optString("name"), h.getJSONArray("offsets").list { a, i -> a.getInt(i) },
                h.optString("level"), h.optString("short"), h.optString("see"), h.optString("mixed"), h.optString("use"), h.optString("angle"),
            )
        },
        paints = root.objects("paints") {
            Paint(it.getString("id"), it.getString("name"), it.getString("hex"), it.optDouble("strength", 1.0), it.optBoolean("basic"), it.optString("note"))
        },
        mixPresets = root.objects("mixPresets") { p ->
            MixPreset(
                p.getString("name"), p.optString("text"),
                p.getJSONArray("items").list { a, i -> a.getJSONArray(i).let { MixItem(it.getString(0), it.getInt(1)) } },
            )
        },
        layerIntro = LayerIntro(layers.optString("wet"), layers.optString("dry")),
        lessons = root.objects("lessons") { l ->
            Lesson(
                id = l.getString("id"),
                level = l.optString("level"),
                minutes = l.optInt("minutes"),
                title = l.optString("title"),
                summary = l.optString("summary"),
                blocks = l.objects("blocks") { b ->
                    Block(
                        text = b.text("text"), demo = b.text("demo"), tip = b.text("tip"),
                        colors = b.optJSONArray("colors")?.strings(),
                        a = b.text("a"), b = b.text("b"), mode = b.text("mode"), id = b.text("id"),
                        color = b.text("color"), center = b.text("center"), left = b.text("left"), right = b.text("right"), kind = b.text("kind"),
                    )
                },
                quiz = l.optJSONObject("quiz")?.let { q ->
                    Quiz(q.getString("q"), q.getJSONArray("options").strings(), q.getInt("answer"), q.optString("why"))
                },
            )
        },
        mira = root.getJSONObject("studio").getJSONObject("mira").cover(),
        listo = root.getJSONObject("studio").getJSONObject("listo").cover(),
        glossary = root.objects("glossary") { Term(it.getString("term"), it.optString("also"), it.optString("text")) },
        guide = GuideContent(
            steps = guide.objects("steps") {
                GuideStep(it.getString("id"), it.getString("title"), it.getString("view"), it.optString("why"), it.getJSONArray("how").strings())
            },
            colorText = guide.texts("colorText"),
            neutralText = guide.texts("neutralText"),
            harmonyText = guide.texts("harmonyText"),
            temperatureText = guide.texts("temperatureText"),
            contrastText = guide.texts("contrastText"),
        ),
    )
}
