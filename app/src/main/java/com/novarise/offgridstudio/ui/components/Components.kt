package com.novarise.offgridstudio.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.ui.theme.Ink
import com.novarise.offgridstudio.ui.theme.Numbers
import kotlinx.coroutines.delay

/** A press feel shared by all tappable surfaces: a small, springy dip. */
@Composable
fun Modifier.pressable(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "press")
    return this.scale(s).clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    color: Color = Ink.ink,
) {
    val bg by androidx.compose.animation.animateColorAsState(if (enabled) color else Ink.line, label = "btn")
    Row(
        modifier
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .pressable(onClick, enabled)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let { Icon(it, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, color = if (enabled) Color.White else Ink.faint, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = Ink.ink) {
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, Ink.line, RoundedCornerShape(12.dp))
            .background(Ink.card)
            .pressable(onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let { Icon(it, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), color: Color = Ink.card, border: Color = Ink.line, content: @Composable () -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = color, border = BorderStroke(1.dp, border)) {
        Box(Modifier.padding(padding)) { content() }
    }
}

@Composable
fun Eyebrow(text: String, color: Color = Ink.faint, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = color, modifier = modifier)
}

@Composable
fun Tag(text: String, color: Color = Ink.soft, bg: Color = Ink.lineSoft, modifier: Modifier = Modifier) {
    Text(
        text, color = color, style = MaterialTheme.typography.labelMedium,
        modifier = modifier.clip(RoundedCornerShape(4.dp)).background(bg).border(1.dp, color.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** Says plainly that the app needs no internet. */
@Composable
fun OfflinePill(modifier: Modifier = Modifier, dark: Boolean = false) {
    Row(modifier.padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.CloudOff, null, tint = if (dark) Color(0xCCFFFFFF) else Ink.soft, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("No internet needed", style = MaterialTheme.typography.labelMedium, color = if (dark) Color.White else Ink.soft)
    }
}

/**
 * The microphone: an orange button in a steel dial, with a sound wave on each side.
 * Idle, the waves breathe gently; while listening they rise and fall with the voice level.
 */
@Composable
fun MicButton(listening: Boolean, level: Float, onClick: () -> Unit, size: Dp = 96.dp) {
    val flame = Color(0xFFFF6A1F); val ember = Color(0xFFE5500C)
    val smooth by animateFloatAsState(level.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessMediumLow), label = "lvl")
    val on by animateFloatAsState(if (listening) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 320f), label = "on")
    val t = rememberInfiniteTransition(label = "idle")
    val wob by t.animateFloat(0f, 6.283f, infiniteRepeatable(tween(if (listening) 700 else 2400, easing = LinearEasing)), label = "wob")
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val dip by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.5f, stiffness = 800f), label = "dip")
    val dial = size * 1.3f
    Box(Modifier.fillMaxWidth().height(dial + 16.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val cy = this.size.height / 2
            val gap = 4.dp.toPx(); val w = 3.5.dp.toPx()
            val inner = dial.toPx() / 2 + 10.dp.toPx()
            val n = ((this.size.width / 2 - inner) / (w + gap)).toInt().coerceAtLeast(0)
            // how loud: a calm breath when idle, the live level while listening
            val loud = 0.55f * (1f - on) + on * (0.3f + 0.7f * smooth)
            for (side in listOf(-1, 1)) for (i in 0 until n) {
                val x = this.size.width / 2 + side * (inner + i * (w + gap))
                val far = i.toFloat() / n
                val shape = (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(far * 7.5f + 0.6f))) * (1f - far).let { it * it }
                val ripple = 0.55f + 0.45f * kotlin.math.abs(kotlin.math.sin(wob + i * 0.7f + side))
                val h = 5.dp.toPx() + dial.toPx() * 0.6f * shape * ripple * loud * 1.8f
                val c = when { far > 0.82f -> Color(0xFF4A4038); far > 0.62f -> Color(0xFFF7B98F); else -> flame }
                drawLine(c, Offset(x, cy - h / 2), Offset(x, cy + h / 2), strokeWidth = w, cap = StrokeCap.Round)
            }
        }
        // the steel dial, its ticks lighting up orange with the voice
        Box(
            Modifier.size(dial).graphicsLayer { val k = 1f + 0.04f * on * smooth; scaleX = k; scaleY = k }
                .shadow(12.dp, CircleShape, spotColor = Color(0x55000000)).clip(CircleShape)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFDFDFC), Color(0xFFC9C6C1), Color(0xFFF3F2EF))))
                .drawBehind {
                    val r = this.size.minDimension / 2
                    val lit = (72 * on * smooth).toInt()
                    for (k in 0 until 72) {
                        val a = k * 6.2832f / 72 - 1.5708f
                        val o = r - 3.dp.toPx(); val l = if (k % 6 == 0) 8.dp.toPx() else 4.5.dp.toPx()
                        drawLine(if (k < lit) flame else Color(0x66403A33),
                            center + Offset(kotlin.math.cos(a) * o, kotlin.math.sin(a) * o),
                            center + Offset(kotlin.math.cos(a) * (o - l), kotlin.math.sin(a) * (o - l)), 1.dp.toPx())
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(size).graphicsLayer { scaleX = dip; scaleY = dip }
                    .shadow(8.dp, CircleShape, spotColor = ember).clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFFFF9A4D), flame, ember)))
                    .clickable(interactionSource = press, indication = null, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.Crossfade(listening, label = "micIcon") { l ->
                    Icon(if (l) Icons.Rounded.Stop else Icons.Rounded.Mic, com.novarise.offgridstudio.i18n.tr(if (l) "Stop" else "Speak"), tint = Color.White, modifier = Modifier.size(size * 0.4f))
                }
            }
        }
    }
}

/** Moving bars for a live level (microphone). */
@Composable
fun LevelBars(level: Float, modifier: Modifier = Modifier, color: Color = Ink.brand, bars: Int = 24) {
    val t = rememberInfiniteTransition(label = "bars")
    val ph by t.animateFloat(0f, 6.283f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "ph")
    val lv by animateFloatAsState(level, spring(stiffness = Spring.StiffnessMedium), label = "lv")
    Canvas(modifier) {
        val w = size.width / bars
        for (i in 0 until bars) {
            val wave = 0.5f + 0.5f * kotlin.math.sin(ph + i * 0.7f)
            val h = size.height * (0.12f + 0.88f * lv * (0.35f + 0.65f * wave))
            drawLine(color, Offset(w * i + w / 2, (size.height - h) / 2), Offset(w * i + w / 2, (size.height + h) / 2), strokeWidth = w * 0.5f, cap = StrokeCap.Round)
        }
    }
}

/** An amount that counts to its new value instead of jumping. */
@Composable
fun AnimatedRupees(value: Double, style: androidx.compose.ui.text.TextStyle, color: Color = Ink.ink, modifier: Modifier = Modifier) {
    // the total on split-flap leaves: only the digits that change flip over
    FlipNumber(Values.rupees(value), style.merge(Numbers), color, modifier)
}

/** Status line used in build steps: spinner → tick (or cross). */
@Composable
fun StepMark(state: Int, modifier: Modifier = Modifier) { // 0 waiting, 1 working, 2 done, 3 failed
    val t = rememberInfiniteTransition(label = "spin")
    val rot by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "r")
    Box(modifier.size(26.dp), contentAlignment = Alignment.Center) {
        when (state) {
            0 -> Box(Modifier.size(22.dp).border(1.6.dp, Ink.line, RoundedCornerShape(5.dp)))
            1 -> Canvas(Modifier.size(22.dp).graphicsLayer { rotationZ = rot }) {
                drawArc(Ink.brand, 0f, 270f, false, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
            }
            else -> {
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { shown = true }
                if (state == 2) PenTick(shown, side = 24.dp)
                else AnimatedVisibility(shown, enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = 500f)) + fadeIn()) {
                    Box(Modifier.size(24.dp).clip(RoundedCornerShape(5.dp)).background(Ink.red), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentedPicker(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, translate: Boolean = true) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(Ink.lineSoft).padding(3.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            val bg by androidx.compose.animation.animateColorAsState(if (on) Ink.card else Color.Transparent, label = "seg")
            androidx.compose.material3.Text(
                if (translate) com.novarise.offgridstudio.i18n.tr(o) else o, style = MaterialTheme.typography.labelLarge, color = if (on) Ink.ink else Ink.soft,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(bg).clickable { onSelect(i) }.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** A row of label + value used in detail sheets. */
@Composable
fun KeyValue(k: String, v: String, modifier: Modifier = Modifier, vColor: Color = Ink.ink) {
    Row(modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = Ink.soft, modifier = Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.bodyMedium.merge(Numbers), color = vColor, fontWeight = FontWeight.Medium)
    }
}

/** Notebook line-art for empty states. */
@Composable
fun NotebookArt(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "nb")
    val pen by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pen")
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val left = w * 0.18f; val top = h * 0.08f; val pw = w * 0.64f; val ph = h * 0.84f
        drawRoundRect(Ink.register, Offset(left, top), Size(pw, ph), androidx.compose.ui.geometry.CornerRadius(14f))
        drawRoundRect(Ink.line, Offset(left, top), Size(pw, ph), androidx.compose.ui.geometry.CornerRadius(14f), style = Stroke(2f))
        drawLine(Ink.margin, Offset(left + pw * 0.10f, top), Offset(left + pw * 0.10f, top + ph), 2.5f)
        drawLine(Ink.margin, Offset(left + pw * 0.10f + 6f, top), Offset(left + pw * 0.10f + 6f, top + ph), 2.5f)
        for (i in 1..6) {
            val y = top + ph * (0.14f + i * 0.12f)
            drawLine(Ink.rule, Offset(left + pw * 0.04f, y), Offset(left + pw * 0.96f, y), 2f)
        }
        // handwriting strokes
        for (i in 1..4) {
            val y = top + ph * (0.14f + i * 0.12f) - 7f
            val len = pw * (0.25f + 0.1f * (i % 3))
            val drawn = if (i == 4) len * pen else len
            drawLine(Ink.brand.copy(alpha = 0.7f), Offset(left + pw * 0.15f, y), Offset(left + pw * 0.15f + drawn, y), 4f, cap = StrokeCap.Round)
            drawLine(Ink.brand.copy(alpha = 0.45f), Offset(left + pw * 0.66f, y), Offset(left + pw * 0.80f, y), 4f, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun SectionGap() = Spacer(Modifier.height(20.dp))

@Composable
fun RowScope.Fill() = Spacer(Modifier.weight(1f))

/** Delays the first composition of [content] — for staggered entrances. */
@Composable
fun Stagger(index: Int, step: Long = 70, content: @Composable () -> Unit) {
    // Moves and fades only: the item keeps its place from the first frame, so nothing below it jumps.
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceAtMost(8) * step)
        p.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 260f))
    }
    Box(Modifier.graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * 36.dp.toPx()
        val sc = 0.97f + 0.03f * p.value
        scaleX = sc; scaleY = sc
    }) { content() }
}

/** A press that dips and springs back, for surfaces that also take a long press. */
@Composable
fun Modifier.pressableLong(onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.55f, stiffness = 700f), label = "press")
    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    return this.scale(s).combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLongClick)
}

/** Light status-bar icons while a dark screen is showing; dark icons again when it leaves. */
@androidx.compose.runtime.Composable
fun DarkStatusBar() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        onDispose { bars?.isAppearanceLightStatusBars = true }
    }
}

/** Paper-coloured backing behind the clock so scrolled content doesn't run under it. */
@androidx.compose.runtime.Composable
fun StatusBarBacking() {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth()
            .windowInsetsTopHeight(androidx.compose.foundation.layout.WindowInsets.statusBars)
            .background(com.novarise.offgridstudio.ui.theme.Ink.paper)
    )
}
