package com.novarise.offgridstudio.ui.screens

import com.novarise.offgridstudio.ui.back

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.data.SoundTrigger
import com.novarise.offgridstudio.engine.SoundPrint
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.SoundListener
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.Eyebrow
import com.novarise.offgridstudio.ui.components.GhostButton
import com.novarise.offgridstudio.ui.components.LevelBars
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.launch
import java.util.UUID

private const val NEEDED = 5

@Composable
fun TeachScreen(nav: NavHostController, appId: String) {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    val store = (ctx.applicationContext as OffgridApp).store
    val app = store.get(appId)
    if (app == null) { LaunchedEffect(Unit) { if (nav.currentDestination?.route == "teach/{id}") nav.popBackStack() }; return }

    val listener = remember { SoundListener() }
    val level by listener.level.collectAsState()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("Counter bell") }
    var message by remember { mutableStateOf("Customer at the counter") }
    val examples = remember { mutableStateListOf<FloatArray>() }
    var recording by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Play the sound once after tapping Record.") }
    var learned by remember { mutableStateOf<SoundPrint.Learned?>(null) }
    var tested by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    fun record() {
        if (!granted) { ask.launch(Manifest.permission.RECORD_AUDIO); return }
        if (recording) return
        recording = true; tested = null
        status = "Listening… play the sound now"
        scope.launch {
            val r = runCatching { listener.recordExample(2.0) }
            recording = false
            r.onFailure { status = "The microphone is busy. Close other apps that use it."; Haptics.error(ctx); return@launch }
            val ex = r.getOrThrow()
            if (!ex.clear) { status = "I couldn't hear it clearly over the room. Play it closer to the phone."; Haptics.error(ctx); return@launch }
            examples += ex.features
            Haptics.tick(ctx)
            if (examples.size >= 3) {
                val l = SoundPrint.learn(examples)
                learned = l
                if (!l.consistent && l.weakest != null) {
                    examples.removeAt(l.weakest)
                    status = "Example ${l.weakest + 1} sounded different from the others, so I dropped it. Record it again."
                    Haptics.error(ctx)
                    return@launch
                }
            }
            status = if (examples.size < NEEDED) "Got it. ${NEEDED - examples.size} more to go." else "Learned. Play it once more to test."
        }
    }

    fun test() {
        if (recording || examples.size < NEEDED) return
        recording = true
        status = "Play the sound once more…"
        scope.launch {
            val r = runCatching { listener.recordExample(3.0) }
            recording = false
            val l = learned ?: SoundPrint.learn(examples)
            r.onSuccess { ex ->
                val sim = if (ex.clear) SoundPrint.match(ex.features, examples) else 0f
                val ok = sim >= l.threshold
                android.util.Log.i("OffgridSound", "test sim=$sim threshold=${l.threshold} clear=${ex.clear}")
                tested = ok to (sim * 100).toInt().coerceIn(0, 100)
                status = when {
                    ok -> "Recognised."
                    !ex.clear -> "I heard nothing clear. Try closer to the phone."
                    else -> "That doesn't sound like ${name.trim().ifBlank { "the sound you taught" }}."
                }
                if (ok) Haptics.alert(ctx) else Haptics.error(ctx)
            }.onFailure { status = "The microphone is busy." }
        }
    }

    fun save() {
        val l = SoundPrint.learn(examples)
        val trig = SoundTrigger(UUID.randomUUID().toString(), name.trim().ifBlank { "Sound" }, message.trim(), examples.toList(), l.threshold)
        store.applyPlan(app.plan.id, app.plan.copy(triggers = app.plan.triggers.filter { it.name != trig.name } + trig), app.lastReport)
        Haptics.success(ctx)
        notify.show("${trig.name} learned. Switch on listening in ${app.plan.name}.")
        nav.back()
    }

    Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back")) }
            Text("Teach a sound", style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Play it about five times.\nThe phone learns it.", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text("Each recording becomes a short sound fingerprint on this phone. The audio itself isn't kept.",
                style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Sound") }, singleLine = true, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(message, { message = it }, Modifier.fillMaxWidth(), label = { Text("When heard, say") }, singleLine = true, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(22.dp))

            Card(Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(NEEDED) { i ->
                            val filled = i < examples.size
                            val c by animateColorAsState(if (filled) Ink.brand else Ink.line, label = "dot")
                            val s by animateDpAsState(if (filled) 18.dp else 14.dp, spring(dampingRatio = 0.4f), label = "dotS")
                            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(s).clip(CircleShape).background(c)) }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LevelBars(if (recording) level else 0f, Modifier.fillMaxWidth().height(46.dp), color = if (recording) Ink.red else Ink.line, bars = 36)
                    Spacer(Modifier.height(12.dp))
                    AnimatedContent(status, label = "status", transitionSpec = { fadeIn() togetherWith fadeOut() }) {
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = Ink.ink)
                    }
                    tested?.let { (ok, pct) ->
                        Spacer(Modifier.height(8.dp))
                        Eyebrow(if (ok) "It matched: $pct%" else "Not a match: $pct%", color = if (ok) Ink.green else Ink.red)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (examples.size < NEEDED) {
                PrimaryButton(if (recording) "Listening…" else "Record example ${examples.size + 1} of $NEEDED", ::record, Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.FiberManualRecord, color = Ink.red, enabled = !recording)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Test it", ::test, Modifier.weight(1f), icon = Icons.Rounded.Hearing)
                    PrimaryButton("Save sound", ::save, Modifier.weight(1.3f), color = Ink.brand, enabled = !recording)
                }
            }
        }
    }
}
