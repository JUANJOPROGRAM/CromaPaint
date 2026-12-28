// Lista de lecciones y glosario.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.core.Lesson

@Composable
fun LearnScreen(vm: AppViewModel) {
    val lessons = vm.book.content.lessons
    val completed = lessons.count { it.id in vm.done }
    val groups = lessons.groupBy { it.level }
    var open by rememberSaveable { mutableStateOf(false) }
    Screen(
        "Aprender",
        first = {
            AppCard {
                Body("$completed de ${lessons.size} lecciones completadas", Modifier.testTag("progreso"), color = Ui.textSoft)
                LinearProgressIndicator(progress = { completed.toFloat() / lessons.size }, Modifier.fillMaxWidth(), trackColor = Ui.surfaceHigh, drawStopIndicator = {})
            }
            groups.entries.take(1).forEach { Level(vm, it.key, it.value) }
        },
        second = {
            groups.entries.drop(1).forEach { Level(vm, it.key, it.value) }
            AppCard {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ControlShape).testTag("glosario")
                        .clickable(role = Role.Button) { open = !open }
                        .semantics { stateDescription = if (open) "Abierto" else "Plegado" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Heading("Glosario", Modifier.weight(1f))
                    Text(if (open) "−" else "+", color = Ui.textSoft, style = MaterialTheme.typography.titleLarge)
                }
                if (open) {
                    vm.book.content.glossary.forEach { term ->
                        Column {
                            Body(term.term, style = MaterialTheme.typography.titleMedium)
                            if (term.also.isNotEmpty()) Soft(term.also)
                            Body(term.text)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun Level(vm: AppViewModel, level: String, lessons: List<Lesson>) {
    Heading(level)
    Column(Modifier.fillMaxWidth().clip(CardShape).background(Ui.surface)) {
        lessons.forEachIndexed { index, lesson ->
            val done = lesson.id in vm.done
            if (index > 0) HorizontalDivider(color = Ui.line)
            Row(
                Modifier.fillMaxWidth().testTag("leccion_${lesson.id}")
                    .clickable(role = Role.Button) { vm.openLesson(lesson.id) }
                    .semantics { stateDescription = if (done) "Completada" else "Sin completar" }
                    .padding(16.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(28.dp)
                        .background(if (done) MaterialTheme.colorScheme.primary else Ui.none, CircleShape)
                        .border(1.5.dp, if (done) Ui.none else Ui.outline, CircleShape),
                    Alignment.Center,
                ) {
                    if (done) Icon(Icons.Check, null, Modifier.size(18.dp), Ui.onAccent)
                }
                Column(Modifier.weight(1f)) {
                    Body(lesson.title, style = MaterialTheme.typography.titleMedium)
                    // Espacios duros: «3 min» no se parte.
                    Soft("${lesson.summary} ·\u00a0${lesson.minutes}\u00a0min")
                }
                Icon(Icons.Next, null, Modifier.size(18.dp), Ui.textSoft)
            }
        }
    }
}
