// Tres escenas propias dibujadas por código (copia de samples.js): sirven sin fotos ajenas.
package com.juanjoprogram.cromapaint.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser

private const val W = 640
private const val H = 480

private class Scene(size: Int) {
    val bitmap: Bitmap = Bitmap.createBitmap(size, size * H / W, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap).apply { scale(size.toFloat() / W, size.toFloat() / W) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun solid(color: Long) = paint.apply { shader = null; this.color = (0xFF000000 or color).toInt() }

    fun fade(top: Long, bottom: Long, y0: Float, y1: Float, from: Float = 0f) {
        solid(0)
        paint.shader = LinearGradient(0f, y0, 0f, y1, (0xFF000000 or top).toInt(), (0xFF000000 or bottom).toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, from, W.toFloat(), H.toFloat(), paint)
        paint.shader = null
    }

    fun shape(color: Long, vararg p: Int) {
        val path = Path().apply {
            moveTo(p[0].toFloat(), p[1].toFloat())
            for (i in 2 until p.size step 2) lineTo(p[i].toFloat(), p[i + 1].toFloat())
            close()
        }
        canvas.drawPath(path, solid(color))
    }

    fun ball(color: Long, x: Int, y: Int, rx: Int, ry: Int = rx, turn: Float = 0f) {
        canvas.save()
        canvas.rotate(Math.toDegrees(turn.toDouble()).toFloat(), x.toFloat(), y.toFloat())
        canvas.drawOval((x - rx).toFloat(), (y - ry).toFloat(), (x + rx).toFloat(), (y + ry).toFloat(), solid(color))
        canvas.restore()
    }

    fun path(color: Long, d: String) = canvas.drawPath(PathParser().parsePathString(d).toPath().asAndroidPath(), solid(color))
}

private fun scene(size: Int, draw: Scene.() -> Unit): Bitmap = Scene(size).apply(draw).bitmap

private fun landscape(size: Int) = scene(size) {
    fade(0x4a86c9, 0xc3dcec, 0f, 300f)
    ball(0xf8e8ae, 118, 92, 36)
    path(0xeef4f6, "M330 96c8-24 44-28 56-8 20-10 44 2 44 22H308c-4-10 8-18 22-14z")
    path(0x7480b0, "M0 290 110 170l92 82L336 138l140 128 84-54 80 62v90H0z")
    path(0x5d689a, "M336 138l140 128-60 6-40-46-22 14zM110 170l92 82-46 8-24-40z")
    path(0x6a9c4e, "M0 290c80-34 190-30 290-6s240-8 350-18v214H0z")
    path(0x3f6f3c, "M0 402c110-50 220-46 330-8s210-6 310-18v104H0z")
    path(0xdcb96e, "M250 480c30-60 90-96 124-134h28c-16 46-10 90-6 134z")
    shape(0xe27a30, 346, 272, 482, 272, 482, 366, 346, 366)
    shape(0xc4611f, 440, 272, 482, 272, 482, 366, 440, 366)
    shape(0xa03b2a, 328, 280, 412, 212, 500, 280)
    shape(0x3d2b27, 398, 314, 428, 314, 428, 366, 398, 366)
    shape(0xf5dda0, 360, 294, 384, 294, 384, 318, 360, 318)
    shape(0x4d3728, 126, 300, 150, 300, 154, 400, 122, 400)
    ball(0x2d5738, 138, 268, 56)
    ball(0x3c6f48, 104, 298, 38)
    ball(0x244a30, 178, 300, 40)
}

private fun fruit(size: Int) = scene(size) {
    fade(0x3f7c86, 0x2c5f6b, 0f, 320f)
    path(0xd9c3a0, "M0 308h640v172H0z")
    path(0xb99b74, "M0 410c200-26 420-20 640-6v76H0z")
    path(0x2b4c9b, "M168 130h84l-8 48c44 30 58 74 50 122-6 36-28 56-84 56s-78-20-84-56c-8-48 6-92 50-122z")
    path(0x1d3674, "M232 178c44 30 58 74 50 122-6 36-28 56-70 56 34-34 48-120 8-178z")
    path(0x7f9fdc, "M150 214c-12 22-16 52-10 82l14 2c-4-30 0-58 10-80z")
    ball(0x8c6c4c, 420, 398, 150, 20)
    ball(0xe8792a, 372, 330, 68)
    path(0xb9521a, "M428 292c16 42-2 88-44 106 38 2 60-28 58-62-1-16-6-32-14-44z")
    ball(0xf6b26a, 350, 302, 16, 11, -0.6f)
    ball(0xc22f34, 490, 342, 58, 54)
    path(0x861e2b, "M536 312c14 38-6 72-42 82 34 4 54-20 54-48 0-12-4-24-12-34z")
    ball(0xe98a86, 470, 320, 13, 9, -0.6f)
    path(0x4b3726, "M488 292c0-18 6-28 16-36l6 5c-8 8-12 18-12 31z")
    path(0x5f9a45, "M504 268c12-20 34-24 52-16-8 18-32 26-52 16z")
    ball(0xf2d23a, 296, 388, 54, 36, -0.15f)
    path(0xc9a21f, "M262 414c28 14 66 8 84-20 2 26-20 36-48 34-16-1-28-6-36-14z")
}

private fun sunset(size: Int) = scene(size) {
    fade(0x5d4a93, 0xf3a05a, 0f, 270f)
    path(0xc4628a, "M0 118c90-26 190-10 270 2s220 0 370-22v34c-140 26-270 34-380 18S90 146 0 156z")
    ball(0xfbe08a, 402, 232, 50)
    fade(0x3f5f9c, 0x1f3566, 262f, 480f, from = 262f)
    path(0xf5b25e, "M362 270h84l-18 16h34l-40 18h30l-44 20h22l-34 22-12-24h-22l22-18h-36l30-16z")
    path(0x3b2f5c, "M0 262c40-46 96-62 150-40 34 14 60 26 96 40z")
    path(0x6a4a2f, "M178 356h178c-10 32-28 46-54 46h-72c-26 0-42-16-52-46z")
    path(0xf3efe4, "M262 150v190h-84c50-52 78-112 84-190z")
    path(0xd8573a, "M274 178c38 44 62 98 66 162h-66z")
    path(0x16284f, "M0 420c120-22 230 14 340 2s200-26 300-10v68H0z")
}

class Sample(val id: String, val name: String, val draw: (Int) -> Bitmap)

val SAMPLES = listOf(
    Sample("casa", "Casa en el valle", ::landscape),
    Sample("fruta", "Bodegón", ::fruit),
    Sample("mar", "Barco al atardecer", ::sunset),
)

/** Bola con luz y sombra, para enseñar cada material y el gesto de cada capa. 300 x 200. */
fun drawBall(): Bitmap {
    val bitmap = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun rgb(color: Long) = (0xFF000000 or color).toInt()
    canvas.drawColor(rgb(0xcfdbe2))
    paint.color = rgb(0xd9b98c)
    canvas.drawRect(0f, 128f, 300f, 200f, paint)
    paint.color = rgb(0xa5835c)
    canvas.drawOval(98f, 153f, 254f, 179f, paint)
    paint.shader = RadialGradient(
        146f, 100f, 76f,
        intArrayOf(rgb(0xffd2b0), rgb(0xee7a45), rgb(0xd2512a), rgb(0x6e2418)),
        floatArrayOf(0f, 0.25f, 0.62f, 1f), Shader.TileMode.CLAMP,
    )
    canvas.drawCircle(146f, 104f, 66f, paint)
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f
    paint.color = rgb(0x33160f)
    canvas.drawCircle(146f, 104f, 66f, paint)
    return bitmap
}
