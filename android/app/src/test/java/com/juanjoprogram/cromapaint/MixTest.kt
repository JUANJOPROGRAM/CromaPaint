package com.juanjoprogram.cromapaint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.juanjoprogram.cromapaint.paint.WetCanvas
import com.juanjoprogram.cromapaint.paint.wetTables
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Comparar, el lienzo que mezcla y el centrado en tableta. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "es-w411dp-h891dp-xhdpi")
class MixTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val prefs = object : ExternalResource() {
        override fun before() {
            val context = ApplicationProvider.getApplicationContext<Context>()
            context.getSharedPreferences("cromapaint", Context.MODE_PRIVATE).edit()
                .putBoolean("welcome", true).putString("tema", "oscuro").putLong("ultima-busqueda", System.currentTimeMillis()).commit()
            Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(prefs).around(compose)

    private fun model() = ViewModelProvider(compose.activity)[AppViewModel::class.java]

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/capturas").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
    private fun tapText(text: String) = compose.onNode(hasText(text)).performSemanticsAction(SemanticsActions.OnClick)

    private fun await(tag: String) = compose.waitUntil(30_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun compareScreen(name: String) {
        tap("tab_mezclar")
        tapText("Comparar")
        compose.waitForIdle()
        shot("$name-1")
        compose.onNodeWithText("Con verde queda más oscuro.", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("que_cambia").performScrollTo()
        shot("$name-2")
        compose.onNodeWithTag("escala_10").performScrollTo()
        shot("$name-3")
        tap("escala_10")
        compose.waitForIdle()
        assertEquals(10, model().cmpParts)
    }

    @Test
    fun compararEligeObjetivoYColores() {
        compareScreen("v16-movil-comparar")
        tapText("Aclarar")
        compose.waitForIdle()
        assertEquals(listOf("blanco", "amarillo"), model().cmpAdds)
        tap("base1")
        compose.waitForIdle()
        tap("pick_azul")
        compose.waitForIdle()
        assertEquals(listOf("azul", "azul"), model().cmpBases)
        tapText("Libre")
        tap("base2")
        compose.waitForIdle()
        tap("pick_verde")
        compose.waitForIdle()
        assertEquals(listOf("azul", "verde"), model().cmpBases)
        tapText("Misma claridad")
        compose.waitForIdle()
        compose.runOnUiThread { model().theme = "claro" }
        shot("v16-movil-comparar-libre")
        // Volver a un objetivo parte otra vez de un solo color.
        tapText("Oscurecer")
        compose.waitForIdle()
        assertEquals(listOf("azul", "azul"), model().cmpBases)
        assertEquals("negro", model().cmpAdds[1])
    }

    @Test
    @Config(sdk = [30], qualifiers = "es-w1280dp-h800dp-land-mdpi")
    fun compararEnTabletaTumbada() = compareScreen("v16-tableta-comparar")

    @Test
    @Config(sdk = [30], qualifiers = "es-w360dp-h740dp-xhdpi", fontScale = 1.3f)
    fun compararConLetraGrande() = compareScreen("v16-pequeno-comparar")

    private fun drag(y: Float) {
        compose.onNodeWithTag("lienzo").performTouchInput { swipe(Offset(width * 0.22f, height * y), Offset(width * 0.78f, height * y), 300) }
        compose.waitForIdle()
    }

    @Test
    fun elLienzoMezclaSegunLaPresion() {
        tap("tab_mezclar")
        tapText("En el lienzo")
        await("lienzo")
        tapText("Limpiar")
        val canvas = model().canvas
        val shares = listOf("Suave" to 0.3f, "Media" to 0.48f, "Fuerte" to 0.66f).map { (name, y) ->
            tapText(name)
            compose.waitForIdle()
            compose.onNodeWithTag("lienzo").performScrollTo()
            drag(y)
            canvas.look(240f, 360 * y)!!.share
        }
        assertTrue("$shares", shares[0] > 0.03f && shares[1] > shares[0] * 1.3f && shares[2] > shares[1] * 1.3f)
        shot("v16-movil-lienzo-fresco")
        compose.onNodeWithTag("lectura").performScrollTo().assertIsDisplayed()
        val before = canvas.look(240f, 360 * 0.48f)!!.color
        tapText("Solo mezclar")
        compose.waitForIdle()
        compose.onNodeWithTag("lienzo").performScrollTo()
        compose.onNodeWithTag("lienzo").performTouchInput { swipe(Offset(width * 0.5f, height * 0.25f), Offset(width * 0.5f, height * 0.75f), 300) }
        compose.waitForIdle()
        assertNotEquals(before, canvas.look(240f, 360 * 0.48f)!!.color)
        shot("v16-movil-lienzo-mezclado")
        tapText("Seco")
        compose.waitForIdle()
        tapText("Limpiar")
        compose.waitForIdle()
        compose.onNodeWithTag("lienzo").performScrollTo()
        tapText("Media")
        repeat(3) { n -> repeat(n + 1) { drag(0.3f + n * 0.18f) } }
        val coats = (0..2).map { canvas.look(240f, 360 * (0.3f + it * 0.18f))!!.coat }
        assertTrue("$coats", coats[0] > 0.03f && coats[1] > coats[0] * 1.3f && coats[2] > coats[1])
        shot("v16-movil-lienzo-seco")
    }

    @Test
    fun insistirMezclaMasYElPincelLimpioNoAnade() {
        val canvas = WetCanvas()
        canvas.use(wetTables("#d22630", "#2e9b4f", "#fdfcf6"))
        fun pass(clean: Boolean) {
            canvas.begin(1, 1, clean)
            canvas.stroke(180f, 180f, 300f, 180f)
        }
        canvas.clear()
        pass(clean = true)
        assertEquals(0f, canvas.look(240f, 180f)!!.share, 0f)
        pass(clean = false)
        val once = canvas.look(240f, 180f)!!.share
        repeat(2) { pass(clean = false) }
        assertTrue(canvas.look(240f, 180f)!!.share > once + 0.1f)
    }

    /** En vertical, los mandos de Pintar quedan en el centro de la pantalla. */
    private fun centred(width: Float, name: String) {
        tap("tab_pintar")
        compose.onNodeWithTag("muestra_mar").performSemanticsAction(SemanticsActions.OnClick)
        await("material_oleo")
        Thread.sleep(2500)
        shadowOf(Looper.getMainLooper()).idle()
        shot("$name-mira")
        if (width > 700) {
            val studio = model().studio!!
            compose.runOnUiThread { studio.go(3) }
            compose.waitUntil(60_000) {
                shadowOf(Looper.getMainLooper()).idle()
                studio.at == 3
            }
            compose.waitForIdle()
            shot("$name-sombras")
            compose.runOnUiThread { studio.go(0) }
            compose.waitForIdle()
        }
        val here = compose.onNodeWithTag("bajar").getBoundsInRoot()
        assertEquals("Mira/Consejos", width / 2, (here.left.value + here.right.value) / 2, 1.5f)
        val left = compose.onNodeWithText("Lienzo").getBoundsInRoot().left.value
        val right = compose.onNodeWithText("Papel grueso").getBoundsInRoot().right.value
        assertTrue("Lienzo/Papel grueso: $left y ${width - right}", abs(left - (width - right)) < 1.5f)
        val first = compose.onNodeWithTag("material_oleo").getBoundsInRoot().left.value
        if (width > 700) {
            val last = compose.onNodeWithTag("material_rotuladores").getBoundsInRoot().right.value
            assertTrue("Materiales: $first y ${width - last}", abs(first - (width - last)) < 1.5f)
        }
    }

    @Test
    @Config(sdk = [30], qualifiers = "es-w800dp-h1280dp-port-mdpi")
    fun todoCentradoEnTableta() = centred(800f, "v16-tableta-vertical")

    @Test
    fun todoCentradoEnMovil() = centred(411.4f, "v16-movil")
}
