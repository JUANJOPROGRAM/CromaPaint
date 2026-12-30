package com.juanjoprogram.cromapaint.ui

import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.isSystemInDarkTheme
import android.app.Activity
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.Sheet
import com.juanjoprogram.cromapaint.VoiceState
import com.juanjoprogram.cromapaint.ui.glass.GlassTab
import com.juanjoprogram.cromapaint.ui.glass.GlassTabBar
import com.juanjoprogram.cromapaint.ui.glass.GlassTabBarSpace
import com.juanjoprogram.cromapaint.ui.glass.LocalGlassClarity
import com.juanjoprogram.cromapaint.ui.glass.glassSource
import com.juanjoprogram.cromapaint.ui.glass.rememberGlassBackdrop

private val tabs = listOf(
    GlassTab("circulo", "Círculo", Icons.Wheel),
    GlassTab("mezclar", "Mezclar", Icons.Mix),
    GlassTab("pintar", "Pintar", Icons.Brush),
    GlassTab("aprender", "Aprender", Icons.Book),
)

/** Ventana ancha: barra lateral en lugar de la de abajo y dos columnas. */
val LocalWide = staticCompositionLocalOf { false }

@Composable
fun CromaApp(vm: AppViewModel) {
    val light = when (vm.theme) {
        "claro" -> true
        "oscuro" -> false
        else -> !isSystemInDarkTheme()
    }
    // Antes de leer ningún color en esta composición.
    if (Ui.light != light) Ui.light = light
    val view = LocalView.current
    LaunchedEffect(light) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        window.decorView.setBackgroundColor(Ui.bg.toArgb())
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
    val hex = vm.book.content.wheel[vm.selected].hex
    val accent = remember(hex, light) { accentFor(hex) }
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE.value
    CromaTheme(accent) {
        CompositionLocalProvider(LocalGlassClarity provides vm.clarity, LocalWide provides wide) {
            val backdrop = rememberGlassBackdrop()
            val holder = rememberSaveableStateHolder()
            val lesson = vm.book.content.lessons.firstOrNull { it.id == vm.lessonId }
            val over = vm.sheet != Sheet.NONE || (vm.asking && !wide)
            val covered = lesson != null || over
            val studio = vm.studio.takeIf { vm.tab == 2 }
            // Atrás cierra la hoja, luego la lección o el taller y luego vuelve a la primera pestaña.
            BackHandler(enabled = covered || vm.asking || vm.tab != 0) {
                when {
                    vm.sheet != Sheet.NONE -> vm.closeSheet()
                    // Mientras se graba, Atrás solo cancela la grabación.
                    vm.asking && vm.assistant.voice.state != VoiceState.IDLE -> vm.assistant.voice.cancel()
                    vm.asking -> vm.asking = false
                    lesson != null -> vm.openLesson("")
                    studio != null -> vm.closePhoto()
                    else -> vm.tab = 0
                }
            }
            // La barra se guarda y se saca: el contenido se coloca de una vez y llega deslizándose.
            val open = vm.sidebar
            val shown by animateFloatAsState(
                if (open) 1f else 0f,
                if (LocalReduceMotion.current) snap() else tween(460, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)),
                label = "barra",
            )
            val space = if (!wide) 0.dp else if (open) SIDEBAR_SPACE else SIDEBAR_STUB
            val side = Modifier.padding(start = space).graphicsLayer {
                if (wide) translationX = (shown - if (open) 1f else 0f) * (SIDEBAR_SPACE - SIDEBAR_STUB).toPx()
            }
            val away = Modifier.graphicsLayer { translationX = (shown - 1) * SIDEBAR_SPACE.toPx(); alpha = shown }
            val present by remember { derivedStateOf { shown > 0.001f } }
            val wheel: @Composable () -> Unit = {
                if (wide && (open || present)) Box(Modifier.fillMaxSize().then(away)) { BackWheel(vm) }
            }
            // Todo lo que queda detrás de la conversación, para que su cristal lo desenfoque.
            val stage = rememberGlassBackdrop()
            Box(Modifier.fillMaxSize().background(Ui.bg)) {
              Box(if (vm.asking) Modifier.fillMaxSize().glassSource(stage).background(Ui.bg) else Modifier.fillMaxSize()) {
                // Con algo encima, el lector de pantalla no debe recorrer lo de detrás.
                Box(if (covered) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
                    if (studio != null) {
                        StudioScreen(vm, studio, backdrop, wide, side, wheel)
                    } else {
                        Box(Modifier.fillMaxSize().glassSource(backdrop).background(Ui.bg)) {
                            wheel()
                            Box(Modifier.fillMaxSize().then(side)) {
                                holder.SaveableStateProvider(vm.tab) {
                                    when (vm.tab) {
                                        0 -> CircleScreen(vm)
                                        1 -> MixScreen(vm)
                                        2 -> PaintScreen(vm)
                                        else -> LearnScreen(vm)
                                    }
                                }
                            }
                        }
                    }
                    if (wide) {
                        if (open || present) Sidebar(vm, tabs, backdrop, away)
                        if (!open) {
                            SidebarLip(vm)
                            GlassButton(
                                Icons.Panel, "Mostrar la barra lateral", backdrop, { vm.sidebar = true },
                                Modifier.statusBarsPadding().padding(16.dp),
                            )
                        }
                    } else if (studio == null) {
                        // Dentro del taller no hay barra: se sale con la X, y los ajustes van en el camino.
                        GlassButton(
                            Icons.Settings, "Ajustes", backdrop, { vm.sheet = Sheet.SETTINGS },
                            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 6.dp, end = 16.dp),
                        )
                        GlassTabBar(
                            tabs = tabs,
                            selected = vm.tab,
                            backdrop = backdrop,
                            accent = accent,
                            behind = Ui.bg,
                            reduceMotion = LocalReduceMotion.current,
                            onSelect = { vm.tab = it },
                            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
                        )
                    }
                }
                if (lesson != null) {
                    Box(if (over) Modifier.clearAndSetSemantics {} else Modifier) {
                        LessonScreen(vm, lesson)
                    }
                }
                val notice = vm.updates.notice && vm.updates.release != null
                if (!covered && studio == null && !vm.asking && !notice) {
                    // En grande va junto a la columna de contenido, no perdido en la esquina.
                    val end = if (wide) {
                        val area = windowWidth() - space
                        val goal = orbEnd(area, if (twoColumns(area, true)) TWO_COLUMNS else ONE_COLUMN)
                        animateDpAsState(goal, if (LocalReduceMotion.current) snap() else tween(460, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)), label = "boton").value
                    } else {
                        16.dp
                    }
                    AskOrb(
                        vm, backdrop,
                        Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                            .padding(end = end, bottom = if (wide) 24.dp else GlassTabBarSpace - 4.dp),
                    )
                }
                if (!covered && studio == null) {
                    UpdateNotice(
                        vm.updates,
                        Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).navigationBarsPadding()
                            .padding(bottom = if (wide) 16.dp else GlassTabBarSpace),
                    )
                }
              }
                AskPanel(vm, stage)
                if (vm.sheet != Sheet.NONE) {
                    Sheets(vm)
                }
            }
        }
    }
}
