package com.novarise.offgridstudio.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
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
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val full: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope) -> androidx.compose.foundation.lazy.grid.GridItemSpan =
            { androidx.compose.foundation.lazy.grid.GridItemSpan(it.maxLineSpan) }
        item(span = full, key = "top") {
            Column {
                Row(Modifier.statusBarsPadding().padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Ink.brand), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Offgrid Studio", style = MaterialTheme.typography.titleMedium.copy(fontFamily = Display), color = Ink.ink)
                    Spacer(Modifier.weight(1f))
                    LanguageSwitch()
                    IconButton({ showCheck = true }) { Icon(Icons.Rounded.PhonelinkSetup, com.novarise.offgridstudio.i18n.tr("Phone check"), tint = Ink.soft) }
                }
                Spacer(Modifier.height(22.dp))
                Text("What should we build today?", style = MaterialTheme.typography.displaySmall, color = Ink.ink)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WifiOff, null, tint = Ink.faint, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Works offline, on this phone", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
                }
                Spacer(Modifier.height(18.dp))
                AskBar(lang, onSpeak = { ask(listen = true) }, onSubmit = { ask(it) }, onScan = { Session.pendingScan.value = null; nav.navigate("scan") })
                Spacer(Modifier.height(18.dp))
                Text("Start from an idea", style = MaterialTheme.typography.labelLarge, color = Ink.soft)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ideasFor(lang).forEach { (emoji, label, request) -> IdeaChip(emoji, label) { ask(request) } }
                }
                com.novarise.offgridstudio.ui.components.LeftoverCopies(apps)
                Spacer(Modifier.height(26.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your apps", style = MaterialTheme.typography.headlineSmall, color = Ink.ink)
                    Spacer(Modifier.width(8.dp))
                    if (apps.isNotEmpty()) Text(com.novarise.offgridstudio.i18n.digits("${apps.size}"),
                        style = MaterialTheme.typography.labelLarge.merge(Numbers), color = Ink.brand,
                        modifier = Modifier.clip(CircleShape).background(Ink.brandSoft).padding(horizontal = 9.dp, vertical = 2.dp))
                    Spacer(Modifier.weight(1f))
                    if (apps.isNotEmpty()) Text("Hold to delete", style = MaterialTheme.typography.bodySmall, color = Ink.faint)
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
        itemsIndexed(apps, key = { _, a -> a.plan.id }) { i, app ->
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
@Composable
private fun AskBar(lang: com.novarise.offgridstudio.i18n.Lang, onSpeak: () -> Unit, onSubmit: (String) -> Unit, onScan: () -> Unit) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "ask")
    val glow by t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1800), androidx.compose.animation.core.RepeatMode.Reverse), label = "glow")
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val send = { val q = text.trim(); if (q.isNotEmpty()) { keyboard?.hide(); text = ""; onSubmit(q) } }
    fun startTyping() { focus.requestFocus(); keyboard?.show() }
    Column(
        Modifier.fillMaxWidth()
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
                .shadow(8.dp, CircleShape, spotColor = if (typing) Ink.brand else Ink.red).clip(CircleShape)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(if (typing) listOf(Ink.brand, Ink.brand) else listOf(Color(0xFFD7374A), Ink.red)))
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

/** One app as a tile: its own colour and symbol, its name, and the one number that matters, with what's due next. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: BuiltApp, onOpen: () -> Unit, onLong: () -> Unit) {
    val p = app.plan
    val hidden = p.lock && p.id !in Session.unlocked
    val open = p.doneColumn?.let { d -> app.records.filter { it[d.key] != "yes" } } ?: app.records
    val total = p.totalKey?.takeIf { !hidden }?.let { Values.total(p, open) }
    val next = if (hidden || !p.datesAreDue) null else p.dateColumn?.let { dc ->
        open.mapNotNull { r -> Values.dueLabel(r[dc.key])?.let { r to it } }.filter { it.second.second >= -30 }.minByOrNull { it.second.second }
    }
    val low = if (hidden) 0 else app.records.count { Values.lowStock(p, it) }
    val look = remember(p.name, p.id, p.kind) { com.novarise.offgridstudio.platform.AppIcon.look(p) }
    // apps of the same kind still get their own shade, so four shop apps never look alike
    val hue = (look.hue + (kotlin.math.abs(p.id.hashCode()) % 9 - 4) * 22f + 360f) % 360f
    val accent = Color.hsv(hue, 0.62f, 0.78f)
    val wash = Color.hsv(hue, 0.10f, 1f)
    Column(
        Modifier.fillMaxWidth().height(190.dp).pressTilt(0.6f).clip(RoundedCornerShape(22.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(wash, Ink.card)))
            .border(1.dp, accent.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
            .pressableLong(onOpen, onLong).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Text(if (p.isTool) "🧮" else look.symbol, fontSize = 22.sp, color = accent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            if (p.lock) Icon(Icons.Rounded.Fingerprint, com.novarise.offgridstudio.i18n.tr("Locked"), tint = Ink.faint, modifier = Modifier.size(17.dp))
            if (p.reminder != null) Icon(Icons.Rounded.NotificationsActive, com.novarise.offgridstudio.i18n.tr("Reminders on"), tint = Ink.faint, modifier = Modifier.padding(start = 4.dp).size(17.dp))
            if (p.nfc) Icon(Icons.Rounded.Nfc, com.novarise.offgridstudio.i18n.tr("NFC"), tint = Ink.faint, modifier = Modifier.padding(start = 4.dp).size(17.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(p.name, style = MaterialTheme.typography.titleMedium, color = Ink.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.sharedThing("name-${p.id}"))
        Text(if (p.isTool) "Calculator" else if (app.records.size == 1) "1 entry" else "${app.records.size} entries",
            style = MaterialTheme.typography.bodySmall, color = Ink.soft)
        Spacer(Modifier.weight(1f))
        when {
            low > 0 -> Tag(com.novarise.offgridstudio.i18n.tr("Low stock"), color = Ink.red, bg = Ink.redSoft)
            next != null -> {
                val (r, d) = next
                val late = d.second < 0
                val who = p.titleColumn?.let { r[it.key] }.orEmpty()
                Tag(if (who.isBlank()) d.first else "$who, ${d.first.replaceFirstChar { it.lowercase() }}",
                    color = if (late) Ink.red else if (d.second <= 1) Ink.amber else Ink.soft,
                    bg = if (late) Ink.redSoft else if (d.second <= 1) Ink.amberSoft else Ink.paper)
            }
            total != null && app.records.isNotEmpty() -> Column {
                AnimatedRupees(total, MaterialTheme.typography.titleLarge, if (total < 0) Ink.red else Ink.ink)
                Text(p.column(p.totalKey)?.name.orEmpty(), style = MaterialTheme.typography.labelMedium, color = Ink.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (p.isTool) "Open" else "Add the first entry", style = MaterialTheme.typography.labelLarge, color = accent)
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = accent, modifier = Modifier.padding(start = 4.dp).size(16.dp))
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
