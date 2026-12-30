// Asistente de color: la conversación con el servicio de la web (Cloudflare Workers AI).
// Solo se envía lo que la persona escribe o graba y las respuestas anteriores; nunca fotos ni datos del dispositivo.
package com.juanjoprogram.cromapaint

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.juanjoprogram.cromapaint.core.AskEvent
import com.juanjoprogram.cromapaint.core.AskMix
import com.juanjoprogram.cromapaint.core.readEvent
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val SERVICE = "https://cromapaint.pages.dev/api/color"
private const val VOICE_SERVICE = "https://cromapaint.pages.dev/api/voz"
/** Mensajes que se envían para que entienda «¿y con blanco?». */
private const val MEMORY = 7
const val ASK_LIMIT = 400

enum class AskProblem(val code: String, val text: String, val again: Boolean) {
    OFFLINE("red", "Necesito internet para responder. Comprueba la conexión.", true),
    SLOW_DOWN("despacio", "Vas muy rápido. Espera un minuto y vuelve a preguntar.", true),
    LIMIT("limite", "Has llegado al máximo de preguntas de hoy. Mañana podrás seguir.", false),
    SPENT("cupo", "Hoy ya se han gastado las respuestas gratis de todos. Vuelve mañana.", false),
    QUESTION("pregunta", "No he podido leer esa pregunta. Prueba a escribirla de otra forma.", false),
    FAILED("fallo", "No he podido responder. Inténtalo otra vez.", true),
}

/** Una pregunta y su respuesta, según va llegando. */
class AskTurn(val question: String) {
    var text by mutableStateOf("")
        internal set
    var mix by mutableStateOf<AskMix?>(null)
        internal set
    var problem by mutableStateOf<AskProblem?>(null)
        internal set
    var busy by mutableStateOf(true)
        internal set
    var stopped by mutableStateOf(false)
        internal set
}

private class Refused(val problem: AskProblem) : IOException()

class Assistant(
    private val scope: CoroutineScope,
    private val service: String = SERVICE,
    voiceService: String = VOICE_SERVICE,
    recorder: () -> Recorder = ::MicRecorder,
) {
    /** Preguntar hablando: lo que se entienda se pregunta directamente. */
    val voice = Voice(scope, voiceService, recorder, ::ask)

    val turns = mutableStateListOf<AskTurn>()
    var draft by mutableStateOf("")
    val busy: Boolean get() = turns.lastOrNull()?.busy == true || turns.any { it.busy }

    private var job: Job? = null
    @Volatile private var connection: HttpURLConnection? = null

    fun ask(text: String) {
        val question = text.trim().take(ASK_LIMIT)
        if (question.isEmpty() || busy) return
        voice.cancel()
        start(AskTurn(question).also { turns += it })
    }

    fun retry(turn: AskTurn) {
        val at = turns.indexOf(turn)
        if (at < 0 || busy) return
        voice.cancel()
        start(AskTurn(turn.question).also { turns[at] = it })
    }

    fun stop() {
        turns.filter { it.busy }.forEach { it.busy = false; it.stopped = true }
        hangUp()
    }

    fun restart() {
        voice.cancel()
        hangUp()
        turns.clear()
    }

    private fun hangUp() {
        job?.cancel()
        // Cortar la conexión puede tocar la red: fuera del hilo principal.
        connection?.let { old -> scope.launch(Dispatchers.IO) { old.disconnect() } }
        connection = null
    }

    private fun start(turn: AskTurn) {
        val before = turns.takeWhile { it !== turn }.filter { it.text.isNotBlank() && it.problem == null }
        val messages = JSONArray()
        fun add(role: String, content: String) = messages.put(JSONObject().put("role", role).put("content", content))
        before.takeLast((MEMORY - 1) / 2).forEach { add("user", it.question); add("assistant", it.text.trim()) }
        add("user", turn.question)
        job = scope.launch {
            var ended = false
            val problem = try {
                talk(JSONObject().put("messages", messages).toString()).collect { event ->
                    when (event) {
                        is AskEvent.Text -> turn.text += event.text
                        is AskEvent.Mixed -> turn.mix = event.mix
                        AskEvent.End -> ended = true
                    }
                }
                if (ended && turn.text.isNotBlank()) null else AskProblem.FAILED
            } catch (e: Refused) {
                e.problem
            } catch (_: IOException) {
                AskProblem.OFFLINE
            }
            if (turn.stopped) return@launch
            turn.problem = problem
            turn.busy = false
        }
    }

    private fun talk(body: String): Flow<AskEvent> = flow {
        val open = URL(service).openConnection() as HttpURLConnection
        connection = open
        try {
            open.requestMethod = "POST"
            open.doOutput = true
            open.connectTimeout = 15_000
            open.readTimeout = 40_000
            open.setRequestProperty("Content-Type", "application/json")
            open.setRequestProperty("User-Agent", "CromaPaint")
            open.outputStream.use { it.write(body.toByteArray()) }
            if (open.responseCode != 200) {
                val answer = open.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val code = try { JSONObject(answer).optString("error") } catch (_: JSONException) { "" }
                throw Refused(AskProblem.entries.firstOrNull { it.code == code } ?: AskProblem.FAILED)
            }
            open.inputStream.bufferedReader().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isNotBlank()) readEvent(line)?.let { emit(it) }
                }
            }
        } finally {
            open.disconnect()
        }
    }.flowOn(Dispatchers.IO)
}
