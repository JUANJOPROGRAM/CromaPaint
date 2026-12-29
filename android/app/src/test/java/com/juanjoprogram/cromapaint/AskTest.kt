package com.juanjoprogram.cromapaint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/** El asistente, contra un servicio de mentira en este mismo ordenador. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "es-w411dp-h891dp-xhdpi")
class AskTest {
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

    private val server = ServerSocket(0)
    private val asked = CopyOnWriteArrayList<JSONObject>()
    @Volatile private var status = "200 OK"
    @Volatile private var reply = ""
    @Volatile private var hang = false

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    runCatching {
                        socket.use {
                            val input = it.getInputStream()
                            val head = StringBuilder()
                            while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                            val size = Regex("(?i)content-length: (\\d+)").find(head)!!.groupValues[1].toInt()
                            asked += JSONObject(String(input.readNBytes(size)))
                            if (hang) Thread.sleep(20_000)
                            val body = reply.toByteArray()
                            it.getOutputStream().write("HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body)
                        }
                    }
                }
            }
        }
    }

    @After
    fun close() = server.close()

    private fun line(text: String) = JSONObject().put("text", text).toString() + "\n"
    private val end = "{\"end\":true}\n"
    private fun assistant() = Assistant(CoroutineScope(Dispatchers.Main), "http://127.0.0.1:${server.localPort}/")
    private fun model() = ViewModelProvider(compose.activity)[AppViewModel::class.java]

    private fun until(what: String, check: () -> Boolean) {
        val limit = System.currentTimeMillis() + 15_000
        while (!check() && System.currentTimeMillis() < limit) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue(what, check())
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/capturas").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun recuerdaLaConversacionYNoLosFallos() {
        val assistant = assistant()
        reply = line("Sale ") + line("**verde**.") + end
        assistant.ask(" ¿Azul y amarillo? ")
        until("responde") { !assistant.busy }
        assertEquals("Sale **verde**.", assistant.turns[0].text)
        status = "429 Too Many Requests"
        reply = "{\"error\":\"cupo\"}"
        assistant.ask("¿Y con blanco?")
        until("cupo") { !assistant.busy }
        assertEquals(AskProblem.SPENT, assistant.turns[1].problem)
        status = "200 OK"
        reply = line("a medias")
        assistant.retry(assistant.turns[1])
        until("cortada") { !assistant.busy }
        assertEquals("Sin el final, no vale", AskProblem.FAILED, assistant.turns[1].problem)
        assistant.ask("Otra")
        until("tercera") { !assistant.busy }
        val sent = asked.last().getJSONArray("messages")
        assertEquals("Los fallos no se envían", 3, sent.length())
        assertEquals("¿Azul y amarillo?", sent.getJSONObject(0).getString("content"))
        assertEquals("assistant", sent.getJSONObject(1).getString("role"))
    }

    @Test
    fun seParaYAvisaSinConexion() {
        val assistant = assistant()
        hang = true
        assistant.ask("hola")
        until("llega") { asked.isNotEmpty() }
        assistant.stop()
        assertFalse(assistant.busy)
        assertTrue(assistant.turns[0].stopped)
        server.close()
        assistant.ask("hola")
        until("sin red") { !assistant.busy }
        assertEquals(AskProblem.OFFLINE, assistant.turns[1].problem)
        assistant.restart()
        assertTrue(assistant.turns.isEmpty())
    }

    private fun conversation(name: String) {
        compose.onNodeWithTag("preguntar").assertIsDisplayed()
        shot("$name-0")
        tap("preguntar")
        compose.waitForIdle()
        shot("$name-1")
        reply = """{"mix":{"title":"marrón","name":"marrón","hex":"#83523c","items":[["rojo-naranja",3],["azul",1]]}}""" + "\n" +
            line("El marrón es un naranja oscuro y apagado.\n\n### Cómo ajustarlo\n- **Más cálido:** añade rojo o amarillo.\n") +
            line("- **Más frío:** un poco más de azul.\n\n### Pasos\n1. **Base:** rojo naranja.\n2. **Apagar:** azul, poco a poco.\n\n**Truco:** prueba antes en un papel.") + end
        val vm = model()
        // La app usa el servicio de verdad; aquí se cambia por el de mentira.
        AppViewModel::class.java.getDeclaredField("assistant").apply { isAccessible = true }.set(vm, assistant())
        vm.asking = false
        compose.waitForIdle()
        vm.asking = true
        compose.waitForIdle()
        compose.onNodeWithTag("pregunta").performTextInput("¿Cómo hago marrón?")
        tap("enviar")
        until("responde") { asked.isNotEmpty() && !vm.assistant.busy }
        assertEquals(null, vm.assistant.turns.last().problem)
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); compose.onAllNodesWithTag("respuesta").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Cómo ajustarlo").assertExists()
        shot("$name-2")
        compose.onNode(hasText("Abrir en Mezclar")).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(1, vm.tab)
        assertEquals(listOf("rojo-naranja" to 3, "azul" to 1), vm.mixItems)
    }

    @Test
    fun conversaEnElMovil() {
        conversation("v17-movil")
        assertFalse("En el móvil la hoja se quita para ver la mezcla", model().asking)
    }

    @Test
    @Config(qualifiers = "es-w1280dp-h800dp-land-mdpi")
    fun conversaEnTableta() {
        conversation("v17-tableta")
        assertTrue("En grande se sigue conversando", model().asking)
        shot("v17-tableta-3")
    }
}
