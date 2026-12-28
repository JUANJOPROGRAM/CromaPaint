// Demostraciones de las lecciones: todas se tocan.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.core.Block
import com.juanjoprogram.cromapaint.core.Portion
import com.juanjoprogram.cromapaint.core.describe
import com.juanjoprogram.cromapaint.core.glaze
import com.juanjoprogram.cromapaint.core.mix
import kotlin.math.roundToInt

@Composable
fun Demo(vm: AppViewModel, block: Block) {
    AppCard {
        when (block.demo) {
            "swatches" -> Swatches(vm, block.colors.orEmpty())
            "mix" -> MixDemo(vm, block.a.orEmpty(), block.b.orEmpty())
            "harmony" -> HarmonyDemo(vm, block.id.orEmpty(), block.color.orEmpty())
            "layers" -> Layers(vm, block.a.orEmpty(), block.b.orEmpty(), block.mode == "wet")
            "contrast" -> Contrast(vm, block.center.orEmpty(), block.left.orEmpty(), block.right.orEmpty())
            "venn" -> Venn(block.kind == "luz")
        }
    }
}

@Composable
private fun Swatches(vm: AppViewModel, ids: List<String>) {
    ids.chunked(3).forEach { row -> Chips(row.map { vm.book[it].name to vm.book[it].hex }) }
}

private fun parts(n: Int) = "$n ${if (n == 1) "parte" else "partes"}"

@Composable
private fun MixDemo(vm: AppViewModel, a: String, b: String) {
    var amount by rememberSaveable { mutableIntStateOf(3) }
    val first = vm.book[a]
    val second = vm.book[b]
    val result = remember(a, b, amount) {
        mix(listOf(Portion(first.hex, 10.0 - amount, first.strength), Portion(second.hex, amount.toDouble(), second.strength)))
    }
    val text = "${parts(10 - amount)} de ${first.name.lowercase()} y $amount de ${second.name.lowercase()}: " +
        remember(result) { describe(result, vm.book.wheel) }
    Box(Modifier.fillMaxWidth().height(120.dp).clip(ControlShape).background(colorOf(result)))
    Text(text, Modifier.fillMaxWidth(), color = Ui.text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Dot(first.hex, 32.dp)
        Slider(
            value = amount.toFloat(),
            onValueChange = { amount = it.roundToInt() },
            valueRange = 0f..10f,
            steps = 9,
            colors = SliderDefaults.colors(activeTickColor = Ui.none, inactiveTickColor = Ui.none),
            modifier = Modifier.weight(1f).semantics {
                contentDescription = "De ${first.name} a ${second.name}"
                stateDescription = text
            },
        )
        Dot(second.hex, 32.dp)
    }
}

@Composable
private fun HarmonyDemo(vm: AppViewModel, id: String, color: String) {
    val rule = vm.book.content.harmonies.firstOrNull { it.id == id } ?: return
    val rings = vm.rings ?: return
    val wheel = vm.book.content.wheel
    var selected by rememberSaveable { mutableIntStateOf(wheel.indexOfFirst { it.id == color }.coerceAtLeast(0)) }
    WheelView(
        rings, wheel.map { it.name }, wheel.map { it.temp }, selected, rule.offsets, { selected = it },
        maxSize = 280.dp, showLabel = false,
    )
    Text(
        "${rule.name}. Toca o gira el círculo.", Modifier.fillMaxWidth(), color = Ui.textSoft,
        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
    )
    Chips(rule.offsets.map { wheel[(selected + it + 12) % 12].let { c -> c.name to c.hex } })
}

@Composable
private fun Layers(vm: AppViewModel, a: String, b: String, wet: Boolean) {
    val under = vm.book[a]
    val over = vm.book[b]
    val colors = remember(a, b, wet) {
        // En seco los grosores van más juntos al principio, que es donde se nota la veladura.
        List(5) { i ->
            if (wet) {
                val t = i * 0.25
                mix(listOf(Portion(under.hex, 1 - 0.85 * t), Portion(over.hex, 0.85 * t)))
            } else {
                glaze(under.hex, over.hex, listOf(0.0, 0.2, 0.5, 1.1, 5.0)[i])
            }
        }
    }
    val label = "${over.name} sobre ${under.name.lowercase()} ${if (wet) "fresco" else "seco"}, de capa fina a gruesa: " +
        remember(colors) { colors.joinToString(", ") { describe(it, vm.book.wheel) } }
    Row(Modifier.fillMaxWidth().height(110.dp).clip(ControlShape).semantics(mergeDescendants = true) { contentDescription = label }) {
        colors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(colorOf(it))) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Soft("Solo ${under.name.lowercase()}", Modifier.weight(1f))
        Text(
            "Más ${over.name.lowercase()} encima", Modifier.weight(1f), color = Ui.textSoft,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun Contrast(vm: AppViewModel, center: String, left: String, right: String) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.clip(ControlShape)) {
        listOf(left, right).forEach { id ->
            Box(
                Modifier.weight(1f).height(170.dp).background(if (hidden) Ui.bg else colorOf(vm.book[id].hex))
                    .semantics { contentDescription = "Mismo color sobre ${if (hidden) "ningún fondo" else vm.book[id].name.lowercase()}" },
                Alignment.Center,
            ) {
                Box(Modifier.size(64.dp).background(colorOf(center)))
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(hidden, role = Role.Switch) { hidden = it },
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Body("Quitar los fondos", Modifier.weight(1f))
        Switch(hidden, null)
    }
}

/** Nombre de una zona, sitio (sobre 300 x 270) y si lleva letra clara. */
private class Zone(val name: String, val x: Float, val y: Float, val white: Boolean = false)

private val CENTERS = listOf(150f to 100f, 108f to 173f, 192f to 173f)

@Composable
private fun Venn(light: Boolean) {
    // Primarios de pantalla y de imprenta: aquí se mezclan luz y tinta, no pintura.
    val colors = if (light) Ui.lightPrimaries else Ui.inkPrimaries
    val zones = if (light) {
        listOf(
            Zone("Rojo", 150f, 58f), Zone("Verde", 72f, 196f), Zone("Azul", 228f, 196f, true),
            Zone("Amarillo", 108f, 124f), Zone("Magenta", 192f, 124f), Zone("Cian", 150f, 193f), Zone("Blanco", 150f, 149f),
        )
    } else {
        listOf(
            Zone("Amarillo", 150f, 58f), Zone("Cian", 72f, 196f), Zone("Magenta", 228f, 196f),
            Zone("Verde", 108f, 124f), Zone("Rojo", 192f, 124f), Zone("Azul", 150f, 193f, true), Zone("Casi\nnegro", 150f, 149f, true),
        )
    }
    val description = if (light) {
        "Mezcla de luz. Rojo y verde dan amarillo, rojo y azul dan magenta, verde y azul dan cian; los tres juntos, blanco."
    } else {
        "Mezcla de tinta. Amarillo y cian dan verde, amarillo y magenta dan rojo, cian y magenta dan azul; los tres juntos, casi negro."
    }
    val measurer = rememberTextMeasurer()
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Canvas(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .aspectRatio(300f / 270f)
                .clip(ControlShape)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .semantics { contentDescription = description },
        ) {
            val unit = size.width / 300
            drawRect(if (light) Ui.pureBlack else Ui.pureWhite)
            CENTERS.forEachIndexed { i, (x, y) ->
                drawCircle(
                    colors[i], 75 * unit, Offset(x * unit, y * unit),
                    blendMode = if (light) BlendMode.Screen else BlendMode.Multiply,
                )
            }
            zones.forEach { zone ->
                val text = measurer.measure(
                    zone.name,
                    TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = if (zone.white) Ui.pureWhite else Ui.pureBlack),
                )
                drawText(text, topLeft = Offset(zone.x * unit - text.size.width / 2, zone.y * unit - text.size.height / 2))
            }
        }
    }
}
