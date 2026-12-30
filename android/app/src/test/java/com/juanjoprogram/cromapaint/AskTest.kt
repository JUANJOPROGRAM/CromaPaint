package com.juanjoprogram.cromapaint

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.Manifest
import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.juanjoprogram.cromapaint.core.wavOf
import java.io.File
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.sin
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
    /** Las grabaciones que llegan y lo que se responde a ellas. */
    private val heard = CopyOnWriteArrayList<ByteArray>()
    @Volatile private var voiceStatus = "200 OK"
    @Volatile private var voiceReply = """{"text":"¿Cómo hago marrón?"}"""
    @Volatile private var voiceHang = false
    private val mics = CopyOnWriteArrayList<FakeMic>()

    /** Un micrófono de mentira: entrega [chunks] trozos de 50 ms al momento y luego se queda callado. */
    private class FakeMic(private val chunks: Int, private val loud: Int) : Recorder {
        @Volatile var closed = false
        private var given = 0

        override fun open() = true

        override fun read(into: ShortArray): Int {
            if (given >= chunks) {
                Thread.sleep(5)
                return 0
            }
            // Sube y baja como al hablar, para que la onda tenga forma.
            val force = loud * abs(sin(given * 0.37) * sin(given * 0.11 + 1))
            for (i in into.indices) into[i] = (sin(i * 0.3) * force).toInt().toShort()
            given++
            return into.size
        }

        override fun close() {
            closed = true
        }
    }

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
                            val sent = input.readNBytes(size)
                            val voice = String(sent, 0, minOf(4, sent.size)) == "RIFF"
                            if (voice) heard += sent else asked += JSONObject(String(sent))
                            if (if (voice) voiceHang else hang) Thread.sleep(20_000)
                            val body = (if (voice) voiceReply else reply).toByteArray()
                            val status = if (voice) voiceStatus else status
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
    private fun assistant(chunks: Int = 100, loud: Int = 12_000) = Assistant(
        CoroutineScope(Dispatchers.Main), "http://127.0.0.1:${server.localPort}/", "http://127.0.0.1:${server.localPort}/voz",
    ) { FakeMic(chunks, loud).also { mics += it } }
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

    /** La app usa el servicio y el micrófono de verdad; aquí se cambian por los de mentira. */
    private fun pretend(vm: AppViewModel, assistant: Assistant = assistant()) {
        AppViewModel::class.java.getDeclaredField("assistant").apply { isAccessible = true }.set(vm, assistant)
        vm.asking = false
        compose.waitForIdle()
        vm.asking = true
        compose.waitForIdle()
    }

    private fun allowMic() = shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.RECORD_AUDIO)

    /** Abre la conversación desde el botón y empieza a grabar. */
    private fun record(assistant: Assistant = assistant()): AppViewModel {
        allowMic()
        reply = line("El marrón es un naranja oscuro.") + end
        tap("preguntar")
        compose.waitForIdle()
        val vm = model()
        pretend(vm, assistant)
        compose.onNodeWithTag("enviar").assertContentDescriptionEquals("Preguntar con la voz")
        tap("enviar")
        until("graba") { vm.assistant.voice.wave.size >= 96 }
        return vm
    }

    private fun speak(assistant: Assistant, bars: Int) {
        assistant.voice.start()
        until("graba") { assistant.voice.wave.size >= bars }
        assistant.voice.send()
        until("termina") { assistant.voice.state == VoiceState.IDLE && !assistant.busy }
    }

    @Test
    fun laCabeceraWavEsCorrecta() {
        val wav = wavOf(byteArrayOf(1, 2, 3, 4))
        val head = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(48, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals(40, head.getInt(4))
        assertEquals("WAVEfmt ", String(wav, 8, 8))
        assertEquals(16, head.getInt(16))
        assertEquals("PCM", 1, head.getShort(20).toInt())
        assertEquals("mono", 1, head.getShort(22).toInt())
        assertEquals(16_000, head.getInt(24))
        assertEquals(32_000, head.getInt(28))
        assertEquals(2, head.getShort(32).toInt())
        assertEquals(16, head.getShort(34).toInt())
        assertEquals("data", String(wav, 36, 4))
        assertEquals(4, head.getInt(40))
        assertEquals(4, wav[47].toInt())
    }

    @Test
    fun laVozSePasaATextoYSePregunta() {
        val assistant = assistant(chunks = 20)
        reply = line("Con naranja y azul.") + end
        speak(assistant, 20)
        assertEquals("RIFF", String(heard.single(), 0, 4))
        assertEquals("Un segundo de sonido", 44 + 32_000, heard.single().size)
        assertEquals("¿Cómo hago marrón?", assistant.turns.single().question)
        assertEquals("¿Cómo hago marrón?", asked.single().getJSONArray("messages").getJSONObject(0).getString("content"))
        assertTrue(mics.single().closed)
    }

    @Test
    fun elSilencioNoSeEnvia() {
        for ((chunks, loud) in listOf(20 to 100, 4 to 12_000)) {
            val assistant = assistant(chunks, loud)
            speak(assistant, chunks)
            assertEquals("No te he oído bien. Acércate al micrófono y prueba otra vez.", assistant.voice.problem)
            assertTrue(assistant.turns.isEmpty())
        }
        assertTrue(heard.isEmpty())
        assertTrue(mics.all { it.closed })
    }

    @Test
    fun losFallosDeVozSeExplican() {
        val assistant = assistant(chunks = 20)
        voiceStatus = "429 Too Many Requests"
        voiceReply = """{"error":"limite"}"""
        speak(assistant, 20)
        assertEquals(AskProblem.LIMIT.text, assistant.voice.problem)
        voiceStatus = "400 Bad Request"
        voiceReply = """{"error":"voz"}"""
        speak(assistant, 20)
        assertEquals("No he podido usar esa grabación. Prueba otra vez.", assistant.voice.problem)
        server.close()
        speak(assistant, 20)
        assertEquals(AskProblem.OFFLINE.text, assistant.voice.problem)
        assertTrue(assistant.turns.isEmpty())
    }

    @Test
    fun cancelarNoPregunta() {
        val assistant = assistant(chunks = 20)
        assistant.voice.start()
        until("graba") { assistant.voice.wave.size >= 20 }
        assistant.voice.cancel()
        until("suelta el micrófono") { mics.single().closed }
        assertEquals(VoiceState.IDLE, assistant.voice.state)
        // También mientras se pasa a texto.
        voiceHang = true
        assistant.voice.start()
        until("graba otra vez") { assistant.voice.wave.size >= 20 }
        assistant.voice.send()
        until("enviando") { heard.isNotEmpty() && assistant.voice.state == VoiceState.SENDING }
        assistant.voice.cancel()
        Thread.sleep(200)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(null, assistant.voice.problem)
        assertTrue(assistant.turns.isEmpty())
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aLosTreintaSegundosSeEnviaSola() {
        val assistant = assistant(chunks = 700)
        reply = line("Vale.") + end
        assistant.voice.start()
        until("se envía") { assistant.turns.isNotEmpty() && !assistant.busy }
        assertEquals(44 + 30 * 32_000, heard.single().size)
        assertTrue(mics.single().closed)
    }

    @Test
    fun elBotonYLaBienvenidaEnElMovil() {
        assertEquals("En el móvil no cambia", 32f, orbEnd(), 1f)
        shot("v18-movil-boton")
        tap("preguntar")
        compose.waitForIdle()
        shot("v18-movil-hola")
    }

    @Test
    fun grabaYPreguntaEnElMovil() {
        val vm = record()
        compose.onNodeWithTag("enviar").assertContentDescriptionEquals("Enviar la grabación")
        compose.onNodeWithText("0:05").assertExists()
        shot("v18-movil-grabando")
        // Atrás cancela la grabación y deja la conversación abierta.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(VoiceState.IDLE, vm.assistant.voice.state)
        assertTrue(vm.asking)
        tap("enviar")
        until("graba") { vm.assistant.voice.wave.size >= 96 }
        voiceHang = true
        tap("enviar")
        until("enviando") { vm.assistant.voice.state == VoiceState.SENDING }
        compose.onNodeWithText("Pasando tu voz a texto").assertExists()
        shot("v18-movil-pasando")
        tap("voz_cancelar")
        voiceHang = false
        voiceStatus = "422 Unprocessable"
        voiceReply = """{"error":"silencio"}"""
        compose.waitForIdle()
        tap("enviar")
        until("graba") { vm.assistant.voice.wave.size >= 96 }
        tap("enviar")
        until("aviso") { vm.assistant.voice.problem != null }
        compose.onNodeWithTag("voz_problema").assertIsDisplayed()
        shot("v18-movil-aviso")
        compose.onNodeWithTag("pregunta").performTextInput("h")
        compose.onNodeWithTag("voz_problema").assertDoesNotExist()
        compose.onNodeWithTag("pregunta").performTextClearance()
        voiceStatus = "200 OK"
        voiceReply = """{"text":"¿Cómo hago marrón?"}"""
        tap("enviar")
        until("graba") { vm.assistant.voice.wave.size >= 96 }
        tap("enviar")
        until("responde") { vm.assistant.turns.isNotEmpty() && !vm.assistant.busy }
        compose.onNodeWithText("¿Cómo hago marrón?").assertExists()
        shot("v18-movil-respuesta")
    }

    @Test
    fun alSalirOCerrarSeSueltaElMicrofono() {
        val vm = record()
        vm.asking = false
        compose.waitForIdle()
        until("al cerrar") { mics.last().closed }
        assertEquals(VoiceState.IDLE, vm.assistant.voice.state)
        vm.asking = true
        compose.waitForIdle()
        tap("enviar")
        until("graba") { vm.assistant.voice.state == VoiceState.RECORDING && mics.size == 2 }
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        until("en segundo plano") { mics.last().closed }
        assertEquals(VoiceState.IDLE, vm.assistant.voice.state)
    }

    @Test
    fun grabaEnClaro() {
        model().theme = "claro"
        compose.waitForIdle()
        record()
        shot("v18-claro-grabando")
    }

    /** Puntos entre el botón y el borde derecho. */
    private fun orbEnd(): Float {
        compose.waitForIdle()
        val orb = compose.onNodeWithTag("preguntar").fetchSemanticsNode().boundsInRoot
        return compose.activity.window.decorView.width - orb.right
    }

    @Test
    @Config(qualifiers = "es-w1280dp-h800dp-land-mdpi")
    fun botonEnTableta() {
        assertEquals("Sin sitio al lado, en la esquina", 24f, orbEnd(), 1f)
        shot("v18-tableta-boton")
        record()
        shot("v18-tableta-grabando")
    }

    @Test
    @Config(qualifiers = "es-w1920dp-h1000dp-land-mdpi")
    fun botonEnPantallaGrande() {
        // (1920 - 264 de barra - 1120 de contenido) / 2 - 60 del botón.
        assertEquals(208f, orbEnd(), 1f)
        shot("v18-grande-boton")
        model().sidebar = false
        assertEquals((1920 - 56 - 1120) / 2 - 60f, orbEnd(), 1f)
        shot("v18-grande-sin-barra")
        compose.runOnUiThread { model().openLesson(model().book.content.lessons.first().id) }
        assertEquals((1920 - 640) / 2 - 60f, orbEnd(), 1f)
        shot("v18-grande-leccion")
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
        pretend(vm)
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
