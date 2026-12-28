// El lienzo del taller: ventana que se acerca, rayado y velo, números, pincel, y la fila de mandos debajo.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.paint.LAST
import com.juanjoprogram.cromapaint.paint.LOOK
import com.juanjoprogram.cromapaint.paint.Spot
import com.juanjoprogram.cromapaint.paint.Studio
import com.juanjoprogram.cromapaint.paint.View
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** El cuadro en su ventana y, debajo, los mandos: nada lo tapa. [maxSide] es el ancho del cuadro sin acercar. */
@Composable
fun Easel(vm: AppViewModel, studio: Studio, maxSide: Dp, wide: Boolean, modifier: Modifier = Modifier) {
    // Mantener el ojo enseña la foto; con lector de pantalla hay una acción que la deja puesta.
    val eye = remember { MutableInteractionSource() }
    val pressed by eye.collectIsPressedAsState()
    var held by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Window(vm, studio, maxSide, pressed || held)
        Tools(vm, studio, wide, eye) { held = !held }
    }
}

@Composable
private fun Window(vm: AppViewModel, studio: Studio, maxSide: Dp, peeking: Boolean) {
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    val zoom = studio.zoom
    zoom.reduce = reduce
    studio.margin = with(density) { 16.dp.toPx() }
    val work = remember(studio) { studio.painter.work.asImageBitmap() }
    val hatch = remember(studio) { studio.painter.hatch.asImageBitmap() }
    val veil = remember(studio) { studio.painter.veil.asImageBitmap() }
    val photo = remember(studio) { studio.photo.asImageBitmap() }
    val values = remember(studio) { studio.values.asImageBitmap() }
    val at = studio.at
    // Solo cambia al pasar de entero a acercado: pellizcar no recompone.
    val zoomed by remember(studio) { derivedStateOf { zoom.z > 1f } }
    LaunchedEffect(zoomed) { if (zoomed) vm.zoomSeen = true }
    // El rayado aparece con un fundido al elegir color.
    val shade = remember { Animatable(1f) }
    LaunchedEffect(studio.well, at) {
        if (!reduce) {
            shade.snapTo(0f)
            shade.animateTo(1f, tween(260))
        }
    }
    // Deslizamiento al acercar con los botones o al seguir un color.
    LaunchedEffect(studio, zoom.glides) {
        if (zoom.glides == 0) return@LaunchedEffect
        val from = View(zoom.shownZ, zoom.shownX, zoom.shownY)
        val to = zoom.target
        Animatable(0f).animateTo(1f, tween(460, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))) {
            val t = value
            zoom.show(View(from.z + (to.z - from.z) * t, from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth
        val width = minOf(room, maxSide)
        val height = width * studio.height / studio.width
        with(density) { zoom.layout(room.toPx(), width.toPx(), height.toPx()) }
        Box(
            Modifier
                .fillMaxWidth().height(height)
                .then(if (zoomed) Modifier.clip(CardShape) else Modifier)
                .testTag("lienzo_taller")
                .semantics {
                    contentDescription = if (studio.painting) {
                        "Tu cuadro, capa ${stepName(vm, at)}. Arrastra para pintar la zona elegida. Con dos dedos, acerca."
                    } else if (at == LOOK) {
                        "Tu imagen. Toca un punto para ver cómo mezclarlo."
                    } else {
                        "Tu cuadro terminado. Arrastra para compararlo con la foto."
                    }
                    customActions = buildList {
                        if (studio.painting) add(CustomAccessibilityAction("Rellenar la zona elegida") { studio.fill(reduce); true })
                        if (at == LOOK) add(CustomAccessibilityAction("Ver la mezcla del centro") { studio.pick(studio.width / 2, studio.height / 2); true })
                        add(CustomAccessibilityAction("Acercar") { zoom.step(1.6f); true })
                        add(CustomAccessibilityAction("Ver el cuadro entero") { zoom.reset(); true })
                    }
                }
                .pointerInput(studio, at) { hand(studio, reduce) },
            Alignment.TopCenter,
        ) {
            Box(
                Modifier
                    .requiredSize(width, height)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = zoom.shownX
                        translationY = zoom.shownY
                        scaleX = zoom.shownZ
                        scaleY = zoom.shownZ
                    }
                    .clip(CardShape).background(Ui.paper),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val target = IntSize(size.width.toInt(), size.height.toInt())
                    if (at == LOOK) {
                        drawImage(if (peeking) values else photo, dstSize = target)
                        return@Canvas
                    }
                    studio.version // Al leerlo aquí, cada pincelada vuelve a dibujar.
                    drawImage(work, dstSize = target)
                    if (peeking) {
                        drawImage(photo, dstSize = target)
                    } else if (studio.painting) {
                        if (vm.guided) drawImage(veil, dstSize = target, alpha = shade.value)
                        drawImage(hatch, dstSize = target, alpha = shade.value)
                    } else if (studio.replaying == 0) {
                        val x = size.width * (1 - studio.split)
                        clipRect(left = x) { drawImage(photo, dstSize = target) }
                        if (studio.split > 0f && studio.split < 1f) {
                            drawLine(Ui.mark, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx() / zoom.shownZ)
                        }
                    }
                }
                if (!peeking) Marks(studio)
                BrushMark(studio.brush != null, studio.brushHex, { 1f / zoom.shownZ }) {
                    val spot = studio.brush ?: return@BrushMark Offset.Zero
                    Offset(spot.x / studio.width, spot.y / studio.height)
                }
            }
            if (studio.replaying > 0) Chip(stepName(vm, studio.replaying), Modifier.align(Alignment.BottomStart))
            if (studio.painting && !vm.zoomSeen) Hint(studio)
        }
    }
}

@Composable
private fun Chip(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(12.dp).clip(ControlShape).background(Ui.toolVeil).padding(horizontal = 16.dp, vertical = 7.dp),
        color = Ui.mark, style = MaterialTheme.typography.labelLarge,
    )
}

/** Explica el pellizco la primera vez y se va sola. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Hint(studio: Studio) {
    var visible by remember(studio) { mutableStateOf(true) }
    LaunchedEffect(studio) {
        delay(6000)
        visible = false
    }
    if (visible) Chip("Pellizca con dos dedos para acercar", Modifier.align(Alignment.BottomCenter))
}

/**
 * Pincel que se ve moverse cuando la app pinta sola. [place] da el punto en fracciones del cuadro y se lee
 * al dibujar, así moverlo no recompone nada. Ocupa todo el cuadro que lo contiene.
 */
@Composable
fun androidx.compose.foundation.layout.BoxScope.BrushMark(on: Boolean, hex: String, scale: () -> Float = { 1f }, place: () -> Offset) {
    Box(Modifier.matchParentSize().clearAndSetSemantics {}) {
        if (!on) return@Box
        BoxWithConstraints(Modifier.matchParentSize()) {
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val move = Modifier.graphicsLayer {
                val spot = place()
                // La punta del pincel queda abajo a la izquierda del dibujo.
                transformOrigin = TransformOrigin(6f / 44f, 38f / 44f)
                translationX = spot.x * w - 6.dp.toPx()
                translationY = spot.y * h - 38.dp.toPx()
                scaleX = scale()
                scaleY = scale()
            }
            Box(move.size(44.dp)) {
                Icon(Icons.Brush, null, Modifier.offset(1.dp, 2.dp).size(44.dp), Ui.toolVeil)
                Icon(Icons.Brush, null, Modifier.size(44.dp), colorOf(hex))
            }
        }
    }
}

/** Números del color elegido, uno por trozo pendiente; con muchos, puntos. En «Mira», el punto tocado. */
@Composable
private fun Marks(studio: Studio) {
    studio.progress
    val zoom = studio.zoom
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = maxWidth
        val h = maxHeight
        // Se mantienen del mismo tamaño aunque el cuadro esté acercado.
        fun place(x: Float, y: Float, side: Dp) = Modifier
            .offset(w * (x / studio.width) - side / 2, h * (y / studio.height) - side / 2)
            .size(side)
            .graphicsLayer {
                scaleX = 1f / zoom.shownZ
                scaleY = 1f / zoom.shownZ
            }
        if (studio.painting) {
            val index = studio.well
            val missing = studio.painter.left(index)
            val dots = missing.size > 3
            val side = if (dots) 12.dp else 26.dp
            missing.forEach { isle ->
                Box(
                    place(isle.x + 0.5f, isle.y + 0.5f, side).clip(CircleShape).background(Ui.markInk)
                        .border(2.dp, Ui.mark, CircleShape),
                    Alignment.Center,
                ) {
                    if (!dots) Text("${index + 1}", color = Ui.mark, style = MaterialTheme.typography.labelMedium)
                }
            }
        } else if (studio.at == LOOK) {
            studio.point?.let {
                Box(
                    place(it.x.toFloat(), it.y.toFloat(), 26.dp).clip(CircleShape).background(colorOf(it.hex))
                        .border(3.dp, Ui.mark, CircleShape),
                )
            }
        }
    }
}

/** Ver la foto, «Solo mi zona», rehacer, acercar y salir. */
@Composable
private fun Tools(vm: AppViewModel, studio: Studio, wide: Boolean, eye: MutableInteractionSource, toggle: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val zoom = studio.zoom
    val zoomed by remember(studio) { derivedStateOf { zoom.z > 1f } }
    studio.progress
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Tool(
            Icons.Eye, if (studio.at == LOOK) "Entrecerrar los ojos (mantener pulsado)" else "Ver la foto (mantener pulsado)",
            {}, source = eye, toggle = toggle,
        )
        if (studio.painting) {
            Tool(Icons.Focus, "Solo mi zona", { vm.guided = !vm.guided }, checked = vm.guided)
            Tool(Icons.Undo, "Volver a empezar esta capa", {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                studio.clearLayer()
            })
            val done = studio.painter.layer.done.getOrElse(studio.well) { true }
            Tool(Icons.Target, "Ir a lo que falta por pintar", studio::focus, enabled = !done)
        }
        Tool(Icons.Minus, "Alejar", { zoom.step(1 / 1.6f) }, enabled = zoomed)
        if (wide) {
            val percent by remember(studio) { derivedStateOf { (zoom.z * 100).roundToInt() } }
            Box(
                Modifier.height(48.dp).widthIn(min = 64.dp).clip(CircleShape).background(Ui.pane)
                    .clickable(enabled = zoomed, role = Role.Button, onClickLabel = "Ver el cuadro entero") { zoom.reset() },
                Alignment.Center,
            ) {
                Text("$percent %", color = if (zoomed) Ui.onGlass else Ui.textDisabled, style = MaterialTheme.typography.labelMedium)
            }
        }
        Tool(Icons.Plus, "Acercar", { zoom.step(1.6f) })
        Tool(Icons.Close, "Salir del taller", vm::closePhoto)
    }
}

/** En pantallas muy estrechas los botones se encogen un poco para caber en una fila. */
@Composable
private fun RowScope.Tool(
    icon: ImageVector,
    label: String,
    click: () -> Unit,
    enabled: Boolean = true,
    checked: Boolean? = null,
    source: MutableInteractionSource? = null,
    toggle: (() -> Unit)? = null,
) {
    val on = checked == true
    Box(
        Modifier.weight(1f, fill = false).widthIn(max = 48.dp).fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape)
            .background(if (on) MaterialTheme.colorScheme.primary else Ui.pane)
            .clickable(source, indication = null, enabled = enabled, role = if (checked == null) Role.Button else Role.Switch, onClick = click)
            .semantics {
                contentDescription = label
                if (checked != null) stateDescription = if (on) "Activado" else "Desactivado"
                if (toggle != null) {
                    customActions = listOf(CustomAccessibilityAction("Dejar o quitar la foto") { toggle(); true })
                }
            },
        Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), if (!enabled) Ui.textDisabled else if (on) Ui.onAccent else Ui.onGlass)
    }
}

/**
 * La mano sobre la ventana: un dedo pinta, elige zona, compara o mira un punto; dos acercan y mueven.
 * Se consume para que la página no se mueva.
 */
private suspend fun PointerInputScope.hand(studio: Studio, reduce: Boolean) {
    val zoom = studio.zoom
    awaitEachGesture {
        val down = awaitFirstDown()
        // Con el cuadro entero, los márgenes de la ventana siguen desplazando la página.
        if (zoom.z <= 1f && (zoom.u(down.position.x) !in 0f..1f)) return@awaitEachGesture
        down.consume()
        fun spot(p: Offset) = Spot(zoom.u(p.x) * studio.width, zoom.v(p.y) * studio.height)
        val at = studio.at
        val start = spot(down.position)
        var last = start
        val color = studio.well
        val pan = at == LOOK && zoom.z > 1f
        var moved = false
        var pinching = false
        var centre = Offset.Zero
        var gap = 1f
        var previous = down.position
        studio.holding = true
        fun compare(x: Float) { studio.split = (1 - zoom.u(x)).coerceIn(0f, 1f) }
        try {
            while (true) {
                val event = awaitPointerEvent()
                val fingers = event.changes.filter { it.pressed }
                event.changes.forEach { it.consume() }
                if (fingers.size >= 2) {
                    // Dos dedos: acercar y mover. Lo que estuviera pintando el primero se deja ahí.
                    val a = fingers[0].position
                    val b = fingers[1].position
                    val middle = (a + b) / 2f
                    val apart = hypot(a.x - b.x, a.y - b.y).coerceAtLeast(1f)
                    if (pinching) {
                        zoom.pan(middle.x - centre.x, middle.y - centre.y)
                        zoom.at(middle.x, middle.y, zoom.z * (apart / gap))
                    }
                    pinching = true
                    centre = middle
                    gap = apart
                    continue
                }
                if (fingers.isEmpty()) {
                    val up = event.changes.firstOrNull { it.id == down.id }
                    // Un toque limpio: sin mover y sin segundo dedo.
                    if (up != null && !moved && !pinching) {
                        if (at == LOOK) studio.pick(start.x.toInt(), start.y.toInt())
                        else if (at == LAST) compare(up.position.x)
                        else studio.tap(start.x, start.y, reduce)
                    }
                    break
                }
                if (pinching) continue
                val change = fingers.firstOrNull { it.id == down.id } ?: continue
                if (!moved && (change.position - down.position).getDistance() < 6.dp.toPx()) continue
                moved = true
                if (at == LAST) {
                    compare(change.position.x)
                } else if (pan) {
                    zoom.pan(change.position.x - previous.x, change.position.y - previous.y)
                } else if (studio.painting) {
                    // Un trazo por aviso, con todos los puntos que haya dado el dedo. Al acercar, pincel más fino.
                    val trail = ArrayList<Spot>(change.historical.size + 2)
                    trail.add(last)
                    change.historical.forEach { trail.add(spot(it.position)) }
                    last = spot(change.position)
                    trail.add(last)
                    studio.painter.stroke(trail, color, 1f / zoom.z.pow(0.8f))
                }
                previous = change.position
            }
        } finally {
            studio.release()
        }
    }
}
