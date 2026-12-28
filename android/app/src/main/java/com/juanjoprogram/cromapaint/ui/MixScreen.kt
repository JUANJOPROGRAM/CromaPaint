package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import com.juanjoprogram.cromapaint.core.difference
import com.juanjoprogram.cromapaint.core.hexToLab
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.ColorBook
import com.juanjoprogram.cromapaint.Sheet
import com.juanjoprogram.cromapaint.core.describe
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MixScreen(vm: AppViewModel) {
    if (vm.rings == null) {
        Screen("Mezclar", first = { Soft("Preparando las pinturas…") }, second = {})
        return
    }
    val toggle: @Composable () -> Unit = {
        Segmented(listOf("En la paleta", "En el lienzo", "Comparar"), vm.mixMode, { vm.mixMode = it })
    }
    if (vm.mixMode == 1) {
        CanvasScreen(vm, toggle)
    } else if (vm.mixMode == 2) {
        CompareScreen(vm, toggle)
    } else {
        Screen("Mezclar", first = { toggle(); Result(vm) }, second = { Explanation(vm) })
    }
}

@Composable
private fun ColumnScope.Result(vm: AppViewModel) {
    val items = vm.mixItems
    val used = items.filter { it.second > 0 }
    val result = remember(items) { vm.book.mixOf(items) }
    val name = if (used.isEmpty()) "nada todavía" else remember(result) { describe(result, vm.book.wheel) }
    AppCard {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            // Mancha de pintura, no un círculo perfecto.
            val blob = RoundedCornerShape(topStartPercent = 48, topEndPercent = 52, bottomEndPercent = 55, bottomStartPercent = 45)
            Box(
                Modifier.size(190.dp, 160.dp).clip(blob)
                    .background(if (used.isEmpty()) Ui.surfaceHigh else colorOf(result))
                    .border(1.dp, Ui.swatchBorder, blob),
            )
            Row(
                Modifier.testTag("resultado").semantics(mergeDescendants = true) {
                    stateDescription = result
                    liveRegion = LiveRegionMode.Polite
                },
                Arrangement.spacedBy(6.dp),
            ) {
                Text("Sale", Modifier.alignByBaseline(), color = Ui.textSoft, style = MaterialTheme.typography.bodyMedium)
                Text(name, Modifier.alignByBaseline(), color = Ui.text, style = MaterialTheme.typography.titleLarge)
            }
            Proportions(vm.book, used)
        }
    }
    Paints(vm)
}

private fun parts(n: Int) = "$n ${if (n == 1) "parte" else "partes"}"

@Composable
private fun Proportions(book: ColorBook, used: List<Pair<String, Int>>) {
    val text = used.joinToString(", ") { "${parts(it.second)} de ${book[it.first].name}" }.ifEmpty { "sin pintura" }
    Row(
        Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Ui.surfaceHigh)
            .semantics { contentDescription = "Proporción: $text" },
        Arrangement.spacedBy(2.dp),
    ) {
        used.forEach { (id, n) -> Box(Modifier.weight(n.toFloat()).height(14.dp).background(colorOf(book[id].hex))) }
    }
}

@Composable
private fun Paints(vm: AppViewModel) {
    val items = vm.mixItems
    AppCard {
        items.forEachIndexed { index, (id, count) ->
            val pigment = vm.book[id]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Dot(pigment.hex, 44.dp)
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Body(pigment.name, Modifier.weight(1f), MaterialTheme.typography.titleMedium)
                        Soft(parts(count))
                    }
                    Slider(
                        value = count.toFloat(),
                        onValueChange = { v -> vm.mixItems = items.toMutableList().also { it[index] = id to v.roundToInt() } },
                        valueRange = 0f..10f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = Ui.text,
                            activeTrackColor = colorOf(pigment.hex),
                            inactiveTrackColor = Ui.sliderTrack,
                            activeTickColor = Ui.none,
                            inactiveTickColor = Ui.none,
                        ),
                        modifier = Modifier.testTag("partes_$index").semantics {
                            contentDescription = "Cantidad de ${pigment.name}"
                            stateDescription = parts(count)
                        },
                    )
                }
                IconButton48(
                    Icons.Minus, "Quitar ${pigment.name}",
                    { vm.mixItems = items.filterIndexed { i, _ -> i != index } },
                    Modifier.clip(CircleShape).background(Ui.surfaceHigh),
                    enabled = items.size > 2,
                )
            }
        }
        if (items.size < 4) {
            PillButton("Añadir color", { vm.sheet = Sheet.ADD_PAINT }, Modifier.fillMaxWidth(), icon = Icons.Plus)
        }
    }
}

@Composable
private fun Explanation(vm: AppViewModel) {
    val items = vm.mixItems
    AppCard {
        Heading("Qué está pasando")
        val lines = remember(items) { explain(vm.book, items.filter { it.second > 0 }, vm.book.mixOf(items)) }
        Column(Modifier.testTag("explicacion"), Arrangement.spacedBy(8.dp)) { lines.forEach { Body(it) } }
    }
    if (items.size == 2) Ratios(vm, items)
    Presets(vm)
}

private val RATIOS = listOf(6 to 1, 4 to 1, 2 to 1, 1 to 1, 1 to 2, 1 to 4, 1 to 6)

@Composable
private fun Ratios(vm: AppViewModel, items: List<Pair<String, Int>>) {
    val (a, b) = items.map { it.first }
    val mixes = remember(a, b) { RATIOS.map { vm.book.mixOf(listOf(a to it.first, b to it.second)) } }
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(Ui.surface).padding(horizontal = 12.dp, vertical = 20.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Heading("Si cambias la cantidad", Modifier.padding(horizontal = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            RATIOS.forEachIndexed { i, (x, y) ->
                val on = items[0].second * y == items[1].second * x && items[0].second > 0
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .selectable(selected = on, role = Role.Button, onClick = { vm.mixItems = listOf(a to x, b to y) })
                        .semantics { contentDescription = "${parts(x)} de ${vm.book[a].name} y ${parts(y)} de ${vm.book[b].name}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(12.dp)).background(colorOf(mixes[i]))
                            .border(if (on) 3.dp else 1.dp, if (on) Ui.selection else Ui.swatchBorder, RoundedCornerShape(12.dp)),
                    )
                    Text("$x·$y", color = Ui.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(12.dp)) {
            Soft("Más ${vm.book[a].name.lowercase()}", Modifier.weight(1f))
            Text(
                "Más ${vm.book[b].name.lowercase()}", Modifier.weight(1f), color = Ui.textSoft,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun Presets(vm: AppViewModel) {
    AppCard {
        Heading("Prueba esto")
        vm.book.content.mixPresets.chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                row.forEach { preset ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(ControlShape).background(Ui.surfaceHigh)
                            .clickable(role = Role.Button) { vm.mixItems = preset.items.map { it.id to it.parts } }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        Arrangement.spacedBy(6.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                            preset.items.forEach { Dot(vm.book[it.id].hex, 26.dp) }
                        }
                        Body(preset.name, style = MaterialTheme.typography.labelLarge)
                        Body(preset.text, style = MaterialTheme.typography.bodySmall, color = Ui.textSoft)
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

private val PRIMARIES = listOf("amarillo", "rojo", "azul")

/** Frases de «Qué está pasando» (las mismas que la web). */
fun explain(book: ColorBook, used: List<Pair<String, Int>>, result: String): List<String> {
    if (used.isEmpty()) return listOf("No hay pintura en la mezcla. **Sube la cantidad** de algún color.")
    fun name(id: String) = book[id].name.lowercase()
    if (used.size == 1) return listOf("Solo hay **${name(used[0].first)}**. Sube otro color para ver qué pasa.")
    val order = book.content.wheel.map { it.id }
    val hues = used.map { it.first }.filter { it in order }
    fun gap(a: String, b: String) = abs(order.indexOf(a) - order.indexOf(b)).let { minOf(it, 12 - it) }
    val pairs = hues.indices.flatMap { i -> (i + 1 until hues.size).map { hues[i] to hues[it] } }
    val ids = used.map { it.first }
    val lines = mutableListOf<String>()
    val opposite = pairs.firstOrNull { gap(it.first, it.second) == 6 }
    when {
        ids.containsAll(PRIMARIES) ->
            lines += "Están los **tres primarios** juntos: se anulan entre sí y aparece un **marrón**."
        opposite != null ->
            lines += "**${book[opposite.first].name}** y **${name(opposite.second)}** son complementarios: **se apagan**. Así salen marrones y grises."
        used.size == 2 && ids.all { it in PRIMARIES } -> lines += "Son dos **primarios**: juntos dan un **secundario**."
        hues.size > 1 && pairs.all { gap(it.first, it.second) <= 2 } ->
            lines += "Son **análogos**, vecinos en el círculo: la mezcla **sigue limpia**."
        hues.size > 1 && pairs.any { gap(it.first, it.second) == 5 } ->
            lines += "Hay dos colores **casi opuestos**: la mezcla pierde bastante intensidad."
        hues.size > 1 -> lines += "Son colores separados en el círculo: sale un color intermedio, algo menos vivo."
    }
    if ("blanco" in ids) lines += "El **blanco** aclara y también quita un poco de viveza."
    if ("negro" in ids) lines += "El **negro** oscurece y apaga el color."
    val most = used.reduce { a, b -> if (b.second > a.second) b else a }
    fun distance(p: Pair<String, Int>) = difference(book[p.first].hex, result)
    val closest = used.reduce { a, b -> if (distance(b) < distance(a)) b else a }
    fun light(p: Pair<String, Int>) = hexToLab(book[p.first].hex)[0]
    when {
        closest.second < most.second && light(closest) < light(most) ->
            lines += "Aunque hay menos **${name(closest.first)}**, se impone: los colores oscuros dominan."
        used.all { it == most || it.second < most.second } ->
            lines += "Manda el **${name(most.first)}**: es el que más partes tiene."
        // Si el resultado no se parece claramente a ninguno, decirlo solo confundiría.
        distance(closest) < 0.55 * used.maxOf { distance(it) } ->
            lines += "Con partes iguales, el **${name(closest.first)}** pesa más."
    }
    return lines
}
