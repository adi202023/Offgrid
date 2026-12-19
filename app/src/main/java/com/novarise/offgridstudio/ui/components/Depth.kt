package com.novarise.offgridstudio.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How far the phone has been tipped from the way it was held when the screen opened, -1..1 on each axis.
 * It drifts back to centre, so the cover rests flat whatever angle the phone is held at.
 */
@Composable
fun rememberTilt(enabled: Boolean): Offset {
    var tilt by remember { mutableStateOf(Offset.Zero) }
    val ctx = LocalContext.current
    DisposableEffect(enabled) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (!enabled || sm == null || sensor == null) return@DisposableEffect onDispose { }
        var baseX = Float.NaN
        var baseY = 0f
        var x = 0f
        var y = 0f
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val gx = e.values[0]
                val gy = e.values[1]
                if (baseX.isNaN()) { baseX = gx; baseY = gy }
                baseX += (gx - baseX) * 0.015f   // slow: the resting angle
                baseY += (gy - baseY) * 0.015f
                x += ((gx - baseX) / 3.2f - x) * 0.18f   // fast: the tip
                y += ((gy - baseY) / 3.2f - y) * 0.18f
                tilt = Offset(x.coerceIn(-1f, 1f), y.coerceIn(-1f, 1f))
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(l) }
    }
    return tilt
}

/**
 * The app's register, as a cloth-bound khata: a red cover with a stitched spine and a paper label.
 * It turns a few degrees as the phone is tipped or the cover is pressed, and the label sits above the cloth.
 */
@Composable
fun RegisterCover(modifier: Modifier = Modifier, label: @Composable () -> Unit) {
    val still = reducedMotion()
    val sensed = rememberTilt(!still)
    val press = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val t = if (still) Offset.Zero else Offset((sensed.x + press.value.x).coerceIn(-1f, 1f), (sensed.y + press.value.y).coerceIn(-1f, 1f))
    val cloth = Ink.red
    val shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 14.dp, bottomEnd = 14.dp)

    Box(
        modifier
            .pointerInput(still) {
                if (still) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun aim(p: Offset) = Offset(((p.x / size.width) - 0.5f) * -1.6f, ((p.y / size.height) - 0.5f) * 1.6f)
                    scope.launch { press.animateTo(aim(down.position), spring(stiffness = Spring.StiffnessMediumLow)) }
                    do {
                        val ev = awaitPointerEvent()
                        ev.changes.firstOrNull()?.let { c -> scope.launch { press.snapTo(aim(c.position)) } }
                    } while (ev.changes.any { it.pressed })
                    scope.launch { press.animateTo(Offset.Zero, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
                }
            }
            .graphicsLayer {
                cameraDistance = 14f * density
                rotationY = t.x * 9f
                rotationX = -t.y * 7f
                shadowElevation = 14.dp.toPx()
                this.shape = shape
                clip = true
            }
            .background(cloth)
            // the cloth's weave, and the light catching it as the cover turns
            .drawWithContent {
                val step = 3.dp.toPx()
                var d = -size.height
                while (d < size.width) {
                    drawLine(Color.Black.copy(alpha = 0.05f), Offset(d, 0f), Offset(d + size.height, size.height), 1f)
                    d += step
                }
                val spine = 18.dp.toPx()
                drawRect(Color.Black.copy(alpha = 0.22f), size = androidx.compose.ui.geometry.Size(spine, size.height))
                drawLine(Color(0xFFF7F2E1).copy(alpha = 0.55f), Offset(spine - 5.dp.toPx(), 8.dp.toPx()), Offset(spine - 5.dp.toPx(), size.height - 8.dp.toPx()),
                    1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                drawContent()
                val cx = size.width * (0.5f - t.x * 0.7f)
                drawRect(Brush.linearGradient(
                    0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.16f), 1f to Color.Transparent,
                    start = Offset(cx - size.width * 0.35f, 0f), end = Offset(cx + size.width * 0.35f, size.height)))
            }
            .padding(start = 30.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
    ) {
        // the pasted label, lifted a little off the cloth
        Column(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = t.x * 5.dp.toPx(); translationY = t.y * 4.dp.toPx() }
                .drawBehind { drawRect(Color.Black.copy(alpha = 0.18f), topLeft = Offset(2.dp.toPx(), 3.dp.toPx()), size = size) }
                .background(Ink.register)
                .border(1.dp, Ink.margin.copy(alpha = 0.55f))
                .padding(3.dp)
                .border(0.75.dp, Ink.margin.copy(alpha = 0.35f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) { label() }
    }
}

/**
 * An entry arrives like a page turning down onto the pile: hinged at its top edge, it falls from upright to flat.
 * Each entry turns once; [order] staggers the first screenful.
 */
fun Modifier.pageTurn(first: Boolean, order: Int): Modifier = composed {
    val still = reducedMotion()
    val p = remember { Animatable(if (first && !still) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(order.coerceAtMost(7) * 55L)
            p.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
        }
    }
    graphicsLayer {
        val v = p.value
        transformOrigin = TransformOrigin(0.5f, 0f)
        cameraDistance = 18f * density
        rotationX = (1f - v) * -78f
        alpha = (v * 1.6f).coerceIn(0f, 1f)
    }
}
