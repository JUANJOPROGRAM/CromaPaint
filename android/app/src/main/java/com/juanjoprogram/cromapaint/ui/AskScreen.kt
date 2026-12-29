// Asistente de color: el botón flotante y su conversación, los dos de cristal.
package com.juanjoprogram.cromapaint.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.juanjoprogram.cromapaint.ASK_LIMIT
import com.juanjoprogram.cromapaint.AppViewModel
import com.juanjoprogram.cromapaint.AskTurn
import com.juanjoprogram.cromapaint.ColorBook
import com.juanjoprogram.cromapaint.core.AskMix
import com.juanjoprogram.cromapaint.core.Passage
import com.juanjoprogram.cromapaint.core.ColorWords
import com.juanjoprogram.cromapaint.core.readPassages
import com.juanjoprogram.cromapaint.ui.glass.GlassBackdrop
import com.juanjoprogram.cromapaint.ui.glass.glassSource
import com.juanjoprogram.cromapaint.ui.glass.liquidGlass
import com.juanjoprogram.cromapaint.ui.glass.rememberGlassBackdrop
import kotlin.math.roundToInt

private val PRIMARIES = listOf("amarillo", "rojo", "azul")
private val Glide = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val ASK_ORB = 58.dp

/** Un bocadillo con los tres primarios como puntos. */
@Composable
fun AskOrb(vm: AppViewModel, backdrop: GlassBackdrop, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier.size(ASK_ORB).testTag("preguntar")
            .graphicsLayer {
                scaleX = if (pressed) 0.92f else 1f
                scaleY = scaleX
            }
            .liquidGlass(backdrop, cornerRadius = ASK_ORB / 2, behind = Ui.bg)
            .border(1.dp, Ui.line, CircleShape)
            .clickable(source, indication = null, role = Role.Button) { vm.asking = true }
            .semantics { contentDescription = "Preguntar sobre color" },
        Alignment.Center,
    ) {
        Icon(Icons.Chat, null, Modifier.size(34.dp), Ui.onGlass)
        Row(Modifier.padding(bottom = 3.dp), Arrangement.spacedBy(2.5.dp)) {
            PRIMARIES.forEach { Box(Modifier.size(5.5.dp).background(colorOf(vm.book[it].hex), CircleShape)) }
        }
    }
}

/** La conversación: hoja en el móvil; en ancho, una ventana en la esquina que deja seguir usando la app. */
@Composable
fun AskPanel(vm: AppViewModel, backdrop: GlassBackdrop) {
    val reduce = LocalReduceMotion.current
    val wide = LocalWide.current
    val none = remember { MutableInteractionSource() }
    val corner = TransformOrigin(0.92f, 1f)
    if (!wide) {
        AnimatedVisibility(vm.asking, enter = if (reduce) EnterTransition.None else fadeIn(tween(220)), exit = if (reduce) ExitTransition.None else fadeOut(tween(170))) {
            Box(Modifier.fillMaxSize().background(Ui.scrim).clickable(none, indication = null, onClickLabel = "Cerrar") { vm.asking = false })
        }
    }
    AnimatedVisibility(
        vm.asking, Modifier.fillMaxSize(),
        enter = if (reduce) EnterTransition.None else fadeIn(tween(200)) + scaleIn(tween(420, easing = Glide), 0.9f, corner),
        exit = if (reduce) ExitTransition.None else fadeOut(tween(170)) + scaleOut(tween(170), 0.92f, corner),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(), if (wide) Alignment.BottomEnd else Alignment.BottomCenter) {
            val margin = if (wide) 24.dp else 8.dp
            val height = (maxHeight - margin * 2).coerceAtMost(if (wide) 680.dp else 720.dp)
            val shape = RoundedCornerShape(34.dp)
            Column(
                Modifier.padding(margin).widthIn(max = if (wide) 408.dp else 520.dp).fillMaxWidth().height(height)
                    .testTag("asistente")
                    .liquidGlass(backdrop, cornerRadius = 34.dp, behind = Ui.bg, clarity = 14f)
                    .border(1.dp, Ui.line, shape)
                    // Los toques no pasan a lo de detrás. Con clickable, el lector de pantalla leería todo como un solo bloque.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = "Pregunta de color" },
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Heading("Pregunta de color", Modifier.weight(1f))
                    if (vm.assistant.turns.isNotEmpty()) IconButton48(Icons.Write, "Empezar otra conversación", vm.assistant::restart)
                    IconButton48(Icons.Close, "Cerrar", { vm.asking = false })
                }
                Talk(vm, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Talk(vm: AppViewModel, modifier: Modifier) {
    val assistant = vm.assistant
    val scroll = rememberScrollState()
    val words = remember(vm.book) { ColorWords(vm.book.choices.map { it.name to it.hex }) }
    // El campo de texto es cristal de verdad: la conversación pasa por debajo.
    val page = rememberGlassBackdrop()
    var foot by remember { mutableIntStateOf(0) }
    val last = assistant.turns.lastOrNull()
    // Se acompaña al texto que llega sin perder de vista la pregunta: la respuesta se lee desde el principio.
    var top by remember { mutableIntStateOf(0) }
    val margin = with(LocalDensity.current) { 10.dp.roundToPx() }
    LaunchedEffect(last, top, scroll.maxValue) {
        val goal = minOf(scroll.maxValue, top - margin).coerceAtLeast(0)
        if (last != null && goal > scroll.value && !scroll.isScrollInProgress) scroll.scrollTo(goal)
    }
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxSize().glassSource(page).fadeEnd(foot).verticalScroll(scroll).padding(horizontal = 22.dp).padding(top = 10.dp),
            Arrangement.spacedBy(18.dp),
        ) {
            if (assistant.turns.isEmpty()) Hello(vm)
            assistant.turns.forEach { turn ->
                Column(
                    Modifier.fillMaxWidth().then(if (turn === last) Modifier.onPlaced { top = it.positionInParent().y.roundToInt() } else Modifier),
                    Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        turn.question,
                        Modifier.align(Alignment.End).padding(start = 48.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp, 22.dp, 7.dp, 22.dp))
                            .padding(horizontal = 17.dp, vertical = 10.dp),
                        color = Ui.onAccent, style = MaterialTheme.typography.bodyLarge,
                    )
                    Reply(vm, turn, words)
                }
            }
            Spacer(Modifier.height(with(LocalDensity.current) { foot.toDp() }))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { foot = it.height }.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
        ) {
            Composer(vm, page)
            Text(
                "Responde una IA de Cloudflare y puede equivocarse. No escribas datos personales.",
                Modifier.padding(horizontal = 16.dp), color = Ui.onGlassSoft, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            )
        }
    }
}

/** El texto se funde antes de llegar al aviso de abajo. */
private fun Modifier.fadeEnd(foot: Int): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val from = (size.height - foot * 0.62f) / size.height
    drawRect(Brush.verticalGradient(0f to Color.Black, from to Color.Black, (from + 1f) / 2 to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable
private fun Composer(vm: AppViewModel, page: GlassBackdrop) {
    val assistant = vm.assistant
    val keyboard = LocalSoftwareKeyboardController.current
    val accent = MaterialTheme.colorScheme.primary
    val send = {
        val text = assistant.draft
        if (text.isNotBlank() && !assistant.busy) {
            assistant.draft = ""
            keyboard?.hide()
            assistant.ask(text)
        }
    }
    Row(
        Modifier.fillMaxWidth().liquidGlass(page, cornerRadius = 30.dp, behind = Ui.sheet.copy(alpha = 1f), clarity = 42f)
            .border(1.dp, Ui.line, RoundedCornerShape(30.dp)).padding(6.dp),
        Arrangement.spacedBy(6.dp), Alignment.Bottom,
    ) {
        BasicTextField(
            assistant.draft, { assistant.draft = it.take(ASK_LIMIT) },
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("pregunta").semantics { contentDescription = "Tu pregunta sobre color" },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ui.onGlass),
            cursorBrush = SolidColor(accent), maxLines = 5,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            decorationBox = { field ->
                Box(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp), Alignment.CenterStart) {
                    if (assistant.draft.isEmpty()) Text("Pregunta sobre color", Modifier.clearAndSetSemantics {}, color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyLarge)
                    field()
                }
            },
        )
        val on = assistant.busy || assistant.draft.isNotBlank()
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(if (on) accent else Ui.fill).testTag("enviar")
                .clickable(enabled = on, role = Role.Button) { if (assistant.busy) assistant.stop() else send() }
                .semantics { contentDescription = if (assistant.busy) "Parar la respuesta" else "Enviar" },
            Alignment.Center,
        ) {
            if (assistant.busy) Box(Modifier.size(13.dp).background(Ui.onAccent, RoundedCornerShape(3.dp)))
            else Icon(Icons.Up, null, Modifier.size(24.dp), if (on) Ui.onAccent else Ui.onGlassSoft)
        }
    }
}

@Composable
private fun Hello(vm: AppViewModel) {
    val color = vm.book.content.wheel[vm.selected].name.lowercase()
    val ideas = when {
        vm.lessonId.isNotEmpty() || vm.tab == 3 -> listOf("¿Qué es la saturación?", "¿Qué transmite el rojo?", "¿Por qué hay colores fríos y cálidos?")
        vm.tab == 0 -> listOf("¿Qué colores combinan con el $color?", "¿Qué es un color complementario?", "¿Cuáles son los colores cálidos?")
        vm.tab == 1 -> listOf("¿Cómo hago marrón?", "¿Cómo oscurezco un color sin ensuciarlo?", "¿Por qué mi mezcla sale apagada?")
        else -> listOf("¿Cómo pinto una sombra?", "¿Por qué parte del cuadro empiezo?", "¿Cómo hago un tono de piel?")
    }
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        Trio(vm.book)
        Text(
            "¿Qué quieres saber del color?", Modifier.padding(top = 20.dp).semantics { heading() }, color = Ui.text,
            style = TextStyle(fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold),
        )
        Body("Mezclas, sombras, combinaciones… Pregunta como te salga.", Modifier.padding(top = 6.dp), color = Ui.onGlassSoft)
        Column(Modifier.padding(top = 22.dp), Arrangement.spacedBy(8.dp)) {
            ideas.forEachIndexed { i, idea ->
                Row(
                    Modifier.fillMaxWidth().enter(i + 1, vm.asking).clip(RoundedCornerShape(26.dp)).background(Ui.fill)
                        .clickable(role = Role.Button) { vm.assistant.ask(idea) }.heightIn(min = 52.dp).padding(start = 18.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                ) {
                    Body(idea, Modifier.weight(1f))
                    Icon(Icons.Next, null, Modifier.size(18.dp), Ui.onGlassSoft)
                }
            }
        }
        Text(
            "Solo se envía lo que escribes. Tus fotos y cuadros no salen de aquí.", Modifier.padding(top = 18.dp),
            color = Ui.onGlassSoft, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Los tres primarios cruzándose. Donde se pisan sale la mezcla de verdad. */
@Composable
private fun Trio(book: ColorBook) {
    val (yellow, red, blue) = PRIMARIES.map { colorOf(book[it].hex) }
    val orange = remember(book) { colorOf(book.mixOf(listOf("amarillo" to 1, "rojo" to 1))) }
    val violet = remember(book) { colorOf(book.mixOf(listOf("rojo" to 1, "azul" to 1))) }
    Canvas(Modifier.size(116.dp, 48.dp).clearAndSetSemantics {}) {
        val r = size.height / 2
        val at = listOf(Offset(r, r), Offset(size.width / 2, r), Offset(size.width - r, r))
        drawCircle(yellow, r, at[0])
        drawCircle(blue, r, at[2])
        drawCircle(red, r, at[1])
        clipPath(Path().apply { addOval(Rect(at[1], r)) }) {
            drawCircle(orange, r, at[0])
            drawCircle(violet, r, at[2])
        }
    }
}

/** Mientras piensa, los tres primarios se juntan y sale su mezcla. */
@Composable
private fun Thinking(book: ColorBook) {
    val colors = PRIMARIES.map { colorOf(book[it].hex) }
    val blend = remember(book) { colorOf(book.mixOf(PRIMARIES.map { it to 1 })) }
    val time = if (LocalReduceMotion.current) null else
        rememberInfiniteTransition(label = "pensando").animateFloat(0f, 1f, infiniteRepeatable(tween(1700, easing = LinearEasing)), label = "mezcla")
    Row(
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(60.dp, 24.dp)) {
            val t = time?.value ?: 0f
            fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            val apart = 1f - ease((t - 0.12f) / 0.36f) + ease((t - 0.66f) / 0.34f)
            val r = 9.dp.toPx()
            colors.forEachIndexed { i, color -> drawCircle(color, r, Offset(center.x + (i - 1) * 20.dp.toPx() * apart, center.y)) }
            val show = ease((t - 0.40f) / 0.10f) * (1f - ease((t - 0.64f) / 0.10f))
            if (show > 0f) drawCircle(blend, r * (0.6f + 0.7f * show), center, alpha = show)
        }
        Text("Pensando", color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Reply(vm: AppViewModel, turn: AskTurn, words: ColorWords) {
    turn.problem?.let { problem ->
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Ui.fill).padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("problema").semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Warn, null, Modifier.size(24.dp), Ui.text)
                Body(problem.text, Modifier.weight(1f))
            }
            if (problem.again) PillButton("Reintentar", { vm.assistant.retry(turn) })
        }
        return
    }
    turn.mix?.let { MixCard(vm, it) }
    // El texto llega a golpes; se enseña a ritmo constante para que se lea fluido.
    val reduce = LocalReduceMotion.current
    var shown by remember(turn) { mutableIntStateOf(if (turn.busy) 0 else turn.text.length) }
    LaunchedEffect(turn, turn.text) {
        if (reduce) shown = turn.text.length
        while (shown < turn.text.length) withFrameNanos {
            shown = (shown + maxOf(2, (turn.text.length - shown + 15) / 16)).coerceAtMost(turn.text.length)
        }
    }
    when {
        turn.text.isNotEmpty() -> {
            val blocks = remember(turn.text, shown) { readPassages(turn.text.take(shown)) }
            val done = !turn.busy && shown >= turn.text.length
            Column(
                Modifier.fillMaxWidth().testTag("respuesta").then(if (done) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
                Arrangement.spacedBy(10.dp),
            ) { blocks.forEachIndexed { i, block -> Piece(block, i == 0, words) } }
        }
        turn.busy -> Thinking(vm.book)
        turn.stopped -> Soft("Respuesta parada.")
    }
}

@Composable
private fun Piece(block: Passage, first: Boolean, words: ColorWords) {
    when (block) {
        is Passage.Title -> Text(
            block.text, Modifier.padding(top = if (first) 0.dp else 8.dp).semantics { heading() },
            color = Ui.text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        is Passage.Paragraph -> Colored(block.text, words)
        is Passage.Items -> Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            block.rows.forEachIndexed { i, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (block.ordered) {
                        Text("${i + 1}.", Modifier.widthIn(min = 18.dp), color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    } else {
                        Box(Modifier.padding(start = 4.dp, top = 9.dp, end = 2.dp).size(6.dp).background(Ui.onGlassSoft, CircleShape))
                    }
                    Colored(row, words, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Texto con **negrita** y una muestra delante de cada color que se nombra. */
@Composable
private fun Colored(text: String, words: ColorWords, modifier: Modifier = Modifier) {
    val (string, colors) = remember(text) { colored(text, words) }
    val dots = colors.associate { hex ->
        hex to InlineTextContent(Placeholder(0.95.em, 0.75.em, PlaceholderVerticalAlign.TextCenter)) {
            Box(Modifier.fillMaxSize().padding(end = 4.dp), Alignment.CenterStart) { Dot(hex, 11.dp) }
        }
    }
    Text(string, modifier, color = Ui.text, style = MaterialTheme.typography.bodyLarge, inlineContent = dots)
}

private fun colored(text: String, words: ColorWords): Pair<AnnotatedString, Set<String>> {
    val used = LinkedHashSet<String>()
    val string = buildAnnotatedString {
        text.split("**").forEachIndexed { i, part ->
            val put = {
                var from = 0
                for ((at, hex) in words.find(part)) {
                    append(part.substring(from, at))
                    appendInlineContent(hex, " ")
                    append('\u2060') // La muestra no se separa de su palabra al saltar de línea.
                    used += hex
                    from = at
                }
                append(part.substring(from))
            }
            if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { put() } else put()
        }
    }
    return string to used
}

private fun parts(n: Int) = if (n == 1) "1 parte" else "$n partes"

/** La mezcla, calculada con el mismo motor que Mezclar. */
@Composable
private fun MixCard(vm: AppViewModel, mix: AskMix) {
    val known = remember(mix) { mix.items.filter { (id, _) -> vm.book.choices.any { it.id == id } } }
    if (known.size < 2) return
    val ring = Ui.surfaceHigh
    val wide = LocalWide.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ui.fill).padding(12.dp), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().height(76.dp).clearAndSetSemantics {}) {
            Row(Modifier.fillMaxSize().padding(end = 50.dp).clip(ControlShape)) {
                known.forEach { (id, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(colorOf(vm.book[id].hex))) }
            }
            Box(Modifier.align(Alignment.CenterEnd).size(76.dp).background(ring, CircleShape).padding(5.dp).background(colorOf(mix.hex), CircleShape))
        }
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text((mix.title ?: mix.name).replaceFirstChar { it.uppercase() }, color = Ui.text, style = MaterialTheme.typography.titleMedium)
            Text(
                known.joinToString(" + ") { (id, n) -> "${parts(n)} de ${vm.book[id].name.lowercase()}" },
                color = Ui.onGlassSoft, style = MaterialTheme.typography.bodyMedium,
            )
        }
        PillButton("Abrir en Mezclar", { if (!wide) vm.asking = false; vm.openMix(known) }, Modifier.fillMaxWidth())
    }
}
