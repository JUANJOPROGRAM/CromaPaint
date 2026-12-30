package com.juanjoprogram.cromapaint

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.juanjoprogram.cromapaint.core.Paint
import com.juanjoprogram.cromapaint.core.Picture
import com.juanjoprogram.cromapaint.core.Stages
import com.juanjoprogram.cromapaint.core.StudioSource
import com.juanjoprogram.cromapaint.core.Technique
import com.juanjoprogram.cromapaint.core.parseCrafts
import com.juanjoprogram.cromapaint.core.prepareStudio
import com.juanjoprogram.cromapaint.core.shrink
import com.juanjoprogram.cromapaint.paint.drawBall
import android.graphics.Bitmap
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import com.juanjoprogram.cromapaint.core.Recipe
import com.juanjoprogram.cromapaint.core.analyze
import com.juanjoprogram.cromapaint.core.buildStages
import com.juanjoprogram.cromapaint.core.renderView
import com.juanjoprogram.cromapaint.core.parseContent
import com.juanjoprogram.cromapaint.core.paintRecipe
import com.juanjoprogram.cromapaint.paint.WetCanvas
import com.juanjoprogram.cromapaint.paint.MAX_SIDE
import com.juanjoprogram.cromapaint.paint.decodePhoto
import com.juanjoprogram.cromapaint.paint.SAMPLES
import com.juanjoprogram.cromapaint.paint.Studio
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hoja abierta sobre la pantalla. */
enum class Sheet { NONE, SETTINGS, WELCOME, ADD_PAINT, UNDER, OVER, CMP_BASE1, CMP_BASE2, CMP_ADD1, CMP_ADD2 }

/** Estado de Compose que además sobrevive a que el sistema cierre la app. */
private class Saved<T : Any>(private val handle: SavedStateHandle, private val key: String, initial: T) :
    ReadWriteProperty<Any?, T> {
    private val state = mutableStateOf(handle.get<T>(key) ?: initial)

    override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        state.value = value
        handle[key] = value
    }
}

class AppViewModel(application: Application, handle: SavedStateHandle) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("cromapaint", Context.MODE_PRIVATE)

    val book = ColorBook(
        parseContent(application.assets.open("content.json").bufferedReader().use { it.readText() }),
    )

    val crafts = parseCrafts(application.assets.open("tecnicas.json").bufferedReader().use { it.readText() })

    /** Anillos del círculo; null mientras se calculan. */
    var rings by mutableStateOf<List<List<String>>?>(null)
        private set

    var tab by Saved(handle, "tab", 0)
    var selected by Saved(handle, "color", 8)
    var harmony by Saved(handle, "harmony", "complementarios")

    // Mezclar. La mezcla se guarda como "id:partes,id:partes".
    private var mixText by Saved(handle, "mix", "amarillo:1,azul:1")
    var mixItems: List<Pair<String, Int>>
        get() = mixText.split(",").map { it.substringBefore(':') to it.substringAfter(':').toInt() }
        set(value) {
            mixText = value.joinToString(",") { "${it.first}:${it.second}" }
        }
    var mixMode by Saved(handle, "mixMode", 0)
    var under by Saved(handle, "under", "rojo")
    var over by Saved(handle, "over", "verde")
    var wet by Saved(handle, "wet", true)
    var brush by Saved(handle, "brush", 1)
    var pressure by Saved(handle, "pressure", 1)
    /** Pincel limpio: solo mezcla lo que ya hay en el lienzo. */
    var cleanBrush by Saved(handle, "cleanBrush", false)
    var strokes = 0
    val canvas by lazy { WetCanvas() }

    // Comparar. Los pares se guardan como "id,id".
    var cmpGoal by Saved(handle, "cmpGoal", "oscurecer")
        private set
    private var cmpBaseText by Saved(handle, "cmpBases", "rojo,rojo")
    private var cmpAddText by Saved(handle, "cmpAdds", "verde,negro")
    val cmpBases: List<String> get() = cmpBaseText.split(",")
    val cmpAdds: List<String> get() = cmpAddText.split(",")
    var cmpParts by Saved(handle, "cmpParts", 5)
    var cmpSame by Saved(handle, "cmpSame", false)

    /** Lo que propone cada objetivo para ese color de partida. */
    private fun proposal(goal: String, base: String): String {
        val wheel = book.content.wheel
        val at = wheel.indexOfFirst { it.id == base }
        val opposite = wheel[(at + 6) % 12].id
        return when (goal) {
            "aclarar" -> "blanco," + if (base == "amarillo") "amarillo-naranja" else "amarillo"
            "apagar" -> "$opposite,${wheel[(at + 1) % 12].id}"
            else -> "$opposite,negro"
        }
    }

    fun chooseGoal(goal: String) {
        cmpGoal = goal
        if (goal != "libre") chooseBase(0, cmpBases[0].takeIf { id -> book.content.wheel.any { it.id == id } } ?: "rojo")
    }

    fun chooseBase(side: Int, id: String) {
        if (cmpGoal == "libre") {
            cmpBaseText = if (side == 0) "$id,${cmpBases[1]}" else "${cmpBases[0]},$id"
        } else {
            cmpBaseText = "$id,$id"
            cmpAddText = proposal(cmpGoal, id)
        }
    }

    fun chooseAdd(side: Int, id: String) {
        cmpAddText = if (side == 0) "$id,${cmpAdds[1]}" else "${cmpAdds[0]},$id"
    }

    /** Versiones nuevas de la app. */
    val updates = Updater(application, viewModelScope)

    /** Asistente de color. */
    val assistant = Assistant(viewModelScope)
    var asking by Saved(handle, "asking", false)

    override fun onCleared() = assistant.voice.cancel()

    /** Lleva una mezcla del asistente a la paleta. */
    fun openMix(items: List<Pair<String, Int>>) {
        mixItems = items.take(4)
        mixMode = 0
        tab = 1
        openLesson("")
    }

    // Pintar.
    var photo by Saved(handle, "photo", "")
        private set
    private var step by Saved(handle, "step", 0)
    var studio by mutableStateOf<Studio?>(null)
        private set

    var loading by mutableStateOf(false)
        private set
    var photoError by mutableStateOf<String?>(null)
        private set
    private var photoJob: Job? = null

    private var craftState by mutableStateOf(prefs.getString("tecnica", "oleo") ?: "oleo")
    private var surfaceState by mutableStateOf(prefs.getString("soporte", "") ?: "")
    val technique: Technique get() = crafts.techniques.firstOrNull { it.id == craftState } ?: crafts.techniques.first()
    /** El soporte guardado si el material lo admite; si no, el primero suyo. */
    val surface: String get() = surfaceState.takeIf { it in technique.surfaces } ?: technique.surfaces.first()

    fun chooseCraft(id: String) {
        craftState = id
        prefs.edit { putString("tecnica", id) }
        studio?.takeUnless { it.revealing }?.prepare()
    }

    fun chooseSurface(id: String) {
        surfaceState = id
        prefs.edit { putString("soporte", id) }
        studio?.takeUnless { it.revealing }?.prepare()
    }

    // La bola de muestra, pintada de verdad con cada material.
    private val ball: Deferred<StudioSource> by lazy {
        viewModelScope.async(Dispatchers.Default) {
            val bitmap = drawBall()
            val picture = Picture(pixelsOf(bitmap), bitmap.width, bitmap.height)
            prepareStudio(analyze(picture.pixels, picture.width, picture.height, book.wheel, book.content), picture, book.wheel)
        }
    }
    private val ballStages = HashMap<String, Deferred<Stages>>()

    /** Las capas de la bola para un material. Llamar desde el hilo principal. */
    fun ballStages(craft: String, surface: String): Deferred<Stages> = ballStages.getOrPut("$craft $surface") {
        viewModelScope.async(Dispatchers.Default) { buildStages(ball.await(), craft, surface) }
    }
    private val recipes = ConcurrentHashMap<String, Recipe>()

    private var themeState by mutableStateOf(prefs.getString("tema", "auto") ?: "auto")
    /** "auto", "claro" u "oscuro". */
    var theme: String
        get() = themeState
        set(value) {
            themeState = value
            prefs.edit { putString("tema", value) }
        }

    // Aprender.
    var lessonId by Saved(handle, "lesson", "")
        private set
    var answer by Saved(handle, "answer", -1)

    // Ajustes y progreso.
    var sheet by Saved(handle, "sheet", if (prefs.getBoolean("welcome", false)) Sheet.NONE else Sheet.WELCOME)
    var welcomeStep by Saved(handle, "welcomeStep", 0)
    var clarity by mutableStateOf(prefs.getFloat("clarity", 50f))
    var done by mutableStateOf(prefs.getStringSet("done", emptySet()).orEmpty().toSet())
        private set
    private var fullPaintsState by mutableStateOf(prefs.getBoolean("fullPaints", false))
    var fullPaints: Boolean
        get() = fullPaintsState
        set(value) {
            fullPaintsState = value
            prefs.edit { putBoolean("fullPaints", value) }
        }
    var canvasVersion by mutableIntStateOf(0)

    /** Barra lateral a la vista, en pantallas anchas. */
    private var sidebarState by mutableStateOf(prefs.getBoolean("barra", true))
    var sidebar: Boolean
        get() = sidebarState
        set(value) {
            sidebarState = value
            prefs.edit { putBoolean("barra", value) }
        }

    /** «Solo mi zona»: velo sobre todo lo que no es del color elegido. */
    private var guidedState by mutableStateOf(prefs.getBoolean("foco", true))
    var guided: Boolean
        get() = guidedState
        set(value) {
            guidedState = value
            prefs.edit { putBoolean("foco", value) }
        }

    /** Si ya se ha acercado el cuadro alguna vez, no hace falta explicarlo. */
    private var zoomSeenState by mutableStateOf(prefs.getBoolean("zoom-visto", false))
    var zoomSeen: Boolean
        get() = zoomSeenState
        set(value) {
            zoomSeenState = value
            prefs.edit { putBoolean("zoom-visto", value) }
        }

    init {
        viewModelScope.launch {
            rings = withContext(Dispatchers.Default) {
                book.warm()
                book.rings()
            }
        }
        if (photo.isNotEmpty()) load(photo, keepStep = true)
    }

    fun saveClarity() = prefs.edit { putFloat("clarity", clarity) }

    fun closeSheet() {
        if (sheet == Sheet.WELCOME) prefs.edit { putBoolean("welcome", true) }
        sheet = Sheet.NONE
    }

    fun showWelcome() {
        welcomeStep = 0
        sheet = Sheet.WELCOME
    }

    fun openLesson(id: String) {
        lessonId = id
        answer = -1
    }

    fun complete(id: String) {
        done = done + id
        prefs.edit { putStringSet("done", done) }
    }

    /** Prepara el taller con una foto o un ejemplo. Una nueva cancela la anterior. */
    fun load(source: String, keepStep: Boolean = false) {
        photoJob?.cancel()
        loading = true
        photoError = null
        photoJob = viewModelScope.launch {
            try {
                val (prepared, steps, values) = withContext(Dispatchers.Default) {
                    val sample = SAMPLES.firstOrNull { it.id == source }
                    val bitmap = sample?.draw?.invoke(MAX_SIDE)
                        ?: decodePhoto(getApplication<Application>().contentResolver, Uri.parse(source))
                    ensureActive()
                    val full = Picture(pixelsOf(bitmap), bitmap.width, bitmap.height)
                    bitmap.recycle()
                    val small = shrink(full.pixels, full.width, full.height, 480)
                    val analysis = analyze(small.pixels, small.width, small.height, book.wheel, book.content)
                    ensureActive()
                    Triple(
                        prepareStudio(analysis, full, book.wheel),
                        analysis.steps,
                        Picture(renderView(analysis, "values"), small.width, small.height),
                    )
                }
                val resume = if (keepStep) step else 0
                studio?.dispose()
                val made = Studio(prepared, steps, values, viewModelScope, { technique.id to surface }) { step = it }
                made.go(resume)
                // Una imagen nueva entra a brochazos; las capas se preparan al terminar.
                if (!keepStep) made.unveil() else if (resume == 0) made.prepare()
                studio = made
                photo = source
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("CromaPaint", "No se pudo abrir la imagen", e)
                photoError = "No se ha podido abrir esa imagen. Prueba con una foto JPG o PNG."
                if (studio == null) photo = ""
            }
            loading = false
        }
    }

    /** Píxeles de la imagen sobre papel blanco: lo transparente cuenta como blanco. */
    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = p ushr 24
            if (a == 255) continue
            fun over(shift: Int) = (((p shr shift) and 255) * a + 255 * (255 - a) + 127) / 255
            pixels[i] = (255 shl 24) or (over(16) shl 16) or (over(8) shl 8) or over(0)
        }
        return pixels
    }

    fun closePhoto() {
        photoJob?.cancel()
        loading = false
        studio?.dispose()
        studio = null
        photo = ""
        photoError = null
        step = 0
    }

    /** Receta con las pinturas elegidas; se recuerda porque buscarla cuesta. */
    suspend fun recipeFor(hex: String, full: Boolean): Recipe = withContext(Dispatchers.Default) {
        val paints: List<Paint> = if (full) book.allPaints else book.basicPaints
        recipes.getOrPut("$hex$full") { paintRecipe(hex, paints, basic = !full) }
    }
}
