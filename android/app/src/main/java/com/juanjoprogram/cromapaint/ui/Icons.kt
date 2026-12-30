// Iconos propios, dibujados como trazos de 24 x 24.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes(path),
            stroke = SolidColor(Ui.mark),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()

object Icons {
    val Wheel = icon("wheel", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7M12 3v5.5M12 15.5V21M4.2 7.5l4.8 2.8M15 13.8l4.8 2.7M19.8 7.5L15 10.3M9 13.8l-4.8 2.7")
    val Mix = icon("mix", "M9 4.500a6 6 0 1 0 0 12a6 6 0 1 0 0-12M15 7.500a6 6 0 1 0 0 12a6 6 0 1 0 0-12")
    val Brush = icon("brush", "M20.5 3.5c-4 1 -8.5 5 -10.5 8.5l2 2c3.5 -2 7.5 -6.5 8.5 -10.5zM9 13.5c-2.5 0 -3.5 1.7 -3.8 3.5c-0.2 1.3 -1 2.3 -2.2 2.8c1.5 0.8 6.8 1.5 7.8 -2.5c0.3 -1.3 -0.3 -2.5 -1.8 -3.8z")

    /** El pincel que pinta: el mango lleva su color y las cerdas se tiñen con el de la zona. */
    val Bristles = ImageVector.Builder("bristles", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M2 22c2.5 0 6.5 -0.4 7.4 -3.6c0.5 -1.8 -0.5 -3.2 -2 -3.7c-2.9 -0.9 -3.9 1.7 -4 3.7C3.3 20 2.9 21.3 2 22z"), fill = SolidColor(Ui.mark))
        .build()
    val Handle = ImageVector.Builder("handle", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M9.6 15.8L21 3.8"), stroke = SolidColor(Color.White), strokeLineWidth = 3.4f, strokeLineCap = StrokeCap.Round)
        .addPath(addPathNodes("M9.6 15.8L21 3.8"), stroke = SolidColor(Color(0xFF8A5A34)), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round)
        .build()
    val Book = icon("book", "M12 6c-2-1.500-5-2-8-1.500v13.5c3-.5 6 0 8 1.500c2-1.500 5-2 8-1.500V4.500c-3-.5-6 0-8 1.500zM12 6v13.500")
    val Settings = icon("settings", "M4 7h9M17 7h3M15 5v4M4 17h3M11 17h9M9 15v4")
    val Close = icon("close", "M6 6l12 12M18 6L6 18")
    val Back = icon("back", "M15 5l-7 7l7 7")
    val Next = icon("next", "M9 5l7 7l-7 7")
    val Swap = icon("swap", "M7 4v16M3.500 7.500L7 4l3.500 3.500M17 20V4M13.500 16.500L17 20l3.500-3.500")
    val Plus = icon("plus", "M12 5v14M5 12h14")
    val Minus = icon("minus", "M6 12h12")
    val Eye = icon("eye", "M2.500 12S6 5.500 12 5.500S21.500 12 21.500 12S18 18.500 12 18.500S2.500 12 2.500 12zM12 9.200a2.800 2.800 0 1 0 0 5.600a2.800 2.800 0 1 0 0-5.600")
    val Photo = icon("photo", "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3zM8.500 8.400a1.600 1.600 0 1 0 0 3.200a1.600 1.600 0 1 0 0-3.200M4 17l5-4.500l4 3l3-2.500l4.500 4")
    val Check = icon("check", "M5 12.500l4.500 4.500L19 7.500")
    val Undo = icon("undo", "M9 7L4.500 11.500L9 16M4.500 11.500H14a5.500 5.500 0 0 1 0 11h-1")
    val Fill = icon("fill", "M11 3.500l8 8l-7.500 7.500a1.500 1.500 0 0 1-2 0L4 13.500a1.500 1.500 0 0 1 0-2zM4.500 11h14M20.500 16c1 1.500 1.500 2.400 1.500 3a1.500 1.500 0 0 1-3 0c0-.6.500-1.500 1.500-3")
    val Replay = icon("replay", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M10 8.500l5.500 3.500l-5.500 3.500z")
    val Save = icon("save", "M12 4v11M7 10.500l5 5l5-5M5 20h14")
    val Lock = icon("lock", "M7 11h10a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2zM8 11V8a4 4 0 0 1 8 0v3")
    val Sun = icon("sun", "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8M12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M18.700 5.300l-1.400 1.400M6.700 17.300l-1.400 1.400")
    val Bulb = icon("bulb", "M9 17h6M10 20.500h4M12 3.500a6 6 0 0 0-3.500 10.900c.7.600 1 1.300 1 2.100v.500h5v-.500c0-.800.300-1.500 1-2.100A6 6 0 0 0 12 3.500z")
    val Warn = icon("warn", "M12 4L2.500 20h19zM12 10v4.500M12 17.500v.010")
    val Focus = icon("focus", "M4 9V6a2 2 0 0 1 2-2h3M15 4h3a2 2 0 0 1 2 2v3M20 15v3a2 2 0 0 1-2 2h-3M9 20H6a2 2 0 0 1-2-2v-3M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6")
    val Target = icon("target", "M12 5a7 7 0 1 0 0 14a7 7 0 1 0 0-14M12 2v4M12 18v4M2 12h4M18 12h4M12 11.500v1")
    val Panel = icon("panel", "M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM9 4v16")
    val Chat = icon("chat", "M12 3.500c5 0 9 3.300 9 7.600s-4 7.600-9 7.600c-.9 0-1.800-.1-2.600-.3c-1.300 1.100-3 1.900-5 2.100c.7-1 1.200-2.100 1.300-3.400C4 15.700 3 13.500 3 11.100c0-4.300 4-7.600 9-7.600z")
    val Up = icon("up", "M12 19V5.500M6 11.500l6-6l6 6")
    val Mic = icon("mic", "M12 3.500a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3zM5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v2.500")
    val Write = icon("write", "M12.500 4.500H7A2.500 2.500 0 0 0 4.500 7v10A2.500 2.500 0 0 0 7 19.500h10a2.500 2.500 0 0 0 2.500-2.500v-5.500M10 14l.6-3L18 3.600a1.700 1.700 0 0 1 2.400 2.400L13 13.400z")
    val Moon = icon("moon", "M20 14.500A8.500 8.500 0 0 1 9.500 4a8.500 8.500 0 1 0 10.500 10.500z")
}
