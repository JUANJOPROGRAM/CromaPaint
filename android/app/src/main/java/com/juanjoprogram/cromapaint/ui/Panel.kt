// Panel del taller: qué toca hacer, material, pocillos, la mezcla en gotas y los botones.
package com.juanjoprogram.cromapaint.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.core.Ingredient
import com.juanjoprogram.cromapaint.core.Recipe
import com.juanjoprogram.cromapaint.core.Well
import com.juanjoprogram.cromapaint.core.describe
import com.juanjoprogram.cromapaint.core.translateRecipe
import com.juanjoprogram.cromapaint.paint.LAST
import com.juanjoprogram.cromapaint.paint.LOOK
import com.juanjoprogram.cromapaint.paint.SAVE_NAME
import com.juanjoprogram.cromapaint.paint.Studio
import com.juanjoprogram.cromapaint.paint.saveToGallery
import com.juanjoprogram.cromapaint.paint.writePng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Caja con velo para el panel y la lección. */
fun Modifier.pane(): Modifier = clip(PaneShape).background(Ui.pane).border(1.dp, Ui.line, PaneShape)

private val PaneShape = RoundedCornerShape(26.dp)

/**
 * [wrap]: en grande, los pocillos van en varias filas y, si no cabe todo, se desplaza el contenido
 * pero los botones quedan siempre a la vista.
 */
@Composable
fun Panel(vm: AppViewModel, studio: Studio, wrap: Boolean, modifier: Modifier = Modifier) {
    studio.progress
    val at = studio.at
    val technique = vm.technique
    val phase = if (studio.painting) technique.phases[at - 1] else null
    val cover = if (at == LAST) vm.book.content.listo else vm.book.content.mira
    val reduce = LocalReduceMotion.current
    val layer = if (studio.painting) studio.painter.layer else null
    val ready = layer != null && studio.painter.complete

    Advance(studio)

    val body = remember(at) { ScrollState(0) }
    Column(modifier.fillMaxWidth().pane().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Column(
            if (wrap) Modifier.weight(1f, fill = false).verticalScroll(body) else Modifier,
            Arrangement.spacedBy(12.dp),
        ) {
        Column(Modifier.enter(0, at).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(2.dp)) {
            if (wrap && phase != null) {
                Text("Capa $at de ${LAST - 1}", color = Ui.onGlassSoft, style = MaterialTheme.typography.labelMedium)
            }
            Text(phase?.title ?: cover.title, color = Ui.onGlass, style = MaterialTheme.typography.titleLarge)
            // En estrecho, al pintar manda la tarjeta de «ahora».
            if (wrap || phase == null || ready) Text(
                if (ready) phase!!.done else phase?.text ?: cover.text,
                color = if (ready) Ui.onGlass else Ui.onGlassSoft,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (ready) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        Column(Modifier.enter(1, at), Arrangement.spacedBy(12.dp)) {
            when {
                at == LOOK -> {
                    Chooser(vm)
                    studio.point?.let { point ->
                        Mix(vm, Target(point.hex, describe(point.hex, vm.book.wheel)), painting = false)
                    }
                }
                layer != null -> {
                    Wells(studio, wrap)
                    val index = studio.well.coerceIn(0, layer.stage.wells.lastIndex)
                    val well = layer.stage.wells[index]
                    if (!ready) Now(studio, index, well.of.takeIf { wrap && at == 1 && technique.opaque })
                    Mix(vm, Target(well.hex, well.name, well), painting = true, compact = wrap)
                }
                else -> Compare(studio)
            }
        }
        }
        Column(Modifier.enter(2, at), Arrangement.spacedBy(8.dp)) {
            if (studio.failed) {
                Text(
                    "No se han podido preparar las capas. Vuelve a intentarlo.",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ui.onGlass,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (at == LAST) {
                Finished(vm, studio)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (layer != null) {
                        Action("Rellenar", Icons.Fill, { studio.fill(reduce) }, Modifier.weight(1f), enabled = !layer.done[studio.well])
                    }
                    Action(
                        when {
                            studio.busy -> "Preparando las capas…"
                            at == LOOK -> "Empezar a pintar"
                            at == LAST - 1 -> "Terminar"
                            else -> "Siguiente capa"
                        },
                        Icons.Next, { studio.go(at + 1) }, Modifier.weight(1f), primary = true, enabled = !studio.busy,
                    )
                }
            }
        }
    }
}

/** El siguiente color espera a que el pincel termine. */
@Composable
private fun Advance(studio: Studio) {
    studio.progress
    val at = studio.at
    val haptics = LocalHapticFeedback.current
    val layer = if (studio.painting) studio.painter.layer else null
    val filled = layer?.done?.count { it } ?: 0
    LaunchedEffect(studio, at, filled) {
        if (layer == null || filled == 0 || !layer.done[studio.well]) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        delay(620)
        studio.advance()
    }
}

/**
 * En el móvil, lo que se toca al pintar va flotando bajo el cuadro: material y soporte en «Mira», color y
 * «Rellenar» con la fila de colores en las capas, y la comparación en «Listo».
 */
@Composable
fun Dock(vm: AppViewModel, studio: Studio, modifier: Modifier = Modifier) {
    studio.progress
    val at = studio.at
    val reduce = LocalReduceMotion.current
    Advance(studio)
    Column(modifier.fillMaxWidth().enter(1, at), Arrangement.spacedBy(10.dp)) {
        if (studio.failed) {
            Text(
                "No se han podido preparar las capas. Vuelve a intentarlo.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ui.onGlass,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        when {
            at == LOOK -> Chooser(vm, compact = true)
            studio.painting -> {
                val layer = studio.painter.layer
                val index = studio.well.coerceIn(0, layer.stage.wells.lastIndex)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ready = studio.painter.complete
                    Box(Modifier.weight(1f)) {
                        Now(studio, index, null, if (ready) vm.technique.phases[at - 1].done else null)
                    }
                    Action("Rellenar", Icons.Fill, { studio.fill(reduce) }, Modifier, enabled = !layer.done[index])
                }
                Wells(studio, wrap = false)
            }
            else -> {
                Compare(studio)
                Finished(vm, studio, again = false)
            }
        }
    }
}

/** En el móvil, bajo la primera pantalla: qué toca y cómo se mezcla. */
@Composable
fun Coach(vm: AppViewModel, studio: Studio, modifier: Modifier = Modifier) {
    studio.progress
    val at = studio.at
    val phase = if (studio.painting) vm.technique.phases[at - 1] else null
    val cover = if (at == LAST) vm.book.content.listo else vm.book.content.mira
    val ready = phase != null && studio.painter.complete
    Column(modifier.fillMaxWidth().pane().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(2.dp)) {
            Text(phase?.title ?: cover.title, color = Ui.onGlass, style = MaterialTheme.typography.titleLarge)
            Text(
                if (ready) phase!!.done else phase?.text ?: cover.text,
                color = if (ready) Ui.onGlass else Ui.onGlassSoft,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (ready) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        if (studio.painting) {
            val wells = studio.painter.layer.stage.wells
            val well = wells[studio.well.coerceIn(0, wells.lastIndex)]
            Mix(vm, Target(well.hex, well.name, well), painting = true)
        } else if (at == LOOK) {
            studio.point?.let { point ->
                Mix(vm, Target(point.hex, describe(point.hex, vm.book.wheel)), painting = false)
            }
        }
    }
}

/** Elegir material, con su bola de muestra, y soporte. */
@Composable
private fun Chooser(vm: AppViewModel, compact: Boolean = false) {
    val technique = vm.technique
    val accent = MaterialTheme.colorScheme.primary
    val count = vm.crafts.techniques.size
    // Si sobra sitio, los materiales llenan la fila; si falta, se desliza.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = maxOf(88.dp, (maxWidth - 6.dp * (count - 1)) / count)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(6.dp)) {
            vm.crafts.techniques.forEach { craft ->
                val on = craft.id == technique.id
                val waiting = vm.studio?.revealing == true
                val ball by produceState<ImageBitmap?>(null, craft.id, waiting) {
                    // Durante la entrada a brochazos no se calcula nada.
                    if (waiting) return@produceState
                    val stages = vm.ballStages(craft.id, craft.surfaces[0]).await()
                    value = withContext(Dispatchers.Default) {
                        val full = Bitmap.createBitmap(stages.phases[2].image, 300, 200, Bitmap.Config.ARGB_8888)
                        Bitmap.createBitmap(full, 62, 28, 174, 116).asImageBitmap()
                    }
                }
                Column(
                    Modifier.width(cell).clip(ControlShape).background(if (on) accent else Ui.none)
                        .testTag("material_${craft.id}")
                        .selectable(selected = on, role = Role.RadioButton) { vm.chooseCraft(craft.id) }
                        .padding(4.dp),
                    Arrangement.spacedBy(5.dp),
                    Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(12.dp)).background(Ui.fill)) {
                        ball?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
                    }
                    Text(
                        craft.name, color = if (on) Ui.onAccent else Ui.onGlass,
                        style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
    val surfaces = vm.crafts.surfaces.filter { it.id in technique.surfaces }
    val surface = surfaces.first { it.id == vm.surface }
    if (!compact) Text("${technique.text} ${surface.text}", color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium)
    Segmented(surfaces.map { it.name }, surfaces.indexOf(surface), { vm.chooseSurface(surfaces[it].id) })
}

@Composable
private fun Action(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val ink = if (!enabled) Ui.textDisabled else if (primary) Ui.onAccent else Ui.onGlass
    Row(
        modifier.heightIn(min = 48.dp).clip(CircleShape)
            .background(if (primary && enabled) MaterialTheme.colorScheme.primary else Ui.fill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        // La flecha de avanzar va detrás del texto.
        if (icon != Icons.Next) Icon(icon, null, Modifier.size(20.dp), ink)
        Text(text, Modifier.weight(1f, fill = false), color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        if (icon == Icons.Next) Icon(icon, null, Modifier.size(20.dp), ink)
    }
}

@Composable
private fun Compare(studio: Studio) {
    Column {
        Slider(
            value = studio.split,
            onValueChange = { studio.split = it },
            modifier = Modifier.testTag("deslizador_comparar").semantics { contentDescription = "Comparar tu cuadro con la foto" },
            enabled = studio.replaying == 0,
            colors = SliderDefaults.colors(inactiveTrackColor = Ui.sliderTrack),
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("Tu cuadro", color = Ui.onGlassSoft, style = MaterialTheme.typography.bodySmall)
            Text("Foto", color = Ui.onGlassSoft, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Wells(studio: Studio, wrap: Boolean) {
    // La capa no es estado observable: sin esto, al cambiar de capa se quedarían los pocillos anteriores.
    studio.progress
    val layer = studio.painter.layer
    val items: @Composable () -> Unit = {
        layer.stage.wells.forEachIndexed { n, well ->
            val on = n == studio.well
            val done = layer.done[n]
            Box(
                Modifier.size(if (wrap) 48.dp else 52.dp).clip(CircleShape).testTag("pocillo_$n")
                    .selectable(selected = on, role = Role.RadioButton, onClick = { studio.choose(n) })
                    .semantics { contentDescription = "${n + 1}, ${well.name}${if (done) ", pintado" else ""}" },
                Alignment.Center,
            ) {
                if (on) Box(Modifier.fillMaxSize().border(3.dp, Ui.onGlass, CircleShape))
                Box(
                    Modifier.size(if (wrap) { if (on) 38.dp else 40.dp } else { if (on) 42.dp else 40.dp }).shadow(2.dp, CircleShape).background(colorOf(well.hex))
                        .border(1.dp, Ui.swatchBorder, CircleShape),
                    Alignment.Center,
                ) {
                    if (done) {
                        Icon(Icons.Check, null, Modifier.size(20.dp), inkOf(well.hex))
                    } else {
                        Text("${n + 1}", color = inkOf(well.hex), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    if (wrap) {
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(2.dp), Arrangement.spacedBy(2.dp)) { items() }
    } else {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) { items() }
    }
}

/** Qué toca ahora: el color, su nombre y cuántas zonas faltan. */
@Composable
private fun Now(studio: Studio, index: Int, under: String?, finished: String? = null) {
    // Los trozos no son estado observable: sin esto la cuenta se quedaría atrás.
    studio.progress
    val well = studio.painter.layer.stage.wells[index]
    val missing = studio.painter.left(index).size
    Row(
        Modifier.fillMaxWidth().testTag("ahora").semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(14.dp)
        Box(Modifier.size(44.dp).clip(shape).background(colorOf(well.hex)).border(1.dp, Ui.swatchBorder, shape), Alignment.Center) {
            Text("${index + 1}", color = inkOf(well.hex), style = MaterialTheme.typography.labelLarge)
        }
        Column {
            val name = well.name.replaceFirstChar { it.uppercase() }
            Text(
                if (under != null) "$name, debajo de $under" else name,
                color = Ui.onGlass, style = MaterialTheme.typography.titleMedium,
            )
            Text(
                finished ?: when (missing) {
                    0 -> "Hecho. Elige otro color."
                    1 -> "Pinta la zona de rayas."
                    else -> "Pinta las rayas: $missing zonas."
                },
                color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** El color que se quiere conseguir. Las sombras traen su propia fórmula en [well]. */
private class Target(val hex: String, val name: String, val well: Well? = null)

/** Cada material mezcla a su manera: partes en la paleta, agua en la acuarela, capas o pasadas en el papel. */
private fun spoken(items: List<Ingredient>, craft: String): String {
    val (one, many) = when (craft) {
        "lapices" -> "capa" to "capas"
        "rotuladores" -> "pasada" to "pasadas"
        else -> "parte" to "partes"
    }
    val all = items.map { "${it.parts} ${if (it.parts == 1) one else many} de ${it.name.lowercase()}" }
    return if (all.size < 2) all.joinToString() else all.dropLast(1).joinToString(", ") + " y " + all.last()
}

/** La receta en gotas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Mix(vm: AppViewModel, target: Target, painting: Boolean, compact: Boolean = false) {
    val full = vm.fullPaints
    val formula = target.well?.formula
    val found by produceState<Pair<String, Recipe>?>(null, target.hex, full, formula) {
        value = if (formula == null) target.hex to vm.recipeFor(target.hex, full) else null
    }
    val recipe = found?.takeIf { it.first == target.hex }?.second
    val raw = formula ?: recipe?.items?.map { (paint, n) -> Ingredient(paint.hex, paint.name, n, paint.id) }
    Column(Modifier.fillMaxWidth().heightIn(min = 104.dp), Arrangement.spacedBy(8.dp)) {
        // En grande el título y las pinturas comparten renglón: así cabe la mezcla sin desplazar.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (painting) "Cómo se mezcla" else target.name.replaceFirstChar { it.uppercase() },
                Modifier.weight(1f), color = Ui.onGlass, style = MaterialTheme.typography.titleMedium,
            )
            if (compact && formula == null) {
                Segmented(listOf("4 colores", "8 colores"), if (full) 1 else 0, { vm.fullPaints = it == 1 }, Modifier.weight(1.3f))
            }
        }
        if (!compact && formula == null) {
            Segmented(listOf("4 colores", "8 colores"), if (full) 1 else 0, { vm.fullPaints = it == 1 })
        }
        if (raw == null) {
            Text("Buscando la mezcla…", color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        val (items, note) = translateRecipe(raw, vm.technique, WATER)
        val result = if (formula != null) target.well!!.mixed else recipe!!.hex
        val error = if (formula != null) target.well!!.error else recipe!!.error
        Row(
            Modifier.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                Modifier.weight(1f, fill = false), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { n, item ->
                    if (n > 0) Text("+", color = Ui.onGlass, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                        repeat(item.parts.coerceAtMost(12)) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(colorOf(item.hex)).border(1.dp, Ui.swatchBorder, CircleShape))
                        }
                    }
                }
            }
            Text("=", color = Ui.onGlass, style = MaterialTheme.typography.titleMedium)
            val drop = RoundedCornerShape(48, 52, 45, 55)
            Box(Modifier.size(38.dp, 34.dp).clip(drop).background(colorOf(result)).border(1.dp, Ui.swatchBorder, drop))
        }
        Text(
            spoken(items, vm.technique.id) + note + if (error > 6) ". Se acerca, pero no es igual." else ".",
            Modifier.testTag("receta"),
            color = Ui.onGlass, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** «Listo»: repetir, guardar y pintar otra. */
@Composable
private fun Finished(vm: AppViewModel, studio: Studio, again: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember(studio) { mutableStateOf("") }

    fun save(block: (Bitmap) -> Unit) = scope.launch {
        message = try {
            withContext(Dispatchers.IO) { block(studio.finished()!!) }
            "Guardado."
        } catch (e: Exception) {
            android.util.Log.w("CromaPaint", "No se pudo guardar", e)
            "No se ha podido guardar."
        }
    }
    // Android 9 no deja escribir en la galería sin permisos: se elige dónde guardarlo.
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri: Uri? ->
        if (uri != null) save { writePng(context.contentResolver, uri, it) }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action("Repetir", Icons.Replay, { studio.replayRun++ }, Modifier.weight(1f), enabled = studio.replaying == 0)
        Action("Guardar", Icons.Save, {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                save { saveToGallery(context.contentResolver, it) }
            } else {
                create.launch(SAVE_NAME)
            }
        }, Modifier.weight(1f))
    }
    if (message.isNotEmpty()) {
        Text(
            message, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            color = Ui.onGlass, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
    }
    // En el móvil, «otra foto» ya está arriba.
    if (again) Action("Pintar otra", Icons.Photo, vm::closePhoto, Modifier.fillMaxWidth(), primary = true)
}
