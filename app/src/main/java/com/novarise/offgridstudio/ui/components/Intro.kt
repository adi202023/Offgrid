package com.novarise.offgridstudio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novarise.offgridstudio.R
import com.novarise.offgridstudio.ui.theme.Display
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private val settle = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val pen = CubicBezierEasing(0.55f, 0f, 0.35f, 1f)

/**
 * The launch (~2.7 s): the register page drops from above the screen, spinning, and lands with a squash,
 * a thud and ink rings; its rules and red margin print on, the blue tick is written, the name rises letter
 * by letter, and the page zooms through the screen to reveal Home. Plays once per launch; a tap skips it; reduced motion skips it entirely.
 */
@Composable
fun IntroOverlay() {
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) return
    if (reducedMotion()) { done = true; return }

    val fall = remember { Animatable(0f) }    // page dropping from above the screen onto the desk (springs past 1)
    val ring = remember { Animatable(0f) }    // ink ring + shake on impact
    val fan = remember { Animatable(0f) }     // the sheets beneath spreading
    val rules = remember { Animatable(0f) }   // ruling printed left to right
    val margin = remember { Animatable(0f) }  // red double margin running down
    val tick = remember { Animatable(0f) }    // the tick being written
    val word = remember { Animatable(0f) }    // the name, letter by letter
    val leave = remember { Animatable(0f) }   // page zooms through the screen, revealing Home

    var skip by remember { mutableStateOf(false) }

    LaunchedEffect(skip) {
        if (skip) {
            leave.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
            done = true
            return@LaunchedEffect
        }
        coroutineScope {
            launch { delay(150); fall.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 110f)) }
            launch { delay(520); ring.animateTo(1f, tween(800, easing = LinearEasing)) }
            launch { delay(560); fan.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow)) }
            launch { delay(700); rules.animateTo(1f, tween(600, easing = settle)) }
            launch { delay(850); margin.animateTo(1f, tween(500, easing = settle)) }
            launch { delay(1200); tick.animateTo(1f, tween(650, easing = pen)) }
            launch { delay(1500); word.animateTo(1f, tween(800, easing = LinearEasing)) }
        }
        delay(550)
        leave.animateTo(1f, tween(600, easing = CubicBezierEasing(0.6f, 0f, 0.9f, 0.4f)))
        done = true
    }

    val l = leave.value
    val r = ring.value
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - l * l }
            .drawBehind {
                drawRect(Ink.paper)
                val c = Offset(size.width / 2, size.height * 0.44f)
                drawRect(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), Color.White.copy(alpha = 0.35f), Color.Transparent), center = c, radius = size.minDimension * 0.55f),
                )
                // two ink rings rolling out from where the page lands
                if (r > 0f && r < 1f) {
                    for (k in 0..1) {
                        val p = (r * 1.3f - k * 0.3f).coerceIn(0f, 1f)
                        if (p > 0f) drawCircle(
                            Ink.brand.copy(alpha = 0.35f * (1f - p)),
                            radius = size.minDimension * (0.25f + p * 0.75f), center = c,
                            style = Stroke((10f - 7f * p) * density),
                        )
                    }
                }
            }
            .pointerInput(Unit) { detectTapGestures { skip = true } },
        contentAlignment = Alignment.Center,
    ) {
        // the 3D field behind: register slips, rupee coins and ticked cards flying down a tunnel of ruled paper,
        // drawn into the page while the tick is written and the name rises
        PaperCosmos(
            Modifier.fillMaxSize().graphicsLayer {
                val z = 1f + 0.9f * l
                scaleX = z; scaleY = z
                alpha = 1f
            },
            pull = { (tick.value * 0.5f + word.value * 0.5f) },
            count = 40,
            warp = true,
            scale = 1.35f,
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                // a short thud when the page hits the desk
                val shake = if (r in 0f..0.35f) sin(r / 0.35f * PI.toFloat() * 4f) * (1f - r / 0.35f) else 0f
                translationY = shake * 7.dp.toPx()
            },
        ) {
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                val f = fall.value
                val tilt = 1f - f
                val a = (f * 3f).coerceIn(0f, 1f)
                Canvas(Modifier.size(220.dp).graphicsLayer { translationY = 26.dp.toPx() + tilt.coerceAtLeast(0f) * 40.dp.toPx() }) {
                    val w = size.width * (0.7f + tilt.coerceAtLeast(0f) * 0.6f)
                    drawOval(
                        Brush.radialGradient(
                            listOf(Ink.ink.copy(alpha = 0.25f * f.coerceIn(0f, 1f) * (1f - l)), Color.Transparent),
                            center = center, radius = w / 2,
                        ),
                        topLeft = Offset(center.x - w / 2, center.y - w * 0.16f), size = Size(w, w * 0.32f),
                    )
                }
                Sheet(-11f, -8f, 0.42f, fan.value, f, l)
                Sheet(9f, 6f, 0.65f, fan.value, f, l)
                Box(
                    Modifier
                        .size(184.dp)
                        .graphicsLayer {
                            cameraDistance = 9f * density
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            rotationX = 60f * tilt
                            rotationY = -30f * tilt
                            rotationZ = -35f * tilt
                            translationY = -460.dp.toPx() * tilt
                            // squash on landing (tilt < 0 while the spring overshoots), then zoom through on exit
                            val squash = (-tilt).coerceAtLeast(0f)
                            val zoom = 1f + 5f * l * l
                            scaleX = (0.7f + 0.3f * f.coerceAtMost(1f) + squash * 0.6f) * zoom
                            scaleY = (0.7f + 0.3f * f.coerceAtMost(1f) - squash * 0.6f) * zoom
                            alpha = a * (1f - l)
                        }
                        .clip(RoundedCornerShape(36.dp)),
                ) {
                    RegisterPage(rules.value, margin.value, tick.value, glare = tilt.coerceAtLeast(0f))
                }
            }
            Spacer(Modifier.height(30.dp))
            val name = stringResource(R.string.app_name)
            val wv = word.value
            Row {
                name.forEachIndexed { i, ch ->
                    val p = ((wv * (name.length + 4) - i) / 4f).coerceIn(0f, 1f)
                    val e = settle.transform(p)
                    Text(
                        ch.toString(),
                        fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.3).sp,
                        color = if (p < 1f) Ink.brand else Ink.ink,
                        modifier = Modifier.graphicsLayer {
                            alpha = e * (1f - l)
                            translationY = (1f - e) * 22.dp.toPx() - l * 30.dp.toPx()
                            rotationX = (1f - e) * 80f
                            cameraDistance = 12f * density
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Sheet(turn: Float, shift: Float, shade: Float, fan: Float, fall: Float, leave: Float) {
    Box(
        Modifier
            .size(184.dp)
            .graphicsLayer {
                cameraDistance = 9f * density
                transformOrigin = TransformOrigin(0.5f, 1f)
                val tilt = 1f - fall
                rotationX = 60f * tilt
                rotationY = -30f * tilt
                rotationZ = turn * fan - 35f * tilt
                translationX = shift.dp.toPx() * fan
                translationY = -460.dp.toPx() * tilt + 4.dp.toPx() * fan + 40.dp.toPx() * leave
                scaleX = 0.7f + 0.3f * fall.coerceAtMost(1f)
                scaleY = scaleX
                alpha = (fall.coerceIn(0f, 1f) * shade) * (1f - leave) * (1f - leave)
            }
            .clip(RoundedCornerShape(36.dp))
            .drawBehind { drawRect(Ink.card); drawRect(Ink.line.copy(alpha = 0.5f), style = Stroke(2f)) },
    )
}

/** The icon, drawn live: lines at the same places as ic_launcher_background / ic_launcher_foreground. */
@Composable
private fun RegisterPage(rules: Float, margin: Float, tick: Float, glare: Float) {
    val path = remember { Path() }
    val part = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / 108f
        drawRect(Ink.paper)
        // ruling, printed one line after another
        listOf(35f, 49f, 63f, 77f).forEachIndexed { i, y ->
            val p = ((rules * 1.6f) - i * 0.2f).coerceIn(0f, 1f)
            if (p > 0f) drawRect(Ink.rule, Offset(0f, y * u), Size(size.width * p, 1.4f * u))
        }
        // the red double margin, top to bottom
        listOf(32f, 36f).forEachIndexed { i, x ->
            val p = (margin * 1.25f - i * 0.25f).coerceIn(0f, 1f)
            if (p > 0f) drawRect(Ink.margin, Offset(x * u, 0f), Size(1.6f * u, size.height * p))
        }
        // the tick, written with the pen
        if (tick > 0f) {
            path.reset()
            path.moveTo(45f * u, 56f * u)
            path.quadraticBezierTo(50f * u, 59f * u, 55f * u, 68f * u)
            path.quadraticBezierTo(63f * u, 49f * u, 76f * u, 37f * u)
            measure.setPath(path, false)
            part.reset()
            val len = measure.length * tick
            measure.getSegment(0f, len, part, true)
            drawPath(part, Ink.brand, style = Stroke(7.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // a bead of ink at the nib while it moves
            if (tick < 1f) {
                val tip = measure.getPosition(len)
                drawCircle(Ink.brandDeep, radius = 4.6f * u, center = tip)
            }
        }
        // light sliding off the page as it lies down
        if (glare > 0.01f) {
            drawRoundRect(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.55f * glare), Color.Transparent),
                    start = Offset(0f, 0f), end = Offset(size.width, size.height),
                ),
                cornerRadius = CornerRadius(0f),
            )
        }
    }
}
