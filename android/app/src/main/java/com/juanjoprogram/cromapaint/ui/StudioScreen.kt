// El estudio de Pintar. En grande: mesa a toda altura y dos paneles, sin desplazar la página. En estrecho:
// Pocket.kt.
package com.juanjoprogram.cromapaint.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.heading
import com.juanjoprogram.cromapaint.ui.glass.rememberGlassBackdrop
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.Sheet
import com.juanjoprogram.cromapaint.core.PHASES
import com.juanjoprogram.cromapaint.paint.LAST
import com.juanjoprogram.cromapaint.paint.LOOK
import com.juanjoprogram.cromapaint.paint.Studio
import com.juanjoprogram.cromapaint.paint.animate
import com.juanjoprogram.cromapaint.paint.animateFor
import com.juanjoprogram.cromapaint.ui.glass.GlassBackdrop
import com.juanjoprogram.cromapaint.ui.glass.glassSource
import kotlinx.coroutines.delay

/** El fondo del taller es la propia foto muy desenfocada. Se calcula una vez. */
private fun ambientOf(photo: Bitmap): Bitmap {
    var from = photo
    for ((w, h) in listOf(48 to 36, 24 to 18, 9 to 7, 24 to 18, 48 to 36, 96 to 72)) {
        from = Bitmap.createScaledBitmap(from, w, h, true)
    }
    return from
}

/** Nombre de cada paso del camino. */
fun stepName(vm: AppViewModel, at: Int): String = when (at) {
    LOOK -> vm.book.content.mira.name
    LAST -> vm.book.content.listo.name
    else -> vm.technique.phases[at - 1].name
}

@Composable
fun StudioScreen(vm: AppViewModel, studio: Studio, backdrop: GlassBackdrop, wide: Boolean, side: Modifier, behind: @Composable () -> Unit) {
    val ambient = remember(studio) { ambientOf(studio.photo).asImageBitmap() }
    val reduce = LocalReduceMotion.current
    // La pintura se sigue extendiendo aunque el dedo ya no esté.
    LaunchedEffect(studio, studio.progress) { if (studio.replaying == 0) studio.painter.animate() }
    Replay(studio, reduce)

    val source = remember(studio) { MutableInteractionSource() }
    val peek = remember(studio) { Peek(source) }
    val pressed by source.collectIsPressedAsState()
    val peeking = pressed || peek.held

    val back: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().glassSource(backdrop).background(Ui.bg)) {
            Image(
                ambient, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.42f,
                filterQuality = FilterQuality.Medium,
            )
            behind()
        }
    }
    if (wide) {
        Box(Modifier.fillMaxSize()) {
            back()
            Desk(vm, studio, peek, peeking, side)
        }
    } else {
        Pocket(vm, studio, peek, peeking, back)
    }
}

/** Pantallas grandes: la mesa y, a su derecha, el paso y los consejos. */
@Composable
private fun Desk(vm: AppViewModel, studio: Studio, peek: Peek, peeking: Boolean, side: Modifier) {
    BoxWithConstraints(Modifier.fillMaxSize().then(side).statusBarsPadding().navigationBarsPadding().padding(top = 16.dp, bottom = 16.dp, end = 16.dp)) {
        val column = if (maxWidth >= 860.dp) 360.dp else 300.dp
        val height = maxHeight
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
            // El cristal de los mandos es hermano de la mesa: así puede doblar lo que pasa por debajo.
            val table = rememberGlassBackdrop()
            // Sin animación de entrada: aquí llega el cuadro y su sitio no puede moverse.
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.fillMaxSize().glassSource(table).clip(TableShape).background(Ui.table)) {
                    Window(vm, studio, peeking, TableFree, TableShape, 64.dp, Modifier.fillMaxSize())
                }
                Box(
                    Modifier.align(Alignment.TopCenter).padding(12.dp).widthIn(max = 640.dp).fillMaxWidth()
                        .enter(0, studio).clip(RoundedCornerShape(28.dp)).background(Ui.pane).border(1.dp, Ui.line, RoundedCornerShape(28.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Path(vm, studio)
                }
                ToolColumn(vm, studio, peek, table, Modifier.align(Alignment.CenterStart).padding(start = 12.dp, top = 80.dp, bottom = 12.dp).enter(1, studio))
                ZoomPod(studio, table, Modifier.align(Alignment.BottomEnd).padding(12.dp).enter(2, studio))
            }
            Column(Modifier.width(column).fillMaxHeight().enter(1, studio), Arrangement.spacedBy(16.dp)) {
                // Los consejos conservan al menos una cuarta parte del alto.
                Panel(vm, studio, wrap = true, Modifier.heightIn(max = height * 0.74f))
                Tips(vm, studio, Modifier.weight(1f))
            }
        }
    }
}

/** «Consejos y trucos», con su propio desplazamiento. */
@Composable
private fun Tips(vm: AppViewModel, studio: Studio, modifier: Modifier) {
    val scroll = remember(studio.at) { ScrollState(0) }
    Column(modifier.fillMaxWidth().pane().padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
        TipsTitle()
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
            StudioLesson(vm, studio, flat = true, Modifier.padding(bottom = 20.dp))
        }
    }
}

@Composable
fun TipsTitle() {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Bulb, null, Modifier.size(22.dp), MaterialTheme.colorScheme.primary)
        Text("Consejos y trucos", Modifier.semantics { heading() }, color = Ui.text, style = MaterialTheme.typography.titleLarge)
    }
}

/** Repite el cuadro entero, capa a capa. */
@Composable
private fun Replay(studio: Studio, reduce: Boolean) {
    LaunchedEffect(studio, studio.replayRun) {
        if (studio.replayRun == 0) return@LaunchedEffect
        val painter = studio.painter
        try {
            painter.clearAll()
            for (n in painter.layers.indices) {
                studio.replaying = n + 1
                painter.show(n)
                delay(260)
                for (k in painter.layer.stage.wells.indices) {
                    painter.fill(k, ms = if (reduce) 0 else 700)
                    painter.animateFor(170)
                }
                painter.animate()
                delay(760)
            }
            painter.finish()
        } finally {
            // Al salir a medias, las capas quedan completas.
            painter.completeAll()
            studio.replaying = 0
        }
    }
}

/** El camino Mira, las cinco capas y Listo, Se puede tocar. */
@Composable
private fun Path(vm: AppViewModel, studio: Studio) {
    val accent = MaterialTheme.colorScheme.primary
    studio.progress
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Con la letra grande cada paso necesita más sitio: el camino se desplaza.
        val each = (maxWidth / (LAST + 1)).coerceAtLeast(50.dp * LocalDensity.current.fontScale)
        val scroll = rememberScrollState()
        Follow(scroll, studio.at)
        Row(Modifier.horizontalScroll(scroll)) {
            for (n in LOOK..LAST) {
                val name = stepName(vm, n)
                val current = n == studio.at
                val done = !current && if (n == LOOK) studio.at > LOOK else n < LAST && studio.layerDone(n - 1)
                val id = if (n == LOOK) "mira" else if (n == LAST) "listo" else PHASES[n - 1]
                Column(
                    Modifier.width(each).heightIn(min = 48.dp).testTag("camino_$id")
                        .clickable(role = Role.Tab) { studio.go(n) }
                        .semantics {
                            selected = current
                            stateDescription = if (current) "Paso actual" else if (done) "Hecho" else "Pendiente"
                        }
                        .drawBehind {
                            if (n > 0) {
                                val y = 13.dp.toPx()
                                drawLine(Ui.outline, Offset(-size.width / 2 + 11.dp.toPx(), y), Offset(size.width / 2 - 11.dp.toPx(), y), 2.dp.toPx())
                            }
                        }
                        .padding(top = 4.dp),
                    Arrangement.spacedBy(3.dp),
                    Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(18.dp).clip(CircleShape)
                            .background(if (done) Ui.text else Ui.bg)
                            .border(if (current) 5.dp else 2.dp, if (current) accent else if (done) Ui.text else Ui.outline, CircleShape),
                        Alignment.Center,
                    ) {
                        if (done) Icon(Icons.Check, null, Modifier.size(12.dp), Ui.bg)
                    }
                    Text(
                        name, color = if (current) Ui.text else Ui.onGlassSoft,
                        style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** El camino se desplaza solo para que se vea el paso actual. */
@Composable
private fun Follow(scroll: ScrollState, at: Int) {
    val reduce = LocalReduceMotion.current
    LaunchedEffect(at, scroll.maxValue) {
        if (scroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        val target = scroll.maxValue * at / LAST
        if (reduce) scroll.scrollTo(target) else scroll.animateScrollTo(target)
    }
}
