// Mezclar en el lienzo: una capa de pintura sobre otra, con el dedo.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.Pigment
import com.juanjoprogram.cromapaint.Sheet
import com.juanjoprogram.cromapaint.core.glaze
import com.juanjoprogram.cromapaint.paint.BRUSHES
import com.juanjoprogram.cromapaint.paint.PRESSURES
import com.juanjoprogram.cromapaint.paint.wetTables
import com.juanjoprogram.cromapaint.core.describe
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CanvasScreen(vm: AppViewModel, toggle: @Composable () -> Unit) {
    val under = vm.book[vm.under]
    val over = vm.book[vm.over]
    val wet = vm.wet
    // Último punto pintado: de ahí se lee el color que ha salido.
    var spot by remember { mutableStateOf<Offset?>(sampleSpot(0)) }
    LaunchedEffect(under, over) {
        val tables = withContext(Dispatchers.Default) { wetTables(under.hex, over.hex, vm.book.white.hex) }
        vm.canvas.use(tables)
        vm.canvasVersion++
    }
    LaunchedEffect(wet) {
        if (vm.canvas.wet != wet) {
            vm.canvas.wet = wet
            spot = sampleSpot(0)
            vm.canvasVersion++
        }
    }
    Screen(
        "Mezclar",
        first = {
            toggle()
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Choice("Debajo", under, { vm.sheet = Sheet.UNDER }, Modifier.weight(1f))
                    IconButton48(Icons.Swap, "Intercambiar los colores", {
                        val previous = vm.under
                        vm.under = vm.over
                        vm.over = previous
                    })
                    Choice("Encima", over, { vm.sheet = Sheet.OVER }, Modifier.weight(1f))
                }
                Segmented(listOf("Fresco", "Seco"), if (wet) 0 else 1, { vm.wet = it == 0 })
                Soft(if (wet) vm.book.content.layerIntro.wet else vm.book.content.layerIntro.dry)
            }
            PaintArea(vm) { spot = it }
            Readout(vm, spot, under, over)
            Tool("Tamaño", BRUSHES.map { it.first }, vm.brush) { vm.brush = it }
            Tool("Presión", PRESSURES.map { it.name }, vm.pressure) { vm.pressure = it }
            // En seco no hay nada que remover: el pincel siempre lleva pintura.
            if (wet) Tool("El pincel va", listOf("Con pintura", "Solo mezclar"), if (vm.cleanBrush) 1 else 0) { vm.cleanBrush = it == 1 }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Dar pincelada", {
                    val offset = listOf(-70, 40, -20, 70, 0)[vm.strokes++ % 5]
                    vm.canvas.sample(offset, vm.brush, vm.pressure, vm.cleanBrush)
                    spot = sampleSpot(offset)
                    vm.canvasVersion++
                }, Modifier.weight(1f))
                PillButton("Limpiar", {
                    vm.canvas.clear()
                    spot = null
                    vm.canvasVersion++
                }, Modifier.weight(1f))
            }
        },
        second = {
            AppCard {
                Heading("El orden importa")
                Soft("Los mismos dos colores, con la capa de abajo ya seca.")
                Order(under, over)
                Order(over, under)
            }
        },
    )
}

@Composable
private fun Choice(label: String, pigment: Pigment, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.heightIn(min = 68.dp).clip(ControlShape).background(Ui.surfaceHigh).testTag(label)
            .clickable(role = Role.Button, onClickLabel = "Cambiar color", onClick = onClick).padding(8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Dot(pigment.hex, 36.dp)
        Column {
            Text(label, color = Ui.textSoft, style = MaterialTheme.typography.bodySmall)
            Text(pigment.name, color = Ui.text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Centro de la pincelada de muestra. */
private fun sampleSpot(offset: Int) = Offset(240f, 360 * 0.62f + offset - 45 + 22 * sin(3.5f))

@Composable
private fun Tool(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Soft(label, Modifier.width(88.dp))
        Segmented(options, selected, onSelect, Modifier.weight(1f))
    }
}

/** Dice qué ha salido donde acabas de pintar. */
@Composable
private fun Readout(vm: AppViewModel, spot: Offset?, under: Pigment, over: Pigment) {
    vm.canvasVersion
    val seen = spot?.let { vm.canvas.look(it.x, it.y) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(ControlShape).background(Ui.surface).testTag("lectura")
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        if (seen == null) {
            Soft("Pinta y te digo qué color sale.")
            return@Row
        }
        val hex = "#%06x".format(seen.color and 0xFFFFFF)
        val (a, b) = under.name.lowercase() to over.name.lowercase()
        val part = (seen.share * 100).roundToInt()
        val what = when {
            vm.canvas.wet -> if (seen.film < 0.08f) "Aquí casi no hay pintura" else "${100 - part} % de $a y $part % de $b"
            seen.coat < 0.02f -> "Aquí no has pintado"
            else -> {
                val thick = if (seen.coat < 0.15f) "muy fina" else if (seen.coat < 0.45f) "fina" else if (seen.coat < 1.2f) "media" else "gruesa"
                "Capa $thick de $b" + if (seen.onBase) " sobre $a" else ""
            }
        }
        Dot(hex, 40.dp)
        Column {
            Body(describe(hex, vm.book.wheel).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
            Soft(what)
        }
    }
}

@Composable
private fun PaintArea(vm: AppViewModel, onSpot: (Offset) -> Unit) {
    val canvas = vm.canvas
    val image = remember(canvas) { canvas.bitmap.asImageBitmap() }
    val tell by rememberUpdatedState(onSpot)
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(canvas.width.toFloat() / canvas.height)
            .clip(CardShape)
            .testTag("lienzo")
            .semantics {
                contentDescription = "Lienzo para pintar: ${vm.book[vm.over].name} encima de ${vm.book[vm.under].name}"
                customActions = listOf(
                    CustomAccessibilityAction("Dar pincelada") {
                        canvas.sample(0, vm.brush, vm.pressure, vm.cleanBrush)
                        tell(sampleSpot(0))
                        vm.canvasVersion++
                        true
                    },
                )
            }
            .pointerInput(canvas) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // Consumido desde el principio: la página no se desplaza al pintar.
                    down.consume()
                    val scale = canvas.width.toFloat() / size.width
                    var last = down.position * scale
                    // Solo los lápices dicen cuánto se aprieta; con el dedo manda «Presión».
                    val pen = down.type == PointerType.Stylus
                    var force = if (pen) 0.3f + 1.4f * down.pressure.coerceIn(0f, 1f) else 1f
                    canvas.begin(vm.brush, vm.pressure, vm.cleanBrush)
                    canvas.dab(last.x, last.y, force)
                    vm.canvasVersion++
                    // Los tramos muy cortos se juntan para que la carga no dependa de la velocidad del dedo.
                    fun to(p: Offset) {
                        val next = p * scale
                        if ((next - last).getDistance() < 3f) return
                        canvas.stroke(last.x, last.y, next.x, next.y, force)
                        last = next
                    }
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        if (pen) force = 0.3f + 1.4f * change.pressure.coerceIn(0f, 1f)
                        change.historical.forEach { to(it.position) }
                        to(change.position)
                        vm.canvasVersion++
                    }
                    tell(last)
                    vm.canvasVersion++
                }
            },
    ) {
        vm.canvasVersion // Al leerlo aquí, cada pincelada vuelve a dibujar.
        drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    }
}

@Composable
private fun Order(under: Pigment, over: Pigment) {
    val colors = remember(under, over) {
        listOf("Capa fina" to glaze(under.hex, over.hex, 0.5), "Capa gruesa" to glaze(under.hex, over.hex, 2.5))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Body("${under.name} y luego ${over.name.lowercase()}", style = MaterialTheme.typography.labelLarge)
        Chips(colors)
    }
}
