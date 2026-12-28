package com.juanjoprogram.cromapaint

import android.app.Activity
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.geometry.Offset
import android.provider.Settings
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.test.SemanticsNodeInteraction
import org.robolectric.Shadows.shadowOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import com.juanjoprogram.cromapaint.paint.Spot
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dibuja la ventana en un mapa de bits (captureToImage no termina en Robolectric). */
private fun capture(activity: Activity, idle: () -> Unit, name: String) {
    idle()
    val view = activity.window.decorView
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    val dir = File("build/capturas").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/** Las capturas usan Android 11, sin lente: así se ve la alternativa del cristal. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "es-w411dp-h891dp-xhdpi")
class AppTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    // La bienvenida se marca como vista antes de abrir la actividad.
    private val prefs = object : ExternalResource() {
        override fun before() {
            val context = ApplicationProvider.getApplicationContext<Context>()
            context.getSharedPreferences("cromapaint", Context.MODE_PRIVATE)
                .edit().putBoolean("welcome", true).putString("tema", "oscuro").commit()
            // Sin animaciones: la demostración y el rayado no dejan de moverse nunca.
            Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(prefs).around(compose)

    private fun shot(name: String) = capture(compose.activity, { compose.waitForIdle() }, name)

    private fun await(matcher: androidx.compose.ui.test.SemanticsMatcher) {
        compose.waitUntil(30_000) {
            // El resultado llega desde otro hilo: hay que dejar correr la cola principal.
            shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun press(node: SemanticsNodeInteraction) {
        node.performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun tab(id: String) = compose.onNodeWithTag("tab_$id").performClick()

    private fun tap(text: String) = press(compose.onNodeWithText(text))

    private fun tapTag(tag: String) = press(compose.onNodeWithTag(tag))

    private fun state(tag: String) =
        compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    fun cuatroPestanasYMezcla() {
        await(hasTestTag("circulo"))
        shot("01-circulo")
        compose.onNodeWithTag("circulo").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        tapTag("armonia_triada")
        shot("02-circulo-triada")
        compose.onNodeWithText("Su complementario").performScrollTo()
        shot("03-circulo-ficha")

        tab("mezclar")
        await(hasTestTag("resultado"))
        shot("04-mezclar")
        val before = state("resultado")
        compose.onNodeWithTag("partes_0").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(9f) }
        compose.waitForIdle()
        assertNotEquals(before, state("resultado"))
        shot("05-mezclar-9partes")
        compose.onNodeWithText("Si cambias la cantidad").performScrollTo()
        shot("06-mezclar-cantidad")
        tap("Añadir color")
        shot("07-hoja-colores")
        tapTag("pick_blanco")
        compose.onNodeWithTag("partes_2").assertExists()

        tap("En el lienzo")
        compose.waitForIdle()
        compose.onNodeWithTag("lienzo").performScrollTo()
        shot("08-lienzo")
        compose.onNodeWithTag("lienzo").performTouchInput { swipeRight() }
        shot("09-lienzo-pintado")
        compose.onNodeWithText("El orden importa").performScrollTo()
        shot("10-lienzo-orden")

        tab("pintar")
        shot("11-pintar-vacio")
        tab("aprender")
        shot("12-aprender")
        tapTag("glosario")
        compose.onNodeWithText("Acento").performScrollTo()
        shot("13-glosario")
        compose.onNodeWithContentDescription("Ajustes").performClick()
        shot("14-ajustes")
    }

    private fun has(description: String) =
        compose.onAllNodes(hasContentDescription(description, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun click(tag: String) = compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)

    private fun enter(sample: String) {
        tab("pintar")
        tapTag("muestra_$sample")
        await(hasTestTag("lienzo_taller"))
    }

    private fun recipe() = await(hasTestTag("receta"))

    /** Avanza el reloj a trozos: cada paso de las animaciones encadenadas necesita su fotograma. */
    private fun run(chunks: Int = 4) = repeat(chunks) {
        compose.mainClock.advanceTimeBy(1000)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun studio() = ViewModelProvider(compose.activity)[AppViewModel::class.java].studio!!

    /** Pasa a la capa siguiente y espera a que esté. */
    private fun next(label: String, step: Int) {
        tap(label)
        compose.waitUntil(60_000) {
            shadowOf(Looper.getMainLooper()).idle()
            studio().at == step
        }
        compose.waitForIdle()
    }

    private fun top() = compose.onNodeWithTag("lienzo_taller").performScrollTo()

    private fun walk(theme: String) {
        val vm = ViewModelProvider(compose.activity)[AppViewModel::class.java]
        compose.runOnUiThread { vm.theme = theme }
        enter("fruta")
        await(hasTestTag("material_oleo"))
        // Las bolas de muestra llegan desde otro hilo.
        Thread.sleep(2500)
        run(2)
        shot("taller-$theme-1-mira")
        compose.onNodeWithTag("material_rotuladores").performScrollTo()
        compose.onNodeWithTag("lienzo_taller").performScrollTo().performTouchInput { click(center) }
        recipe()
        shot("taller-$theme-2-mira-mezcla")
        compose.onNodeWithTag("leccion_taller").performScrollTo()
        shot("taller-$theme-3-mira-leccion")

        next("Empezar a pintar", 1)
        recipe()
        next("Siguiente capa", 2)
        recipe()
        tap("Rellenar")
        run(3)
        val half = studio().painter.layer.done.count { it }
        assert(half == 1) { "Una zona rellenada: $half" }
        // Los pocillos son los de esta capa y el rellenado queda marcado.
        val wells = studio().painter.layer.stage.wells
        compose.onNodeWithTag("pocillo_0").assert(hasContentDescription("1, ${wells[0].name}, pintado"))
        compose.onNodeWithTag("lienzo_taller").performScrollTo().performTouchInput {
            swipe(Offset(width * 0.1f, height * 0.75f), Offset(width * 0.9f, height * 0.8f))
            swipe(Offset(width * 0.9f, height * 0.85f), Offset(width * 0.1f, height * 0.9f))
        }
        run(2)
        recipe()
        top()
        shot("taller-$theme-4-capa-a-medias")
        compose.onNodeWithText("Cómo se hace").performScrollTo().performClick()
        compose.onNodeWithText("Ver otra vez").performScrollTo()
        run(8)
        Thread.sleep(1000)
        run(8)
        shot("taller-$theme-5-leccion")
        compose.onNodeWithText("Por qué funciona").performScrollTo()
        shot("taller-$theme-6-leccion-final")

        next("Siguiente capa", 3)
        next("Siguiente capa", 4)
        next("Siguiente capa", 5)
        recipe()
        top()
        shot("taller-$theme-7-detalles")
        next("Terminar", 6)
        compose.onNodeWithTag("deslizador_comparar").assertExists()
        top()
        shot("taller-$theme-8-listo")
    }

    @Test
    fun tallerDelEjemploDeLaFotoAlCuadro() {
        walk("claro")
        tap("Repetir")
        run(2)
        compose.onNodeWithText("Repetir").assertIsNotEnabled()
        compose.waitUntil(120_000) {
            compose.mainClock.advanceTimeBy(1000)
            shadowOf(Looper.getMainLooper()).idle()
            studio().replaying == 0
        }
        compose.onNodeWithText("Repetir").assertIsEnabled()
        compose.onNodeWithContentDescription("Salir del taller").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("muestra_fruta").assertExists()
        compose.onNodeWithTag("tab_pintar").assertExists()
    }

    @Test
    fun tallerEnOscuro() = walk("oscuro")

    /** Fuera de la zona del color no se pinta; al cubrir el 70 % la zona se completa. */
    @Test
    fun pintarNoSaleDeLaZona() {
        enter("casa")
        next("Empezar a pintar", 1)
        val painter = studio().painter
        fun pixels() = IntArray(painter.width * painter.height).also {
            painter.work.getPixels(it, 0, painter.width, 0, 0, painter.width, painter.height)
        }
        compose.runOnUiThread {
            val empty = pixels()
            val owner = painter.layer.stage.owner
            painter.stroke(listOf(Spot(0f, 0f), Spot(painter.width - 1f, painter.height - 1f)), 0)
            val painted = pixels()
            assert(owner.indices.any { painted[it] != empty[it] }) { "No ha pintado" }
            // El borde se funde con la zona de al lado, nunca más de dos píxeles.
            val w = painter.width
            fun near(i: Int) = (-2..2).any { v -> (-2..2).any { u -> owner.getOrNull(i + v * w + u)?.toInt() == 1 } }
            assert(owner.indices.none { painted[it] != empty[it] && !near(it) }) { "Se sale de la zona" }
            val zone = painter.layer.stage.wells[0]
            var y = zone.top.toFloat()
            while (y <= zone.bottom && !painter.layer.done[0]) {
                painter.stroke(listOf(Spot(zone.left.toFloat(), y), Spot(zone.right.toFloat(), y)), 0)
                y += 20
            }
            assert(painter.layer.done[0]) { "No se completa" }
            painter.stop()
            val full = pixels()
            val image = painter.layer.stage.image
            assert(owner.indices.all { owner[it].toInt() != 1 || full[it] == image[it] }) { "La zona queda exacta" }
            painter.clear()
            assert(pixels().contentEquals(empty)) { "Rehacer capa deja el cuadro como estaba" }
        }
    }

    /** Separa dos dedos alrededor de un punto de la ventana, dado en partes. */
    private fun pinch(x: Float = 0.5f, y: Float = 0.5f) {
        compose.onNodeWithTag("lienzo_taller").performTouchInput {
            val c = Offset(width * x, height * y)
            val step = width * 0.04f
            down(0, c - Offset(step, 0f))
            down(1, c + Offset(step, 0f))
            for (n in 2..3) {
                updatePointerTo(0, c - Offset(step * n, 0f))
                updatePointerTo(1, c + Offset(step * n, 0f))
                move()
            }
            up(1)
            up(0)
        }
        compose.waitForIdle()
    }

    @Test
    fun acercarConDosDedosYPintarUnTrozo() {
        enter("casa")
        next("Empezar a pintar", 1)
        recipe()
        top()
        val studio = studio()
        val painter = studio.painter
        fun painted() = painter.layer.painted.count { it }
        val before = IntArray(painter.width * painter.height).also {
            painter.work.getPixels(it, 0, painter.width, 0, 0, painter.width, painter.height)
        }
        pinch()
        assert(studio.zoom.z > 2f) { "No acerca: ${studio.zoom.z}" }
        val after = IntArray(before.size).also { painter.work.getPixels(it, 0, painter.width, 0, 0, painter.width, painter.height) }
        assert(before.contentEquals(after) && painted() == 0) { "Los dos dedos no pintan" }

        compose.onNodeWithContentDescription("Ir a lo que falta por pintar").performClick()
        compose.waitForIdle()
        val isle = painter.left(studio.well).first()
        compose.onNodeWithTag("lienzo_taller").performTouchInput {
            click(
                Offset(
                    studio.zoom.windowX((isle.x + 0.5f) / studio.width),
                    studio.zoom.windowY((isle.y + 0.5f) / studio.height),
                ),
            )
        }
        run(2)
        assert(painted() == 1) { "Un trozo pintado: ${painted()}" }
        assert(painter.work.getPixel(isle.x, isle.y) == painter.layer.stage.image[isle.y * painter.width + isle.x]) { "El trozo queda exacto" }

        compose.onNodeWithContentDescription("Alejar").performClick()
        compose.onNodeWithContentDescription("Alejar").performClick()
        compose.onNodeWithContentDescription("Alejar").performClick()
        compose.waitForIdle()
        assertEquals(1f, studio.zoom.z, 0f)
    }

    /** Capas Base y Detalles, enteras y acercadas, para revisarlas. */
    private fun zoomShots(prefix: String) {
        val vm = ViewModelProvider(compose.activity)[AppViewModel::class.java]
        for (theme in listOf("claro", "oscuro")) {
            compose.runOnUiThread { vm.closePhoto(); vm.theme = theme }
            if (compose.onAllNodesWithTag("tab_pintar").fetchSemanticsNodes().isEmpty()) {
                compose.onNodeWithContentDescription("Mostrar la barra lateral").performClick()
            }
            click("tab_pintar")
            tapTag("muestra_casa")
            await(hasTestTag("lienzo_taller"))
            fun pair(name: String) {
                recipe()
                top()
                run(7)
                shot("$prefix-$theme-$name")
                pinch(0.5f, 0.45f)
                // En la base la zona ocupa todo el ancho y la diana dejaría el cuadro entero.
                if (name == "detalles") compose.onNodeWithContentDescription("Ir a lo que falta por pintar").performClick()
                run(1)
                shot("$prefix-$theme-$name-zoom")
            }
            next("Empezar a pintar", 1)
            pair("base")
            // Base pintada entera y, encima, la capa de color a medias: así se ven las uniones.
            compose.runOnUiThread { studio().painter.layer.stage.wells.indices.forEach { studio().painter.fill(it, ms = 0) } }
            run(2)
            pinch(0.5f, 0.45f)
            run(1)
            shot("$prefix-$theme-pintada-zoom")
            next("Siguiente capa", 2)
            compose.runOnUiThread { (0 until studio().painter.layer.stage.wells.size step 2).forEach { studio().painter.fill(it, ms = 0) } }
            run(2)
            pinch(0.5f, 0.45f)
            run(1)
            shot("$prefix-$theme-color-zoom")
            for (step in 3..5) next("Siguiente capa", step)
            assertEquals("Al cambiar de paso vuelve el cuadro entero", 1f, studio().zoom.z, 0f)
            pair("detalles")
        }
    }

    @Test
    fun capturasDelZoomEnMovil() = zoomShots("v13-movil")

    @Test
    @Config(sdk = [30], qualifiers = "es-w1280dp-h800dp-land-mdpi")
    fun capturasDelZoomEnTableta() = zoomShots("v13-tableta")

    @Test
    @Config(sdk = [30], qualifiers = "es-w1280dp-h800dp-land-mdpi")
    fun laBarraLateralSeGuardaYSeRecuerda() {
        val vm = ViewModelProvider(compose.activity)[AppViewModel::class.java]
        fun hidden() {
            compose.waitForIdle()
            compose.onNodeWithTag("lateral").assertDoesNotExist()
        }
        compose.onNodeWithContentDescription("Ocultar la barra lateral").performClick()
        hidden()
        assert(!vm.sidebar)
        shot("v13-tableta-barra-guardada-circulo")
        compose.onNodeWithTag("borde_lateral").performTouchInput { swipe(centerLeft, centerLeft + Offset(200f, 0f)) }
        compose.onNodeWithTag("lateral").assertExists()
        compose.onNodeWithTag("lateral").performTouchInput { swipe(center, center - Offset(180f, 0f)) }
        hidden()
        compose.activityRule.scenario.recreate()
        hidden()
        val again = ViewModelProvider(compose.activity)[AppViewModel::class.java]
        compose.onNodeWithContentDescription("Mostrar la barra lateral").performClick()
        compose.onNodeWithTag("lateral").assertExists()
        compose.onNodeWithContentDescription("Ocultar la barra lateral").performClick()
        hidden()
        for (theme in listOf("claro", "oscuro")) {
            compose.runOnUiThread { again.theme = theme; again.closePhoto() }
            compose.onNodeWithContentDescription("Mostrar la barra lateral").performClick()
            click("tab_pintar")
            tapTag("muestra_casa")
            await(hasTestTag("lienzo_taller"))
            next("Empezar a pintar", 1)
            recipe()
            compose.onNodeWithContentDescription("Ocultar la barra lateral").performClick()
            compose.waitForIdle()
            top()
            run(7)
            shot("v13-tableta-barra-guardada-taller-$theme")
        }
    }

    @Test
    fun atrasSaleDelTaller() {
        enter("casa")
        compose.onNodeWithTag("tab_pintar").assertDoesNotExist()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("muestra_casa").assertExists()
        compose.onNodeWithTag("tab_pintar").assertExists()
    }

    @Test
    fun temaClaroYOscuro() {
        val vm = ViewModelProvider(compose.activity)[AppViewModel::class.java]
        for (theme in listOf("claro", "oscuro")) {
            compose.runOnUiThread { vm.theme = theme; vm.closePhoto() }
            tab("circulo")
            await(hasTestTag("circulo"))
            shot("$theme-1-circulo")
            tab("mezclar")
            await(hasTestTag("resultado"))
            shot("$theme-2-mezclar")
            tab("pintar")
            compose.waitForIdle()
            Thread.sleep(1500)
            shadowOf(Looper.getMainLooper()).idle()
            shot("$theme-3-pintar")
            enter("mar")
            next("Empezar a pintar", 1)
            recipe()
            shot("$theme-3-taller")
            compose.runOnUiThread { vm.closePhoto() }
            tab("aprender")
            shot("$theme-4-aprender")
            compose.onNodeWithContentDescription("Ajustes").performClick()
            shot("$theme-5-ajustes")
            compose.runOnUiThread { vm.closeSheet() }
        }
    }

    @Test
    @Config(sdk = [30], qualifiers = "es-w1280dp-h800dp-land-mdpi")
    fun tabletaConBarraLateral() {
        val vm = ViewModelProvider(compose.activity)[AppViewModel::class.java]
        compose.onNodeWithTag("lateral").assertExists()
        for (theme in listOf("claro", "oscuro")) {
            compose.runOnUiThread { vm.theme = theme; vm.closePhoto() }
            click("tab_circulo")
            await(hasTestTag("circulo"))
            shot("tableta-$theme-circulo")
            click("tab_mezclar")
            shot("tableta-$theme-mezclar")
            click("tab_pintar")
            shot("tableta-$theme-pintar")
            tapTag("muestra_casa")
            await(hasTestTag("lienzo_taller"))
            next("Empezar a pintar", 1)
            recipe()
            shot("tableta-$theme-taller")
            compose.runOnUiThread { vm.closePhoto() }
            click("tab_aprender")
            shot("tableta-$theme-aprender")
        }
    }

    @Test
    fun completarUnaLeccion() {
        tab("aprender")
        tapTag("leccion_primarios")
        shot("30-leccion")
        tapTag("opcion_0")
        tap("Intentar otra vez")
        tapTag("opcion_1")
        compose.onNodeWithTag("porque").performScrollTo()
        shot("31-leccion-respuesta")
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithTag("progreso").assertExists()
        compose.onNodeWithText("1 de 11 lecciones completadas").assertExists()
        for (id in listOf("modelos", "complementarios", "contraste", "capas")) {
            tapTag("leccion_$id")
            compose.waitForIdle()
            shot("32-leccion-$id")
            compose.onNodeWithTag("opcion_0").performScrollTo()
            shot("33-leccion-$id-final")
            compose.onNodeWithContentDescription("Volver").performClick()
        }
    }

    @Test
    fun atrasCierraLaLeccionAntesQueLaApp() {
        tab("aprender")
        tapTag("leccion_primarios")
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("progreso").assertExists()
        assertEquals(false, compose.activity.isFinishing)
    }

    @Test
    fun girarNoPierdeElTallerNiElPaso() {
        enter("casa")
        next("Empezar a pintar", 1)
        compose.activityRule.scenario.recreate()
        await(hasText("Siguiente capa"))
    }

    @Test
    @Config(sdk = [30], qualifiers = "es-w411dp-h891dp-xhdpi", fontScale = 1.3f)
    fun letraGrande() {
        await(hasTestTag("circulo"))
        shot("40-grande-circulo")
        tab("mezclar")
        await(hasTestTag("resultado"))
        compose.onNodeWithTag("partes_0").performScrollTo()
        shot("41-grande-mezclar")
        tap("En el lienzo")
        shot("42-grande-lienzo")
        enter("casa")
        next("Empezar a pintar", 1)
        recipe()
        shot("43-grande-taller")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tab("aprender")
        shot("44-grande-aprender")
    }

    @Test
    @Config(sdk = [30], qualifiers = "es-w1000dp-h700dp-land-mdpi")
    fun pantallaAncha() {
        await(hasTestTag("circulo"))
        shot("50-ancho-circulo")
        click("tab_mezclar")
        await(hasTestTag("resultado"))
        shot("51-ancho-mezclar")
        click("tab_pintar")
        tapTag("muestra_casa")
        await(hasTestTag("lienzo_taller"))
        shot("52-ancho-taller")
    }
}

/** Con Android 12 se recorre el camino del desenfoque. La lente (13+) no se puede probar aquí. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "es-w411dp-h891dp-xhdpi")
class BlurTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun arrancaConLaBienvenida() {
        compose.onNodeWithText("Elige un color del círculo").assertExists()
        compose.onNodeWithText("Saltar").performClick()
        compose.onNodeWithTag("tab_aprender").performClick()
        compose.onNodeWithTag("progreso").assertExists()
        compose.waitForIdle()
        capture(compose.activity, { compose.waitForIdle() }, "60-desenfoque")
        compose.onNodeWithTag("tab_pintar").performClick()
        compose.onNodeWithTag("muestra_mar").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(30_000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithTag("lienzo_taller").fetchSemanticsNodes().isNotEmpty()
        }
        capture(compose.activity, { compose.waitForIdle() }, "61-desenfoque-taller")
    }
}
