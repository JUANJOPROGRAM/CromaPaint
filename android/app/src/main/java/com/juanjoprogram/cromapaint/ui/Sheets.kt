// Hojas: ajustes, bienvenida y elección de color.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.juanjoprogram.cromapaint.UpdateState
import com.juanjoprogram.cromapaint.Updater
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.Pigment
import com.juanjoprogram.cromapaint.Sheet

private class Step(val icon: ImageVector, val title: String, val text: String)

private val welcome = listOf(
    Step(Icons.Wheel, "Elige un color del círculo", "Gíralo con el dedo y mira qué colores combinan con él."),
    Step(Icons.Mix, "Mézclalo y mira qué pasa", "Cambia las cantidades o píntalo sobre otro color."),
    Step(Icons.Brush, "Pinta tu propia foto", "La convierto en un dibujo y tú la pintas capa a capa."),
)

@Composable
fun Sheets(vm: AppViewModel) {
    when (vm.sheet) {
        Sheet.SETTINGS -> GlassSheet("Ajustes", vm::closeSheet, aboveBar = true) { Settings(vm) }
        Sheet.WELCOME -> GlassSheet("Bienvenida a CromaPaint", vm::closeSheet) { Welcome(vm) }
        Sheet.ADD_PAINT -> ColorPicker("Añadir color", vm, vm.mixItems.map { it.first }) {
            vm.mixItems = vm.mixItems + (it.id to 1)
        }
        Sheet.UNDER -> ColorPicker("Color de debajo", vm, emptyList()) { vm.under = it.id }
        Sheet.OVER -> ColorPicker("Color de encima", vm, emptyList()) { vm.over = it.id }
        Sheet.CMP_BASE1 -> ColorPicker("Color de partida", vm, if (vm.cmpGoal == "libre") listOf(vm.cmpAdds[0]) else listOf("blanco", "negro")) { vm.chooseBase(0, it.id) }
        Sheet.CMP_BASE2 -> ColorPicker("Color de partida", vm, listOf(vm.cmpAdds[1])) { vm.chooseBase(1, it.id) }
        Sheet.CMP_ADD1 -> ColorPicker("Qué le añades", vm, listOf(vm.cmpBases[0])) { vm.chooseAdd(0, it.id) }
        Sheet.CMP_ADD2 -> ColorPicker("Qué le añades", vm, listOf(vm.cmpBases[1])) { vm.chooseAdd(1, it.id) }
        Sheet.NONE -> {}
    }
}

@Composable
private fun Settings(vm: AppViewModel) {
    var how by rememberSaveable { mutableStateOf(false) }
    val themes = listOf("auto", "claro", "oscuro")
    Body("Apariencia", style = MaterialTheme.typography.titleMedium)
    Segmented(listOf("Automático", "Claro", "Oscuro"), themes.indexOf(vm.theme).coerceAtLeast(0), { vm.theme = themes[it] })
    Body("Cristal", style = MaterialTheme.typography.titleMedium)
    Slider(
        value = vm.clarity,
        onValueChange = { vm.clarity = it },
        onValueChangeFinished = vm::saveClarity,
        valueRange = 0f..100f,
        modifier = Modifier.semantics { contentDescription = "Nivel del cristal" },
    )
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Soft("Opaco")
        Soft("Translúcido")
    }
    Updates(vm.updates)
    PillButton("Volver a ver la bienvenida", vm::showWelcome, Modifier.fillMaxWidth())
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { how = !how }
            .semantics { stateDescription = if (how) "Abierto" else "Plegado" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Body("Cómo se calculan las mezclas", Modifier.weight(1f), MaterialTheme.typography.titleMedium)
        Text(if (how) "−" else "+", color = Ui.text, style = MaterialTheme.typography.titleLarge)
    }
    if (how) {
        Soft("Usamos el modelo de Kubelka-Munk, que calcula cuánta luz absorbe la pintura. Es una aproximación: tus tubos pueden variar según la marca y el pigmento.")
    }
}

@Composable
private fun Updates(updates: Updater) {
    Body("Actualizaciones", style = MaterialTheme.typography.titleMedium)
    Soft(updates.text, Modifier.testTag("actualizaciones").semantics { liveRegion = LiveRegionMode.Polite })
    when (updates.state) {
        UpdateState.DOWNLOADING -> LinearProgressIndicator({ updates.percent / 100f }, Modifier.fillMaxWidth())
        UpdateState.AVAILABLE, UpdateState.READY -> PillButton(
            if (updates.state == UpdateState.READY) "Instalar" else "Actualizar ahora", updates::install, Modifier.fillMaxWidth(), primary = true,
        )
        UpdateState.FAILED -> PillButton("Volver a intentarlo", updates::install, Modifier.fillMaxWidth(), primary = true)
        else -> PillButton("Buscar actualizaciones", { updates.check() }, Modifier.fillMaxWidth(), enabled = updates.state != UpdateState.CHECKING)
    }
}

/** Aviso que aparece solo cuando la app encuentra una versión nueva por su cuenta. */
@Composable
fun UpdateNotice(updates: Updater, modifier: Modifier) {
    val version = updates.release?.version
    if (!updates.notice || version == null) return
    val busy = updates.state == UpdateState.DOWNLOADING
    Column(
        modifier.padding(horizontal = 16.dp).widthIn(max = 440.dp).fillMaxWidth().clip(CardShape).background(Ui.sheet)
            .border(1.dp, Ui.line, CardShape).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(12.dp),
    ) {
        Body(if (updates.state == UpdateState.AVAILABLE) "Hay una versión nueva: la $version." else updates.text, style = MaterialTheme.typography.titleMedium)
        if (busy) {
            LinearProgressIndicator({ updates.percent / 100f }, Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Ahora no", { updates.notice = false }, Modifier.weight(1f))
                PillButton(if (updates.state == UpdateState.READY) "Instalar" else "Actualizar", updates::install, Modifier.weight(1f), primary = true)
            }
        }
    }
}

@Composable
private fun Welcome(vm: AppViewModel) {
    val at = vm.welcomeStep.coerceIn(0, welcome.lastIndex)
    val step = welcome[at]
    val last = at == welcome.lastIndex
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Icon(step.icon, null, Modifier.padding(vertical = 8.dp).size(76.dp), MaterialTheme.colorScheme.primary)
        Soft("${at + 1} de ${welcome.size}")
        Text(step.title, color = Ui.text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(step.text, color = Ui.text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(4.dp))
    PillButton(if (last) "Empezar" else "Siguiente", { if (last) vm.closeSheet() else vm.welcomeStep = at + 1 }, Modifier.fillMaxWidth(), primary = true)
    if (!last) PillButton("Saltar", vm::closeSheet, Modifier.fillMaxWidth())
}

@Composable
private fun ColorPicker(
    title: String,
    vm: AppViewModel,
    taken: List<String>,
    pick: (Pigment) -> Unit,
) {
    GlassSheet(title, vm::closeSheet) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.book.choices.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { pigment ->
                        val free = pigment.id !in taken
                        Column(
                            Modifier.weight(1f).clip(ControlShape).testTag("pick_${pigment.id}")
                                .alpha(if (free) 1f else 0.3f)
                                .clickable(enabled = free, role = Role.Button) {
                                    pick(pigment)
                                    vm.closeSheet()
                                }
                                .padding(vertical = 8.dp),
                            Arrangement.spacedBy(6.dp),
                            Alignment.CenterHorizontally,
                        ) {
                            Dot(pigment.hex, 52.dp)
                            Text(pigment.name, color = Ui.text, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}
