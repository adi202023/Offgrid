package com.novarise.offgridstudio.ui.prints

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The opening: "Ideas in. Apps out." with the Voice, Scan and Type prints (OffGridStudio.java).
 * It sits above the real home screen. When the tour ends, or Open Studio or Back is pressed,
 * it fades away and the home screen underneath is ready to use. Nothing here changes app data.
 */
@Composable
fun PrintsOverlay(started: Boolean) {
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) return
    var leaving by remember { mutableStateOf(false) }
    val fade = remember { Animatable(0f) }

    BackHandler(enabled = !leaving) { leaving = true }
    LaunchedEffect(leaving) {
        if (leaving) {
            fade.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            done = true
        }
    }
    var view by remember { mutableStateOf<OffGridStudio?>(null) }
    // the tour waits for the logo to leave, then plays from Voice
    LaunchedEffect(started, view) { val v = view ?: return@LaunchedEffect; if (started) v.replayOpening() else v.holdOpening() }
    AndroidView(
        factory = { ctx -> OffGridStudio(ctx).apply { onEnter = Runnable { leaving = true }; holdOpening(); view = this } },
        modifier = Modifier.fillMaxSize().graphicsLayer {
            alpha = 1f - fade.value
            val s = 1f + 0.06f * fade.value
            scaleX = s; scaleY = s
        },
    )
}
