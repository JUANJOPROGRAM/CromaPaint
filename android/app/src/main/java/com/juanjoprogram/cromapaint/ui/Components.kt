// Piezas comunes: tarjetas, botones, segmentos, muestras, hoja y esqueleto de pantalla.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juanjoprogram.cromapaint.ui.glass.GlassBackdrop
import com.juanjoprogram.cromapaint.ui.glass.GlassTabBarSpace
import com.juanjoprogram.cromapaint.ui.glass.liquidGlass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer

val CardShape = RoundedCornerShape(26.dp)
val ControlShape = RoundedCornerShape(16.dp)

/** Ancho a partir del cual hay dos columnas. */
val WIDE = 840.dp
/** Ancho máximo del contenido: en una columna y en dos. */
val ONE_COLUMN = 640.dp
val TWO_COLUMNS = 1120.dp

/** Con barra lateral quedan menos puntos para las dos columnas. */
fun twoColumns(width: Dp, large: Boolean) = width >= WIDE || (large && width >= 660.dp)

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(Ui.surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Texto con **negrita**. */
fun rich(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Ui.text) {
    Text(rich(text), modifier, color = color, style = style)
}

@Composable
fun Soft(text: String, modifier: Modifier = Modifier) {
    Body(text, modifier, MaterialTheme.typography.bodyMedium, Ui.textSoft)
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, color = Ui.text, style = MaterialTheme.typography.titleLarge)
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val background = if (primary) MaterialTheme.colorScheme.primary else Ui.surfaceHigh
    val ink = if (primary) Ui.onAccent else Ui.text
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (enabled) background else Ui.surfaceHigh.copy(alpha = 0.5f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (enabled) ink else Ui.textDisabled
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint)
        Text(text, color = tint, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun IconButton48(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), if (enabled) Ui.text else Ui.textDisabled)
    }
}

/** Botón redondo de cristal que flota sobre el contenido. */
@Composable
fun GlassButton(icon: ImageVector, label: String, backdrop: GlassBackdrop, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .liquidGlass(backdrop, cornerRadius = 24.dp, behind = Ui.bg)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), Ui.text)
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, tight: Boolean = false) {
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(ControlShape).background(Ui.segmentTrack).padding(2.dp)
            .selectableGroup(),
        Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (i == selected) Ui.segmentOn else Ui.none)
                    .selectable(selected = i == selected, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(horizontal = if (tight) 2.dp else 8.dp, vertical = 4.dp),
                Alignment.Center,
            ) {
                if (tight) {
                    // Palabras sueltas: antes que partirse, encogen.
                    BasicText(
                        label, style = MaterialTheme.typography.labelMedium.copy(color = Ui.text, textAlign = TextAlign.Center), maxLines = 1,
                        autoSize = TextAutoSize.StepBased(9.sp, MaterialTheme.typography.labelMedium.fontSize, 0.5.sp),
                    )
                } else {
                    Text(label, color = Ui.text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Muestra de color. El borde fino la separa del fondo aunque sea muy oscura. */
@Composable
fun Dot(hex: String, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(colorOf(hex)).border(1.dp, Ui.swatchBorder, CircleShape))
}

/** Muestra grande con su nombre encima: nada depende solo del color. */
@Composable
fun Chip(hex: String, name: String, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 96.dp).clip(ControlShape).background(colorOf(hex))
            .border(1.dp, Ui.swatchBorder, ControlShape).padding(horizontal = 8.dp, vertical = 10.dp),
        Alignment.BottomStart,
    ) {
        Text(name, color = inkOf(hex), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Fila de muestras del mismo ancho y alto. */
@Composable
fun Chips(colors: List<Pair<String, String>>) {
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        colors.forEach { (name, hex) -> Chip(hex, name, Modifier.weight(1f).fillMaxHeight()) }
    }
}

/**
 * Hoja desde abajo, con un velo en vez de cristal.
 * [aboveBar] deja la barra de pestañas a la vista para ver cómo cambia el cristal.
 */
@Composable
fun GlassSheet(
    title: String,
    onClose: () -> Unit,
    aboveBar: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val none = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(if (aboveBar) Ui.scrimLight else Ui.scrim)
                .clickable(none, indication = null, onClickLabel = "Cerrar", onClick = onClose),
        )
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding(), Alignment.BottomCenter) {
            val bottom = if (aboveBar && !LocalWide.current) GlassTabBarSpace else 8.dp
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(start = 8.dp, end = 8.dp, bottom = bottom)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight - bottom - 48.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(Ui.sheet)
                    .border(1.dp, Ui.line, RoundedCornerShape(34.dp))
                    .clickable(none, indication = null) {}
                    .semantics { paneTitle = title }
                    .padding(start = 22.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading(title, Modifier.weight(1f))
                    IconButton48(Icons.Close, "Cerrar", onClose)
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = content,
                )
            }
        }
    }
}

/** Entrada escalonada, solo con opacidad y posición. Cambiar [key] la repite. */
@Composable
fun Modifier.enter(index: Int, key: Any?, shift: Dp = 10.dp): Modifier {
    val reduce = LocalReduceMotion.current
    val shown = remember(key) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(key) {
        shown.animateTo(1f, tween(420, delayMillis = index * 45, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
    }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * shift.toPx()
    }
}

/** Espacio al final para que la barra flotante no tape nada. */
@Composable
fun BarSpacer() {
    Spacer(Modifier.height((if (LocalWide.current) 96.dp else GlassTabBarSpace + 64.dp) + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
}

/** Barra superior pequeña que aparece al desplazar. */
@Composable
fun SmallTopBar(title: String, visible: Boolean) {
    if (!visible) return
    Box(Modifier.fillMaxWidth().background(Ui.bg.copy(alpha = 0.94f)).statusBarsPadding().padding(horizontal = 72.dp).heightIn(min = 60.dp), Alignment.Center) {
        Text(title, color = Ui.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/**
 * Pantalla con título grande. En estrecho, [first] y [second] van seguidos; en ancho, en dos
 * columnas: lo que se toca a la izquierda y fijo, la explicación a la derecha.
 */
@Composable
fun Screen(
    title: String,
    first: @Composable ColumnScope.() -> Unit,
    second: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val large = LocalWide.current
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    val scrolled by remember(scroll) { derivedStateOf { scroll.value > threshold } }
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.TopCenter) {
        val wide = twoColumns(maxWidth, large)
        val header: @Composable () -> Unit = {
            Text(
                title,
                Modifier.fillMaxWidth().padding(end = 56.dp).heightIn(min = 48.dp).semantics { heading() },
                color = Ui.text,
                style = MaterialTheme.typography.headlineLarge,
            )
        }
        @Composable
        fun column(modifier: Modifier, state: ScrollState, content: @Composable ColumnScope.() -> Unit) {
            Column(
                modifier.verticalScroll(state).statusBarsPadding().padding(horizontal = 20.dp).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                content()
                BarSpacer()
            }
        }
        if (wide) {
            Row(Modifier.widthIn(max = TWO_COLUMNS).fillMaxSize()) {
                column(Modifier.weight(1f), rememberScrollState()) { header(); first() }
                column(Modifier.weight(1f), scroll) { Spacer(Modifier.height(48.dp)); second() }
            }
        } else {
            column(Modifier.widthIn(max = ONE_COLUMN).fillMaxSize(), scroll) { header(); first(); second() }
            SmallTopBar(title, scrolled)
        }
    }
}
