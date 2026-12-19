package com.novarise.offgridstudio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pressed, a card leans away under the finger, the way a page gives under a thumb, and springs back on release.
 * It never takes the touch, so taps and long presses still reach the card.
 */
fun Modifier.pressTilt(strength: Float = 1f): Modifier = composed {
    if (reducedMotion()) return@composed this
    val lean = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val sink = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun aim(p: Offset) = Offset(((p.y / size.height) - 0.5f) * 2f, ((p.x / size.width) - 0.5f) * 2f)
                scope.launch { lean.animateTo(aim(down.position), spring(stiffness = Spring.StiffnessMedium)) }
                scope.launch { sink.animateTo(1f, spring(stiffness = Spring.StiffnessMedium)) }
                do {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull()
                    // a scroll is not a press: let go of the lean as soon as the finger travels
                    if (c != null && (c.position - down.position).getDistance() > 24.dp.toPx()) break
                } while (ev.changes.any { it.pressed })
                scope.launch { lean.animateTo(Offset.Zero, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow)) }
                scope.launch { sink.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow)) }
            }
        }
        .graphicsLayer {
            cameraDistance = 12f * density
            rotationX = -lean.value.x * 7f * strength
            rotationY = lean.value.y * 9f * strength
            val s = 1f - sink.value * 0.025f * strength
            scaleX = s; scaleY = s
        }
}

/**
 * The list as the pages of a bound register: rows curl back over the top edge as they scroll away,
 * and rise up out of the binding at the bottom. Read while drawing, so scrolling never recomposes.
 */
fun Modifier.registerCurl(state: LazyListState, key: Any, topInset: Dp = 0.dp, bottomInset: Dp = 0.dp): Modifier = composed {
    if (reducedMotion()) return@composed this
    graphicsLayer {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == key } ?: return@graphicsLayer
        val h = item.size.toFloat().coerceAtLeast(1f)
        val top = item.offset - topInset.toPx()
        val bottom = item.offset + h - (info.viewportEndOffset - bottomInset.toPx())
        cameraDistance = 14f * density
        when {
            top < 0f -> {
                val f = (-top / h).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 1f)
                rotationX = f * 72f
                alpha = 1f - f * 0.85f
            }
            bottom > 0f -> {
                val f = (bottom / h).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 0f)
                rotationX = -f * 48f
                val s = 1f - f * 0.06f
                scaleX = s; scaleY = s
                alpha = 1f - f * 0.5f
            }
        }
    }
}

/** The register's cover lies back into the screen as the list is scrolled up past it. */
fun Modifier.recede(state: LazyListState, distance: Dp = 260.dp): Modifier = composed {
    if (reducedMotion()) return@composed this
    graphicsLayer {
        val f = if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / distance.toPx()).coerceIn(0f, 1f)
        cameraDistance = 14f * density
        transformOrigin = TransformOrigin(0.5f, 1f)
        rotationX = f * 58f
        val s = 1f - f * 0.1f
        scaleX = s; scaleY = s
        alpha = 1f - f * 0.6f
    }
}

/** A page opening from its left edge, like turning to an entry in the book. */
fun Modifier.openPage(): Modifier = composed {
    val still = reducedMotion()
    val p = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 220f)) }
    graphicsLayer {
        val v = p.value
        cameraDistance = 16f * density
        transformOrigin = TransformOrigin(0f, 0.5f)
        rotationY = (1f - v) * -62f
        alpha = (v * 2f).coerceIn(0f, 1f)
    }
}

/**
 * A number on split-flap leaves: when a digit changes, its leaf flips over to the new one.
 * Digits are shown in the app's language (₹१,२००, ₹೧,೨೦೦).
 */
@Composable
fun FlipNumber(text: String, style: TextStyle, color: Color = Ink.ink, modifier: Modifier = Modifier) {
    val shown = com.novarise.offgridstudio.i18n.digits(text)
    // read as one number, not digit by digit
    Row(modifier.clearAndSetSemantics { this.text = androidx.compose.ui.text.AnnotatedString(shown) }) {
        shown.forEachIndexed { i, c ->
            // keyed from the right, so ₹950 → ₹1,050 flips the units in place and grows on the left
            key(shown.length - i) { FlipChar(c, style, color) }
        }
    }
}

@Composable
private fun FlipChar(c: Char, style: TextStyle, color: Color) {
    val still = reducedMotion()
    var now by remember { mutableStateOf(c) }
    var was by remember { mutableStateOf(c) }
    val p = remember { Animatable(1f) }
    LaunchedEffect(c) {
        if (c != now) {
            was = now; now = c
            if (still) return@LaunchedEffect
            p.snapTo(0f)
            p.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 320f))
        }
    }
    Box {
        if (p.value < 1f) androidx.compose.material3.Text(was.toString(), style = style, color = color, modifier = Modifier.graphicsLayer {
            cameraDistance = 8f * density
            transformOrigin = TransformOrigin(0.5f, 0f)
            rotationX = (p.value * 2f).coerceAtMost(1f) * 90f
            alpha = 1f - (p.value * 2f).coerceAtMost(1f)
        })
        androidx.compose.material3.Text(now.toString(), style = style, color = color, modifier = Modifier.graphicsLayer {
            val v = ((p.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
            cameraDistance = 8f * density
            transformOrigin = TransformOrigin(0.5f, 1f)
            rotationX = (1f - v) * -90f
            alpha = v
        })
    }
}

/**
 * The register being bound while the app is built: a page drops onto the pile for every part that lands,
 * and when the app is ready the cloth cover swings shut over them with its name on the label.
 */
@Composable
fun BindingRegister(pages: Int, total: Int, closed: Boolean, name: String, modifier: Modifier = Modifier) {
    val still = reducedMotion()
    val tilt = rememberTilt(!still)
    val cover by animateFloatAsState(if (closed) 1f else 0f, if (still) tween(0) else spring(dampingRatio = 0.62f, stiffness = 140f), label = "cover")
    val settle by animateFloatAsState(if (closed) 1f else 0f, tween(900), label = "settle")
    val bookShape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp)
    Box(modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth(0.62f).height(118.dp).graphicsLayer {
                // the whole book held at an angle, turning a little as the phone moves and squaring up once bound
                cameraDistance = 18f * density
                rotationX = 26f * (1f - settle * 0.55f) - tilt.y * 6f
                rotationY = -14f * (1f - settle) + tilt.x * 8f
                rotationZ = -3f * (1f - settle)
            },
        ) {
            // the board under the pages
            if (pages > 0) Box(Modifier.fillMaxSize().offset(x = 3.dp, y = 6.dp).background(Color.Black.copy(alpha = 0.08f), bookShape))
            for (i in 0 until total.coerceAtMost(9)) {
                val landed = i < pages
                val drop by animateFloatAsState(if (landed) 1f else 0f, if (still) tween(0) else spring(dampingRatio = 0.6f, stiffness = 300f), label = "page$i")
                if (drop > 0.001f) Box(
                    Modifier.fillMaxSize()
                        .offset(x = (-(i % 3)).dp, y = (-i * 2).dp)
                        .graphicsLayer {
                            cameraDistance = 14f * density
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            rotationX = (1f - drop) * -95f
                            alpha = drop.coerceIn(0f, 1f)
                            rotationZ = ((i * 37) % 5 - 2) * 0.35f
                        }
                        .background(Ink.register, bookShape)
                        .border(0.6.dp, Ink.line, bookShape)
                        .drawBehind {
                            val step = 11.dp.toPx()
                            var y = 18.dp.toPx()
                            while (y < size.height - 6.dp.toPx()) { drawLine(Ink.rule, Offset(10.dp.toPx(), y), Offset(size.width - 8.dp.toPx(), y), 1f); y += step }
                            val mx = 22.dp.toPx()
                            drawLine(Ink.margin.copy(alpha = 0.6f), Offset(mx, 0f), Offset(mx, size.height), 1.2f)
                            drawLine(Ink.margin.copy(alpha = 0.4f), Offset(mx + 3.dp.toPx(), 0f), Offset(mx + 3.dp.toPx(), size.height), 0.8f)
                        },
                )
            }
            // the cover, hinged on the spine: lying open to the left, then swung shut
            if (cover > 0.02f) Box(
                Modifier.fillMaxSize().offset(y = (-total.coerceAtMost(9) * 2 - 2).dp)
                    .graphicsLayer {
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        rotationY = (1f - cover) * -178f
                        // the inside of the cover is plain board: don't show the label mirrored
                        alpha = if (rotationY < -90f) 0f else 1f
                        shadowElevation = 10.dp.toPx() * cover
                        shape = bookShape; clip = true
                    }
                    .background(Ink.red)
                    .drawWithContent {
                        val step = 3.dp.toPx()
                        var d = -size.height
                        while (d < size.width) { drawLine(Color.Black.copy(alpha = 0.05f), Offset(d, 0f), Offset(d + size.height, size.height), 1f); d += step }
                        val spine = 14.dp.toPx()
                        drawRect(Color.Black.copy(alpha = 0.22f), size = Size(spine, size.height))
                        drawLine(Color(0xFFF7F2E1).copy(alpha = 0.55f), Offset(spine - 4.dp.toPx(), 6.dp.toPx()), Offset(spine - 4.dp.toPx(), size.height - 6.dp.toPx()),
                            1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                        drawContent()
                        val cx = size.width * (0.5f - tilt.x * 0.6f)
                        drawRect(Brush.linearGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.15f), 1f to Color.Transparent,
                            start = Offset(cx - size.width * 0.4f, 0f), end = Offset(cx + size.width * 0.4f, size.height)))
                    }
                    .padding(start = 24.dp, end = 12.dp, top = 22.dp, bottom = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().background(Ink.register).border(1.dp, Ink.margin.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Text(com.novarise.offgridstudio.i18n.tr(name), style = MaterialTheme.typography.titleSmall, color = Ink.ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}


/**
 * A small khata standing for an app in the list: red cloth, stitched spine, the app's first letter on the label,
 * held at an angle that follows the phone.
 */
@Composable
fun MiniRegister(name: String, modifier: Modifier = Modifier, tilt: Offset = Offset.Zero) {
    val shape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 7.dp, bottomEnd = 7.dp)
    Box(
        modifier.graphicsLayer {
            cameraDistance = 10f * density
            rotationY = -22f + tilt.x * 14f
            rotationX = 8f - tilt.y * 10f
            shadowElevation = 6.dp.toPx(); this.shape = shape; clip = true
        }.background(Ink.red).drawWithContent {
            // page edges showing on the right, the spine on the left
            drawRect(Ink.register, topLeft = Offset(size.width - 3.dp.toPx(), 2.dp.toPx()), size = Size(3.dp.toPx(), size.height - 4.dp.toPx()))
            drawRect(Color.Black.copy(alpha = 0.24f), size = Size(7.dp.toPx(), size.height))
            drawLine(Color(0xFFF7F2E1).copy(alpha = 0.6f), Offset(5.dp.toPx(), 4.dp.toPx()), Offset(5.dp.toPx(), size.height - 4.dp.toPx()), 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
            drawContent()
            val cx = size.width * (0.5f - tilt.x * 0.8f)
            drawRect(Brush.linearGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.2f), 1f to Color.Transparent,
                start = Offset(cx - size.width * 0.6f, 0f), end = Offset(cx + size.width * 0.6f, size.height)))
        }.padding(start = 11.dp, end = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().background(Ink.register).border(0.6.dp, Ink.margin.copy(alpha = 0.6f)).padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Text(com.novarise.offgridstudio.i18n.tr(name).trim().take(1).uppercase(), style = MaterialTheme.typography.titleSmall, color = Ink.ink)
        }
    }
}
