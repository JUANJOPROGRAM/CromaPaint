// Círculo de 12 porciones y 4 anillos, con la figura de la armonía encima.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.ui.glass.glassSource
import com.juanjoprogram.cromapaint.ui.glass.liquidGlass
import com.juanjoprogram.cromapaint.ui.glass.rememberGlassBackdrop
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// Radios sobre 102, como en la web: anillos (fuera, dentro) y sitio de las marcas.
private val RINGS = listOf(99f to 75f, 75f to 61.5f, 61.5f to 50f, 50f to 39f)
private const val MARK = 87f
private const val HOLE = 37f / 102f

private fun polar(center: Offset, radius: Float, degrees: Float): Offset {
    val a = Math.toRadians(degrees - 90.0)
    return Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat())
}

/** 0 grados arriba, en el sentido del reloj. */
private fun angleOf(p: Offset, center: Offset): Float =
    ((Math.toDegrees(atan2(p.y - center.y, p.x - center.x).toDouble()) + 450) % 360).toFloat()

@Composable
fun WheelView(
    rings: List<List<String>>,
    names: List<String>,
    temps: List<String>,
    selected: Int,
    offsets: List<Int>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    maxSize: Dp = 520.dp,
    showLabel: Boolean = true,
) {
    val reduce = LocalReduceMotion.current
    val select by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)
    var dragAngle by remember { mutableStateOf<Float?>(null) }
    val rotation = remember { Animatable(selected * 30f) }
    LaunchedEffect(selected, dragAngle, reduce) {
        val goal = dragAngle ?: (selected * 30f)
        // Por el camino más corto.
        val target = rotation.value + ((goal - rotation.value) % 360 + 540) % 360 - 180
        if (reduce || dragAngle != null) rotation.snapTo(target) else rotation.animateTo(target, spring(0.72f, 320f))
    }
    val participants = offsets.map { ((selected + it) % 12 + 12) % 12 }.toSet()
    val backdrop = rememberGlassBackdrop()
    fun move(by: Int) = select((current + by + 12) % 12)

    BoxWithConstraints(modifier.fillMaxWidth(), Alignment.Center) {
        val side = minOf(maxWidth, maxSize)
        Box(
            Modifier
                .width(side)
                .aspectRatio(1f)
                .testTag("circulo")
                .semantics {
                    contentDescription = "Círculo cromático. Desliza arriba o abajo para cambiar de color."
                    stateDescription = "Color elegido: ${names[selected]}"
                    progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..11f, 10)
                    setProgress { value ->
                        select(value.roundToInt().coerceIn(0, 11))
                        true
                    }
                    customActions = listOf(
                        CustomAccessibilityAction("Color siguiente") { move(1); true },
                        CustomAccessibilityAction("Color anterior") { move(-1); true },
                    )
                }
                .onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (it.key) {
                        Key.DirectionRight, Key.DirectionDown -> move(1)
                        Key.DirectionLeft, Key.DirectionUp -> move(-1)
                        else -> return@onKeyEvent false
                    }
                    true
                }
                .focusable()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.width / 2f
                        val distance = hypot(down.position.x - center.x, down.position.y - center.y)
                        // Fuera del anillo se deja desplazar la página.
                        if (distance > radius || distance < radius * HOLE) return@awaitEachGesture
                        down.consume()
                        var moved = false
                        fun follow(p: Offset) {
                            val angle = angleOf(p, center)
                            if (moved) dragAngle = angle
                            val index = (angle / 30f).roundToInt() % 12
                            if (index != current) select(index)
                        }
                        follow(down.position)
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                follow(change.position)
                            }
                        } finally {
                            dragAngle = null
                        }
                    }
                },
            Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().glassSource(backdrop)) {
                drawRings(rings, participants)
                drawFigure(rings, offsets, rotation.value, showLabel)
            }
            if (showLabel) {
                Column(
                    Modifier
                        .width(side * 0.37f)
                        .aspectRatio(1f)
                        .liquidGlass(backdrop, cornerRadius = side * 0.185f, behind = Ui.bg)
                        .padding(6.dp),
                    Arrangement.Center,
                    Alignment.CenterHorizontally,
                ) {
                    Text(names[selected], color = Ui.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(temps[selected], color = Ui.textSoft, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun DrawScope.drawRings(rings: List<List<String>>, participants: Set<Int>) {
    val center = Offset(size.width / 2, size.height / 2)
    val unit = size.width / 204
    val gap = 2.dp.toPx()
    for (i in 0 until 12) {
        val alpha = if (i in participants) 1f else 0.42f
        RINGS.forEachIndexed { k, (outer, inner) ->
            val middle = (outer + inner) / 2 * unit
            val space = Math.toDegrees((gap / middle).toDouble()).toFloat()
            drawArc(
                color = colorOf(rings[i][k]).copy(alpha = alpha),
                startAngle = i * 30f - 105f + space / 2,
                sweepAngle = 30f - space,
                useCenter = false,
                topLeft = center - Offset(middle, middle),
                size = Size(middle * 2, middle * 2),
                style = Stroke((outer - inner) * unit - 1.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawFigure(rings: List<List<String>>, offsets: List<Int>, rotation: Float, labelled: Boolean) {
    val center = Offset(size.width / 2, size.height / 2)
    val unit = size.width / 204
    val reach = MARK * unit
    val points = offsets.map { polar(center, reach, rotation + it * 30) }
    val path = Path()
    val neighbours = offsets.size == 3 && offsets.max() - offsets.min() == 2
    when {
        // Análogos: un arco que une vecinos.
        neighbours -> path.addArc(
            androidx.compose.ui.geometry.Rect(center - Offset(reach, reach), Size(reach * 2, reach * 2)),
            rotation + offsets.min() * 30 - 90, 60f,
        )
        points.size == 1 -> {
            val from = polar(center, 45 * unit, rotation)
            path.moveTo(from.x, from.y)
            path.lineTo(points[0].x, points[0].y)
        }
        else -> {
            points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            if (points.size > 2) path.close()
        }
    }
    fun line(alpha: Float) {
        drawPath(path, Ui.markShadow.copy(alpha = 0.45f * alpha), style = Stroke(4.5f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, Ui.mark.copy(alpha = alpha), style = Stroke(2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (labelled) {
        // Bajo la etiqueta central la figura se atenúa para que no tache el nombre.
        val middle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, 38 * unit)) }
        clipPath(middle, ClipOp.Difference) { line(1f) }
        clipPath(middle) { line(0.25f) }
    } else {
        line(1f)
    }
    points.forEachIndexed { k, p ->
        val index = (((rotation / 30f).roundToInt() + offsets[k]) % 12 + 12) % 12
        val radius = (if (offsets[k] == 0) 8 else 6) * unit
        drawCircle(Ui.markShadow.copy(alpha = 0.35f), radius + 2 * unit, p)
        drawCircle(colorOf(rings[index][0]), radius, p)
        drawCircle(Ui.mark, radius, p, style = Stroke(2.5f * unit))
    }
}
