package com.juanjoprogram.cromapaint.ui

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.juanjoprogram.cromapaint.core.hexToLab
import com.juanjoprogram.cromapaint.core.hexToLinear
import com.juanjoprogram.cromapaint.core.inkFor
import com.juanjoprogram.cromapaint.core.labToHex

/** Los colores de un tema. */
class Palette(
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val text: Color,
    val textSoft: Color,
    val textDisabled: Color,
    val onGlass: Color,
    val onGlassSoft: Color,
    val onAccent: Color,
    val line: Color,
    val fill: Color,
    val outline: Color,
    val segmentTrack: Color,
    val segmentOn: Color,
    val swatchBorder: Color,
    val sliderTrack: Color,
    val selection: Color,
    val scrim: Color,
    val scrimLight: Color,
    val glassFallback: Color,
    /** Reflejo del cristal: cápsula y filo de la barra. */
    val glassShine: Color,
    val sidePill: Color,
    /** Velos: panel y lección del taller, y hojas. Sin cristal: detrás ya está desenfocado. */
    val pane: Color,
    val sheet: Color,
    val notice: Color,
)

private val dark = Palette(
    bg = Color(0xFF161616), surface = Color(0xFF222222), surfaceHigh = Color(0xFF2E2E2E),
    text = Color(0xFFF5F5F5), textSoft = Color(0xFFB4B4B4), textDisabled = Color(0xFF8A8A8A),
    onGlass = Color(0xFFFFFFFF), onGlassSoft = Color(0xFFD2D2D2), onAccent = Color(0xFF111111),
    line = Color(0x1AFFFFFF), fill = Color(0x14FFFFFF), outline = Color(0xFF7A7A7A),
    segmentTrack = Color(0x14FFFFFF), segmentOn = Color(0xFF555555), swatchBorder = Color(0x2EFFFFFF),
    sliderTrack = Color(0xFF474747), selection = Color(0xFFFFFFFF), scrim = Color(0x8C000000),
    scrimLight = Color(0x40000000), glassFallback = Color(0xFF2E2E2E), glassShine = Color(0xFFFFFFFF),
    sidePill = Color(0x2BFFFFFF), pane = Color(0x8C3A3A3C), sheet = Color(0xF52E2E2E), notice = Color(0xFF4A4A4E),
)

private val bright = Palette(
    bg = Color(0xFFECECEC), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFE6E6E6),
    text = Color(0xFF171717), textSoft = Color(0xFF575757), textDisabled = Color(0xFF8A8A8A),
    onGlass = Color(0xFF171717), onGlassSoft = Color(0xFF404040), onAccent = Color(0xFFFFFFFF),
    line = Color(0x1A000000), fill = Color(0x12000000), outline = Color(0xFF8A8A8A),
    segmentTrack = Color(0x12000000), segmentOn = Color(0xFFFFFFFF), swatchBorder = Color(0x24000000),
    sliderTrack = Color(0xFFC6C6C6), selection = Color(0xFF171717), scrim = Color(0x59000000),
    scrimLight = Color(0x26000000), glassFallback = Color(0xFFFAFAFA), glassShine = Color(0xFF000000),
    sidePill = Color(0x1A000000), pane = Color(0xB8FFFFFF), sheet = Color(0xF7FAFAFA), notice = Color(0xFFFFFFFF),
)

/**
 * Todos los colores de la interfaz. Los de pintura vienen de content.json.
 * Cambiar [light] redibuja todo lo que los lee.
 */
object Ui {
    var light by mutableStateOf(false)
    private val p get() = if (light) bright else dark

    // Grises neutros: el fondo no debe alterar cómo se ven los colores.
    val bg get() = p.bg
    val surface get() = p.surface
    val surfaceHigh get() = p.surfaceHigh
    val text get() = p.text
    val textSoft get() = p.textSoft
    val textDisabled get() = p.textDisabled
    val onGlass get() = p.onGlass
    val onGlassSoft get() = p.onGlassSoft
    val onAccent get() = p.onAccent
    val line get() = p.line
    val fill get() = p.fill
    val outline get() = p.outline
    val segmentTrack get() = p.segmentTrack
    val segmentOn get() = p.segmentOn
    val swatchBorder get() = p.swatchBorder
    val sliderTrack get() = p.sliderTrack
    val selection get() = p.selection
    val scrim get() = p.scrim
    val scrimLight get() = p.scrimLight
    val glassFallback get() = p.glassFallback
    val glassShine get() = p.glassShine
    val sidePill get() = p.sidePill
    val pane get() = p.pane
    /** La mesa de trabajo, un poco más oscura que el fondo. */
    val table get() = if (light) Color(0x12000000) else Color(0x38000000)
    val sheet get() = p.sheet
    /** Avisos sobre una hoja: se distinguen de ella. */
    val notice get() = p.notice
    val none = Color(0x00000000)

    // Trazos que se dibujan encima de la pintura: iguales en los dos temas.
    val mark = Color(0xFFFFFFFF)
    val markShadow = Color(0xFF000000)
    val markFill = Color(0xDBFFFFFF)
    val markInk = Color(0xFF171717)
    /** Botones que flotan sobre el cuadro. */
    val toolVeil = Color(0x9E141414)
    /** El lienzo en blanco. */
    val paper = Color(0xFFFBFAF5)

    // Demostraciones de luz y de tinta.
    val pureWhite = Color(0xFFFFFFFF)
    val pureBlack = Color(0xFF000000)
    val lightPrimaries = listOf(Color(0xFFFF0000), Color(0xFF00FF00), Color(0xFF0000FF))
    val inkPrimaries = listOf(Color(0xFFFFFF00), Color(0xFF00FFFF), Color(0xFFFF00FF))
}

/** El agua de la acuarela en las recetas. */
const val WATER = "#dcebf2"

val LocalReduceMotion = staticCompositionLocalOf { false }

fun colorOf(hex: String) = Color(android.graphics.Color.parseColor(hex))
fun inkOf(hex: String) = colorOf(inkFor(hex))

private fun linearOf(color: Color) = hexToLinear(String.format("#%06x", color.toArgb() and 0xFFFFFF))

private fun contrast(hex: String): Double {
    val (r, g, b) = hexToLinear(hex)
    val own = 0.2126 * r + 0.7152 * g + 0.0722 * b + 0.05
    val back = linearOf(if (Ui.light) Ui.bg else Ui.surface)[0] + 0.05
    return maxOf(own, back) / minOf(own, back)
}

/** El color elegido, aclarado u oscurecido hasta que se lea sobre el fondo. */
fun accentFor(hex: String): Color {
    val lab = hexToLab(hex)
    var color = hex
    while (contrast(color) < 4.6 && lab[0] < 0.97 && lab[0] > 0.1) {
        lab[0] += if (Ui.light) -0.02 else 0.02
        color = labToHex(lab)
    }
    return colorOf(color)
}

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val type = Typography(
    headlineLarge = style(34, 41, FontWeight.Bold),
    titleLarge = style(22, 28, FontWeight.Bold),
    titleMedium = style(17, 22, FontWeight.SemiBold),
    bodyLarge = style(17, 24),
    bodyMedium = style(15, 21),
    bodySmall = style(13, 18),
    labelLarge = style(15, 20, FontWeight.SemiBold),
    labelMedium = style(13, 18, FontWeight.Medium),
    labelSmall = style(11, 13, FontWeight.SemiBold),
)

@Composable
fun CromaTheme(accent: Color, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val reduce = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val base = if (Ui.light) lightColorScheme() else darkColorScheme()
    val scheme = base.copy(
        primary = accent,
        onPrimary = Ui.onAccent,
        background = Ui.bg,
        onBackground = Ui.text,
        surface = Ui.surface,
        onSurface = Ui.text,
        onSurfaceVariant = Ui.textSoft,
        surfaceVariant = Ui.surfaceHigh,
        surfaceContainerHighest = Ui.surfaceHigh,
        secondaryContainer = Ui.surfaceHigh,
        outline = Ui.outline,
    )
    MaterialTheme(colorScheme = scheme, typography = type) {
        CompositionLocalProvider(LocalReduceMotion provides reduce, content = content)
    }
}
