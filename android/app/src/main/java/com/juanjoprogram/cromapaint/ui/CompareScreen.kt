// Mezclar → Comparar: dos mezclas lado a lado que parten del mismo color, o de dos distintos en «Libre».
package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.Pigment
import com.juanjoprogram.cromapaint.Sheet
import com.juanjoprogram.cromapaint.core.BASE_PARTS
import com.juanjoprogram.cromapaint.core.COMPARE_STEPS
import com.juanjoprogram.cromapaint.core.Side
import com.juanjoprogram.cromapaint.core.blend
import com.juanjoprogram.cromapaint.core.compare
import com.juanjoprogram.cromapaint.core.describe
import com.juanjoprogram.cromapaint.core.shift
import com.juanjoprogram.cromapaint.core.verdict
import kotlin.math.roundToInt

class Goal(val id: String, val name: String, val tip: String)

val GOALS = listOf(
    Goal("oscurecer", "Oscurecer", "El **complementario** cambia un poco el tono y es más fácil de controlar. El **negro** oscurece muy deprisa: añádelo poco a poco."),
    Goal("aclarar", "Aclarar", "El **blanco** da un tono pastel, más frío. Para una luz cálida, como la del sol, añade algo de **amarillo**."),
    Goal("apagar", "Apagar", "Con un color **vecino** la mezcla sigue viva. Con su **contrario** se apaga: así salen grises y marrones naturales."),
    Goal("libre", "Libre", "Elige las cuatro pinturas y compara lo que quieras."),
)

private fun amount(n: Double): String {
    val text = if (n % 1.0 == 0.0) n.toInt().toString() else n.toString().replace('.', ',')
    return "$text ${if (n == 1.0) "parte" else "partes"}"
}

@Composable
fun CompareScreen(vm: AppViewModel, toggle: @Composable () -> Unit) {
    val book = vm.book
    // Los 14 de la paleta: hay pinturas de tubo que también se llaman «blanco» por dentro.
    fun pigment(id: String) = book.choices.firstOrNull { it.id == id } ?: book[id]
    val bases = vm.cmpBases.map(::pigment)
    val adds = vm.cmpAdds.map(::pigment)
    val sides = List(2) { Side(bases[it].hex, adds[it].hex, adds[it].name.lowercase(), bases[it].name.lowercase()) }
    val mixed = remember(sides, vm.cmpParts, vm.cmpSame) { compare(sides[0], sides[1], vm.cmpParts, vm.cmpSame) }
    val both = listOf(mixed.first, mixed.second)
    val goal = GOALS.firstOrNull { it.id == vm.cmpGoal } ?: GOALS[0]
    val free = goal.id == "libre"
    Screen(
        "Mezclar",
        first = {
            toggle()
            AppCard {
                Segmented(GOALS.map { it.name }, GOALS.indexOf(goal), { vm.chooseGoal(GOALS[it].id) }, tight = true)
                // Las muestras se tocan: es la única forma de ver bien la diferencia.
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).testTag("muestras")) {
                    Row { (if (free) sides else sides.take(1)).forEach { Block(it.base, "Solo ${it.baseName}", null, 56, Modifier.weight(1f)) } }
                    Row { sides.forEachIndexed { i, s -> Block(both[i].hex, "Con ${s.name}", describe(both[i].hex, book.wheel), 148, Modifier.weight(1f)) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (free) {
                        Pick("Mezcla 1", bases[0], "base1", Modifier.weight(1f)) { vm.sheet = Sheet.CMP_BASE1 }
                        Pick("Mezcla 2", bases[1], "base2", Modifier.weight(1f)) { vm.sheet = Sheet.CMP_BASE2 }
                    } else {
                        Pick("Color de partida", bases[0], "base1", Modifier.weight(1f)) { vm.sheet = Sheet.CMP_BASE1 }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val label = if (free || LocalDensity.current.fontScale > 1.15f) "Con" else "Mezclado con"
                    Pick(label, adds[0], "con1", Modifier.weight(1f)) { vm.sheet = Sheet.CMP_ADD1 }
                    Pick(label, adds[1], "con2", Modifier.weight(1f)) { vm.sheet = Sheet.CMP_ADD2 }
                }
            }
            AppCard {
                val now = amount(vm.cmpParts.toDouble())
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Body("Cuánto añades", style = MaterialTheme.typography.titleMedium)
                    Soft(now)
                }
                Slider(
                    value = vm.cmpParts.toFloat(),
                    onValueChange = { vm.cmpParts = it.roundToInt() },
                    valueRange = 0f..10f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = Ui.text, inactiveTrackColor = Ui.sliderTrack, activeTickColor = Ui.none, inactiveTickColor = Ui.none,
                    ),
                    modifier = Modifier.testTag("comparar_partes").semantics {
                        contentDescription = "Cuánto añades"
                        stateDescription = now
                    },
                )
                Segmented(listOf("Misma cantidad", "Misma claridad"), if (vm.cmpSame) 1 else 0, { vm.cmpSame = it == 1 })
                val from = if (free) "cada color de partida" else sides[0].baseName
                Soft(
                    "Por cada $BASE_PARTS partes de $from" + if (vm.cmpSame) {
                        ": ${amount(both[0].parts)} de ${sides[0].name} y ${amount(both[1].parts)} de ${sides[1].name}."
                    } else ".",
                )
            }
        },
        second = {
            AppCard {
                Heading("Qué cambia")
                val lines = remember(goal, sides, mixed) { verdict(book.wheel, goal.id, sides[0], sides[1], mixed, vm.cmpParts, vm.cmpSame) }
                Column(Modifier.testTag("que_cambia").semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp)) {
                    lines.forEach { Body(it) }
                }
                Body(goal.tip, Modifier.fillMaxWidth().clip(ControlShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)).padding(16.dp))
            }
            AppCard {
                Heading("Así queda en una bola")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    sides.forEachIndexed { i, s ->
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                            Ball(s.base, both[i].hex)
                            Body("Con ${s.name}")
                        }
                    }
                }
            }
            Ladder(vm, sides)
        },
    )
}

@Composable
private fun Block(hex: String, top: String, bottom: String?, high: Int, modifier: Modifier) {
    Column(
        modifier.height(high.dp).background(colorOf(hex)).padding(horizontal = 14.dp, vertical = 10.dp),
        if (bottom == null) Arrangement.Center else Arrangement.Bottom,
    ) {
        Text(top, color = inkOf(hex), style = MaterialTheme.typography.bodySmall)
        if (bottom != null) {
            Text(bottom.replaceFirstChar { it.uppercase() }, color = inkOf(hex), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Pick(label: String, pigment: Pigment, tag: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 60.dp).clip(ControlShape).background(Ui.surfaceHigh).testTag(tag)
            .clickable(role = Role.Button, onClickLabel = "Cambiar color", onClick = onClick).padding(10.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Dot(pigment.hex, 36.dp)
        Column {
            Text(label, color = Ui.textSoft, style = MaterialTheme.typography.bodySmall)
            Text(pigment.name, color = Ui.text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Una bola con el color de partida y la mezcla en su sombra, o en su luz si aclara. */
@Composable
private fun Ball(base: String, hex: String) {
    val dark = shift(base, hex) <= 0
    Canvas(Modifier.size(132.dp).clip(CircleShape)) {
        val u = size.width / 92f
        drawRect(colorOf(if (dark) hex else base))
        if (dark) drawCircle(colorOf(base), 44 * u, Offset(34 * u, 32 * u)) else drawCircle(colorOf(hex), 22 * u, Offset(31 * u, 29 * u))
    }
}

@Composable
private fun ColumnScope.Ladder(vm: AppViewModel, sides: List<Side>) {
    val steps = remember(sides) { COMPARE_STEPS.map { n -> sides.map { blend(it.base, it.add, n.toDouble()) } } }
    AppCard {
        Heading("De menos a más")
        Soft("Las dos mezclas con la misma cantidad. Toca una para verla arriba.")
        Soft("Con ${sides[0].name}")
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            COMPARE_STEPS.forEachIndexed { i, n ->
                val on = n == vm.cmpParts
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).testTag("escala_$n")
                        .selectable(selected = on, role = Role.Button, onClick = { vm.cmpParts = n })
                        .semantics { contentDescription = "Añadir ${amount(n.toDouble())}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.clip(RoundedCornerShape(12.dp))) {
                        steps[i].forEach { Box(Modifier.fillMaxWidth().height(46.dp).background(colorOf(it))) }
                    }
                    Text(
                        "$n",
                        Modifier.padding(top = 4.dp).clip(CircleShape).background(if (on) Ui.text else Ui.none).padding(horizontal = 8.dp),
                        color = if (on) Ui.bg else Ui.textSoft, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    )
                }
            }
        }
        Soft("Con ${sides[1].name}")
    }
}
