// Lectura de la foto (reducida y girada como toca) y guardado del cuadro.
package com.juanjoprogram.cromapaint.paint

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

const val MAX_SIDE = 960
const val SAVE_NAME = "mi-cuadro-cromapaint.png"

/** ImageDecoder ya respeta la orientación de la foto. */
fun decodePhoto(resolver: ContentResolver, uri: Uri): Bitmap {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        val side = max(info.size.width, info.size.height)
        if (side > MAX_SIDE) {
            val scale = MAX_SIDE.toFloat() / side
            decoder.setTargetSize(
                (info.size.width * scale).roundToInt().coerceAtLeast(8),
                (info.size.height * scale).roundToInt().coerceAtLeast(8),
            )
        }
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
    }
    return if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false)
}

fun writePng(resolver: ContentResolver, uri: Uri, image: Bitmap) {
    resolver.openOutputStream(uri)?.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        ?: throw IOException("Sin salida")
}

/** Desde Android 10 se puede añadir a la galería sin pedir permisos. */
@RequiresApi(Build.VERSION_CODES.Q)
fun saveToGallery(resolver: ContentResolver, image: Bitmap) {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, SAVE_NAME)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CromaPaint")
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("Sin destino")
    try {
        writePng(resolver, uri, image)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}
