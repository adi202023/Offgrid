package com.novarise.offgridstudio.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novarise.offgridstudio.ui.theme.Handwriting
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.delay

/** An ease that overshoots a little and settles, like a page set down on a table. */
val Settle = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1.08f)
/** A plain ease-out for lines that are drawn by hand. */
val PenEase = CubicBezierEasing(0.33f, 0f, 0.12f, 1f)

/** True when the person has turned animations off in Android's settings. */
@Composable
fun reducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
            .getOrDefault(1f) == 0f
    }
}

/** Fraction of a segment [start, end] (ms) on a running clock, eased. */
fun seg(clock: Float, start: Float, end: Float, easing: androidx.compose.animation.core.Easing = PenEase): Float =
    easing.transform(((clock - start) / (end - start)).coerceIn(0f, 1f))

/**
 * A register page behind its content: blue rules drawn across and the red double margin
 * drawn down, each by [rules] and [margin] (0..1).
 */
fun Modifier.ruledPaper(rules: Float = 1f, margin: Float = 1f, gap: Dp = 34.dp, marginAt: Dp = 22.dp, top: Dp = 0.dp): Modifier = drawBehind {
    val g = gap.toPx()
    var y = top.toPx() + g
    var i = 0
    while (y < size.height) {
        // each rule starts a little after the one above it
        val p = ((rules * 1.6f) - i * 0.08f).coerceIn(0f, 1f)
        if (p > 0f) drawLine(Ink.rule, Offset(0f, y), Offset(size.width * p, y), 1.dp.toPx())
        y += g; i++
    }
    val x = marginAt.toPx()
    val h = size.height * margin
    drawLine(Ink.margin.copy(alpha = 0.85f), Offset(x, 0f), Offset(x, h), 1.4.dp.toPx())
    drawLine(Ink.margin.copy(alpha = 0.85f), Offset(x + 3.5.dp.toPx(), 0f), Offset(x + 3.5.dp.toPx(), h), 1.4.dp.toPx())
}

/** Two short ink lines under a total, the way a bahi-khata closes a column. */
fun Modifier.doubleUnderline(color: Color = Ink.ink, progress: Float = 1f): Modifier = drawBehind {
    val w = size.width * progress
    val y = size.height + 1.dp.toPx()
    drawLine(color, Offset(size.width - w, y), Offset(size.width, y), 1.2.dp.toPx())
    drawLine(color, Offset(size.width - w, y + 3.dp.toPx()), Offset(size.width, y + 3.dp.toPx()), 1.2.dp.toPx())
}

/**
 * Writes [lines] one at a time in the person's hand on ruled lines, the pen following the
 * last letter; holds each, lifts it away and writes the next. [rule] (0..1) draws the
 * lines in. Still, showing the first line, when motion is off.
 */
@Composable
fun HandwrittenCycle(
    lines: List<String>, modifier: Modifier = Modifier, start: Boolean = true, rule: Float = 1f,
    style: TextStyle = Handwriting, color: Color = Ink.brand,
) {
    val still = reducedMotion()
    var index by remember { mutableIntStateOf(0) }
    var shown by remember { mutableIntStateOf(if (still) lines[0].length else 0) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val lift = remember { Animatable(0f) }
    LaunchedEffect(start) {
        if (!start || still) return@LaunchedEffect
        while (true) {
            val line = lines[index]
            lift.snapTo(0f)
            for (n in 1..line.length) {
                shown = n
                // a pen is quicker inside a word and pauses at the spaces
                delay(if (line[n - 1] == ' ') 90 else 42)
            }
            delay(2400)
            lift.animateTo(1f, tween(340, easing = LinearEasing))
            shown = 0
            index = (index + 1) % lines.size
            delay(180)
        }
    }
    val t = rememberInfiniteTransition(label = "pen")
    val blink by t.animateFloat(1f, 0.15f, infiniteRepeatable(tween(480), RepeatMode.Reverse), label = "blink")
    val text = lines[index].take(shown)
    Box(
        modifier.fillMaxWidth().drawBehind {
            val l = layout ?: return@drawBehind
            val step = style.lineHeight.toPx()
            val first = l.getLineBaseline(0) + 6.dp.toPx()
            for (i in 0 until 2) {
                val p = ((rule * 1.4f) - i * 0.4f).coerceIn(0f, 1f)
                val y = first + i * step
                if (p > 0f) drawLine(Ink.rule, Offset(-6.dp.toPx(), y), Offset(-6.dp.toPx() + (size.width + 6.dp.toPx()) * p, y), 1.2.dp.toPx())
            }
        },
    ) {
        Text(
            com.novarise.offgridstudio.i18n.digits(text), style = style, color = color, minLines = 2, maxLines = 2, onTextLayout = { layout = it },
            modifier = Modifier
                .graphicsLayer { alpha = 1f - lift.value; translationY = -lift.value * 8.dp.toPx() }
                .drawWithContent {
                    drawContent()
                    val l = layout
                    if (!still && start && l != null && shown <= l.layoutInput.text.length) {
                        val c = l.getCursorRect(shown.coerceAtMost(l.layoutInput.text.length))
                        // the nib, leaning like a held pen
                        val x = c.left + 3.dp.toPx()
                        drawLine(color.copy(alpha = blink), Offset(x + 4.dp.toPx(), c.top + 4.dp.toPx()), Offset(x, c.bottom - 6.dp.toPx()), 2.4.dp.toPx(), StrokeCap.Round)
                    }
                },
        )
    }
}

/** A check box whose tick is drawn with a pen stroke when it turns on. */
@Composable
fun PenTick(checked: Boolean, modifier: Modifier = Modifier, side: Dp = 26.dp, color: Color = Ink.green) {
    val p by animateFloatAsState(if (checked) 1f else 0f, if (checked) tween(340, easing = PenEase) else tween(160), label = "tick")
    val box by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "box")
    Canvas(modifier.size(side).graphicsLayer { val s = 1f + 0.08f * (box - p).coerceAtLeast(0f); scaleX = s; scaleY = s }) {
        val r = 5.dp.toPx()
        drawRoundRect(
            if (checked) color else Ink.faint, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
            style = Stroke(1.6.dp.toPx()),
        )
        if (p > 0f) {
            val path = Path().apply {
                moveTo(size.width * 0.22f, size.height * 0.55f)
                lineTo(size.width * 0.43f, size.height * 0.74f)
                lineTo(size.width * 0.84f, size.height * 0.16f)
            }
            val m = PathMeasure().apply { setPath(path, false) }
            val part = Path()
            m.getSegment(0f, m.length * p, part, true)
            drawPath(part, color, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** A rubber stamp that comes down hard once, tilted as a hand-held stamp is. */
@Composable
fun Stamp(text: String, modifier: Modifier = Modifier, color: Color = Ink.green, tilt: Float = -7f, play: Boolean = true) {
    val still = reducedMotion()
    val down = remember { Animatable(if (still || !play) 1f else 0f) }
    LaunchedEffect(play) { if (play && !still) { down.snapTo(0f); down.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f)) } }
    Box(
        modifier
            .graphicsLayer {
                rotationZ = tilt
                val s = 1.7f - 0.7f * down.value
                scaleX = s; scaleY = s
                alpha = down.value.coerceIn(0f, 1f)
            }
            .border(2.dp, color.copy(alpha = 0.85f), RoundedCornerShape(5.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(com.novarise.offgridstudio.i18n.tr(text), style = MaterialTheme.typography.labelLarge, color = color.copy(alpha = 0.9f))
    }
}

/** A thin rule line, as printed in a register. */
@Composable
fun Rule(modifier: Modifier = Modifier, color: Color = Ink.rule) {
    Canvas(modifier.fillMaxWidth().height(1.dp)) { drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), size.height) }
}

/* ---- the app's name travels from its line on the home page to the top of its page ---- */

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
val LocalRouteScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Marks this element as the same thing on two pages, so it moves between them. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedThing(key: String): Modifier {
    val shared = LocalShared.current ?: return this
    val route = LocalRouteScope.current ?: return this
    if (reducedMotion()) return this
    return with(shared) {
        this@sharedThing.sharedBounds(
            rememberSharedContentState(key), route,
            boundsTransform = { _, _ -> spring(dampingRatio = 0.86f, stiffness = 340f) },
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(),
        )
    }
}

/** Remembers whether the opening of the home page has already played in this run of the app. */
object Opening { var played = false }

@Suppress("unused")
private val keepImports = mutableStateOf(0)
