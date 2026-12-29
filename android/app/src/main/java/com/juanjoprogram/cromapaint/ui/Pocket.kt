// El estudio en pantallas pequeñas: el cuadro en el centro y todo lo demás flotando en círculos sueltos.
// Abajo, fijos, atrás y adelante a la izquierda y «⋯» a la derecha, que despliega los siete pasos.
package com.juanjoprogram.cromapaint.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.Sheet
import com.juanjoprogram.cromapaint.core.PHASES
import com.juanjoprogram.cromapaint.paint.LAST
import com.juanjoprogram.cromapaint.paint.LOOK
import com.juanjoprogram.cromapaint.paint.Studio
import com.juanjoprogram.cromapaint.ui.glass.GlassBackdrop
import com.juanjoprogram.cromapaint.ui.glass.glassSource
import com.juanjoprogram.cromapaint.ui.glass.liquidGlass
import com.juanjoprogram.cromapaint.ui.glass.rememberGlassBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ORB = 54.dp
private val EDGE = 16.dp

@Composable
fun Pocket(
    vm: AppViewModel,
    studio: Studio,
    peek: Peek,
    peeking: Boolean,
    back: @Composable () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var menu by remember(studio) { mutableStateOf(false) }
    // Atrás cierra primero el menú de pasos.
    BackHandler(menu) { menu = false }
    // Al cambiar de paso se vuelve arriba, donde están el cuadro y lo que toca.
    LaunchedEffect(studio.at) { if (reduce) scroll.scrollTo(0) else scroll.animateScrollTo(0) }
    val zoomed by remember(studio) { derivedStateOf { studio.zoom.z > 1f } }
    // Al pintar, los mandos se apartan.
    val calm by animateFloatAsState(if (studio.stroking) 1f else 0f, if (reduce) snap() else tween(200), label = "pintando")
    // El cristal de los círculos es hermano de la página: así dobla lo que pasa por debajo.
    val page = rememberGlassBackdrop()

    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val start = sides.calculateLeftPadding(direction)
    val end = sides.calculateRightPadding(direction)
    val navigation = sides.calculateBottomPadding()
    val low = maxOf(14.dp, navigation + 8.dp)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = maxHeight
        val across = maxWidth
        // Teléfono tumbado: el cuadro a un lado y los mandos al otro.
        val lying = full < 480.dp && across > full
        val half = if (lying) across * 0.5f else 0.dp
        var dock by remember(studio) { mutableStateOf(240.dp) }
        val top = status + 6.dp
        val screen = if (lying) full else maxOf(full, top + 236.dp + dock)

        Box(
            (if (menu) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()).glassSource(page),
        ) {
            back()
            Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(screen)) {
                    val free = if (lying) {
                        Free(EDGE + start, top + 54.dp, half + 6.dp, low)
                    } else {
                        Free(EDGE + start, top + 56.dp, EDGE + end, dock + 14.dp)
                    }
                    Window(vm, studio, peeking, free, RectangleShape, free.bottom, Modifier.fillMaxSize(), cover = true)
                    ToolRow(
                        vm, studio, peek, zoomed,
                        Modifier.align(Alignment.TopStart).padding(start = start + 14.dp, top = top, end = end + 70.dp)
                            .enter(0, studio, (-20).dp).alpha(1f - 0.6f * calm),
                    )
                    // Con el cuadro acercado, un velo separa los mandos de lo que pasa por detrás.
                    val veil = Ui.bg.copy(alpha = 0.86f)
                    Column(
                        Modifier.align(if (lying) Alignment.BottomEnd else Alignment.BottomCenter).width(if (lying) across - half else minOf(across, 640.dp))
                            .onSizeChanged { dock = with(density) { it.height.toDp() } }
                            .enter(2, studio, 40.dp)
                            .alpha(1f - 0.65f * calm)
                            .drawBehind {
                                if (zoomed) {
                                    val from = -36.dp.toPx()
                                    drawRect(
                                        Brush.verticalGradient(listOf(Color.Transparent, veil), from, from + 46.dp.toPx()),
                                        Offset(0f, from), Size(size.width, size.height - from),
                                    )
                                }
                            }
                            .padding(bottom = low),
                        Arrangement.spacedBy(10.dp),
                    ) {
                        Dock(vm, studio, Modifier.padding(start = if (lying) 8.dp else EDGE + start, end = EDGE + end))
                        // Entre los círculos: dónde estás y el atajo a la mezcla y los consejos.
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = ORB)
                                // Centrado en la pantalla, no en el hueco que dejan dos círculos a un lado y uno al otro.
                                .padding(horizontal = 134.dp),
                            Alignment.Center,
                        ) {
                            Here(vm, studio) {
                                // La mezcla queda por debajo de «Ajustes», no tras él.
                                val to = with(density) { (screen - top - 48.dp).roundToPx() }
                                scope.launch { if (reduce) scroll.scrollTo(to) else scroll.animateScrollTo(to) }
                            }
                        }
                    }
                }
                Column(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth()
                        .padding(start = EDGE + start, end = EDGE + end, top = 8.dp, bottom = low + ORB + 24.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    Coach(vm, studio)
                    Box(Modifier.padding(top = 8.dp)) { TipsTitle() }
                    StudioLesson(vm, studio, flat = false)
                }
            }
            // Desplazado, la hora del sistema no debe mezclarse con el texto.
            val scrolled by remember { derivedStateOf { scroll.value > 0 } }
            if (scrolled) Box(Modifier.fillMaxWidth().height(status).background(Ui.bg.copy(alpha = 0.85f)))
        }
        GlassButton(
            Icons.Settings, "Ajustes", page, { vm.sheet = Sheet.SETTINGS },
            Modifier.align(Alignment.TopEnd).padding(top = top, end = end + 14.dp).enter(0, studio, (-20).dp),
        )
        StepMenu(vm, studio, menu, lying, end, low, full - status - low - ORB - 12.dp) { menu = false }

        val first = if (lying) half + 8.dp + EDGE else start + EDGE
        val quiet = Modifier.enter(4, studio, 60.dp).alpha(1f - 0.65f * calm)
        val at = studio.at
        studio.progress
        val ready = at == LOOK || (studio.painting && studio.painter.complete)
        Orb(
            "Paso anterior", page,
            Modifier.align(Alignment.BottomStart).padding(start = first, bottom = low).then(quiet),
            enabled = at > LOOK,
            onClick = { menu = false; studio.go(at - 1) },
        ) { ink -> Icon(Icons.Back, null, Modifier.size(24.dp), ink) }
        Orb(
            when {
                studio.busy -> "Preparando las capas…"
                at == LOOK -> "Empezar a pintar"
                at == LAST - 1 -> "Terminar"
                at == LAST -> "Paso siguiente"
                else -> "Siguiente capa"
            },
            page,
            Modifier.align(Alignment.BottomStart).padding(start = first + ORB + 8.dp, bottom = low).then(quiet),
            enabled = at < LAST && !studio.busy,
            filled = ready,
            onClick = { menu = false; studio.go(at + 1) },
        ) { ink -> Icon(Icons.Next, null, Modifier.size(24.dp), ink) }
        val turn by animateFloatAsState(if (menu) 90f else 0f, if (reduce) snap() else tween(350), label = "puntos")
        Orb(
            "Todos los pasos", page,
            Modifier.align(Alignment.BottomEnd).padding(end = end + EDGE, bottom = low).then(quiet),
            state = if (menu) "Abierto" else "Cerrado",
            onClick = { menu = !menu },
        ) { ink ->
            Row(Modifier.rotate(turn), Arrangement.spacedBy(3.5.dp)) {
                repeat(3) { Box(Modifier.size(4.5.dp).background(ink, CircleShape)) }
            }
        }
    }
}

@Composable
private fun Here(vm: AppViewModel, studio: Studio, down: () -> Unit) {
    val name = stepName(vm, studio.at)
    Column(
        Modifier.heightIn(min = ORB).clip(ControlShape).testTag("bajar")
            .clickable(role = Role.Button, onClickLabel = "Bajar a la mezcla y los consejos", onClick = down)
            .padding(horizontal = 6.dp),
        Arrangement.Center,
        Alignment.CenterHorizontally,
    ) {
        Text(
            if (studio.busy) "Preparando las capas…" else if (studio.painting) "$name ${studio.at}/${LAST - 1}" else name,
            color = Ui.onGlass, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Consejos",
                Modifier.weight(1f, fill = false), color = Ui.onGlassSoft, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Next, null, Modifier.size(14.dp).rotate(90f), Ui.onGlassSoft)
        }
    }
}

/** Círculo suelto de cristal. [filled] lo pinta del color de acento. */
@Composable
private fun Orb(
    label: String,
    page: GlassBackdrop,
    modifier: Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
    state: String? = null,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val solid = filled && enabled
    Box(
        modifier
            .size(ORB)
            .graphicsLayer {
                scaleX = if (pressed) 0.9f else 1f
                scaleY = scaleX
            }
            .then(
                if (solid) Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                else Modifier.liquidGlass(page, cornerRadius = ORB / 2, behind = Ui.bg).border(1.dp, Ui.line, CircleShape),
            )
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (state != null) stateDescription = state
            },
        Alignment.Center,
    ) {
        content(if (solid) Ui.onAccent else if (enabled) Ui.onGlass else Ui.textDisabled)
    }
}

private val stepIcons = listOf(Icons.Eye, Icons.Fill, Icons.Brush, Icons.Moon, Icons.Sun, Icons.Target, Icons.Check)

/** Los siete pasos en círculos que salen de «⋯», uno tras otro y con un rebote. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.BoxScope.StepMenu(
    vm: AppViewModel,
    studio: Studio,
    open: Boolean,
    lying: Boolean,
    end: Dp,
    low: Dp,
    room: Dp,
    close: () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    var present by remember(studio) { mutableStateOf(false) }
    val veil by animateFloatAsState(if (open) 1f else 0f, if (reduce) snap() else tween(250), label = "velo")
    LaunchedEffect(open) {
        if (open) {
            present = true
        } else {
            if (!reduce) delay(230)
            present = false
        }
    }
    if (!open && !present) return
    val none = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(Color.Black.copy(alpha = 0.66f))
            .testTag("velo_pasos")
            .clickable(none, indication = null, onClickLabel = "Cerrar el menú de pasos", onClick = close),
    )
    studio.progress
    val items: @Composable () -> Unit = {
        MenuItem("preguntar_paso", "Preguntar", Icons.Chat, LAST + 1, open, lying) {
            close()
            vm.asking = true
        }
        for (n in LOOK..LAST) StepItem(vm, studio, n, open, lying) {
            close()
            studio.go(n)
        }
    }
    val place = Modifier.align(Alignment.BottomEnd).padding(end = end + 18.dp, bottom = low + ORB + 10.dp)
    if (lying) {
        FlowRow(
            place.heightIn(max = room).verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(14.dp, Alignment.End), Arrangement.spacedBy(10.dp), maxItemsInEachRow = 4,
        ) { items() }
    } else {
        Column(
            place.heightIn(max = room).verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(8.dp), Alignment.End,
        ) { items() }
    }
}

@Composable
private fun StepItem(vm: AppViewModel, studio: Studio, n: Int, open: Boolean, lying: Boolean, choose: () -> Unit) {
    val current = n == studio.at
    val done = !current && if (n == LOOK) studio.at > LOOK else n < LAST && studio.layerDone(n - 1)
    val id = if (n == LOOK) "mira" else if (n == LAST) "listo" else PHASES[n - 1]
    MenuItem("paso_$id", stepName(vm, n), stepIcons[n], LAST - n, open, lying, current, done, step = true, choose)
}

/** Un círculo con su nombre. [order] es su puesto contando desde abajo: marca cuándo sale. */
@Composable
private fun MenuItem(
    tag: String,
    name: String,
    icon: ImageVector,
    order: Int,
    open: Boolean,
    lying: Boolean,
    current: Boolean = false,
    done: Boolean = false,
    step: Boolean = false,
    choose: () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val out = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (reduce) {
            out.snapTo(if (open) 1f else 0f)
        } else if (open) {
            delay(order * 26L)
            out.animateTo(1f, tween(460, easing = CubicBezierEasing(0.3f, 1.45f, 0.5f, 1f)))
        } else {
            out.animateTo(0f, tween(200))
        }
    }
    val item = Modifier
        .testTag(tag)
        .graphicsLayer {
            val p = out.value
            transformOrigin = TransformOrigin(1f, 0.5f)
            alpha = p.coerceIn(0f, 1f)
            translationY = (1 - p) * ((order + 1) * 34).dp.toPx()
            scaleX = 0.4f + 0.6f * p
            scaleY = scaleX
        }
        .clickable(enabled = open, role = if (step) Role.RadioButton else Role.Button, onClick = choose)
        .semantics(mergeDescendants = true) {
            if (!step) return@semantics
            selected = current
            stateDescription = if (current) "Paso actual" else if (done) "Hecho" else "Pendiente"
        }
    val circle: @Composable () -> Unit = {
        Box(Modifier.size(50.dp)) {
            Box(
                Modifier.fillMaxSize().clip(CircleShape)
                    .background(if (current) MaterialTheme.colorScheme.primary else Color(0xD9262629))
                    .border(1.dp, Color(0x40FFFFFF), CircleShape),
                Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(24.dp), if (current) Ui.onAccent else Color.White)
            }
            if (done) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset((-1).dp, 1.dp).size(13.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape).border(2.dp, Color(0xFF171717), CircleShape),
                )
            }
        }
    }
    val label: @Composable () -> Unit = {
        Text(name, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
    if (lying) {
        Column(item.widthIn(min = 64.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            circle()
            label()
        }
    } else {
        Row(item, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            label()
            circle()
        }
    }
}
