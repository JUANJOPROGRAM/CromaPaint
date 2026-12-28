package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextAlign
import com.juanjoprogram.cromapaint.ColorBook
import com.juanjoprogram.cromapaint.core.HarmonyRule
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.core.describe

/** Colores de la armonía; la monocromática se completa con blanco y negro. */
private fun harmonyColors(book: ColorBook, rule: HarmonyRule, selected: Int): Pair<List<Pair<String, String>>, List<Pair<String, Int>>> {
    val base = book.wheelPigments[selected]
    if (rule.id == "monocromatico") {
        return listOf(
            base.name to base.hex,
            "${base.name} con blanco" to book.mixOf(listOf(base.id to 1, "blanco" to 2)),
            "${base.name} con negro" to book.mixOf(listOf(base.id to 3, "negro" to 1)),
        ) to listOf(base.id to 3, "blanco" to 2, "negro" to 1)
    }
    val group = rule.offsets.map { book.wheelPigments[(selected + it + 12) % 12] }
    return group.map { it.name to it.hex } to group.map { it.id to 1 }
}

@Composable
fun CircleScreen(vm: AppViewModel) {
    val book = vm.book
    val rules = book.content.harmonies
    val rule = rules.firstOrNull { it.id == vm.harmony } ?: rules.first()
    val color = book.content.wheel[vm.selected]
    Screen(
        "Círculo",
        first = {
            Soft("Gira el círculo o toca un color.")
            val rings = vm.rings
            if (rings == null) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f), Alignment.Center) { CircularProgressIndicator() }
            } else {
                WheelView(
                    rings, book.wheelPigments.map { it.name }, book.content.wheel.map { it.temp },
                    vm.selected, rule.offsets, { vm.selected = it },
                )
            }
            val row = rememberScrollState()
            Row(
                Modifier.fillMaxWidth().horizontalScroll(row).selectableGroup(),
                Arrangement.spacedBy(8.dp),
            ) {
                rules.forEach { item ->
                    val on = item.id == rule.id
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primary else Ui.surface)
                            .testTag("armonia_${item.id}")
                            .selectable(selected = on, role = Role.RadioButton, onClick = { vm.harmony = item.id })
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        Alignment.Center,
                    ) {
                        Text(item.name, color = if (on) Ui.onAccent else Ui.text, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
        second = {
            if (vm.rings == null) return@Screen
            val (shown, items) = remember(rule, vm.selected) { harmonyColors(book, rule, vm.selected) }
            val mixed = remember(items) { book.mixOf(items) }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Heading(rule.name, Modifier.weight(1f))
                    Text(
                        rule.level,
                        Modifier.clip(CircleShape).background(Ui.surfaceHigh).padding(horizontal = 12.dp, vertical = 4.dp),
                        color = Ui.textSoft, style = MaterialTheme.typography.bodySmall,
                    )
                }
                Soft("${rule.short}\nÁngulo en el círculo: ${rule.angle}")
                Chips(shown)
                Say("Juntos", rule.see)
                Say("Mezclados", rule.mixed) {
                    Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Dot(mixed, 52.dp)
                        Text(
                            remember(mixed) { describe(mixed, book.wheel) }.replaceFirstChar { it.uppercase() },
                            color = Ui.textSoft, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                        )
                    }
                }
                Say("Consejo", rule.use)
                PillButton(
                    "Mezclar estos colores",
                    {
                        vm.mixItems = items.take(4)
                        vm.mixMode = 0
                        vm.tab = 1
                    },
                    Modifier.fillMaxWidth(),
                    primary = true,
                )
            }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Dot(color.hex, 32.dp)
                    Heading(color.name)
                }
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    Fact("Tipo", color.kind, Modifier.weight(1f).fillMaxHeight())
                    Fact("Temperatura", color.temp, Modifier.weight(1f).fillMaxHeight())
                }
                Body("Cómo se consigue", style = MaterialTheme.typography.titleMedium)
                Body(color.made)
                Body("Su complementario", style = MaterialTheme.typography.titleMedium)
                val opposite = book.content.wheel[(vm.selected + 6) % 12]
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(ControlShape).background(Ui.surfaceHigh)
                        .clickable(role = Role.Button, onClickLabel = "Elegir el complementario") { vm.selected = (vm.selected + 6) % 12 }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Dot(opposite.hex, 32.dp)
                    Body(opposite.name)
                }
            }
        },
    )
}

@Composable
private fun Say(title: String, text: String, extra: @Composable () -> Unit = {}) {
    HorizontalDivider(color = Ui.line)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Body(text)
        }
        extra()
    }
}

@Composable
private fun Fact(title: String, value: String, modifier: Modifier) {
    Column(modifier.clip(ControlShape).background(Ui.surfaceHigh).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(title, color = Ui.textSoft, style = MaterialTheme.typography.bodySmall)
        Body(value.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
    }
}
