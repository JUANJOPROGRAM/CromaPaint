// Estado del taller: la capa, el pocillo elegido y los mapas de bits que se ven.
package com.juanjoprogram.cromapaint.paint

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.juanjoprogram.cromapaint.core.GuideStep
import com.juanjoprogram.cromapaint.core.Picture
import com.juanjoprogram.cromapaint.core.Stages
import com.juanjoprogram.cromapaint.core.StudioSource
import com.juanjoprogram.cromapaint.core.buildStages
import com.juanjoprogram.cromapaint.core.bytesToHex
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 0 es «Mira», 1 a 5 las capas y 6 «Listo». */
const val LOOK = 0
const val LAST = 6

/** Punto tocado en «Mira», en píxeles de la imagen. */
data class Point(val x: Int, val y: Int, val hex: String)

/** Un color de la imagen y cuánto ocupa. */
class PaletteColor(val hex: String, val name: String, val share: Double)

class Studio(
    private val source: StudioSource,
    /** Pasos de la guía con los colores de esta imagen. */
    val steps: List<GuideStep>,
    values: Picture,
    private val scope: CoroutineScope,
    /** Material y soporte elegidos. */
    private val choice: () -> Pair<String, String>,
    private val onStep: (Int) -> Unit,
) {
    val width = source.width
    val height = source.height
    val painter = Painter(width, height)
    val zoom = Zoom()
    /** Hay un dedo pintando: el cambio de color automático espera a que se levante. */
    var holding = false
    /** El dedo está trazando: los mandos se atenúan. */
    var stroking by mutableStateOf(false)
    /** La entrada a brochazos, mientras dura. */
    var reveal by mutableStateOf<Reveal?>(null)
        private set
    val revealing get() = reveal != null
    private var waiting = false
    /** Margen en píxeles para dar un punto por visible. */
    var margin = 48f
    val photo: Bitmap = Bitmap.createBitmap(source.pixels, width, height, Bitmap.Config.ARGB_8888)
    val values: Bitmap = Bitmap.createBitmap(values.pixels, values.width, values.height, Bitmap.Config.ARGB_8888)
    val palette = source.zones.map { source.palette[it] }.map { PaletteColor(it.hex, it.name, it.share) }
        .sortedByDescending { it.share }

    var at by mutableIntStateOf(LOOK)
        private set
    var well by mutableIntStateOf(0)
        private set
    /** Cambia con cada pincelada: solo lo lee quien dibuja. */
    var version by mutableIntStateOf(0)
        private set
    /** Cambia cuando una zona se completa, se borra la capa o se cambia de paso. */
    var progress by mutableIntStateOf(0)
        private set
    /** Parte de la foto que se ve a la derecha al comparar, de 0 a 1. */
    var split by mutableFloatStateOf(0.5f)
    var point by mutableStateOf<Point?>(null)
        private set
    /** Las capas todavía se están preparando. */
    var busy by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    /** Capa que se está repitiendo en «Listo», o 0. */
    var replaying by mutableIntStateOf(0)
    /** Cambia cada vez que se pide repetir. */
    var replayRun by mutableIntStateOf(0)
    var brush by mutableStateOf<Spot?>(null)
        private set
    var brushHex by mutableStateOf("#000000")
        private set

    val painting get() = at in 1 until LAST

    private var made: Pair<Pair<String, String>, Deferred<Stages>>? = null
    private var going = 0

    init {
        painter.onChange = { version++ }
        painter.onZone = { progress++ }
        painter.onIsle = { progress++ }
        painter.onBrush = { spot, hex ->
            brush = spot
            if (spot != null) brushHex = hex
        }
    }

    /** Deja las capas haciéndose mientras se elige: al empezar ya están. */
    fun prepare(): Deferred<Stages> {
        val key = choice()
        made?.let { if (it.first == key && !it.second.isCancelled) return it.second }
        made?.second?.cancel()
        val next = scope.async(Dispatchers.Default) { buildStages(source, key.first, key.second) { ensureActive() } }
        made = key to next
        return next
    }

    /** La imagen acaba de llegar: se pintará a brochazos y hasta entonces no se calcula nada. */
    fun unveil() {
        reveal = Reveal(photo)
    }

    fun unveiled() {
        if (reveal == null) return
        reveal = null
        prepare()
    }

    fun layerDone(index: Int): Boolean = painter.layers.getOrNull(index)?.done?.all { it } == true

    fun go(step: Int) {
        if (step !in LOOK..LAST) return
        if (step != LOOK) reveal = null
        val mine = ++going
        failed = false
        val key = choice()
        val loaded = painter.stages
        if (step == LOOK || (loaded != null && loaded.technique == key.first && loaded.surface == key.second)) {
            busy = false
            enter(step)
            return
        }
        busy = true
        val stages = prepare()
        scope.launch {
            try {
                val result = stages.await()
                if (mine != going) return@launch
                painter.load(result)
                busy = false
                enter(step)
            } catch (e: CancellationException) {
                // Se ha cambiado de material mientras se preparaban: se espera a las nuevas.
                if (mine == going && scope.isActive) go(step)
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("CromaPaint", "No se han podido preparar las capas", e)
                if (mine != going) return@launch
                made = null
                busy = false
                failed = true
            }
        }
    }

    private fun enter(step: Int) {
        // Al salir de una repetición a medias, las capas quedan completas antes de dibujar.
        if (replayRun != 0) painter.completeAll() else painter.stop()
        if (step != at) zoom.reset()
        waiting = false
        replaying = 0
        replayRun = 0
        point = null
        at = step
        onStep(step)
        when (step) {
            LOOK -> painter.release()
            LAST -> { split = 0.5f; painter.finish() }
            else -> {
                painter.show(step - 1)
                choose(painter.layer.done.indexOf(false).coerceAtLeast(0))
            }
        }
        progress++
    }

    fun choose(index: Int) {
        if (!painting || index !in painter.layer.stage.wells.indices) return
        well = index
        painter.mark(index)
        follow()
    }

    /** Acerca el cuadro al siguiente trozo que falta del color elegido. */
    fun focus() {
        if (!painting) return
        val isle = painter.left(well).firstOrNull() ?: return
        zoom.fit(
            isle.left.toFloat() / width, isle.top.toFloat() / height,
            (isle.right + 1f) / width, (isle.bottom + 1f) / height,
        )
    }

    /** Con el cuadro acercado, acompaña al color: si nada de lo que falta está a la vista, va hasta allí. */
    private fun follow() {
        if (zoom.z <= 1f || !painting || holding) return
        val missing = painter.left(well)
        if (missing.isNotEmpty() && missing.none { zoom.sees((it.x + 0.5f) / width, (it.y + 0.5f) / height, margin) }) focus()
    }

    /** Tras completar un color: el siguiente, o el cuadro entero si la capa está hecha. */
    fun advance() {
        if (!painting || !painter.layer.done.getOrElse(well) { false }) return
        when {
            painter.complete -> { painter.mark(null); zoom.reset() }
            holding -> waiting = true
            else -> choose(painter.layer.done.indexOf(false))
        }
    }

    /** El dedo se levanta. */
    fun release() {
        holding = false
        stroking = false
        if (!waiting) return
        waiting = false
        advance()
    }

    /** Un toque: en otra zona cambia de color; en un trozo rayado lo rellena. */
    fun tap(x: Float, y: Float, reduce: Boolean) {
        if (!painting) return
        val touched = painter.wellAt(x, y)
        if (touched < 0) return
        if (touched != well) {
            choose(touched)
            return
        }
        val isle = painter.isleAt(x, y)
        if (isle > 0) painter.fillIsle(isle, Spot(x, y), if (reduce) 0 else 620)
        else painter.fill(touched, Spot(x, y), if (reduce) 0 else 900)
    }

    fun fill(reduce: Boolean) {
        if (painting) painter.fill(well, null, if (reduce) 0 else 900)
    }

    /** En «Mira»: color medio de 5 x 5 alrededor del punto. */
    fun pick(x: Int, y: Int) {
        val cx = x.coerceIn(2, width - 3)
        val cy = y.coerceIn(2, height - 3)
        val sum = IntArray(3)
        for (v in -2..2) for (u in -2..2) {
            val p = source.pixels[(cy + v) * width + cx + u]
            for (c in 0 until 3) sum[c] += (p shr (16 - 8 * c)) and 255
        }
        point = Point(cx, cy, bytesToHex((sum[0] + 12) / 25, (sum[1] + 12) / 25, (sum[2] + 12) / 25))
    }

    fun clearLayer() {
        if (!painting) return
        painter.clear()
        choose(0)
        progress++
    }

    /** El cuadro terminado, para guardarlo. */
    fun finished(): Bitmap? = painter.stages?.let {
        Bitmap.createBitmap(it.phases.last().image, width, height, Bitmap.Config.ARGB_8888)
    }

    fun dispose() {
        going++
        made?.second?.cancel()
        made = null
        painter.release()
    }
}

/** Extiende la pintura fotograma a fotograma mientras haga falta. */
suspend fun Painter.animate() {
    while (filling) withFrameNanos { tick(it / 1_000_000) }
}

/** Igual, pero deja pasar al menos [ms] milisegundos de fotogramas. */
suspend fun Painter.animateFor(ms: Int) {
    var start = -1L
    var waited = 0L
    while (waited < ms) withFrameNanos {
        val now = it / 1_000_000
        if (start < 0) start = now
        waited = now - start
        tick(now)
    }
}
