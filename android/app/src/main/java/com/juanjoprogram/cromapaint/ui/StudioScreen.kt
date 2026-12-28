// Taller de Pintar: camino de capas, lienzo, panel y la lección debajo del cuadro.
package com.juanjoprogram.cromapaint.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var lessonTop by remember { mutableIntStateOf(0) }
    val help: () -> Unit = {
        scope.launch { if (reduce) scroll.scrollTo(lessonTop) else scroll.animateScrollTo(lessonTop) }
    }
    val lesson = Modifier.onGloballyPositioned { lessonTop = it.positionInParent().y.roundToInt() }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().glassSource(backdrop).background(Ui.bg)) {
            Image(
                ambient, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.42f,
                filterQuality = FilterQuality.Medium,
            )
            behind()
        }
        BoxWithConstraints(
            Modifier.fillMaxSize().then(side).statusBarsPadding().navigationBarsPadding(),
            Alignment.TopCenter,
        ) {
            val ratio = studio.width.toFloat() / studio.height
            val height = maxHeight
            val panel = if (maxWidth >= 840.dp) 340.dp else 290.dp
            if (maxWidth >= 620.dp) {
                Row(Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(20.dp)) {
                    Column(
                        Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 8.dp),
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterHorizontally,
                    ) {
                        Header(vm, studio, backdrop, gear = !wide)
                        Easel(vm, studio, ((height - 150.dp) * ratio).coerceAtLeast(230.dp), wide = true)
                        StudioLesson(vm, studio, lesson)
                    }
                    Column(
                        Modifier.width(panel).verticalScroll(rememberScrollState())
                            .padding(top = 8.dp, bottom = 16.dp),
                    ) {
                        Panel(vm, studio, wrap = true, onHelp = help)
                    }
                }
            } else {
                Column(
                    Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(scroll)
                        .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterHorizontally,
                ) {
                    Header(vm, studio, backdrop, gear = !wide)
                    Easel(vm, studio, ((height - 440.dp) * ratio).coerceAtLeast(260.dp), wide = false)
                    Panel(vm, studio, wrap = false, onHelp = help)
                    StudioLesson(vm, studio, lesson)
                }
            }
        }
    }
}

/** El camino y, sin barra lateral, el botón de ajustes. Se desplaza con la página para no tapar nada. */
@Composable
private fun Header(vm: AppViewModel, studio: Studio, backdrop: GlassBackdrop, gear: Boolean) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Path(vm, studio) }
        if (gear) GlassButton(Icons.Settings, "Ajustes", backdrop, { vm.sheet = Sheet.SETTINGS })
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

/** El camino Mira, las cinco capas y Listo. Se puede tocar. */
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
