// Actualizar desde la propia app: mira las publicaciones de GitHub, descarga el APK, comprueba su huella
// y se lo pasa al instalador de Android. No envía ningún dato: solo pregunta cuál es la última versión.
package com.juanjoprogram.cromapaint

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val REPO = "JUANJOPROGRAM/CromaPaint"
private const val LARGEST = 200L shl 20
private const val DAY = 20 * 3600 * 1000L

enum class UpdateState { IDLE, CHECKING, LATEST, AVAILABLE, DOWNLOADING, READY, OFFLINE, FAILED }

class Release(val version: String, val url: String, val hash: String, val size: Long)

private fun numbers(version: String): List<Int>? =
    version.removePrefix("v").split(".").map { it.toIntOrNull() ?: return null }.takeIf { it.size == 3 }

fun newer(a: String, b: String): Boolean {
    val x = numbers(a) ?: return false
    val y = numbers(b) ?: return false
    for (i in 0..2) if (x[i] != y[i]) return x[i] > y[i]
    return false
}

/** La versión publicada si es más nueva y trae un APK de este repositorio con su huella; si no, null. */
fun readRelease(json: String, current: String, origin: String): Release? {
    val release = JSONObject(json)
    val version = release.getString("tag_name").removePrefix("v")
    if (!newer(version, current)) return null
    val assets = release.getJSONArray("assets")
    for (i in 0 until assets.length()) {
        val asset = assets.getJSONObject(i)
        if (asset.getString("name") != "CromaPaint-Android-$version.apk") continue
        val url = asset.getString("browser_download_url")
        val digest = asset.optString("digest")
        val size = asset.getLong("size")
        if (url.startsWith(origin) && digest.startsWith("sha256:") && size in 1..LARGEST) {
            return Release(version, url, digest.removePrefix("sha256:"), size)
        }
    }
    return null
}

class Updater(
    private val context: Context,
    private val scope: CoroutineScope,
    private val feed: String = "https://api.github.com/repos/$REPO/releases/latest",
    private val origin: String = "https://github.com/$REPO/releases/download/",
    private val share: (File) -> Uri = { FileProvider.getUriForFile(context, "${context.packageName}.archivos", it) },
) {
    private val prefs = context.getSharedPreferences("cromapaint", Context.MODE_PRIVATE)
    private val folder = File(context.cacheDir, "actualizaciones")
    val current: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.0.0"

    var state by mutableStateOf(UpdateState.IDLE)
        private set
    var percent by mutableStateOf(0)
        private set
    var release by mutableStateOf<Release?>(null)
        private set
    /** Aviso sobre la pantalla: solo cuando la app encuentra algo por su cuenta. */
    var notice by mutableStateOf(false)
    private var file: File? = null

    val text: String
        get() {
            val version = release?.version
            return when (state) {
                UpdateState.IDLE -> "Tienes la versión $current."
                UpdateState.CHECKING -> "Buscando…"
                UpdateState.LATEST -> "Tienes la última versión, la $current."
                UpdateState.AVAILABLE -> "Hay una versión nueva: la $version. Tienes la $current."
                UpdateState.DOWNLOADING -> "Descargando la versión $version: $percent %"
                UpdateState.READY -> "La versión $version está lista. Android te pedirá permiso para instalarla."
                UpdateState.OFFLINE -> "No se ha podido buscar. Comprueba la conexión y vuelve a intentarlo."
                UpdateState.FAILED -> "No se ha podido actualizar. No se ha cambiado nada: vuelve a intentarlo."
            }
        }

    /** Al abrir la app: como mucho una vez al día y sin molestar si no hay conexión. */
    fun hello() {
        if (state != UpdateState.IDLE) return
        if (System.currentTimeMillis() - prefs.getLong("ultima-busqueda", 0) in 0 until DAY) return
        check(quiet = true)
    }

    fun check(quiet: Boolean = false) {
        if (state == UpdateState.CHECKING || state == UpdateState.DOWNLOADING) return
        if (!quiet) state = UpdateState.CHECKING
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    folder.deleteRecursively()
                    readRelease(open(feed).use { it.inputStream.bufferedReader().readText() }, current, origin)
                }
                prefs.edit { putLong("ultima-busqueda", System.currentTimeMillis()) }
                release = found
                if (found != null) {
                    state = UpdateState.AVAILABLE
                    notice = quiet
                } else if (!quiet) {
                    state = UpdateState.LATEST
                }
            } catch (_: IOException) {
                if (!quiet) state = UpdateState.OFFLINE
            } catch (_: JSONException) {
                if (!quiet) state = UpdateState.OFFLINE
            }
        }
    }

    /** Descarga la versión nueva o, si ya está, la instala. */
    fun install() {
        val next = release ?: return
        if (state == UpdateState.DOWNLOADING) return
        file?.takeIf { state == UpdateState.READY && it.exists() }?.let { launchInstaller(it); return }
        percent = 0
        state = UpdateState.DOWNLOADING
        scope.launch {
            try {
                val done = withContext(Dispatchers.IO) { download(next) }
                file = done
                state = UpdateState.READY
                launchInstaller(done)
            } catch (_: IOException) {
                withContext(Dispatchers.IO) { folder.deleteRecursively() }
                state = UpdateState.FAILED
            }
        }
    }

    private fun download(next: Release): File {
        folder.mkdirs()
        val target = File(folder, "CromaPaint-Android-${next.version}.apk")
        val hash = MessageDigest.getInstance("SHA-256")
        open(next.url).use { connection ->
            connection.inputStream.use { from ->
                target.outputStream().use { to ->
                    val buffer = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        val read = from.read(buffer)
                        if (read < 0) break
                        done += read
                        if (done > next.size) throw IOException("Tamaño inesperado")
                        hash.update(buffer, 0, read)
                        to.write(buffer, 0, read)
                        percent = (done * 100 / next.size).toInt()
                    }
                }
            }
        }
        val got = hash.digest().joinToString("") { "%02x".format(it) }
        if (!got.equals(next.hash, ignoreCase = true)) throw IOException("La huella no coincide")
        return target
    }

    /** Android comprueba además que la firma sea la misma que la de la app instalada. */
    private fun launchInstaller(apk: File) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(share(apk), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            state = UpdateState.FAILED
        }
    }

    private fun open(address: String): HttpURLConnection {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "CromaPaint")
        if (connection.responseCode != 200) {
            connection.disconnect()
            throw IOException("Respuesta ${connection.responseCode}")
        }
        return connection
    }

    private inline fun <T> HttpURLConnection.use(work: (HttpURLConnection) -> T): T = try { work(this) } finally { disconnect() }
}
