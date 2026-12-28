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
import com.juanjoprogram.cromapaint.paint.layerTables
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CanvasScreen(vm: AppViewModel, toggle: @Composable () -> Unit) {
    val under = vm.book[vm.under]
    val over = vm.book[vm.over]
    val wet = vm.wet
    LaunchedEffect(under, over, wet) {
        val tables = withContext(Dispatchers.Default) { layerTables(under, over, vm.book.white.hex, wet) }
        vm.canvas.use(tables)
        vm.canvasVersion++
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
            PaintArea(vm)
            Segmented(BRUSHES.map { it.first }, vm.brush, { vm.brush = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Dar pincelada", {
                    vm.canvas.sample(listOf(-70, 40, -20, 70, 0)[vm.strokes++ % 5], vm.brush)
                    vm.canvasVersion++
                }, Modifier.weight(1f))
                PillButton("Limpiar", {
                    vm.canvas.clear()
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

@Composable
private fun PaintArea(vm: AppViewModel) {
    val canvas = vm.canvas
    val image = remember(canvas) { canvas.bitmap.asImageBitmap() }
    val brush by rememberUpdatedState(vm.brush)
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
                        canvas.sample(0, brush)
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
                    canvas.dab(last.x, last.y, brush)
                    vm.canvasVersion++
                    // Los tramos muy cortos se juntan para que la carga no dependa de la velocidad del dedo.
                    fun to(p: Offset) {
                        val next = p * scale
                        if ((next - last).getDistance() < 3f) return
                        canvas.stroke(last.x, last.y, next.x, next.y, brush)
                        last = next
                    }
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        change.historical.forEach { to(it.position) }
                        to(change.position)
                        vm.canvasVersion++
                    }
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
