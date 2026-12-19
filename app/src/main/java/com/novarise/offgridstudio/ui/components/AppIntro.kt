package com.novarise.offgridstudio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.i18n.Text
import com.novarise.offgridstudio.platform.AppIcon
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The landing page of a separate app (~3 s): its own 3D token spins in out of the depth and lands, sparks orbit it,
 * the app's name is written letter by letter, its line about the job and its fields rise in, then the page opens up
 * into the app. A tap skips it; reduced motion skips it entirely.
 */
@Composable
fun AppIntro(app: BuiltApp) {
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) return
    if (reducedMotion()) { done = true; return }

    val plan = app.plan
    val look = remember(plan.id) { AppIcon.look(plan) }
    val bg = remember(plan.id) { AppIcon.background(plan, 540).asImageBitmap() }
    val fg = remember(plan.id) { AppIcon.foreground(plan, 540).asImageBitmap() }

    val spin = remember { Animatable(0f) }
    val name = remember { Animatable(0f) }
    val line = remember { Animatable(0f) }
    val chips = remember { Animatable(0f) }
    val leave = remember { Animatable(0f) }
    var skip by remember { mutableStateOf(false) }

    LaunchedEffect(skip) {
        if (skip) { leave.animateTo(1f, tween(260)); done = true; return@LaunchedEffect }
        coroutineScope {
            launch { delay(100); spin.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 60f)) }
            launch { delay(900); name.animateTo(1f, tween(700, easing = LinearEasing)) }
            launch { delay(1450); line.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
            launch { delay(1700); chips.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        }
        delay(700)
        leave.animateTo(1f, tween(550, easing = CubicBezierEasing(0.6f, 0f, 0.9f, 0.4f)))
        done = true
    }

    val loop = rememberInfiniteTransition(label = "token")
    val orbit by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "orbit")
    val bob by loop.animateFloat(-1f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")

    val s = spin.value
    val l = leave.value
    val hue = Color.hsv(((look.hue % 360) + 360) % 360, 0.7f, 1f)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - l * l }
            .clickable(remember { MutableInteractionSource() }, null) { skip = true },
        contentAlignment = Alignment.Center,
    ) {
        Image(bg, null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.15f + l * 0.4f; scaleY = scaleX }, contentScale = ContentScale.Crop)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
                // sparks orbiting the token on a tilted ring: smaller and fainter when behind it
                Canvas(Modifier.size(300.dp).graphicsLayer { alpha = s.coerceIn(0f, 1f) }) {
                    val c = center
                    for (i in 0 until 9) {
                        val a = (orbit + i / 9f) * 2 * PI
                        val z = sin(a).toFloat()
                        val p = Offset(c.x + cos(a).toFloat() * size.width * 0.44f, c.y + z * size.height * 0.12f + size.height * 0.04f)
                        drawCircle(Color.White.copy(alpha = 0.35f + 0.5f * (z + 1) / 2), radius = 3.dp.toPx() + 3.dp.toPx() * (z + 1) / 2, center = p)
                    }
                }
                Image(
                    fg, null,
                    Modifier.size(300.dp).graphicsLayer {
                        cameraDistance = 14f * density
                        rotationY = (1f - s) * -540f + bob * 6f
                        rotationX = (1f - s) * 40f
                        val k = 0.25f + 0.75f * s
                        scaleX = k * (1f + l * 1.8f); scaleY = scaleX
                        translationY = bob * 6.dp.toPx() + (1f - s) * 120.dp.toPx()
                        alpha = s.coerceIn(0f, 1f)
                    },
                )
            }
            val full = plan.name
            val shown = full.take((full.length * name.value).toInt().coerceAtLeast(if (name.value > 0f) 1 else 0))
            androidx.compose.material3.Text(
                shown.ifEmpty { " " }, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                look.tagline, color = Color.White.copy(alpha = 0.9f), fontSize = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = line.value; translationY = (1f - line.value) * 24.dp.toPx() },
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.columns.take(3).forEachIndexed { i, col ->
                    val k = ((chips.value * 3f) - i).coerceIn(0f, 1f)
                    androidx.compose.material3.Text(
                        col.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .graphicsLayer { alpha = k; translationY = (1f - k) * 30.dp.toPx(); scaleX = 0.8f + 0.2f * k; scaleY = scaleX }
                            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.28f), hue.copy(alpha = 0.25f))), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
