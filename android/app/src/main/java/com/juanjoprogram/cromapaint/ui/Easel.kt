// El lienzo del taller: ventana que se acerca, rayado y velo, números, pincel y los mandos.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign
import com.juanjoprogram.cromapaint.ui.glass.GlassBackdrop
import com.juanjoprogram.cromapaint.ui.glass.liquidGlass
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import com.juanjoprogram.cromapaint.paint.REVEAL_MS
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

/** Lo que dejan libre los mandos alrededor del cuadro en la mesa grande. */
private val TABLE_LEFT = 112.dp
private val TABLE_TOP = 92.dp
private val TABLE_RIGHT = 24.dp
private val TABLE_BOTTOM = 76.dp
val TableShape = RoundedCornerShape(30.dp)

/** Margen de la ventana donde no va el cuadro sin acercar: es el sitio de los mandos. */
class Free(val left: Dp, val top: Dp, val right: Dp, val bottom: Dp)

val TableFree = Free(TABLE_LEFT, TABLE_TOP, TABLE_RIGHT, TABLE_BOTTOM)

/** Mantener el ojo enseña la foto; con lector de pantalla hay una acción que la deja puesta. */
class Peek(val source: MutableInteractionSource) {
    var held by mutableStateOf(false)
}

/**
 * El cuadro en su ventana, que es todo el sitio disponible: sin acercar se centra en lo que dejan libre los
 * mandos ([free]) y acercado llena la ventana y pasa por debajo. [cover] dice si los mandos tapan al encuadrar;
 * [lift] sube los avisos de abajo.
 */
@Composable
fun Window(
    vm: AppViewModel,
    studio: Studio,
    peeking: Boolean,
    free: Free,
    shape: Shape,
    lift: Dp,
    modifier: Modifier = Modifier,
    cover: Boolean = false,
) {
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
    BoxWithConstraints(modifier) {
        val ratio = studio.width.toFloat() / studio.height
        val roomX = maxWidth
        val roomY = maxHeight
        val freeX = (roomX - free.left - free.right).coerceAtLeast(120.dp)
        val freeY = (roomY - free.top - free.bottom).coerceAtLeast(120.dp)
        val width = minOf(freeX, freeY * ratio)
        val height = width / ratio
        val left = free.left + (freeX - width) / 2
        val top = free.top + (freeY - height) / 2
        with(density) {
            if (cover) zoom.cover(free.top.toPx(), free.bottom.toPx()) else zoom.cover(0f, 0f)
            zoom.layout(roomX.toPx(), roomY.toPx(), left.toPx(), top.toPx(), width.toPx(), height.toPx())
        }
        // La entrada: el lienzo en blanco llega y la foto se pinta en él.
        val reveal = studio.reveal
        val arrive = remember(studio) { Animatable(if (reveal == null || reduce) 1f else 0f) }
        val veiled = remember(studio) { Animatable(1f) }
        LaunchedEffect(studio) { arrive.animateTo(1f, tween(460, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))) }
        LaunchedEffect(studio, reveal) {
            if (reveal == null) return@LaunchedEffect
            if (!reduce) {
                // El reloj empieza cuando la pantalla ya está montada: así no se come el principio.
                var start = -1L
                while (reveal.progress < 1f) withFrameNanos {
                    val now = it / 1_000_000
                    if (start < 0) start = now + if (reveal.progress == 0f) 160 else -(reveal.progress * REVEAL_MS).toLong()
                    reveal.draw((now - start).toFloat() / REVEAL_MS)
                }
                veiled.animateTo(0f, tween(260))
            }
            studio.unveiled()
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(if (zoomed) Modifier.clip(shape) else Modifier)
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
        ) {
            // El sitio del cuadro entero.
            Box(
                Modifier.absoluteOffset(left, top).requiredSize(width, height).graphicsLayer {
                    alpha = arrive.value
                    scaleX = 0.9f + 0.1f * arrive.value
                    scaleY = scaleX
                },
            ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = zoom.shownX
                        translationY = zoom.shownY
                        scaleX = zoom.shownZ
                        scaleY = zoom.shownZ
                    }
                    // Acercado en el móvil llega a las esquinas de la pantalla: sin redondeo.
                    .clip(if (cover && zoomed) RectangleShape else CardShape).background(Ui.paper),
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
                if (reveal != null) {
                    val sheet = remember(reveal) { reveal.sheet.asImageBitmap() }
                    Canvas(Modifier.fillMaxSize().testTag("revelado")) {
                        reveal.frame // Al leerlo aquí, cada fotograma vuelve a dibujar.
                        drawImage(sheet, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = veiled.value)
                    }
                    BrushMark(reveal.brush != null, studio.palette.first().hex) {
                        val spot = reveal.brush ?: return@BrushMark Offset.Zero
                        Offset(spot.x / studio.width, spot.y / studio.height)
                    }
                }
                if (!peeking) Marks(studio)
                BrushMark(studio.brush != null, studio.brushHex, { 1f / zoom.shownZ }) {
                    val spot = studio.brush ?: return@BrushMark Offset.Zero
                    Offset(spot.x / studio.width, spot.y / studio.height)
                }
            }
            }
            if (studio.replaying > 0) Chip(stepName(vm, studio.replaying), Modifier.align(Alignment.BottomStart).padding(bottom = lift))
            if (studio.painting && !vm.zoomSeen) Hint(studio, lift)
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
private fun androidx.compose.foundation.layout.BoxScope.Hint(studio: Studio, lift: Dp) {
    var visible by remember(studio) { mutableStateOf(true) }
    LaunchedEffect(studio) {
        delay(6000)
        visible = false
    }
    if (visible) Chip("Pellizca con dos dedos para acercar", Modifier.align(Alignment.BottomCenter).padding(bottom = lift))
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
                transformOrigin = TransformOrigin(4f / 44f, 40f / 44f)
                translationX = spot.x * w - 4.dp.toPx()
                translationY = spot.y * h - 40.dp.toPx()
                scaleX = scale()
                scaleY = scale()
            }
            Box(move.size(44.dp)) {
                Icon(Icons.Bristles, null, Modifier.offset(1.dp, 2.dp).size(44.dp), Ui.toolVeil)
                Icon(Icons.Bristles, null, Modifier.size(44.dp), colorOf(hex))
                Icon(Icons.Handle, null, Modifier.size(44.dp), Color.Unspecified)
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

/** Fondo de un mando flotante. Con el cuadro acercado pasa por debajo y el cristal lo dobla. */
@Composable
private fun Modifier.floating(table: GlassBackdrop?, bent: Boolean, radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return if (table != null && bent) {
        liquidGlass(table, cornerRadius = radius, behind = Ui.bg)
    } else {
        clip(shape).background(Ui.pane).border(1.dp, Ui.line, shape)
    }
}

/** Mandos de arriba en estrecho: círculos sueltos de 44 dp, con 48 de zona que se toca. */
@Composable
fun ToolRow(vm: AppViewModel, studio: Studio, peek: Peek, zoomed: Boolean, modifier: Modifier = Modifier) {
    studio.progress
    BoxWithConstraints(modifier) {
        // En pantallas muy estrechas encogen lo justo para caber junto a «Ajustes».
        val d = minOf(48.dp, (maxWidth - 10.dp) / 6)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            val eye = if (studio.at == LOOK) "Entrecerrar los ojos" else "Ver la foto"
            Circle(
                Icons.Eye, "$eye (mantener pulsado)", d, zoomed, {},
                source = peek.source, toggle = { peek.held = !peek.held },
            )
            if (studio.painting) {
                val haptics = LocalHapticFeedback.current
                Circle(Icons.Focus, "Solo mi zona", d, zoomed, { vm.guided = !vm.guided }, checked = vm.guided)
                Circle(Icons.Undo, "Volver a empezar esta capa", d, zoomed, {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    studio.clearLayer()
                })
                val done = studio.painter.layer.done.getOrElse(studio.well) { true }
                Circle(Icons.Target, "Ir a lo que falta por pintar", d, zoomed, studio::focus, enabled = !done)
            }
            if (zoomed) {
                val percent by remember(studio) { derivedStateOf { (studio.zoom.z * 100).roundToInt() } }
                Circle(null, "Ver el cuadro entero", d, true, { studio.zoom.reset() }, text = "$percent %")
            }
            Circle(Icons.Close, "Salir del taller", d, zoomed, vm::closePhoto)
        }
    }
}

@Composable
private fun Circle(
    icon: ImageVector?,
    label: String,
    size: Dp,
    zoomed: Boolean,
    click: () -> Unit,
    enabled: Boolean = true,
    checked: Boolean? = null,
    source: MutableInteractionSource? = null,
    toggle: (() -> Unit)? = null,
    text: String = "",
) {
    val on = checked == true
    val ink = if (!enabled) Ui.textDisabled else if (on) Ui.onAccent else Ui.onGlass
    Box(
        Modifier.size(size)
            .clickable(source, indication = null, enabled = enabled, role = if (checked == null) Role.Button else Role.Switch, onClick = click)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                if (checked != null) stateDescription = if (on) "Activado" else "Desactivado"
                if (toggle != null) {
                    customActions = listOf(CustomAccessibilityAction("Dejar o quitar la foto") { toggle(); true })
                }
            },
        Alignment.Center,
    ) {
        Box(
            Modifier.size(size - 4.dp).clip(CircleShape)
                // Con el cuadro por detrás, el fondo del mando se cierra para que se lea.
                .background(if (on) MaterialTheme.colorScheme.primary else if (zoomed) Ui.bg.copy(alpha = 0.78f) else Ui.pane)
                .border(1.dp, Ui.line, CircleShape),
            Alignment.Center,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(21.dp), ink)
            } else {
                Text(text, Modifier.clearAndSetSemantics {}, color = ink, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/** Columna de mandos en grande, con el nombre bajo cada icono. */
@Composable
fun ToolColumn(vm: AppViewModel, studio: Studio, peek: Peek, table: GlassBackdrop, modifier: Modifier = Modifier) {
    val zoomed by remember(studio) { derivedStateOf { studio.zoom.z > 1f } }
    studio.progress
    Column(
        modifier.width(84.dp).floating(table, zoomed, 28.dp).verticalScroll(rememberScrollState()).padding(6.dp),
        Arrangement.spacedBy(2.dp),
        Alignment.CenterHorizontally,
    ) {
        Tools(vm, studio, peek)
    }
}

@Composable
private fun Tools(vm: AppViewModel, studio: Studio, peek: Peek) {
    val haptics = LocalHapticFeedback.current
    val eye = if (studio.at == LOOK) "Entrecerrar los ojos" else "Ver la foto"
    Tool(
        Icons.Eye, "$eye (mantener pulsado)", eye, {},
        source = peek.source, toggle = { peek.held = !peek.held },
    )
    if (studio.painting) {
        Tool(Icons.Focus, "Solo mi zona", "Solo mi zona", { vm.guided = !vm.guided }, checked = vm.guided)
        Tool(Icons.Undo, "Volver a empezar esta capa", "Rehacer capa", {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            studio.clearLayer()
        })
    }
    Tool(Icons.Close, "Salir del taller", "Otra foto", vm::closePhoto)
}

/** En grande: acercar, alejar e ir a lo que falta. */
@Composable
fun ZoomPod(studio: Studio, table: GlassBackdrop, modifier: Modifier = Modifier) {
    val zoom = studio.zoom
    val zoomed by remember(studio) { derivedStateOf { zoom.z > 1f } }
    studio.progress
    Row(modifier.floating(table, zoomed, 28.dp), verticalAlignment = Alignment.CenterVertically) {
        if (studio.painting) {
            val done = studio.painter.layer.done.getOrElse(studio.well) { true }
            PodButton(Icons.Target, "Ir a lo que falta por pintar", studio::focus, !done)
        }
        PodButton(Icons.Minus, "Alejar", { zoom.step(1 / 1.6f) }, zoomed)
        val percent by remember(studio) { derivedStateOf { (zoom.z * 100).roundToInt() } }
        Box(
            Modifier.heightIn(min = 48.dp).widthIn(min = 64.dp).clip(CircleShape)
                .clickable(enabled = zoomed, role = Role.Button, onClickLabel = "Ver el cuadro entero") { zoom.reset() },
            Alignment.Center,
        ) {
            Text("$percent %", color = if (zoomed) Ui.onGlass else Ui.textDisabled, style = MaterialTheme.typography.labelMedium)
        }
        PodButton(Icons.Plus, "Acercar", { zoom.step(1.6f) }, true)
    }
}

@Composable
private fun PodButton(icon: ImageVector, label: String, click: () -> Unit, enabled: Boolean) {
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = click)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), if (enabled) Ui.onGlass else Ui.textDisabled)
    }
}

@Composable
private fun Tool(
    icon: ImageVector,
    label: String,
    caption: String,
    click: () -> Unit,
    checked: Boolean? = null,
    source: MutableInteractionSource? = null,
    toggle: (() -> Unit)? = null,
) {
    val on = checked == true
    val ink = if (on) Ui.onAccent else Ui.onGlass
    Column(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(22.dp))
            .background(if (on) MaterialTheme.colorScheme.primary else Ui.none)
            .clickable(source, indication = null, role = if (checked == null) Role.Button else Role.Switch, onClick = click)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                if (checked != null) stateDescription = if (on) "Activado" else "Desactivado"
                if (toggle != null) {
                    customActions = listOf(CustomAccessibilityAction("Dejar o quitar la foto") { toggle(); true })
                }
            }
            .padding(vertical = 8.dp, horizontal = 2.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), ink)
        Text(
            caption, Modifier.clearAndSetSemantics {}, color = ink,
            style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
        )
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
        if (zoom.z <= 1f && (zoom.u(down.position.x) !in 0f..1f || zoom.v(down.position.y) !in 0f..1f)) return@awaitEachGesture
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
                    studio.stroking = true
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
