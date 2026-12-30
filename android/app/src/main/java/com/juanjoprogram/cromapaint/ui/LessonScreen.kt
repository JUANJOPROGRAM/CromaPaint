// Lección a pantalla completa: texto, demostraciones, consejos y pregunta.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.core.Lesson
import com.juanjoprogram.cromapaint.core.Quiz
import com.juanjoprogram.cromapaint.ui.glass.glassSource
import com.juanjoprogram.cromapaint.ui.glass.rememberGlassBackdrop

@Composable
fun LessonScreen(vm: AppViewModel, lesson: Lesson) {
    val backdrop = rememberGlassBackdrop()
    val lessons = vm.book.content.lessons
    val next = lessons.getOrNull(lessons.indexOf(lesson) + 1)
    // El pointerInput vacío evita que un toque llegue a la pantalla de detrás.
    Box(Modifier.fillMaxSize().pointerInput(Unit) {}.semantics { paneTitle = lesson.title }) {
        Box(Modifier.fillMaxSize().glassSource(backdrop).background(Ui.bg), Alignment.TopCenter) {
            key(lesson.id) {
                Column(
                    Modifier.widthIn(max = ONE_COLUMN).fillMaxSize().verticalScroll(rememberScrollState())
                        .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
                    Arrangement.spacedBy(16.dp),
                ) {
                    Spacer(Modifier.height(64.dp))
                    Soft("${lesson.level} · ${lesson.minutes} min")
                    Text(
                        lesson.title, Modifier.semantics { heading() }, color = Ui.text,
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    lesson.blocks.forEach { block ->
                        block.text?.let { Body(it) }
                        if (block.demo != null) Demo(vm, block)
                        block.tip?.let { Tip(it) }
                    }
                    lesson.quiz?.let { quiz ->
                        Question(vm, lesson, quiz) {
                            PillButton(
                                if (next != null) "Siguiente lección" else "Volver a las lecciones",
                                { vm.openLesson(next?.id ?: "") },
                                Modifier.fillMaxWidth(),
                                primary = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(92.dp))
                }
            }
        }
        // Franja para que el texto no pase por debajo del reloj.
        Box(Modifier.fillMaxWidth().background(Ui.bg.copy(alpha = 0.9f)).statusBarsPadding())
        GlassButton(
            Icons.Back, "Volver", backdrop, { vm.openLesson("") },
            Modifier.statusBarsPadding().padding(start = 16.dp, top = 6.dp),
        )
        val end = if (LocalWide.current) orbEnd(windowWidth(), ONE_COLUMN) else 16.dp
        if (!vm.asking) AskOrb(vm, backdrop, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = end, top = 16.dp, bottom = 16.dp))
    }
}

@Composable
private fun Tip(text: String) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(ControlShape).background(Ui.surface)
            .drawBehind { drawRect(accent, size = Size(4.dp.toPx(), size.height)) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Body("Consejo", style = MaterialTheme.typography.labelLarge)
        Body(text)
    }
}

@Composable
private fun Question(vm: AppViewModel, lesson: Lesson, quiz: Quiz, following: @Composable () -> Unit) {
    val answer = vm.answer
    AppCard {
        Soft("La pregunta")
        Heading(quiz.q)
        quiz.options.forEachIndexed { i, option ->
            val chosen = answer == i
            val right = chosen && i == quiz.answer
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(ControlShape).background(Ui.surfaceHigh)
                    .border(
                        2.dp,
                        if (chosen) (if (right) Ui.selection else Ui.outline) else Ui.none,
                        ControlShape,
                    )
                    .testTag("opcion_$i")
                    .clickable(enabled = answer < 0, role = Role.Button) {
                        vm.answer = i
                        if (i == quiz.answer) vm.complete(lesson.id)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                Body(option, Modifier.weight(1f))
                // Con palabras, no solo con color.
                if (chosen) Body(if (right) "Correcto" else "No es esta", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (answer >= 0) {
            val right = answer == quiz.answer
            // La explicación sale siempre: ayuda también al fallar.
            Body(
                (if (right) "**¡Muy bien! Lección completada.** " else "**Casi.** ") + quiz.why,
                Modifier.testTag("porque").semantics { liveRegion = LiveRegionMode.Polite },
            )
            PillButton(if (right) "Repetir la pregunta" else "Intentar otra vez", { vm.answer = -1 }, Modifier.fillMaxWidth())
        }
        following()
    }
}
