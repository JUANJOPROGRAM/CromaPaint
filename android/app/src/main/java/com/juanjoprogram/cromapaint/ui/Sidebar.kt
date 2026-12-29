// Pantallas anchas: barra lateral de cristal y, detrás, una rueda grande que gira con el color elegido.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.Sheet
import com.juanjoprogram.cromapaint.ui.glass.GlassBackdrop
import com.juanjoprogram.cromapaint.ui.glass.GlassTab
import com.juanjoprogram.cromapaint.ui.glass.liquidGlass

/** Lo que ocupa la barra lateral: 16 de margen, 232 de barra y 16 de aire. */
val SIDEBAR_SPACE = 264.dp
/** Con la barra guardada solo queda el sitio del botón que la saca. */
val SIDEBAR_STUB = 56.dp

private fun DrawScope.colorWheel(hexes: List<String>, inner: Float) {
    val outer = size.minDimension / 2
    val ring = outer - inner * outer
    val radius = outer - ring / 2
    hexes.forEachIndexed { i, hex ->
        drawArc(
            colorOf(hex), startAngle = i * 30f - 90f - 14f, sweepAngle = 28f, useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius), size = Size(radius * 2, radius * 2),
            style = Stroke(ring),
        )
    }
}

/** La rueda que asoma tras la barra: es lo que el cristal dobla. Va dentro de la copia de fondo. */
@Composable
fun BackWheel(vm: AppViewModel) {
    val reduce = LocalReduceMotion.current
    // Gira por el camino más corto y deja el color elegido asomando a la derecha.
    val turns = remember { intArrayOf(2 - vm.selected) }
    val target = remember(vm.selected) {
        turns[0] += ((2 - vm.selected - turns[0]) % 12 + 18) % 12 - 6
        turns[0]
    }
    val angle by animateFloatAsState(
        target * 30f, if (reduce) snap() else spring(dampingRatio = 0.85f, stiffness = 60f), label = "rueda",
    )
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val hexes = vm.book.content.wheel.map { it.hex }
        Canvas(Modifier.offset((-196).dp, maxHeight - 300.dp).size(420.dp).graphicsLayer {}) {
            rotate(angle) { colorWheel(hexes, 0.43f) }
        }
    }
}

@Composable
fun Sidebar(vm: AppViewModel, tabs: List<GlassTab>, backdrop: GlassBackdrop, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val accent = MaterialTheme.colorScheme.primary
    val mark by animateFloatAsState(
        vm.tab.toFloat(), if (reduce) snap() else spring(dampingRatio = 0.72f, stiffness = 320f), label = "marca",
    )
    // Lo que se lleva arrastrada hacia la izquierda.
    var drag by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier.statusBarsPadding().navigationBarsPadding().padding(16.dp).width(232.dp).fillMaxHeight()
            .graphicsLayer { translationX = drag }
            .testTag("lateral")
            .pointerInput(vm) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -60.dp.toPx()) vm.sidebar = false; drag = 0f },
                    onDragCancel = { drag = 0f },
                ) { change, amount ->
                    change.consume()
                    total += amount
                    drag = total.coerceAtMost(0f)
                }
            }
            .liquidGlass(backdrop, cornerRadius = 30.dp, behind = Ui.bg),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(horizontal = 12.dp, vertical = 16.dp),
            Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically,
                ) {
                    val hexes = vm.book.content.wheel.map { it.hex }
                    Canvas(Modifier.size(32.dp)) { colorWheel(hexes, 0.45f) }
                    Text(
                        "CromaPaint", Modifier.weight(1f), color = Ui.onGlass,
                        style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    )
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .clickable(role = Role.Button) { vm.sidebar = false }
                            .semantics { contentDescription = "Ocultar la barra lateral" },
                        Alignment.Center,
                    ) {
                        Icon(Icons.Panel, null, Modifier.size(22.dp), Ui.onGlass)
                    }
                }
                Box(Modifier.selectableGroup()) {
                    Box(
                        Modifier.offset(y = 52.dp * mark).fillMaxWidth().height(48.dp)
                            .clip(RoundedCornerShape(18.dp)).background(Ui.sidePill),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        tabs.forEachIndexed { i, tab ->
                            SideItem(
                                tab.icon, tab.label, if (i == vm.tab) accent else Ui.onGlass,
                                Modifier.testTag("tab_${tab.id}").selectable(i == vm.tab, role = Role.Tab) { vm.tab = i },
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(2.dp)) {
                // En el taller no flota el botón: taparía el cuadro.
                if (vm.tab == 2 && vm.studio != null) {
                    SideItem(Icons.Chat, "Preguntar", Ui.onGlass, Modifier.testTag("preguntar_lado").clickable(role = Role.Button) { vm.asking = true })
                }
                SideItem(
                    if (Ui.light) Icons.Moon else Icons.Sun, if (Ui.light) "Modo oscuro" else "Modo claro", Ui.onGlass,
                    Modifier.clickable(role = Role.Button) { vm.theme = if (Ui.light) "oscuro" else "claro" },
                )
                SideItem(Icons.Settings, "Ajustes", Ui.onGlass, Modifier.clickable(role = Role.Button) { vm.sheet = Sheet.SETTINGS })
            }
        }
    }
}

/** El borde de la pantalla: arrastrar desde él saca la barra guardada. */
@Composable
fun SidebarLip(vm: AppViewModel, modifier: Modifier = Modifier) {
    Box(
        modifier.statusBarsPadding().padding(top = 76.dp).width(24.dp).fillMaxHeight().testTag("borde_lateral")
            .pointerInput(vm) {
                var total = 0f
                detectHorizontalDragGestures(onDragStart = { total = 0f }) { change, amount ->
                    change.consume()
                    total += amount
                    if (total > 36.dp.toPx()) vm.sidebar = true
                }
            },
    )
}

@Composable
private fun SideItem(icon: ImageVector, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).then(modifier).heightIn(min = 48.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), color)
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}
