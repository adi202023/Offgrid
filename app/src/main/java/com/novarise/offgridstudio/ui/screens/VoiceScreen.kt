package com.novarise.offgridstudio.ui.screens

import com.novarise.offgridstudio.ui.back

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.Session
import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.Speech
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.Eyebrow
import com.novarise.offgridstudio.ui.components.GhostButton
import com.novarise.offgridstudio.ui.components.MicButton
import com.novarise.offgridstudio.ui.components.OfflinePill
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.SegmentedPicker
import com.novarise.offgridstudio.ui.components.Stagger
import com.novarise.offgridstudio.ui.components.Tag
import com.novarise.offgridstudio.ui.components.pressable
import com.novarise.offgridstudio.ui.theme.Ink

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceScreen(nav: NavHostController, appId: String?) {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    val store = (ctx.applicationContext as OffgridApp).store
    val app = appId?.let { store.get(it) }
    val changing = app != null
    val speech = remember {
        Speech(ctx).apply {
            // Lean the recogniser towards what people ask this app for; when changing an app, its own column names too.
            hints = (app?.plan?.columns?.map { it.name }.orEmpty() + Planner.speechHints).distinct().take(100)
        }
    }
    DisposableEffect(Unit) { onDispose { speech.destroy() } }
    val st by speech.state.collectAsState()

    // The language spoken is the app's language: picked on the first page, and changing it here changes every screen.
    val spoken = com.novarise.offgridstudio.i18n.I18n.lang
    val lang = spoken.ordinal
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    var request by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<Planner.Result?>(null) }
    fun pickLang(i: Int) {
        com.novarise.offgridstudio.i18n.I18n.set(ctx, com.novarise.offgridstudio.i18n.Lang.entries[i])
        speech.reset(); result = null; request = ""
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val typeFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var focusTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(typing, focusTick) {
        if (typing) {
            kotlinx.coroutines.delay(180) // let the field slide in first
            runCatching { typeFocus.requestFocus() }
            keyboard?.show()
        }
    }

    fun process(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        request = t
        val r = if (app != null) Planner.change(app.plan, t) else Planner.build(t)
        result = r
        // Declined: keep what was typed, to fix a word, and the keyboard down so the reason above is in view.
        if (r is Planner.Declined) Haptics.error(ctx) else Haptics.success(ctx)
    }

    fun submitTyped() {
        if (typed.isBlank()) return
        focus.clearFocus(force = true); keyboard?.hide(); process(typed)
    }

    // When an answer arrives, glide it up so "You said" and the plan are in view, not under the mic.
    val scroll = rememberScrollState()
    var transcriptTop by remember { mutableIntStateOf(0) }
    var micTop by remember { mutableIntStateOf(0) }
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    LaunchedEffect(result) {
        if (result == null) { scroll.animateScrollTo(0, spring(stiffness = Spring.StiffnessLow)); return@LaunchedEffect }
        kotlinx.coroutines.delay(120)
        // A plan: show it from "You said". A question back: keep the mic in reach so they can answer by voice.
        val target = if (result is Planner.Declined) micTop else transcriptTop
        scroll.animateScrollTo((target - gap).coerceAtLeast(0),
            spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
    }

    var waitedForRest by remember { mutableStateOf(false) }
    var extending by remember { mutableStateOf(false) }
    var pieces by remember { mutableIntStateOf(0) }
    var lastHeard by remember { mutableStateOf("") }
    // "Done" (or the mic) tapped while talking: build from what was heard, without listening on for more.
    var finishNow by remember { mutableStateOf(false) }
    fun done() { finishNow = true; extending = false; speech.stop() }
    // Listening for more after a whole request: if nothing new comes within a few seconds, finish with what was heard.
    LaunchedEffect(extending, st.listening, st.partial, st.voiced) {
        if (!extending || !st.listening) return@LaunchedEffect
        // once new words come, the recogniser ends by itself when they stop; only silence is cut short here
        if (st.partial.trim() != st.carried.trim()) return@LaunchedEffect
        // a voice (or a noisy room) with no words yet gets longer before the mic is closed
        kotlinx.coroutines.delay(if (st.voiced) 6000 else 4000)
        speech.stop()
    }
    val debugListen by com.novarise.offgridstudio.Session.debugListen.collectAsState()
    LaunchedEffect(debugListen) {
        val (path, tag) = debugListen ?: return@LaunchedEffect
        com.novarise.offgridstudio.Session.debugListen.value = null
        com.novarise.offgridstudio.i18n.I18n.use(com.novarise.offgridstudio.i18n.Lang.entries.firstOrNull { it.speech == tag } ?: com.novarise.offgridstudio.i18n.Lang.EN)
        result = null; request = ""
        waitedForRest = true // a file has no second half to wait for
        speech.audioSource = runCatching { android.os.ParcelFileDescriptor.open(java.io.File(path), android.os.ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull()
        speech.start(tag)
    }
    LaunchedEffect(st.turn) {
        val heard = st.final ?: return@LaunchedEffect
        if (heard.isBlank()) return@LaunchedEffect
        // The recogniser gives a few guesses; use the one that reads as a request it can act on.
        val options = (listOf(heard) + st.alternatives).distinct()
        val pick = if (app != null) options.firstOrNull { Planner.change(app.plan, it) !is Planner.Declined } ?: heard
                   else Planner.bestOf(options)
        // "Make me an app…" and a pause: the person hasn't finished. Listen for the rest once, then join them.
        // Listening on after a pause brought more words: listen once more, so a sentence said in pieces arrives whole.
        if (finishNow) { finishNow = false; extending = false; process(pick); return@LaunchedEffect }
        if (app == null && extending && pieces < 4 && heard.trim() != lastHeard.trim() && st.error == null) {
            pieces++; lastHeard = heard
            speech.continueAfter(heard)
            return@LaunchedEffect
        }
        if (app == null && !waitedForRest) {
            val r = Planner.build(pick)
            if (r is Planner.Declined && r.picks.isNotEmpty()) {
                waitedForRest = true
                Haptics.tick(ctx)
                speech.continueAfter(pick)
                return@LaunchedEffect
            }
            // A whole request, then a breath: "…with phone number," … "remind me 2 days before".
            // Keep the mic open a few seconds for the rest; silence ends it with what was said.
            // heard in one unbroken session, pauses and all: it is the whole request, so no second listen
            if (r is Planner.Built && !st.continuous) {
                waitedForRest = true
                extending = true
                pieces = 1; lastHeard = pick
                speech.continueAfter(pick)
                return@LaunchedEffect
            }
        }
        extending = false
        process(pick)
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) speech.start(spoken.speech)
        else notify.show("Allow the microphone to speak requests, or type them instead.")
    }

    fun toggleMic() {
        if (st.listening) { if (st.partial.isNotBlank()) done() else speech.stop(); return }
        finishNow = false
        result = null
        request = ""   // a new try must not show the last one's words under "You said"
        waitedForRest = false
        extending = false
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            speech.start(spoken.speech)
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Arrived from the home page with an idea tapped, or the mic pressed there.
    LaunchedEffect(Unit) {
        com.novarise.offgridstudio.Session.prefill?.let { com.novarise.offgridstudio.Session.prefill = null; process(it) }
        if (com.novarise.offgridstudio.Session.autoListen) { com.novarise.offgridstudio.Session.autoListen = false; toggleMic() }
    }

    // Examples in the language being spoken; each one is checked in MultilingualPlannerTest.
    val examples = when (spoken) {
        com.novarise.offgridstudio.i18n.Lang.HI -> if (changing) listOf("फ़ोन नंबर का कॉलम जोड़ो", "2 दिन पहले याद दिलाओ", "फ़िंगरप्रिंट लॉक लगाओ")
            else listOf("मेरे सिलाई के ऑर्डर के लिए ऐप बनाओ", "ट्यूशन फ़ीस का ऐप, 2 दिन पहले याद दिलाओ", "उधार का ऐप जिसमें फ़ोन नंबर हो")
        com.novarise.offgridstudio.i18n.Lang.KN -> if (changing) listOf("ಫೋನ್ ನಂಬರ್ ಕಾಲಮ್ ಸೇರಿಸಿ", "2 ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ", "ಬೆರಳಚ್ಚು ಲಾಕ್ ಹಾಕಿ")
            else listOf("ನನ್ನ ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಆ್ಯಪ್ ಮಾಡಿ", "ಟ್ಯೂಷನ್ ಶುಲ್ಕಕ್ಕೆ ಆ್ಯಪ್, 2 ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ", "ಹಾಲಿನ ಲೆಕ್ಕಕ್ಕೆ ಆ್ಯಪ್ ಮಾಡಿ")
        else -> if (changing) listOf("Add a phone number column", "Remind me 2 days before due", "Lock it with fingerprint", "Open orders with an NFC tag")
            else listOf("Make me an app for my tailoring orders", "App for tuition fees with parent phone, remind me 2 days before", "Repair jobs app with phone and NFC tag")
    }

    Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back")) }
            Text(if (changing) "Change ${app!!.plan.name}" else "Say it", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            OfflinePill(Modifier.padding(end = 12.dp))
        }

        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp)) {
            // Sideways the screen is short: heading on the left, mic on the right, so the mic is never below the fold.
            val wide = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
            val heading: @Composable () -> Unit = {
                Text(
                    if (changing) "What should change?" else if (wide) "What do you want to keep track of?" else "What do you want\nto keep track of?",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (changing) (if (app!!.records.size == 1) "Your 1 entry stays as it is. You'll see the change before it's made." else "Your ${app!!.records.size} entries stay as they are. You'll see the change before it's made.")
                    else "Say it the way you'd tell a helper. The app is built on this phone.",
                    style = MaterialTheme.typography.bodyMedium, color = Ink.soft,
                )
            }
            val mic: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { size ->
                Box(Modifier.padding(vertical = 6.dp).onGloballyPositioned { micTop = it.positionInParent().y.toInt() }, contentAlignment = Alignment.Center) {
                    MicButton(st.listening, st.level, ::toggleMic, size)
                }
            }
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Spacer(Modifier.height(4.dp))
                        heading()
                        Spacer(Modifier.height(14.dp))
                        SegmentedPicker(com.novarise.offgridstudio.i18n.Lang.entries.map { it.native }, lang, ::pickLang, translate = false)
                    }
                    mic(72.dp)
                }
            } else {
                Spacer(Modifier.height(8.dp))
                heading()
                Spacer(Modifier.height(18.dp))
                SegmentedPicker(com.novarise.offgridstudio.i18n.Lang.entries.map { it.native }, lang, ::pickLang, Modifier.align(Alignment.CenterHorizontally), translate = false)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { mic(96.dp) }
            }

            // live transcript
            AnimatedContent(
                targetState = when {
                    st.listening && st.partial.isBlank() -> "…"
                    st.listening -> st.partial
                    request.isNotBlank() -> request   // what was sent, after any fix by typing
                    st.partial.isNotBlank() -> st.partial
                    else -> ""
                },
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "transcript",
                modifier = Modifier.fillMaxWidth().onGloballyPositioned { transcriptTop = it.positionInParent().y.toInt() },
            ) { t ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (t.isEmpty()) {
                        Text("Tap the mic and speak", color = Ink.faint, style = MaterialTheme.typography.bodyLarge)
                    } else {
                        Eyebrow(if (st.listening) "Listening" else "You said")
                        Spacer(Modifier.height(6.dp))
                        Text(if (t == "…") t else "“$t”", style = com.novarise.offgridstudio.ui.theme.Handwriting.copy(fontSize = 25.sp, lineHeight = 34.sp), color = Ink.brand, textAlign = TextAlign.Center)
                        // A misheard word is fixed by typing: the words go into the box below, ready to correct and send.
                        if (!st.listening && t == request && !(typing && typed == request && (result == null || result is Planner.Declined))) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.clip(RoundedCornerShape(50)).background(Ink.card).pressable({ typed = request; result = null; typing = true; focusTick++ })
                                .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Edit, null, tint = Ink.brand, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Fix the words", style = MaterialTheme.typography.labelLarge, color = Ink.ink)
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(st.listening && st.carried.isNotBlank(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Text(if (extending) "Still listening… add more, or pause and it builds by itself." else "Go on: what is the app for?",
                    style = if (extending) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium, color = if (extending) Ink.soft else Ink.brand, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
            if (st.listening && st.partial.isNotBlank() && st.carried.isBlank()) {
                Text("Take your time, short pauses are fine. Stop for a few seconds when done, or tap Done.",
                    style = MaterialTheme.typography.bodyMedium, color = Ink.soft, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
            if (st.listening) {
                Text(if (st.onDevice) "Recognised on this phone" else "Using the phone's speech service",
                    style = MaterialTheme.typography.bodySmall, color = Ink.faint, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
            }

            AnimatedVisibility(st.error != null && result == null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Card(Modifier.fillMaxWidth().padding(top = 14.dp), color = Ink.amberSoft, border = Ink.amberSoft) {
                    Column {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Info, null, tint = Ink.amber, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(st.error.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Ink.ink)
                        }
                        if (st.error?.contains("offline speech pack") == true) {
                            Spacer(Modifier.height(10.dp))
                            GhostButton("Get the offline ${spoken.native} pack", {
                                val ok = speech.downloadOfflinePack(spoken.speech)
                                notify.show(if (ok) "The phone is downloading the speech pack. Try again in a minute." else "Open Settings › Google › Voice › Offline speech recognition to add the language.")
                            }, icon = Icons.Rounded.Download)
                        }
                    }
                }
            }

            // result
            // a rename changes only the name: same plan id, same content, so the name box keeps the keyboard
            AnimatedContent(result, label = "result", contentKey = { (it as? Planner.Built)?.plan?.id ?: it }, transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 6 }) togetherWith fadeOut(tween(120))
            }) { r ->
                when (r) {
                    null -> Spacer(Modifier.height(1.dp))
                    is Planner.Built -> PlanPreview(r.plan, r.understood) { n -> result = r.copy(plan = r.plan.copy(name = n)) }
                    is Planner.Changed -> ChangePreview(r.changes, app?.records?.size ?: 0)
                    is Planner.Declined -> Card(Modifier.fillMaxWidth().padding(top = 16.dp), color = Ink.amberSoft, border = Ink.amberSoft) { Column {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Info, null, tint = Ink.amber, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(r.reason, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (r.picks.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                r.picks.forEachIndexed { i, (label, ask) ->
                                    Stagger(i, step = 35) {
                                        Text(label, style = MaterialTheme.typography.labelLarge, color = Ink.ink,
                                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Ink.card)
                                                .pressable({ typed = ""; process(ask) })
                                                .padding(horizontal = 14.dp, vertical = 9.dp))
                                    }
                                }
                            }
                        }
                    } }
                }
            }

            if (result == null || result is Planner.Declined) {
                Spacer(Modifier.height(18.dp))
                Eyebrow("Try saying")
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    examples.forEach { e ->
                        Text(e, style = MaterialTheme.typography.bodyMedium, color = Ink.ink,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Ink.card)
                                .pressable({ typed = e; typing = true })
                                .padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // bottom: typed input or the action for the result
        Column(Modifier.fillMaxWidth().background(Ink.paper).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            when (val r = result) {
                is Planner.Built -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(if (typing) "Try again" else "Say again", { result = null; request = ""; typed = ""; speech.reset(); focusTick++ }, Modifier.weight(1f))
                    PrimaryButton("Build this app", {
                        Session.pendingBuild = Session.PendingBuild(r.plan, emptyList(), "voice", request, r.understood)
                        nav.navigate("build") { popUpTo("voice?appId={appId}") { inclusive = true } }
                    }, Modifier.weight(1.4f))
                }
                is Planner.Changed -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Cancel", { result = null; request = ""; typed = ""; speech.reset(); focusTick++ }, Modifier.weight(1f))
                    PrimaryButton("Make the change", {
                        Session.pendingBuild = Session.PendingBuild(r.plan, app!!.records, "change", request, emptyList(), appId = app.plan.id, changes = r.changes)
                        nav.navigate("build") { popUpTo("voice?appId={appId}") { inclusive = true } }
                    }, Modifier.weight(1.4f))
                }
                else -> {
                    if (st.listening && st.partial.isNotBlank()) {
                        PrimaryButton(if (changing) "Done" else "Done, build it", { done() }, Modifier.fillMaxWidth())
                    } else {
                    AnimatedVisibility(typing) {
                        OutlinedTextField(
                            typed, { typed = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(typeFocus).onPreviewKeyEvent { e ->
                                // A hardware Enter: act on key-up, so the key-up can't land on another button.
                                if (e.key == Key.Enter || e.key == Key.NumPadEnter) { if (e.type == KeyEventType.KeyUp) submitTyped(); true } else false
                            },
                            singleLine = false, maxLines = 5,
                            placeholder = { Text(if (changing) "e.g. add a phone number column" else "e.g. an app for my tailoring orders", color = Ink.faint) },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Ink.card, unfocusedContainerColor = Ink.card, unfocusedBorderColor = Ink.line),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitTyped() }),
                            trailingIcon = { IconButton({ submitTyped() }, enabled = typed.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, com.novarise.offgridstudio.i18n.tr("Send"), tint = Ink.brand) } },
                        )
                    }
                    if (!typing) GhostButton("Type instead", { typing = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Keyboard)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanPreview(plan: AppPlan, understood: List<String>, onRename: (String) -> Unit) {
    Column(Modifier.padding(top = 18.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column {
                Eyebrow("The app I'll build", color = Ink.brand)
                Spacer(Modifier.height(4.dp))
                // The name can be changed here, before anything is built (a misheard word, a shop's own name).
                var name by remember(plan.id) { mutableStateOf(com.novarise.offgridstudio.i18n.tr(plan.name)) }
                val nameFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.text.BasicTextField(
                        name, { v -> name = v.take(40); if (v.isNotBlank()) onRename(v.trim().take(40)) },
                        textStyle = MaterialTheme.typography.headlineSmall.copy(color = Ink.ink),
                        singleLine = true,
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink.brand),
                        modifier = Modifier.weight(1f).focusRequester(nameFocus),
                    )
                    // the pencil is a button too: it opens the name for typing, like tapping the name
                    Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).then(Modifier.clickable { nameFocus.requestFocus() }), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Edit, com.novarise.offgridstudio.i18n.tr("Rename"), tint = Ink.faint, modifier = Modifier.size(18.dp))
                    }
                }
                if (understood.any { it.contains("made from your words") }) {
                    Text("Made from your words. Tap the name to change it.", style = MaterialTheme.typography.bodySmall, color = Ink.faint)
                }
                Spacer(Modifier.height(12.dp))
                plan.columns.forEachIndexed { i, c ->
                    Stagger(i, 60) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (c.type == com.novarise.offgridstudio.data.FieldType.CHOICE && c.options.isNotEmpty())
                                // a dropdown says what it will offer
                                Tag(com.novarise.offgridstudio.i18n.tr("Dropdown") + ": " + c.options.joinToString(" · ") { com.novarise.offgridstudio.i18n.tr(it) },
                                    color = Ink.brand, bg = Ink.brandSoft, modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false))
                            else if (c.formula != null) Tag(com.novarise.offgridstudio.i18n.tr("Worked out"), color = Ink.green, bg = Ink.greenSoft)
                            else Tag(c.type.label)
                        }
                    }
                }
                if (understood.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    understood.filter { !it.startsWith("Kind of app") && !it.startsWith("Column") }.forEachIndexed { i, line ->
                        val out = line.startsWith("Left out")
                        Stagger(plan.columns.size + i, 60) {
                            Text(if (out) line else "•  $line", style = MaterialTheme.typography.bodyMedium,
                                color = if (out) Ink.amber else Ink.soft,
                                modifier = Modifier.padding(vertical = 2.dp).then(
                                    if (out) Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Ink.amberSoft).padding(horizontal = 10.dp, vertical = 6.dp) else Modifier))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Eyebrow("Ready-made parts")
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            plan.parts().forEachIndexed { i, p -> Stagger(i, 50) { Tag(p, color = Ink.brandDeep, bg = Ink.brandSoft) } }
        }
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.Text(plan.planText(), style = MaterialTheme.typography.bodySmall, color = Ink.soft,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ink.lineSoft).horizontalScroll(rememberScrollState()).padding(12.dp))
    }
}

/** "+" for what is added, "−" for what is hidden or turned off, "↻" for what is renamed or now worked out differently. */
internal fun changeMark(c: String): Pair<String, androidx.compose.ui.graphics.Color> = when {
    Regex("hidden|removed|turned off|No .* column to remove|couldn't|isn't|doesn't|There is no").containsMatchIn(c) -> "−" to Ink.red
    Regex("renamed|replaced|instead of|now worked out|choices:|Total of").containsMatchIn(c) -> "↻" to Ink.brand
    else -> "+" to Ink.green
}

@Composable
private fun ChangePreview(changes: List<String>, entries: Int) {
    Card(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Column {
            Eyebrow("What will change", color = Ink.brand)
            Spacer(Modifier.height(8.dp))
            changes.forEachIndexed { i, c ->
                Stagger(i, 80) {
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (mark, tint) = changeMark(c)
                        Text(mark, style = MaterialTheme.typography.titleMedium, color = tint, modifier = Modifier.width(18.dp))
                        Text(c, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(if (entries == 1) "Your 1 entry stays exactly as it is. You can undo this change later." else "Your $entries entries stay exactly as they are. You can undo this change later.",
                style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
        }
    }
}
