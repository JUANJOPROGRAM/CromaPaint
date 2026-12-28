package com.juanjoprogram.cromapaint

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Actualizar desde la app, contra un servidor en este mismo ordenador. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class UpdaterTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val apk = ByteArray(300_000) { (it * 31).toByte() }
    private val hash = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private var feed = ""
    private val server = ServerSocket(0)
    private val site = "http://127.0.0.1:${server.localPort}/"

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                socket.use {
                    val reader = it.getInputStream().bufferedReader()
                    val path = reader.readLine().orEmpty().split(" ").getOrElse(1) { "" }
                    while (!reader.readLine().isNullOrEmpty()) Unit
                    val body = if (path == "/feed") feed.toByteArray() else apk
                    val status = if (path == "/feed" && feed.isEmpty()) "500 Error" else "200 OK"
                    it.getOutputStream().run {
                        write("HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            }
        }
    }

    @After
    fun close() = server.close()

    private fun release(version: String, digest: String = hash, url: String = "${site}app.apk") =
        """{"tag_name":"v$version","assets":[{"name":"CromaPaint-Windows-$version.exe","browser_download_url":"${site}x","digest":"sha256:0","size":5},
        {"name":"CromaPaint-Android-$version.apk","browser_download_url":"$url","digest":"sha256:$digest","size":${apk.size}}]}"""

    private fun updater() = Updater(app, CoroutineScope(Dispatchers.Main), "${site}feed", site) {
        // FileProvider no reconoce las rutas de Windows; en Android se usa el de la app.
        Uri.parse("content://${app.packageName}.archivos/${it.name}")
    }

    private fun Updater.await(vararg states: UpdateState) {
        val end = System.currentTimeMillis() + 15_000
        while (state !in states && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("Se quedó en $state", state in states)
    }

    @Test
    fun comparaVersiones() {
        assertTrue(newer("1.10.0", "1.9.9"))
        assertTrue(newer("2.0.0", "1.9.9"))
        assertFalse(newer("1.2.0", "1.2.0"))
        assertFalse(newer("1.1.9", "1.2.0"))
        assertFalse(newer("1.2.0-beta", "1.0.0"))
        assertNull("Solo se descarga de este repositorio", readRelease(release("9.0.0", url = "https://otro.example/a.apk"), "1.0.0", site))
    }

    @Test
    fun descargaCompruebaYAbreElInstalador() {
        feed = release("9.0.0")
        val updater = updater()
        updater.check()
        updater.await(UpdateState.AVAILABLE)
        assertFalse("Si lo has pedido tú no hace falta el aviso", updater.notice)
        updater.install()
        updater.await(UpdateState.READY, UpdateState.FAILED)
        assertEquals(UpdateState.READY, updater.state)
        val file = File(app.cacheDir, "actualizaciones/CromaPaint-Android-9.0.0.apk")
        assertTrue(file.readBytes().contentEquals(apk))
        val intent = shadowOf(app).nextStartedActivity
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals("content", intent.data!!.scheme)
    }

    @Test
    fun rechazaUnaDescargaAlterada() {
        feed = release("9.0.0", digest = "00".repeat(32))
        val updater = updater()
        updater.check()
        updater.await(UpdateState.AVAILABLE)
        updater.install()
        updater.await(UpdateState.READY, UpdateState.FAILED)
        assertEquals(UpdateState.FAILED, updater.state)
        assertFalse(File(app.cacheDir, "actualizaciones").exists())
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun alAbrirAvisaUnaVezAlDiaYSinRedNoMolesta() {
        val prefs = app.getSharedPreferences("cromapaint", Context.MODE_PRIVATE)
        val quiet = updater()
        quiet.hello()
        repeat(100) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertEquals(UpdateState.IDLE, quiet.state)
        assertFalse(prefs.contains("ultima-busqueda"))
        quiet.check()
        quiet.await(UpdateState.OFFLINE)

        feed = release("9.0.0")
        val updater = updater()
        updater.hello()
        updater.await(UpdateState.AVAILABLE)
        assertTrue(updater.notice)
        val again = updater()
        again.hello()
        repeat(30) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertEquals(UpdateState.IDLE, again.state)

        feed = release(updater.current)
        again.check()
        again.await(UpdateState.LATEST)
    }
}
