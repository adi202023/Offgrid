package com.novarise.offgridstudio.ui.screens

import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.unit.sp
import com.novarise.offgridstudio.ui.components.HandwrittenCycle
import androidx.compose.foundation.lazy.grid.itemsIndexed

import com.novarise.offgridstudio.ui.components.pressTilt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.Session
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.platform.Fingerprint
import com.novarise.offgridstudio.platform.NfcBus
import com.novarise.offgridstudio.platform.Reminders
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import com.novarise.offgridstudio.ui.components.AnimatedRupees
import com.novarise.offgridstudio.ui.components.Opening
import com.novarise.offgridstudio.ui.components.Rule
import com.novarise.offgridstudio.ui.components.Settle
import com.novarise.offgridstudio.ui.components.doubleUnderline
import com.novarise.offgridstudio.ui.components.reducedMotion
import com.novarise.offgridstudio.ui.components.ruledPaper
import com.novarise.offgridstudio.ui.components.seg
import com.novarise.offgridstudio.ui.components.sharedThing
import com.novarise.offgridstudio.ui.theme.Display
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.border
import com.novarise.offgridstudio.ui.components.pressableLong
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.Eyebrow
import com.novarise.offgridstudio.ui.components.NotebookArt
import com.novarise.offgridstudio.ui.components.OfflinePill
import com.novarise.offgridstudio.ui.components.Stagger
import com.novarise.offgridstudio.ui.components.Tag
import com.novarise.offgridstudio.ui.components.pressable
import com.novarise.offgridstudio.ui.theme.Ink
import com.novarise.offgridstudio.ui.theme.Numbers

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val apps by store.apps.collectAsState()
    var byName by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val notify = LocalNotify.current
    var showCheck by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<BuiltApp?>(null) }
    val lang = com.novarise.offgridstudio.i18n.I18n.lang

    fun ask(text: String? = null, listen: Boolean = false) {
        Session.pendingScan.value = null
        Session.prefill = text
        Session.autoListen = listen
        nav.navigate("voice")
    }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val full: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope) -> androidx.compose.foundation.lazy.grid.GridItemSpan =
            { androidx.compose.foundation.lazy.grid.GridItemSpan(it.maxLineSpan) }
        item(span = full, key = "top") {
            Column {
                HomeHeader(onCheck = { showCheck = true })
                Spacer(Modifier.height(26.dp))
                HomeTitle()
                Spacer(Modifier.height(18.dp))
                MicDial { ask(listen = true) }
                Spacer(Modifier.height(20.dp))
                var tab by rememberSaveable { mutableStateOf(2) } // 0 none, 1 type, 2 ideas (open by default)
                ModeBar(
                    onType = { tab = if (tab == 1) 0 else 1 },
                    onScan = { Session.pendingScan.value = null; nav.navigate("scan") },
                    onIdeas = { tab = if (tab == 2) 0 else 2 },
                    active = tab,
                )
                androidx.compose.animation.AnimatedVisibility(tab == 1) {
                    Column { Spacer(Modifier.height(14.dp)); AskBar(lang, autoFocus = true, onSpeak = { ask(listen = true) }, onSubmit = { ask(it) }, onScan = { Session.pendingScan.value = null; nav.navigate("scan") }) }
                }
                androidx.compose.animation.AnimatedVisibility(tab == 2) {
                    Row(Modifier.padding(top = 14.dp).fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ideasFor(lang).forEach { (emoji, label, request) -> IdeaChip(emoji, label) { ask(request) } }
                    }
                }
                com.novarise.offgridstudio.ui.components.LeftoverCopies(apps)
                Spacer(Modifier.height(26.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your apps", style = MaterialTheme.typography.titleLarge, color = Ink.ink)
                    Spacer(Modifier.width(8.dp))
                    if (apps.isNotEmpty()) Text(com.novarise.offgridstudio.i18n.digits("${apps.size}"),
                        style = MaterialTheme.typography.labelLarge.merge(Numbers), color = Ink.soft,
                        modifier = Modifier.clip(CircleShape).background(Ink.line).padding(horizontal = 9.dp, vertical = 2.dp))
                    Spacer(Modifier.weight(1f))
                    if (apps.size > 1) Row(
                        Modifier.clip(CircleShape).background(Ink.card).border(1.dp, Ink.line, CircleShape)
                            .clickable { byName = !byName }.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, null, tint = Ink.brand, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (byName) "A to Z" else "Recently used", style = MaterialTheme.typography.labelMedium, color = Ink.ink)
                    }
                    if (apps.size > 1) Box(
                        Modifier.padding(start = 6.dp).size(34.dp).clip(CircleShape).background(if (searching) Ink.brandSoft else Ink.card)
                            .border(1.dp, Ink.line, CircleShape).clickable { searching = !searching; if (!searching) query = "" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, com.novarise.offgridstudio.i18n.tr(if (searching) "Close" else "Search apps"), tint = Ink.ink, modifier = Modifier.size(18.dp)) }
                }
                androidx.compose.animation.AnimatedVisibility(searching) {
                    androidx.compose.material3.OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 12.dp),
                        placeholder = { Text("Search your apps") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                }
            }
        }
        if (apps.isEmpty()) {
            item(span = full, key = "empty") {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(1.5.dp, Ink.line, RoundedCornerShape(20.dp)).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    NotebookArt(Modifier.size(72.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("No apps yet", style = MaterialTheme.typography.titleMedium)
                    Text("Tap the mic and say what you keep track of. Your apps show up here.",
                        style = MaterialTheme.typography.bodyMedium, color = Ink.soft, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        val shown = apps.filter { query.isBlank() || it.plan.name.contains(query.trim(), true) }
            .let { l -> if (byName) l.sortedBy { it.plan.name.lowercase() } else l.sortedByDescending { lastUsed(it) } }
        itemsIndexed(shown, key = { _, a -> a.plan.id }, span = { _, _ -> full(this) }) { i, app ->
            Box(Modifier.animateItem(fadeInSpec = tween(260), placementSpec = spring(dampingRatio = 0.8f, stiffness = 380f), fadeOutSpec = tween(200))) {
                Stagger(i, 50) { AppTile(app, onOpen = { nav.navigate("app/${app.plan.id}") }, onLong = { deleting = app }) }
            }
        }
    }
    }
    com.novarise.offgridstudio.ui.components.StatusBarBacking()

    deleting?.let { app ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${app.plan.name}?") },
            text = { Text("This removes the app and ${if (app.records.size == 1) "its 1 entry" else "its ${app.records.size} entries"} from this phone. It can't be undone.") },
            confirmButton = {
                TextButton({
                    app.records.forEach { Reminders.cancel(ctx, it.id) }
                    app.plan.columns.filter { it.type == com.novarise.offgridstudio.data.FieldType.PHOTO }.forEach { c -> app.records.forEach { com.novarise.offgridstudio.platform.Photos.file(ctx, it[c.key])?.delete() } }
                    store.delete(app.plan.id); deleting = null
                    notify.show("${app.plan.name} deleted")
                }) { Text("Delete", color = Ink.red) }
            },
            dismissButton = { TextButton({ deleting = null }) { Text("Keep") } },
        )
    }

    if (showCheck) {
        ModalBottomSheet({ showCheck = false }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.card) { PhoneCheck() }
    }
}

/** One-tap starting points, in the language of the screen. Each request is one the planner is tested on. */
private fun ideasFor(lang: com.novarise.offgridstudio.i18n.Lang): List<Triple<String, String, String>> = when (lang) {
    com.novarise.offgridstudio.i18n.Lang.HI -> listOf(
        Triple("📦", "Shop stock & profit", "मेरी कपड़ों की दुकान के लिए ऐप बनाओ जिसमें सामान का नाम, मात्रा, खरीद कीमत, बिक्री कीमत और मुनाफ़ा हो"),
        Triple("📒", "Credit book", "ग्राहक का नाम, फ़ोन नंबर और बकाया रकम के साथ उधार खाता बनाओ और नियत तारीख से 2 दिन पहले याद दिलाओ"),
        Triple("✂️", "Tailor orders", "मेरे सिलाई के ऑर्डर के लिए ऐप बनाओ"),
        Triple("🥛", "Milk account", "दूध वालों का हिसाब रखना है"),
        Triple("📚", "Tuition fees", "ट्यूशन के बच्चों की फ़ीस का हिसाब"),
    )
    com.novarise.offgridstudio.i18n.Lang.KN -> listOf(
        Triple("✂️", "Tailor orders", "ಟೈಲರ್ ಆರ್ಡರ್‌ಗಳಿಗೆ ಗ್ರಾಹಕರ ಹೆಸರು, ಫೋನ್ ನಂಬರ್, ಬಟ್ಟೆ, ಡೆಲಿವರಿ ದಿನಾಂಕ ಮತ್ತು ಬಾಕಿ ಇರುವ ಆ್ಯಪ್ ಮಾಡಿ"),
        Triple("🧮", "Profit & GST calculator", "ಖರ್ಚು ಮತ್ತು ಜಿಎಸ್ಟಿ ನಂತರ ಎಷ್ಟು ಲಾಭ ಸಿಗುತ್ತದೆ ಎಂದು ಲೆಕ್ಕ ಹಾಕುವ ಕ್ಯಾಲ್ಕುಲೇಟರ್ ಮಾಡಿ"),
        Triple("🥛", "Milk account", "ಹಾಲಿನ ಲೆಕ್ಕ ಇಡಬೇಕು"),
        Triple("📚", "Tuition fees", "ಟ್ಯೂಷನ್ ಮಕ್ಕಳ ಶುಲ್ಕದ ಲೆಕ್ಕ"),
        Triple("📒", "Credit book", "ಯಾರು ಎಷ್ಟು ಸಾಲ ಕೊಡಬೇಕು"),
    )
    else -> listOf(
        Triple("📦", "Shop stock & profit", "make an app for my shop with item name, size dropdown small medium large, quantity, cost price, selling price, profit and gst, remind me when stock is low"),
        Triple("✂️", "Tailor orders", "make a tailor orders app with customer name, phone number, cloth type, measurements, delivery date, advance paid and balance, remind me 1 day before delivery"),
        Triple("📒", "Credit book", "make a kirana credit book with customer name, phone, amount given, amount paid, balance, payment mode dropdown cash upi card and remind me 2 days before due date"),
        Triple("🧮", "Profit & GST calculator", "make a calculator to find my profit based on expenses and after gst what profit will i get"),
        Triple("📚", "Tuition fees", "make a tuition fees app with student name, class, parent phone, monthly fee, paid or not and remind me on due date"),
        Triple("👷", "Labour wages", "make a labour attendance app with worker name, days worked, daily wage and total pay"),
    )
}

/** The one way in: a real message box. Type right here and send, tap the mic to speak, or the camera to scan a page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AskBar(lang: com.novarise.offgridstudio.i18n.Lang, autoFocus: Boolean = false, onSpeak: () -> Unit, onSubmit: (String) -> Unit, onScan: () -> Unit) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "ask")
    val glow by t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1800), androidx.compose.animation.core.RepeatMode.Reverse), label = "glow")
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val send = { val q = text.trim(); if (q.isNotEmpty()) { keyboard?.hide(); text = ""; onSubmit(q) } }
    fun startTyping() { focus.requestFocus(); keyboard?.show() }
    LaunchedEffect(Unit) { if (autoFocus) { kotlinx.coroutines.delay(120); startTyping() } }
    // keep the box above the keyboard: scroll it into view once the keyboard has opened
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val imeUp = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    // and again as the text grows onto more lines, so the box and its Build button never slide under the keyboard
    // (keyed on the text: a new key restarts the wait, so it scrolls once typing pauses, not at every letter)
    LaunchedEffect(focused, imeUp, text) { if (focused && imeUp) { kotlinx.coroutines.delay(150); bring.bringIntoView() } }
    Column(
        Modifier.fillMaxWidth().bringIntoViewRequester(bring)
            .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Ink.brand.copy(alpha = 0.25f), spotColor = Ink.brand.copy(alpha = 0.25f))
            .clip(RoundedCornerShape(26.dp)).background(Ink.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) Ink.brand else Ink.brand.copy(alpha = 0.12f + 0.18f * glow), RoundedCornerShape(26.dp))
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = text, onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp, max = 160.dp).focusRequester(focus)
                .onFocusChanged { focused = it.isFocused },
            textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, color = Ink.ink),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Ink.brand),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                imeAction = androidx.compose.ui.text.input.ImeAction.Send),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { send() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                    if (text.isEmpty()) {
                        if (focused) Text("Type what you want to keep track of…", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal), color = Ink.faint)
                        else HandwrittenCycle(
                            when (lang) {
                                com.novarise.offgridstudio.i18n.Lang.HI -> listOf("मेरे सिलाई के ऑर्डर के लिए ऐप बनाओ", "दूध वालों का हिसाब रखना है", "किसने कितना उधार लिया, कब से")
                                com.novarise.offgridstudio.i18n.Lang.KN -> listOf("ನನ್ನ ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಆ್ಯಪ್ ಮಾಡಿ", "ಹಾಲಿನ ಲೆಕ್ಕ ಇಡಬೇಕು", "ಯಾರು ಎಷ್ಟು ಸಾಲ ಕೊಡಬೇಕು")
                                else -> listOf("Make a gym members app with fee due date…", "Track my plant watering every 3 days…", "Cricket team scores with runs and wickets…", "Wedding guest list with RSVP dropdown…")
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal), color = Ink.faint, rule = 0f,
                        )
                    }
                    inner()
                }
            },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (text.isEmpty()) {
                Row(Modifier.clip(RoundedCornerShape(50)).clickable { startTyping() }.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Keyboard, null, tint = Ink.soft, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Type", style = MaterialTheme.typography.labelLarge, color = Ink.soft)
                }
            } else {
                Row(Modifier.clip(RoundedCornerShape(50)).clickable { text = "" }.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Close, null, tint = Ink.soft, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear", style = MaterialTheme.typography.labelLarge, color = Ink.soft)
                }
            }
            Row(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onScan).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CameraAlt, null, tint = Ink.soft, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan a page", style = MaterialTheme.typography.labelLarge, color = Ink.soft)
            }
            Spacer(Modifier.weight(1f))
            val typing = text.isNotBlank()
            Box(Modifier.size(58.dp).graphicsLayer { val s = if (typing) 1f else 1f + 0.04f * glow; scaleX = s; scaleY = s }
                .shadow(8.dp, CircleShape, spotColor = Ink.brand).clip(CircleShape)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(if (typing) listOf(Ink.brand, Ink.brand) else listOf(Color(0xFFD9541F), Ink.brand)))
                .pressable(onClick = { if (typing) send() else onSpeak() })
                .semantics { contentDescription = com.novarise.offgridstudio.i18n.tr(if (typing) "Build" else "Say it") },
                contentAlignment = Alignment.Center) {
                Icon(if (typing) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun IdeaChip(emoji: String, label: String, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Ink.card).border(1.dp, Ink.line, RoundedCornerShape(50))
        .pressable(onClick).padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Text(emoji, fontSize = 16.sp)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Ink.ink, maxLines = 1)
    }
}

private fun lastUsed(app: BuiltApp): Long = maxOf(app.plan.createdAt, app.records.maxOfOrNull { it.updatedAt } ?: 0L)

private fun ago(t: Long): String {
    val m = ((System.currentTimeMillis() - t) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> "just now"
        m < 60 -> "${m}m ago"
        m < 60 * 24 -> "${m / 60}h ago"
        m < 60 * 48 -> "Yesterday"
        else -> "${m / (60 * 24)}d ago"
    }
}

/** One app as a card: its symbol, its name, how much is in it and when it was last used, and the one thing that matters now. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: BuiltApp, onOpen: () -> Unit, onLong: () -> Unit) {
    val p = app.plan
    val hidden = p.lock && p.id !in Session.unlocked
    val open = p.doneColumn?.let { d -> app.records.filter { it[d.key] != "yes" } } ?: app.records
    val total = p.totalKey?.takeIf { !hidden }?.let { Values.total(p, open) }
    val dues = if (hidden || !p.datesAreDue) emptyList() else p.dateColumn?.let { dc ->
        open.mapNotNull { r -> Values.dueLabel(r[dc.key])?.let { r to it } }.filter { it.second.second >= -30 }
    }.orEmpty()
    val late = dues.count { it.second.second < 0 }
    val next = dues.minByOrNull { it.second.second }
    val low = if (hidden) 0 else app.records.count { Values.lowStock(p, it) }
    val look = remember(p.name, p.id, p.kind) { com.novarise.offgridstudio.platform.AppIcon.look(p) }
    val hue = (look.hue + (kotlin.math.abs(p.id.hashCode()) % 9 - 4) * 22f + 360f) % 360f
    val warm = ((hue / 60f).toInt() % 2 == 0)
    val accent = if (warm) Ink.brand else Ink.ink
    val badge = if (warm) Ink.brandSoft else Ink.greenSoft
    var menu by remember { mutableStateOf(false) }
    val money = total?.takeIf { app.records.isNotEmpty() }?.let { (Values.rupees(it) + " " + p.column(p.totalKey)?.name.orEmpty().let { n -> if (com.novarise.offgridstudio.i18n.I18n.lang == com.novarise.offgridstudio.i18n.Lang.EN) n.lowercase() else com.novarise.offgridstudio.i18n.tr(n) }).trim() }
    Row(
        Modifier.fillMaxWidth().pressTilt(0.4f).clip(RoundedCornerShape(20.dp))
            .background(Ink.card)
            .border(1.dp, Ink.line, RoundedCornerShape(20.dp))
            .pressableLong(onOpen, onLong).padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(badge), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Text(if (p.isTool) "🧮" else look.symbol, fontSize = 22.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).sharedThing("name-${p.id}"))
                if (p.lock) Icon(Icons.Rounded.Fingerprint, com.novarise.offgridstudio.i18n.tr("Locked"), tint = Ink.faint, modifier = Modifier.padding(start = 6.dp).size(15.dp))
                if (p.reminder != null) Icon(Icons.Rounded.NotificationsActive, com.novarise.offgridstudio.i18n.tr("Reminders on"), tint = Ink.faint, modifier = Modifier.padding(start = 4.dp).size(15.dp))
                if (p.nfc) Icon(Icons.Rounded.Nfc, com.novarise.offgridstudio.i18n.tr("NFC"), tint = Ink.faint, modifier = Modifier.padding(start = 4.dp).size(15.dp))
            }
            val count = if (p.isTool) "Calculator" else if (app.records.size == 1) "1 entry" else "${app.records.size} entries"
            Text(com.novarise.offgridstudio.i18n.tr(count) + " · " + com.novarise.offgridstudio.i18n.tr(ago(lastUsed(app))), style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            val (icon, line, tint) = when {
                low > 0 -> Triple(Icons.Rounded.Error, listOfNotNull(com.novarise.offgridstudio.i18n.tr("$low low stock"), money).joinToString(" · "), Ink.red)
                late > 0 -> Triple(Icons.Rounded.Warning, listOfNotNull(com.novarise.offgridstudio.i18n.tr("$late overdue"), money).joinToString(" · "), Ink.ink)
                next != null -> {
                    val (r, d) = next
                    val who = p.titleColumn?.let { r[it.key] }.orEmpty()
                    Triple(Icons.Rounded.Event, if (who.isBlank()) d.first else "$who, ${d.first.replaceFirstChar { it.lowercase() }}",
                        if (d.second <= 1) Ink.amber else Ink.ink)
                }
                money != null -> Triple(null, money, Ink.ink)
                !hidden && app.records.isNotEmpty() -> Triple(null, app.records.maxByOrNull { it.updatedAt }
                    ?.let { r -> p.titleColumn?.let { r[it.key] } }?.takeIf { it.isNotBlank() }?.let { "Latest: $it" } ?: "Up to date", Ink.ink)
                hidden -> Triple(Icons.Rounded.Fingerprint, "Locked", Ink.soft)
                else -> Triple(null, if (p.isTool) "Tap to open" else "Add the first entry", Ink.brand)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
                else Box(Modifier.size(5.dp).clip(CircleShape).background(tint))
                Spacer(Modifier.width(6.dp))
                Text(line, style = MaterialTheme.typography.bodySmall.merge(Numbers), color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            androidx.compose.material3.IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, com.novarise.offgridstudio.i18n.tr("More"), tint = Ink.soft) }
            androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                androidx.compose.material3.DropdownMenuItem({ Text("Open") }, { menu = false; onOpen() })
                androidx.compose.material3.DropdownMenuItem({ Text("Delete", color = Ink.red) }, { menu = false; onLong() })
            }
        }
    }
}

/** A live check of the phone parts Offgrid Studio uses. */
@Composable
private fun PhoneCheck() {
    val ctx = LocalContext.current
    val nfc by NfcBus.enabled.collectAsState()
    val pm = ctx.packageManager
    val perms = runCatching { pm.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toList() }.getOrNull().orEmpty()
    val noInternet = Manifest.permission.INTERNET !in perms
    val onDeviceSpeech = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
    val anySpeech = SpeechRecognizer.isRecognitionAvailable(ctx)
    val fp = Fingerprint.problem(ctx)
    Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 26.dp).navigationBarsPadding()) {
        Text("Phone check", style = MaterialTheme.typography.headlineSmall)
        Text("What Offgrid Studio can use on this phone, right now.", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
        Spacer(Modifier.height(16.dp))
        var row = 0
        @Composable fun next(content: @Composable () -> Unit) = Stagger(row++, 60, content)
        next { CheckRow(Icons.Rounded.WifiOff, "No internet", if (noInternet) "This app has no internet permission at all" else "Internet permission found", noInternet) }
        next { CheckRow(Icons.Rounded.TextFields, "Reading handwriting", "Built into the app (English, Hindi and Kannada script)", true) }
        next { CheckRow(Icons.Rounded.Mic, "Understanding speech",
            when { onDeviceSpeech -> "On-device recogniser ready"; anySpeech -> "System recogniser, offline pack preferred"; else -> "No recogniser — type requests instead" },
            onDeviceSpeech || anySpeech) }
        if (onDeviceSpeech) next { SpeechPacks() }
        next { CheckRow(Icons.Rounded.Nfc, "NFC tags", when (nfc) { true -> "Ready"; false -> "Turned off in Settings"; null -> "This phone has no NFC" }, nfc == true) }
        next { CheckRow(Icons.Rounded.Fingerprint, "Fingerprint lock", fp ?: "Ready", fp == null) }
    }
}

/** Which of English, Hindi and Kannada the phone can hear offline, with one button to fetch the rest. */
@Composable
private fun SpeechPacks() {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    val langs = com.novarise.offgridstudio.i18n.Lang.entries
    var installed by remember { mutableStateOf<List<String>?>(null) }
    var supported by remember { mutableStateOf<List<String>>(emptyList()) }
    var asked by remember { mutableIntStateOf(0) }
    // After asking, look again every few seconds for a minute: the phone downloads in the background.
    LaunchedEffect(asked) {
        repeat(if (asked == 0) 1 else 12) { n ->
            if (n > 0 || asked > 0) kotlinx.coroutines.delay(5000)
            com.novarise.offgridstudio.platform.Speech.packs(ctx) { i, s -> installed = i; supported = s }
        }
    }
    val covers = com.novarise.offgridstudio.platform.Speech.Companion::covers
    val have = installed?.let { i -> langs.filter { covers(i, it.speech) } }
    val missing = have?.let { h -> langs - h.toSet() }.orEmpty()
    val loading = installed.orEmpty().filter { it.endsWith("…") }.map { it.removeSuffix("…") }
    val fetchable = missing.filter { l -> covers(supported, l.speech) && !covers(loading, l.speech) }
    val coming = missing.filter { l -> covers(loading, l.speech) }
    val notOffered = missing - fetchable.toSet() - coming.toSet()
    val names = { l: List<com.novarise.offgridstudio.i18n.Lang> -> l.joinToString(", ") { it.native } }
    Column {
        CheckRow(Icons.Rounded.Translate, "Offline speech packs",
            when {
                have == null -> "Checking…"
                missing.isEmpty() -> "All three on this phone: ${names(have)}"
                have.isEmpty() -> "Missing: ${names(missing)}"
                else -> "On this phone: ${names(have)}. Missing: ${names(missing)}"
            }, have != null && missing.isEmpty())
        val note = Modifier.padding(start = 50.dp, bottom = 6.dp)
        if (coming.isNotEmpty()) Text("Downloading: ${names(coming)}", style = MaterialTheme.typography.bodySmall, color = Ink.brand, modifier = note)
        if (notOffered.isNotEmpty()) Text("This phone has no offline pack for ${names(notOffered)}. Speaking it needs the internet; typing it works offline.",
            style = MaterialTheme.typography.bodySmall, color = Ink.amber, modifier = note)
        if (fetchable.isNotEmpty()) {
            com.novarise.offgridstudio.ui.components.GhostButton("Download the missing packs", {
                val ok = com.novarise.offgridstudio.platform.Speech(ctx).downloadOfflinePacks(fetchable.map { it.speech })
                notify.show(if (ok) "The phone is downloading ${names(fetchable)}. It needs the internet once; after that it works offline."
                    else "Open Settings › Google › Voice › Offline speech recognition to add the language.")
                asked++
            }, icon = Icons.Rounded.Download, modifier = note)
        }
    }
}

/** EN / हि / ಕ: the language of every screen, the read-aloud voice and the first choice for speaking. */
@Composable
private fun LanguageSwitch() {
    val ctx = LocalContext.current
    val now = com.novarise.offgridstudio.i18n.I18n.lang
    Row(Modifier.padding(end = 4.dp).clip(RoundedCornerShape(10.dp)).background(Ink.lineSoft).padding(2.dp)) {
        com.novarise.offgridstudio.i18n.Lang.entries.forEach { l ->
            val on = l == now
            val bg by androidx.compose.animation.animateColorAsState(if (on) Ink.card else Color.Transparent, label = "lang")
            androidx.compose.material3.Text(
                when (l) { com.novarise.offgridstudio.i18n.Lang.EN -> "EN"; com.novarise.offgridstudio.i18n.Lang.HI -> "हि"; else -> "ಕ" },
                style = MaterialTheme.typography.labelLarge, color = if (on) Ink.ink else Ink.soft,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg)
                    .clickable { com.novarise.offgridstudio.i18n.I18n.set(ctx, l) }
                    .semantics { contentDescription = l.native }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun CheckRow(icon: ImageVector, title: String, detail: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Ink.lineSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Ink.ink, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
        }
        val pop = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(220); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (ok) Ink.green else Ink.amber,
            modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) })
    }
}


// ---- the top of Home, after the opening: header, question, the mic dial and the three ways in ----

private val Flame = Color(0xFFFF6A1F)
private val Ember = Color(0xFFE5500C)

@Composable
private fun HomeHeader(onCheck: () -> Unit) {
    val ctx = LocalContext.current
    val now = com.novarise.offgridstudio.i18n.I18n.lang
    var langOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    Row(Modifier.statusBarsPadding().padding(top = 10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.novarise.offgridstudio.R.drawable.og_logo), null, Modifier.size(30.dp))
        Spacer(Modifier.width(8.dp))
        Text(androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.ExtraBold)); append("Offgrid"); pop(); append(" Studio")
        }, style = MaterialTheme.typography.titleLarge.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif, fontWeight = FontWeight.Normal, letterSpacing = (-0.5).sp), color = Ink.ink)
        Spacer(Modifier.weight(1f))
        Box {
            Row(Modifier.shadow(4.dp, RoundedCornerShape(50), ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
                .clip(RoundedCornerShape(50)).background(Ink.card).clickable { langOpen = true }
                .semantics { contentDescription = now.native }
                .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, null, tint = Ink.ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                androidx.compose.material3.Text(code(now), style = MaterialTheme.typography.labelLarge, color = Ink.ink)
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Ink.ink, modifier = Modifier.size(18.dp))
            }
            androidx.compose.material3.DropdownMenu(langOpen, { langOpen = false }) {
                com.novarise.offgridstudio.i18n.Lang.entries.forEach { l ->
                    androidx.compose.material3.DropdownMenuItem(text = { androidx.compose.material3.Text(l.native) },
                        onClick = { langOpen = false; com.novarise.offgridstudio.i18n.I18n.set(ctx, l) })
                }
            }
        }
        Box {
            IconButton({ moreOpen = true }) { Icon(Icons.Rounded.MoreHoriz, com.novarise.offgridstudio.i18n.tr("More"), tint = Ink.ink) }
            androidx.compose.material3.DropdownMenu(moreOpen, { moreOpen = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Phone check") },
                    leadingIcon = { Icon(Icons.Rounded.PhonelinkSetup, null) }, onClick = { moreOpen = false; onCheck() })
            }
        }
    }
}

private fun code(l: com.novarise.offgridstudio.i18n.Lang) = when (l) { com.novarise.offgridstudio.i18n.Lang.EN -> "EN"; com.novarise.offgridstudio.i18n.Lang.HI -> "हि"; else -> "ಕ" }

@Composable
private fun HomeTitle() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("What will you build?", style = MaterialTheme.typography.displaySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 32.sp, letterSpacing = (-1).sp),
            color = Ink.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.drawBehind {
                // a hand-drawn orange stroke under the end of the question
                val y = size.height - 2.dp.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width * 0.62f, y + 1.dp.toPx())
                    quadraticTo(size.width * 0.8f, y - 3.dp.toPx(), size.width * 0.93f, y - 2.dp.toPx())
                }
                drawPath(path, Flame, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            })
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.VerifiedUser, null, tint = Color(0xFF3F7D62), modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Works offline, on this phone", style = MaterialTheme.typography.bodyLarge, color = Ink.soft)
        }
    }
}

/** The big orange button in a steel dial, with a sound wave on each side. Tap to speak. */
@Composable
private fun MicDial(onSpeak: () -> Unit) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "dial")
    val phase by t.animateFloat(0f, 6.2832f, androidx.compose.animation.core.infiniteRepeatable(tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "wave")
    val still = com.novarise.offgridstudio.ui.components.reducedMotion()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val cy = size.height / 2
                val gap = 4.dp.toPx(); val w = 3.5.dp.toPx()
                val inner = 90.dp.toPx()
                val n = ((size.width / 2 - inner) / (w + gap)).toInt()
                for (side in listOf(-1, 1)) for (i in 0 until n) {
                    val x = size.width / 2 + side * (inner + i * (w + gap))
                    val far = i.toFloat() / n
                    val env = (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(far * 7.5f + 0.6f))) * (1f - far).let { it * it }
                    val wob = if (still) 0.7f else 0.55f + 0.45f * kotlin.math.sin(phase + i * 0.7f).let { kotlin.math.abs(it) }
                    val h = (5.dp.toPx() + 70.dp.toPx() * env * wob)
                    val c = when { far > 0.82f -> Color(0xFF4A4038); far > 0.62f -> Color(0xFFF7B98F); else -> Flame }
                    drawLine(c, androidx.compose.ui.geometry.Offset(x, cy - h / 2), androidx.compose.ui.geometry.Offset(x, cy + h / 2), w, androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            // steel ring with ticks
            Box(Modifier.size(170.dp).shadow(14.dp, CircleShape, spotColor = Color(0x55000000)).clip(CircleShape)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFDFDFC), Color(0xFFC9C6C1), Color(0xFFF3F2EF))))
                .drawBehind {
                    val r = size.minDimension / 2
                    for (k in 0 until 72) {
                        val a = k * 6.2832f / 72
                        val o = r - 3.dp.toPx(); val l = if (k % 6 == 0) 9.dp.toPx() else 5.dp.toPx()
                        drawLine(Color(0x66403A33), center + androidx.compose.ui.geometry.Offset(kotlin.math.cos(a) * o, kotlin.math.sin(a) * o),
                            center + androidx.compose.ui.geometry.Offset(kotlin.math.cos(a) * (o - l), kotlin.math.sin(a) * (o - l)), 1.dp.toPx())
                    }
                }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(132.dp).shadow(8.dp, CircleShape, spotColor = Ember).clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFFFF9A4D), Flame, Ember), center = androidx.compose.ui.geometry.Offset(150f, 110f), radius = 380f))
                    .pressable(onClick = onSpeak)
                    .semantics { contentDescription = com.novarise.offgridstudio.i18n.tr("Tap to speak") },
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(54.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Tap to speak", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Ink.ink)
    }
}

@Composable
private fun ModeBar(onType: () -> Unit, onScan: () -> Unit, onIdeas: () -> Unit, active: Int) {
    Row(Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(24.dp), ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
        .clip(RoundedCornerShape(24.dp)).background(Ink.card).height(IntrinsicSize.Min).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        @Composable fun Slot(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, click: () -> Unit) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClick = click).padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = if (on) Flame else Ink.ink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), color = if (on) Flame else Ink.ink, maxLines = 1)
            }
        }
        @Composable fun Rule() = Box(Modifier.width(1.dp).fillMaxHeight(0.6f).background(Ink.line))
        Slot(Icons.Rounded.Edit, "Type", active == 1, onType)
        Rule()
        Slot(Icons.Rounded.DocumentScanner, "Scan page", false, onScan)
        Rule()
        Slot(Icons.Rounded.Lightbulb, "Ideas", active == 2, onIdeas)
    }
}
