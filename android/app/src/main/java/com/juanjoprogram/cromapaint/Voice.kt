// Preguntar con la voz: se graba en memoria (nunca a disco) y el servicio de la web la pasa a texto.
package com.juanjoprogram.cromapaint

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.juanjoprogram.cromapaint.core.wavOf
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val RATE = 16_000
/** Muestras de cada lectura: 50 ms, una barra de la onda. */
private const val CHUNK = RATE / 20
private const val LONGEST = RATE * 30
private const val SHORTEST = RATE * 2 / 5
/** Por debajo de este pico (de 32767) no se ha oído nada. */
private const val QUIET = 500
/** Barras que se recuerdan. */
private const val WAVE = 96

private const val SILENCE = "No te he oído bien. Acércate al micrófono y prueba otra vez."
private const val UNUSABLE = "No he podido usar esa grabación. Prueba otra vez."
private const val DENIED = "Necesito permiso para usar el micrófono. Puedes darlo en los ajustes del móvil."

/** El micrófono, detrás de algo que las pruebas pueden imitar. */
interface Recorder {
    fun open(): Boolean
    /** Espera a que haya sonido y devuelve cuántas muestras ha dejado en [into]; negativo si falla. */
    fun read(into: ShortArray): Int
    fun close()
}

class MicRecorder : Recorder {
    private var record: AudioRecord? = null

    // El permiso se pide antes, al tocar el micrófono; sin él, open() devuelve false.
    @SuppressLint("MissingPermission")
    override fun open(): Boolean = try {
        val least = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val new = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(least, CHUNK * 8),
        )
        record = new
        new.startRecording()
        new.recordingState == AudioRecord.RECORDSTATE_RECORDING
    } catch (_: RuntimeException) {
        false
    }

    override fun read(into: ShortArray): Int = record?.read(into, 0, into.size) ?: -1

    override fun close() {
        record?.release()
        record = null
    }
}

enum class VoiceState { IDLE, RECORDING, SENDING }

private class Unheard(val text: String) : IOException()

class Voice(
    private val scope: CoroutineScope,
    private val service: String,
    private val recorder: () -> Recorder,
    private val heard: (String) -> Unit,
) {
    var state by mutableStateOf(VoiceState.IDLE)
        private set
    var seconds by mutableIntStateOf(0)
        private set
    /** Niveles de voz de 0 a 1 (RMS), el último al final. */
    var wave by mutableStateOf(emptyList<Float>())
        private set
    var problem by mutableStateOf<String?>(null)

    private var job: Job? = null
    private var finish = AtomicBoolean()
    @Volatile private var connection: HttpURLConnection? = null

    fun start() {
        if (state != VoiceState.IDLE) return
        clear()
        state = VoiceState.RECORDING
        val stop = AtomicBoolean().also { finish = it }
        job = scope.launch {
            val result = try {
                val sound = ByteArrayOutputStream()
                var samples = 0
                var peak = 0
                record(stop).collect { chunk ->
                    var squares = 0.0
                    for (s in chunk) {
                        sound.write(s.toInt())
                        sound.write(s.toInt() shr 8)
                        peak = maxOf(peak, abs(s.toInt()))
                        squares += s.toDouble() * s
                    }
                    samples += chunk.size
                    seconds = samples / RATE
                    // La misma altura que en la web; la potencia hace que se vea también la voz baja.
                    val rms = sqrt(squares / chunk.size) / 32768
                    wave = (wave + (rms * 2.6).pow(0.8).toFloat().coerceAtMost(1f)).takeLast(WAVE)
                }
                if (samples < SHORTEST || peak < QUIET) throw Unheard(SILENCE)
                state = VoiceState.SENDING
                Result.success(transcribe(wavOf(sound.toByteArray(), RATE)))
            } catch (e: Unheard) {
                Result.failure(e)
            } catch (_: IOException) {
                Result.failure(Unheard(AskProblem.OFFLINE.text))
            }
            // Si se canceló mientras tanto, no se toca nada.
            ensureActive()
            job = null
            state = VoiceState.IDLE
            result.fold(heard) { problem = (it as Unheard).text }
        }
    }

    /** Deja de grabar y manda lo grabado. */
    fun send() = finish.set(true)

    /** Suelta el micrófono y olvida la grabación. */
    fun cancel() {
        job?.cancel()
        job = null
        // Cortar la conexión puede tocar la red: fuera del hilo principal.
        connection?.let { old -> scope.launch(Dispatchers.IO) { old.disconnect() } }
        connection = null
        state = VoiceState.IDLE
        clear()
    }

    fun deny() {
        problem = DENIED
    }

    private fun clear() {
        problem = null
        seconds = 0
        wave = emptyList()
    }

    /** Lee del micrófono hasta que se pida parar o pasen 30 segundos. Siempre lo suelta. */
    private fun record(stop: AtomicBoolean): Flow<ShortArray> = flow {
        val mic = recorder()
        try {
            if (!mic.open()) throw Unheard(UNUSABLE)
            val buffer = ShortArray(CHUNK)
            var total = 0
            while (!stop.get() && total < LONGEST) {
                currentCoroutineContext().ensureActive()
                val read = mic.read(buffer)
                if (read < 0) {
                    if (total == 0) throw Unheard(UNUSABLE)
                    break
                }
                if (read == 0) continue
                val chunk = buffer.copyOf(minOf(read, LONGEST - total))
                total += chunk.size
                emit(chunk)
            }
        } finally {
            mic.close()
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun transcribe(wav: ByteArray): String = withContext(Dispatchers.IO) {
        val open = URL(service).openConnection() as HttpURLConnection
        connection = open
        try {
            open.requestMethod = "POST"
            open.doOutput = true
            open.connectTimeout = 15_000
            open.readTimeout = 40_000
            open.setRequestProperty("Content-Type", "audio/wav")
            open.setRequestProperty("User-Agent", "CromaPaint")
            open.setFixedLengthStreamingMode(wav.size)
            open.outputStream.use { it.write(wav) }
            val ok = open.responseCode == 200
            val answer = (if (ok) open.inputStream else open.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = try { JSONObject(answer) } catch (_: JSONException) { JSONObject() }
            if (!ok) throw Unheard(
                when (val code = json.optString("error")) {
                    "silencio" -> SILENCE
                    "voz" -> UNUSABLE
                    else -> (AskProblem.entries.firstOrNull { it.code == code } ?: AskProblem.FAILED).text
                },
            )
            if (!json.has("text")) throw Unheard(AskProblem.FAILED.text)
            json.optString("text").trim().ifEmpty { throw Unheard(SILENCE) }
        } finally {
            open.disconnect()
        }
    }
}
