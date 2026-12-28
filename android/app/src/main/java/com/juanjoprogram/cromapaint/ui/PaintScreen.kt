// Entrada de Pintar: un cuadro que se pinta solo, tu foto o un ejemplo. El taller está en StudioScreen.
package com.juanjoprogram.cromapaint.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.core.analyze
import com.juanjoprogram.cromapaint.core.buildStages
import com.juanjoprogram.cromapaint.core.Picture
import com.juanjoprogram.cromapaint.core.Stages
import com.juanjoprogram.cromapaint.core.prepareStudio
import com.juanjoprogram.cromapaint.paint.Spot
import com.juanjoprogram.cromapaint.paint.animate
import com.juanjoprogram.cromapaint.paint.animateFor
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.delay
import com.juanjoprogram.cromapaint.paint.Painter
import com.juanjoprogram.cromapaint.paint.SAMPLES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PaintScreen(vm: AppViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.load(uri.toString())
    }
    Screen(
        "Pinta tu foto",
        // Mientras se prepara la imagen, la portada se atenúa.
        first = { Box(Modifier.alpha(if (vm.loading) 0.45f else 1f)) { Demo(vm) } },
        second = {
            Body("La convierto en un dibujo y tú la pintas con el dedo, capa a capa.")
            if (vm.loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Body("Preparando tu dibujo…", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            vm.photoError?.let { Body(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            PillButton(
                "Elegir una foto",
                { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                Modifier.fillMaxWidth(), primary = true, icon = Icons.Photo,
            )
            Soft("O empieza con uno de estos:")
            Samples(vm)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Lock, null, Modifier.size(18.dp), Ui.textSoft)
                Soft("La foto no sale de tu dispositivo.")
            }
        },
    )
}

@Composable
private fun Samples(vm: AppViewModel) {
    val thumbs = remember { SAMPLES.map { it to it.draw(240).asImageBitmap() } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        thumbs.forEach { (sample, thumb) ->
            Column(
                Modifier.weight(1f).clip(ControlShape).testTag("muestra_${sample.id}")
                    .clickable(role = Role.Button, onClickLabel = "Pintar este ejemplo") { vm.load(sample.id) },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Image(
                    thumb, null,
                    Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(ControlShape),
                    contentScale = ContentScale.Crop,
                )
                // El margen evita que las esquinas redondeadas corten las letras.
                Text(sample.name, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), color = Ui.text, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** El ejemplo, pintado solo capa a capa. Una pasada y se queda terminado: nada se mueve sin fin. */
@Composable
private fun Demo(vm: AppViewModel) {
    val reduce = LocalReduceMotion.current
    val technique = vm.technique
    val stages by produceState<Stages?>(null, technique.id) {
        value = withContext(Dispatchers.Default) {
            val bitmap = SAMPLES[0].draw(DEMO_WIDTH)
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val picture = Picture(pixels, bitmap.width, bitmap.height)
            val analysis = analyze(pixels, bitmap.width, bitmap.height, vm.book.wheel, vm.book.content)
            buildStages(prepareStudio(analysis, picture, vm.book.wheel), technique.id, technique.surfaces[0])
        }
    }
    val painter = remember { Painter(DEMO_WIDTH, DEMO_HEIGHT) }
    val image = remember { painter.work.asImageBitmap() }
    var version by remember { mutableIntStateOf(0) }
    var spot by remember { mutableStateOf<Spot?>(null) }
    var hex by remember { mutableStateOf("#000000") }
    var label by remember { mutableStateOf("") }
    painter.onChange = { version++ }
    painter.onBrush = { point, color ->
        spot = point
        if (point != null) hex = color
    }
    LaunchedEffect(stages, reduce) {
        val own = stages ?: return@LaunchedEffect
        painter.load(own)
        if (reduce) {
            label = technique.name
            painter.finish()
            return@LaunchedEffect
        }
        for (n in painter.layers.indices) {
            label = "${technique.name} · ${technique.phases[n].name}"
            painter.show(n)
            delay(350)
            for (k in painter.layer.stage.wells.indices) {
                painter.fill(k, ms = 620)
                painter.animateFor(210)
            }
            painter.animate()
            delay(750)
        }
        painter.finish()
        label = technique.name
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(CardShape).background(Ui.paper)
            .border(1.dp, Ui.line, CardShape)
            .semantics { contentDescription = "Demostración: un paisaje que se pinta por capas" },
    ) {
        Canvas(Modifier.matchParentSize()) {
            version // Al leerlo aquí, cada cambio vuelve a dibujar.
            drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        }
        BrushMark(spot != null, hex) {
            val point = spot ?: return@BrushMark Offset.Zero
            Offset(point.x / DEMO_WIDTH, point.y / DEMO_HEIGHT)
        }
        if (label.isNotEmpty()) {
            Text(
                label,
                Modifier.align(Alignment.BottomStart).padding(12.dp).clip(ControlShape).background(Ui.toolVeil)
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                color = Ui.mark, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private const val DEMO_WIDTH = 480
private const val DEMO_HEIGHT = 360
