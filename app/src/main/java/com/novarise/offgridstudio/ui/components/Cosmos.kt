package com.novarise.offgridstudio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.novarise.offgridstudio.ui.theme.Ink
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** One floating thing: a ruled register slip, a ₹ coin or a ticked card. */
private class Bit(
    val kind: Int, val r: Float, val a0: Float, val spin: Float, val z0: Float,
    val rx: Float, val ry: Float, val rz: Float, val w: Float, val size: Float,
)

private val Gold = Color(0xFFD9A441)
private val GoldDeep = Color(0xFF9A6A12)

private const val NEAR = 0.55f
private const val DEPTH = 10f
private const val FAR = NEAR + DEPTH

/**
 * A 3D field drawn by hand on a Canvas: you travel down a tunnel of ruled register paper (blue rules flowing
 * past on the floor and ceiling, red margin rails running to the vanishing point) while slips of paper, rupee
 * coins and ticked cards spiral towards you, turning in 3D, lit from the top left and fading into the fog.
 * [pull] (0..1) draws everything into the centre: scattered paper becoming one app.
 * [strength] scales every alpha, so a screen can use it as a quiet backdrop.
 * Time is read only while drawing, so it never recomposes. Reduced motion freezes it.
 */
@Composable
fun PaperCosmos(
    modifier: Modifier = Modifier,
    pull: () -> Float = { 0f },
    strength: Float = 1f,
    count: Int = 26,
    tunnel: Boolean = true,
    centerY: Float = 0.44f,
    warp: Boolean = false,
    scale: Float = 1f,
) {
    val still = reducedMotion()
    val time = remember { mutableFloatStateOf(0f) }
    if (!still) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time.floatValue = (it - start) / 1_000_000_000f }
    }
    val bits = remember(count) {
        val rnd = Random(11)
        List(count) { i ->
            Bit(
                kind = i % 3,
                r = 0.85f + rnd.nextFloat() * 1.5f,
                a0 = rnd.nextFloat() * 6.283f,
                spin = (0.12f + rnd.nextFloat() * 0.22f) * (if (i % 2 == 0) 1f else -1f),
                z0 = i * DEPTH / count + rnd.nextFloat() * 0.3f,
                rx = rnd.nextFloat() * 6.283f, ry = rnd.nextFloat() * 6.283f, rz = rnd.nextFloat() * 6.283f,
                w = 0.35f + rnd.nextFloat() * 0.7f,
                size = 0.8f + rnd.nextFloat() * 0.45f,
            )
        }
    }
    val path = remember { Path() }
    val order = remember(count) { IntArray(count) }
    val zs = remember(count) { FloatArray(count) }

    Canvas(modifier) {
        val t = if (still) 6f else time.floatValue
        // travel: with warp, a rush down the tunnel for the first second or so, easing to a drift
        val go = if (warp && !still) t * 0.5f + 4.2f * (1f - kotlin.math.exp(-1.7f * t)) else t * 0.5f
        val p = pull().coerceIn(0f, 1f)
        val cx = size.width / 2
        val cy = size.height * centerY
        val f = size.minDimension * 0.82f
        val k = strength

        fun fog(z: Float) = ((FAR - z) / 3.2f).coerceIn(0f, 1f) * ((z - NEAR) / 0.6f).coerceIn(0f, 1f)

        // ---- the tunnel of ruled paper ----
        if (tunnel) {
            val gap = 0.8f
            val lines = 14
            val span = gap * lines
            for (i in 0 until lines) {
                val z = NEAR + ((i * gap - go * 1.4f) % span + span) % span
                val a = fog(z) * k * (1f - 0.6f * p)
                if (a <= 0.01f) continue
                val sw = (2.4f / z).coerceIn(0.4f, 3f) * density
                val floor = cy + f * 1.6f / z
                val ceil = cy - f * 1.9f / z
                if (floor < size.height + 4) drawLine(Ink.rule.copy(alpha = 0.9f * a), Offset(0f, floor), Offset(size.width, floor), sw)
                if (ceil > -4) drawLine(Ink.rule.copy(alpha = 0.45f * a), Offset(0f, ceil), Offset(size.width, ceil), sw)
            }
            // red double margin rails on the floor, and faint blue ones on the ceiling, meeting at the vanishing point
            for ((x, y, c) in listOf(Triple(-1.05f, 1.6f, Ink.margin), Triple(-1.17f, 1.6f, Ink.margin), Triple(1.1f, -1.9f, Ink.rule))) {
                val s = Offset(cx + f * x / NEAR, cy + f * y / NEAR)
                val e = Offset(cx + f * x / FAR, cy + f * y / FAR)
                drawLine(
                    Brush.linearGradient(listOf(c.copy(alpha = 0.55f * k * (1f - 0.6f * p)), Color.Transparent), start = s, end = e),
                    s, e, strokeWidth = 1.6f * density,
                )
            }
        }

        // ---- the floating things, far ones first ----
        for (i in bits.indices) {
            val b = bits[i]
            val z = NEAR + ((b.z0 - go) % DEPTH + DEPTH) % DEPTH
            zs[i] = z + (3.0f - z) * p
            order[i] = i
        }
        for (i in 1 until order.size) {             // insertion sort by depth, far first; no allocation per frame
            val v = order[i]; var j = i - 1
            while (j >= 0 && zs[order[j]] < zs[v]) { order[j + 1] = order[j]; j-- }
            order[j + 1] = v
        }
        for (idx in order) drawBit(bits[idx], zs[idx], t, p, cx, cy, f, k, scale, path, ::fog)
    }
}

private fun DrawScope.drawBit(
    b: Bit, z: Float, t: Float, p: Float, cx: Float, cy: Float, f: Float, k: Float, scale: Float, path: Path, fog: (Float) -> Float,
) {
    val a = b.a0 + t * b.spin
    val ring = b.r + (1.4f + 0.25f * (b.r - 0.85f) - b.r) * p            // drawn into an orbit around the page
    val wx = ring * cos(a)
    val wy = ring * sin(a) * 0.82f
    val alpha = fog(z) * k * (1f - 0.5f * p * p)
    if (alpha <= 0.02f) return
    val s = b.size * scale * (1f - 0.35f * p)

    val ax = b.rx + t * b.w; val ay = b.ry + t * b.w * 0.7f; val az = b.rz + t * b.w * 0.3f
    val sx = sin(ax); val cxr = cos(ax); val sy = sin(ay); val cyr = cos(ay); val sz = sin(az); val czr = cos(az)

    // local (lx, ly) on the flat thing -> screen
    fun pt(lx: Float, ly: Float): Offset {
        val x1 = (lx * czr - ly * sz) * s
        val y1 = (lx * sz + ly * czr) * s
        val y2 = y1 * cxr
        val z2 = y1 * sx
        val x3 = x1 * cyr + z2 * sy
        val z3 = -x1 * sy + z2 * cyr
        val zz = (z + z3).coerceAtLeast(0.2f)
        return Offset(cx + f * (wx + x3) / zz, cy + f * (wy + y2) / zz)
    }
    // its normal, for light and for which side faces us
    val nx = cxr * sy; val ny = -sx; val nz = cxr * cyr
    val front = nz < 0f
    val light = abs(nx * -0.42f + ny * -0.55f + nz * -0.72f).coerceIn(0f, 1f)
    val unit = f * s / z                          // pixels per local unit, for stroke widths

    fun quad(w: Float, h: Float) {
        path.reset()
        val p0 = pt(-w, -h); path.moveTo(p0.x, p0.y)
        pt(w, -h).let { path.lineTo(it.x, it.y) }
        pt(w, h).let { path.lineTo(it.x, it.y) }
        pt(-w, h).let { path.lineTo(it.x, it.y) }
        path.close()
    }
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, c: Color, w: Float) =
        drawLine(c, pt(x0, y0), pt(x1, y1), (w * unit).coerceAtLeast(0.6f), cap = StrokeCap.Round)

    when (b.kind) {
        0 -> { // a ruled register slip with its red double margin
            val w = 0.3f; val h = 0.4f
            quad(w, h)
            drawPath(path, lerp(Color(0xFFE3E6EE), Color.White, light).copy(alpha = alpha))
            drawPath(path, Ink.line.copy(alpha = alpha), style = Stroke((0.012f * unit).coerceAtLeast(0.6f)))
            if (front) {
                var y = -0.26f
                while (y < h - 0.04f) { line(-w + 0.02f, y, w - 0.02f, y, Ink.rule.copy(alpha = alpha), 0.012f); y += 0.11f }
                line(-0.17f, -h, -0.17f, h, Ink.margin.copy(alpha = alpha * 0.85f), 0.011f)
                line(-0.14f, -h, -0.14f, h, Ink.margin.copy(alpha = alpha * 0.85f), 0.011f)
                line(-0.08f, -0.16f, 0.17f, -0.16f, Ink.ink.copy(alpha = alpha * 0.55f), 0.022f)   // a line of writing
                line(-0.08f, -0.05f, 0.09f, -0.05f, Ink.ink.copy(alpha = alpha * 0.55f), 0.022f)
            }
        }
        1 -> { // a rupee coin
            val r = 0.17f
            path.reset()
            for (j in 0..20) {
                val q = j / 20f * 6.2832f
                val o = pt(r * cos(q), r * sin(q))
                if (j == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            path.close()
            drawPath(path, lerp(GoldDeep, Gold, 0.35f + 0.65f * light).copy(alpha = alpha))
            drawPath(path, GoldDeep.copy(alpha = alpha), style = Stroke((0.02f * unit).coerceAtLeast(0.7f)))
            if (front) {
                val c = Color(0xFF6E4A08).copy(alpha = alpha)
                line(-0.065f, -0.08f, 0.065f, -0.08f, c, 0.022f)
                line(-0.065f, -0.035f, 0.065f, -0.035f, c, 0.022f)
                path.reset()
                pt(-0.02f, -0.08f).let { path.moveTo(it.x, it.y) }
                val m = pt(0.07f, -0.04f); val e = pt(-0.06f, 0.0f)
                path.quadraticBezierTo(m.x, m.y, e.x, e.y)
                pt(0.06f, 0.1f).let { path.lineTo(it.x, it.y) }
                drawPath(path, c, style = Stroke((0.022f * unit).coerceAtLeast(0.7f), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        else -> { // a card with the blue tick written on it
            val w = 0.17f
            quad(w, w)
            drawPath(path, lerp(Color(0xFFDDE1F2), Color.White, light).copy(alpha = alpha))
            drawPath(path, Ink.brand.copy(alpha = alpha * 0.35f), style = Stroke((0.014f * unit).coerceAtLeast(0.6f)))
            if (front) {
                path.reset()
                pt(-0.09f, 0.0f).let { path.moveTo(it.x, it.y) }
                val m1 = pt(-0.03f, 0.02f); val e1 = pt(-0.02f, 0.08f)
                path.quadraticBezierTo(m1.x, m1.y, e1.x, e1.y)
                val m2 = pt(0.03f, -0.04f); val e2 = pt(0.1f, -0.1f)
                path.quadraticBezierTo(m2.x, m2.y, e2.x, e2.y)
                drawPath(path, Ink.brand.copy(alpha = alpha), style = Stroke((0.035f * unit).coerceAtLeast(0.8f), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** A slow band of light passing over a button, like fresh ink catching the light. Drawn only; never recomposes. */
fun Modifier.inkSheen(on: Boolean = true, period: Int = 2800): Modifier = composed {
    if (!on || reducedMotion()) return@composed this
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "sheen")
    val x = t.animateFloat(
        -0.6f, 1.8f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(period, delayMillis = 700, easing = androidx.compose.animation.core.LinearEasing)),
        label = "x",
    )
    this
        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
        .drawWithContent {
            drawContent()
            val w = size.width
            val c = w * x.value
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.30f), Color.Transparent),
                    start = Offset(c - w * 0.22f, 0f), end = Offset(c + w * 0.22f, size.height),
                ),
            )
        }
}

/** A soft breathing scale, to point at the one thing to do next (the Add button on an empty register). */
fun Modifier.breathe(on: Boolean): Modifier = composed {
    if (!on || reducedMotion()) return@composed this
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "breathe")
    val s = t.animateFloat(
        1f, 1.035f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "s",
    )
    this.graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/**
 * An empty register, open on the desk and tilted towards you in 3D: its pages keep turning over the spine,
 * one after another, while a pen writes a first line on the right-hand page.
 */
@androidx.compose.runtime.Composable
fun TurningRegister(modifier: Modifier = Modifier) {
    val still = reducedMotion()
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "turn")
    val clock = tr.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(4200, easing = androidx.compose.animation.core.LinearEasing)),
        label = "t",
    )
    androidx.compose.foundation.layout.Box(
        modifier.graphicsLayer {
            cameraDistance = 14f * density
            rotationX = 28f
        },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        // the red cloth cover under the pages, and its shadow
        Canvas(androidx.compose.ui.Modifier.matchParentSize()) {
            val r = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx())
            drawRoundRect(Ink.ink.copy(alpha = 0.16f), topLeft = Offset(4.dp.toPx(), 10.dp.toPx()), size = size, cornerRadius = r)
            drawRoundRect(Ink.red, cornerRadius = r)
            drawRoundRect(Color.Black.copy(alpha = 0.18f), topLeft = Offset(size.width / 2 - 5.dp.toPx(), 0f),
                size = androidx.compose.ui.geometry.Size(10.dp.toPx(), size.height))
        }
        androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.matchParentSize().padding(6.dp)) {
            // left page
            Canvas(androidx.compose.ui.Modifier.weight(1f).fillMaxHeight()) { page(left = true, written = 1f) }
            // right page, with the pen writing
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f).fillMaxHeight()) {
                Canvas(androidx.compose.ui.Modifier.matchParentSize()) {
                    val t = if (still) 0.6f else clock.value
                    val w = (t / 0.7f).coerceIn(0f, 1f)
                    page(left = false, written = w)
                    // the pen, leaning, its nib at the end of the line being written
                    val y = size.height * 0.34f
                    val x = size.width * (0.2f + 0.6f * w)
                    if (t < 0.85f) {
                        drawLine(Ink.ink, Offset(x + 16.dp.toPx(), y - 34.dp.toPx()), Offset(x, y - 2.dp.toPx()), 5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(Ink.brand, Offset(x + 3.dp.toPx(), y - 7.dp.toPx()), Offset(x, y - 2.dp.toPx()), 3.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
                // three loose pages turning over the spine in turn
                for (i in 0..2) {
                    val start = i * 0.18f
                    Canvas(
                        androidx.compose.ui.Modifier.matchParentSize().graphicsLayer {
                            val t = if (still) 0f else clock.value
                            val raw = ((t - start) / 0.42f).coerceIn(0f, 1f)
                            val e = androidx.compose.animation.core.FastOutSlowInEasing.transform(raw)
                            cameraDistance = 10f * density
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                            rotationY = -180f * e
                            // turned pages fade into the pile before the loop starts again
                            alpha = if (t > 0.9f) ((1f - t) / 0.1f) else if (raw <= 0f) 0f else 1f
                        },
                    ) {
                        val bend = 0.92f
                        drawRect(Ink.register, size = androidx.compose.ui.geometry.Size(size.width * bend, size.height))
                        var y = size.height * 0.22f
                        while (y < size.height - 6.dp.toPx()) {
                            drawLine(Ink.rule, Offset(size.width * 0.06f, y), Offset(size.width * bend * 0.94f, y), 1.dp.toPx()); y += size.height * 0.12f
                        }
                        drawRect(Color.Black.copy(alpha = 0.06f), size = androidx.compose.ui.geometry.Size(size.width * 0.12f, size.height))
                    }
                }
            }
        }
    }
}

/** One page of the open register: ruled, with the red margin on the outer side and a written line or two. */
private fun DrawScope.page(left: Boolean, written: Float) {
    drawRect(Ink.register)
    val gap = size.height * 0.12f
    var y = size.height * 0.22f
    while (y < size.height - 4.dp.toPx()) { drawLine(Ink.rule, Offset(size.width * 0.06f, y), Offset(size.width * 0.94f, y), 1.dp.toPx()); y += gap }
    val m = if (left) size.width * 0.14f else size.width * 0.12f
    drawLine(Ink.margin.copy(alpha = 0.8f), Offset(m, 0f), Offset(m, size.height), 1.dp.toPx())
    drawLine(Ink.margin.copy(alpha = 0.8f), Offset(m + 3.dp.toPx(), 0f), Offset(m + 3.dp.toPx(), size.height), 1.dp.toPx())
    // shade towards the spine
    drawRect(
        Brush.horizontalGradient(
            if (left) listOf(Color.Transparent, Color.Black.copy(alpha = 0.10f)) else listOf(Color.Black.copy(alpha = 0.10f), Color.Transparent),
            startX = if (left) size.width * 0.75f else 0f, endX = if (left) size.width else size.width * 0.25f,
        ),
    )
    val ly = size.height * 0.34f - 3.dp.toPx()
    if (left) {
        drawLine(Ink.brand.copy(alpha = 0.55f), Offset(size.width * 0.22f, ly), Offset(size.width * 0.7f, ly), 2.5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Ink.brand.copy(alpha = 0.55f), Offset(size.width * 0.22f, ly + gap), Offset(size.width * 0.55f, ly + gap), 2.5.dp.toPx(), cap = StrokeCap.Round)
    } else if (written > 0f) {
        drawLine(Ink.brand, Offset(size.width * 0.2f, ly), Offset(size.width * (0.2f + 0.6f * written), ly), 2.5.dp.toPx(), cap = StrokeCap.Round)
    }
}
