// La lección bajo el cuadro: gesto, paso a paso, truco, errores, porqué y lo propio de esta imagen.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.core.Phase
import com.juanjoprogram.cromapaint.paint.LAST
import com.juanjoprogram.cromapaint.paint.LOOK
import com.juanjoprogram.cromapaint.paint.Painter
import com.juanjoprogram.cromapaint.paint.Spot
import com.juanjoprogram.cromapaint.paint.Studio
import com.juanjoprogram.cromapaint.paint.animate
import com.juanjoprogram.cromapaint.paint.animateFor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Qué paso de la guía personalizada acompaña a cada momento. */
private val PERSONAL = listOf("observa", "base", "masas", "sombras", "acentos", null, "final")

@Composable
fun StudioLesson(vm: AppViewModel, studio: Studio, flat: Boolean, modifier: Modifier = Modifier) {
    val at = studio.at
    val technique = vm.technique
    val phase = if (studio.painting) technique.phases[at - 1] else null
    val step = studio.steps.firstOrNull { it.id == PERSONAL[at] }
    // En las capas solo interesan las frases con los colores de esta foto. La base clara de acuarela,
    // lápices y rotuladores no usa el color contrario.
    val mine = if (at == 1 && !technique.opaque) emptyList() else
        step?.how.orEmpty().filter { phase == null || ("**" in it && "se seque" !in it) }
    val cards = buildList<@Composable ColumnScope.() -> Unit> {
        val personal: @Composable ColumnScope.() -> Unit = {
            Title("En tu imagen", Icons.Eye)
            mine.forEach { Bullet(it) }
        }
        val need: @Composable ColumnScope.() -> Unit = {
            Title("Qué necesitas para ${technique.name.lowercase()}", Icons.Fill)
            technique.need.forEach { item ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Check, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
                    Plain(item)
                }
            }
        }
        val palette: @Composable ColumnScope.() -> Unit = {
            Title("Los colores de tu imagen", Icons.Mix)
            studio.palette.take(10).forEach {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(it.hex, 28.dp)
                    Text(it.name.replaceFirstChar(Char::uppercase), Modifier.weight(1f), color = Ui.onGlass, style = MaterialTheme.typography.bodyMedium)
                    Text("${max(1, (it.share * 100).roundToInt())} %", color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (at == LOOK) {
            if (mine.isNotEmpty()) add(personal)
            add(palette)
            add(need)
        } else if (at == LAST) {
            add {
                Title("Llévalo al papel o al lienzo", Icons.Brush)
                technique.phases.forEachIndexed { n, p -> Numbered(n + 1, p.title, p.how.first().text) }
            }
            add(need)
            if (mine.isNotEmpty()) add(personal)
            add(palette)
        } else if (phase != null) {
            add { Gesture(vm, studio, phase) }
            add {
                Title("Paso a paso", Icons.Brush)
                phase.how.forEachIndexed { n, h -> Numbered(n + 1, h.title, h.text) }
            }
            add { Title("Truco", Icons.Bulb); Plain(phase.tip) }
            add { Title("Si algo sale mal", Icons.Warn); Plain(phase.mistake) }
            add { Title("Por qué funciona", Icons.Book); Plain(phase.why) }
            if (mine.isNotEmpty()) add(personal)
        }
    }
    // En grande los consejos van seguidos dentro de su panel; en estrecho, cada uno en su tarjeta.
    Column(modifier.fillMaxWidth().testTag("leccion_taller"), Arrangement.spacedBy(if (flat) 0.dp else 12.dp)) {
        cards.forEachIndexed { i, card ->
            if (flat && i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Ui.line))
            Column(
                Modifier.fillMaxWidth().appear(Triple(at, technique.id, studio))
                    .then(if (flat) Modifier.padding(vertical = 16.dp) else Modifier.pane().padding(18.dp)),
                Arrangement.spacedBy(10.dp),
                content = card,
            )
        }
    }
}

/** Cada consejo aparece al llegar a él. */
@Composable
private fun Modifier.appear(key: Any): Modifier {
    if (LocalReduceMotion.current) return this
    var seen by remember(key) { mutableStateOf(false) }
    val shown = remember(key) { Animatable(0f) }
    LaunchedEffect(key, seen) {
        if (seen) shown.animateTo(1f, tween(560, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
    }
    return onGloballyPositioned { if (!seen && it.boundsInWindow().height > 0f) seen = true }
        .graphicsLayer {
            alpha = shown.value
            translationY = (1 - shown.value) * 28.dp.toPx()
            scaleX = 0.97f + 0.03f * shown.value
            scaleY = scaleX
        }
}

@Composable
private fun Title(text: String, icon: ImageVector) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), MaterialTheme.colorScheme.primary)
        Text(text, Modifier.semantics { heading() }, color = Ui.onGlass, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Plain(text: String) = Body(text, style = MaterialTheme.typography.bodyMedium, color = Ui.onGlass)

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Plain("•")
        Plain(text)
    }
}

@Composable
private fun Numbered(n: Int, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
            Text("$n", color = Ui.onAccent, style = MaterialTheme.typography.labelLarge)
        }
        Column {
            Text(title, color = Ui.onGlass, style = MaterialTheme.typography.labelLarge)
            Text(text, color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** La capa pintada sola sobre la bola de muestra. Se mueve una vez, cuando se ve. */
@Composable
private fun Gesture(vm: AppViewModel, studio: Studio, phase: Phase) {
    val at = studio.at
    val technique = vm.technique
    val surface = vm.surface
    val reduce = LocalReduceMotion.current
    val painter = remember { Painter(300, 200) }
    val image = remember { painter.work.asImageBitmap() }
    var version by remember { mutableIntStateOf(0) }
    var spot by remember { mutableStateOf<Spot?>(null) }
    var hex by remember { mutableStateOf("#000000") }
    var seen by remember(at) { mutableStateOf(false) }
    var again by remember(at) { mutableIntStateOf(0) }
    painter.onChange = { version++ }
    painter.onBrush = { point, color ->
        spot = point
        if (point != null) hex = color
    }
    LaunchedEffect(at, technique.id, surface, seen, again) {
        if (!seen) return@LaunchedEffect
        val stages = vm.ballStages(technique.id, surface).await()
        if (painter.stages !== stages) painter.load(stages)
        painter.clearAll()
        painter.show(at - 1)
        if (!reduce) delay(500)
        for (z in painter.layer.stage.wells.indices) {
            painter.fill(z, ms = if (reduce) 0 else 1100)
            if (!reduce) painter.animateFor(650)
        }
        painter.animate()
    }
    Box(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1.5f).clip(ControlShape).background(Ui.paper)
            .onGloballyPositioned { if (!seen && it.boundsInWindow().height > it.size.height * 0.4f) seen = true }
            .semantics { contentDescription = "Muestra de la capa ${phase.name} en ${technique.name}" },
    ) {
        Canvas(Modifier.matchParentSize()) {
            version // Al leerlo aquí, cada cambio vuelve a dibujar.
            drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
        BrushMark(spot != null, hex) {
            val point = spot ?: return@BrushMark Offset.Zero
            Offset(point.x / 300f, point.y / 200f)
        }
    }
    Title("Así se ve el gesto", Icons.Brush)
    Text("${technique.name}, capa «${phase.name}».", color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium)
    PillButton("Ver otra vez", { again++ }, icon = Icons.Replay)
}
