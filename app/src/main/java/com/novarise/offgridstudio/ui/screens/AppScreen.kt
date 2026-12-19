package com.novarise.offgridstudio.ui.screens

import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.graphics.graphicsLayer
import com.novarise.offgridstudio.ui.components.pressTilt
import com.novarise.offgridstudio.ui.components.recede
import com.novarise.offgridstudio.ui.components.registerCurl
import com.novarise.offgridstudio.ui.back

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.lazy.itemsIndexed
import com.novarise.offgridstudio.ui.components.pageTurn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import com.novarise.offgridstudio.platform.Export
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.LocalSpeaker
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.Session
import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.platform.Fingerprint
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.Reminders
import com.novarise.offgridstudio.platform.SoundListener
import com.novarise.offgridstudio.ui.components.DarkStatusBar
import com.novarise.offgridstudio.ui.components.PenTick
import com.novarise.offgridstudio.ui.components.Rule
import com.novarise.offgridstudio.ui.components.Stamp
import com.novarise.offgridstudio.ui.components.doubleUnderline
import com.novarise.offgridstudio.ui.components.sharedThing
import androidx.compose.foundation.border
import com.novarise.offgridstudio.ui.components.AnimatedRupees
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.Eyebrow
import com.novarise.offgridstudio.ui.components.LevelBars
import com.novarise.offgridstudio.ui.components.NotebookArt
import com.novarise.offgridstudio.ui.components.breathe
import com.novarise.offgridstudio.ui.components.inkSheen
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.Tag
import com.novarise.offgridstudio.ui.components.pressable
import com.novarise.offgridstudio.ui.theme.Ink
import com.novarise.offgridstudio.ui.theme.Numbers
import kotlinx.coroutines.delay

/** Asks for the fingerprint before showing a locked app. */
@Composable
fun LockGate(plan: AppPlan, onBack: () -> Unit, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    var open by remember(plan.id) { mutableStateOf(!plan.lock || plan.id in Session.unlocked) }
    var message by remember { mutableStateOf<String?>(null) }
    fun ask() {
        val problem = Fingerprint.problem(ctx)
        if (problem != null) { message = problem; return }
        Fingerprint.ask(ctx as FragmentActivity, "Unlock ${plan.name}", "Only the owner can open this app") { ok, msg ->
            if (ok) { Session.unlocked += plan.id; open = true; Haptics.success(ctx) }
            else message = if (msg.orEmpty().contains("cancel", true)) "Tap the fingerprint to try again" else msg
        }
    }
    LaunchedEffect(plan.id, open) { if (!open) ask() }
    if (open) { content(); return }
    DarkStatusBar()
    Column(Modifier.fillMaxSize().background(Ink.night).statusBarsPadding().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back"), tint = Color.White) } }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(96.dp).clip(CircleShape).background(Color(0x22FFFFFF)).pressable(::ask), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Fingerprint, com.novarise.offgridstudio.i18n.tr("Unlock"), tint = Color.White, modifier = Modifier.size(54.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(plan.name, color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Text("Locked to the owner's fingerprint", color = Color(0xB3FFFFFF), style = MaterialTheme.typography.bodyMedium)
        message?.let { Spacer(Modifier.height(12.dp)); Text(it, color = Color(0xFFFFB4A8), style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.weight(1.3f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppScreen(nav: NavHostController, id: String) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val apps by store.apps.collectAsState()
    val app = apps.firstOrNull { it.plan.id == id }
    if (app == null) { LaunchedEffect(Unit) { if (nav.currentDestination?.route == "app/{id}") nav.popBackStack() }; return }
    LockGate(app.plan, { nav.back() }) { AppBody(nav, app) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppBody(nav: NavHostController, app: BuiltApp) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val notify = LocalNotify.current
    val speaker = LocalSpeaker.current
    val p = app.plan
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var separate by remember { mutableStateOf(false) }
    val isCopy = remember { com.novarise.offgridstudio.platform.Standalone.isCopy(ctx) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sitePanel by remember { mutableStateOf(false) }
    val stockTarget = remember(p) { com.novarise.offgridstudio.engine.StockSync.target(p) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Files are written off the main thread, then handed to the phone's share sheet or browser.
    fun handOn(kind: String) = scope.launch {
        val a = store.get(p.id) ?: return@launch
        try {
            val f = withContext(Dispatchers.IO) {
                when (kind) { "pdf" -> Export.pdfFile(ctx, a); "csv" -> Export.csvFile(ctx, a); else -> Export.htmlFile(ctx, a) }
            }
            val name = com.novarise.offgridstudio.i18n.tr(a.plan.name)
            when (kind) {
                "pdf" -> Export.share(ctx, f, "application/pdf", name)
                "csv" -> Export.share(ctx, f, "text/csv", name)
                "open" -> if (!Export.open(ctx, f, "text/html")) { notify.show("No browser on this phone. Share the page instead."); Export.share(ctx, f, "text/html", name) }
                else -> Export.share(ctx, f, "text/html", name)
            }
        } catch (e: Exception) {
            notify.show("Couldn't make the file: ${e.message ?: "unknown problem"}")
        }
    }
    var listening by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf<String?>(null) }
    val listener = remember { SoundListener() }
    val level by listener.level.collectAsState()

    val micAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        listening = ok
        if (!ok) notify.show("The microphone is needed to listen for ${p.triggers.firstOrNull()?.name ?: "taught sounds"}.")
    }

    if (listening && p.triggers.isNotEmpty()) {
        LaunchedEffect(p.triggers) {
            listener.listen(p.triggers.map { SoundListener.Target(it.id, it.examples, it.threshold) })
        }
        LaunchedEffect(Unit) {
            listener.heard.collect { (tid, _) ->
                val t = p.triggers.firstOrNull { it.id == tid } ?: return@collect
                heard = t.message.ifBlank { t.name }
                Haptics.alert(ctx)
                speaker.speak(t.message.ifBlank { t.name })
            }
        }
    }
    LaunchedEffect(heard) { if (heard != null) { delay(4500); heard = null } }

    val title = p.titleColumn
    val sub = p.subtitleColumn
    val money = p.column(p.totalKey)
    val date = p.dateColumn
    val done = p.doneColumn
    val shown = app.records
        .filter { r -> query.isBlank() || r.values.values.any { it.contains(query.trim(), ignoreCase = true) } }
        .sortedWith(compareBy<Record>({ done?.let { d -> it[d.key] == "yes" } ?: false }, { date?.let { d -> it[d.key].ifEmpty { "9999" } } ?: "" }, { if (p.kind == AppPlan.KIND_CHECKLIST) it.createdAt else -it.createdAt }))

    // Each entry turns down like a page the first time it is shown; the first screenful one after another.
    val turned = remember(p.id) { HashSet<String>() }
    val openedAt = remember(p.id) { System.currentTimeMillis() }

    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val topInset = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        // slips, coins and ticked cards drifting far behind the register: quiet, so the entries stay easy to read
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 170.dp)) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (!nav.back() && isCopy) (ctx as? android.app.Activity)?.finish() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back")) }
                    Spacer(Modifier.weight(1f))
                    if (!isCopy) androidx.compose.material3.FilledTonalButton(
                        { separate = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Icon(Icons.Rounded.InstallMobile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Get app")
                    }
                    IconButton({ nav.navigate("voice?appId=${p.id}") }) { Icon(Icons.Rounded.Mic, com.novarise.offgridstudio.i18n.tr("Change by voice"), tint = Ink.brand) }
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, com.novarise.offgridstudio.i18n.tr("More")) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Test report & plan") }, { menu = false; nav.navigate("report/${p.id}") }, leadingIcon = { Icon(Icons.Rounded.Verified, null) })
                            DropdownMenuItem({ Text("Share as PDF") }, { menu = false; handOn("pdf") }, leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) })
                            DropdownMenuItem({ Text("Share as spreadsheet") }, { menu = false; handOn("csv") }, leadingIcon = { Icon(Icons.Rounded.TableChart, null) })
                            DropdownMenuItem({ Text("Web page") }, { menu = false; sitePanel = true }, leadingIcon = { Icon(Icons.Rounded.Language, null) })
                            if (stockTarget != null) DropdownMenuItem({ Text("Update stock from a photo") }, { menu = false; nav.navigate("stockscan/${p.id}") }, leadingIcon = { Icon(Icons.Rounded.DocumentScanner, null) })
                            if (!p.isTool) DropdownMenuItem({ Text("Put online") }, { menu = false; nav.navigate("publish/${p.id}") }, leadingIcon = { Icon(Icons.Rounded.Public, null) })
                            DropdownMenuItem({ Text("Teach a sound") }, { menu = false; nav.navigate("teach/${p.id}") }, leadingIcon = { Icon(Icons.Rounded.GraphicEq, null) })
                            if (app.history.isNotEmpty()) DropdownMenuItem({ Text("Undo last change") }, {
                                menu = false
                                store.undoPlan(p.id)?.let { store.get(p.id)?.let { a -> Reminders.scheduleApp(ctx, a) }; notify.show("Back to the earlier version. Entries kept.") }
                            }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Undo, null) })
                            if (!isCopy) DropdownMenuItem({ Text("Delete app", color = Ink.red) }, { menu = false; confirmDelete = true }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Ink.red) })
                        }
                    }
                }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    // the app's own colour and symbol, its name, and what it does on its own
                    val look = remember(p.name, p.id) { com.novarise.offgridstudio.platform.AppIcon.look(p) }
                    val hue = (look.hue + (kotlin.math.abs(p.id.hashCode()) % 9 - 4) * 22f + 360f) % 360f
                    val accent = Color.hsv(hue, 0.62f, 0.78f)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp).recede(list).clip(RoundedCornerShape(24.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.hsv(hue, 0.14f, 1f), Ink.card)))
                        .border(1.dp, accent.copy(alpha = 0.18f), RoundedCornerShape(24.dp)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Text(if (p.isTool) "🧮" else look.symbol, fontSize = 28.sp, color = accent, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.headlineSmall, color = Ink.ink, modifier = Modifier.sharedThing("name-${p.id}"))
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${app.records.size} ${if (app.records.size == 1) "entry" else "entries"}", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
                                if (p.reminder != null) Icon(Icons.Rounded.NotificationsActive, com.novarise.offgridstudio.i18n.tr("Reminders on"), tint = Ink.soft, modifier = Modifier.size(16.dp))
                                if (p.nfc) Icon(Icons.Rounded.Nfc, com.novarise.offgridstudio.i18n.tr("NFC tags"), tint = Ink.soft, modifier = Modifier.size(16.dp))
                                if (p.lock) Icon(Icons.Rounded.Fingerprint, com.novarise.offgridstudio.i18n.tr("Fingerprint lock"), tint = Ink.soft, modifier = Modifier.size(16.dp))
                                if (p.triggers.isNotEmpty()) Icon(Icons.Rounded.GraphicEq, com.novarise.offgridstudio.i18n.tr("Sound trigger"), tint = Ink.soft, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    if (p.site) {
                        Card(Modifier.fillMaxWidth(), padding = PaddingValues(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Language, null, tint = Ink.brand)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f).pressable({ sitePanel = true })) {
                                    Text("Web page", style = MaterialTheme.typography.titleSmall)
                                    Text("Opens in any browser, no internet needed", style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 2)
                                }
                                IconButton({ handOn("open") }) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, com.novarise.offgridstudio.i18n.tr("Open page"), tint = Ink.brand) }
                                IconButton({ handOn("html") }) { Icon(Icons.Rounded.Share, com.novarise.offgridstudio.i18n.tr("Share page"), tint = Ink.brand) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (stockTarget != null) {
                        Card(Modifier.fillMaxWidth().pressable({ nav.navigate("stockscan/${p.id}") }), padding = PaddingValues(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.DocumentScanner, null, tint = Ink.brand)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Update stock from a photo", style = MaterialTheme.typography.titleSmall)
                                    Text("Scan a bill or your shelf count. The counts update by themselves.", style = MaterialTheme.typography.bodySmall, color = Ink.soft, maxLines = 2)
                                }
                                IconButton({ nav.navigate("stockscan/${p.id}") }) { Icon(Icons.Rounded.CameraAlt, com.novarise.offgridstudio.i18n.tr("Scan with camera"), tint = Ink.brand) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (p.triggers.isNotEmpty()) {
                        Card(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Hearing, null, tint = if (listening) Ink.brand else Ink.faint)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Listen for ${p.triggers.joinToString { it.name }}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (listening) LevelBars(level, Modifier.fillMaxWidth().height(14.dp).padding(top = 4.dp), bars = 32)
                                    else Text("While this app is open", style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                                }
                                Switch(listening, {
                                    if (it && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                                        micAsk.launch(Manifest.permission.RECORD_AUDIO)
                                    else listening = it
                                }, colors = SwitchDefaults.colors(checkedTrackColor = Ink.brand))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    KindPanel(app)
                    if (app.records.size > 4) {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                            placeholder = { Text("Search ${p.name.lowercase()}") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Ink.card, focusedContainerColor = Ink.card, unfocusedBorderColor = Ink.line))
                        Spacer(Modifier.height(12.dp))
                    }
                    if (app.records.isEmpty() && p.isTool) {
                        // a calculator, counter or timer: its saved results gather here
                        Text("Nothing saved yet", style = MaterialTheme.typography.titleMedium, color = Ink.soft, modifier = Modifier.padding(top = 4.dp))
                        Text("What you keep shows up here.", style = MaterialTheme.typography.bodyMedium, color = Ink.faint)
                    } else if (app.records.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(top = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            com.novarise.offgridstudio.ui.components.TurningRegister(Modifier.size(width = 230.dp, height = 150.dp))
                            Spacer(Modifier.height(22.dp))
                            Text("No entries yet", style = MaterialTheme.typography.titleLarge)
                            Text("Tap “Add” to write the first one.", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
                        }
                    }
                }
            }
            itemsIndexed(shown, key = { _, r -> r.id }) { i, r ->
                val first = remember(r.id) { turned.add(r.id) }
                Box(Modifier.animateItem(fadeInSpec = null, placementSpec = spring(stiffness = Spring.StiffnessMediumLow)).padding(horizontal = 20.dp)
                    .registerCurl(list, r.id, topInset = topInset, bottomInset = 205.dp)
                    .pageTurn(first, if (System.currentTimeMillis() - openedAt < 700) i else 0)) {
                    RecordRow(app, r,
                        onOpen = { nav.navigate("record/${p.id}/${r.id}") },
                        onToggleDone = done?.let { d -> {
                            val now = if (r[d.key] == "yes") "no" else "yes"
                            val nr = r.copy(values = r.values + (d.key to now))
                            store.upsertRecord(p.id, nr); Haptics.tick(ctx)
                            store.get(p.id)?.let { Reminders.schedule(ctx, it, nr) }
                        } },
                        onDelete = {
                            store.deleteRecord(p.id, r.id)?.let { (rec, idx) ->
                                Reminders.cancel(ctx, rec.id)
                                store.get(p.id)?.takeIf { it.plan.recall }?.let { Reminders.scheduleApp(ctx, it) }
                                notify.show("Deleted ${title?.let { rec[it.key] }.orEmpty()}", "Undo") {
                                    store.restoreRecord(p.id, rec, idx); store.get(p.id)?.let { Reminders.scheduleApp(ctx, it) }
                                }
                            }
                        })
                }
            }
        }

        // heard a taught sound
        AnimatedVisibility(heard != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp, start = 20.dp, end = 20.dp),
            enter = slideInVertically(spring(dampingRatio = 0.6f)) { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            Card(Modifier.fillMaxWidth(), color = Ink.red, border = Ink.red) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Text(heard.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        // total bar + add
        com.novarise.offgridstudio.ui.components.StatusBarBacking()
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Ink.paper.copy(alpha = 0f), 0.22f to Ink.paper))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 12.dp)) {
            // sideways: the slip and Add share one line, so the list keeps the height
            val wide = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
            val slip: @Composable (Modifier) -> Unit = { mod ->
                val pending = done?.let { d -> app.records.filter { it[d.key] != "yes" } } ?: app.records
                Row(mod.clip(RoundedCornerShape(12.dp)).background(Ink.card)
                    .border(1.dp, Ink.line, RoundedCornerShape(12.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (done != null) "${money!!.name} still open" else "Total ${money!!.name.lowercase()}", color = Ink.soft, style = MaterialTheme.typography.bodyMedium)
                        p.registerTotal?.let { w ->
                            val same = kotlin.math.abs(Values.total(p, app.records) - w) < 0.5
                            if (same) Text("Same as the total written in the register", color = Ink.green, style = MaterialTheme.typography.bodySmall)
                            else Text("Register page said ${Values.rupees(w)}", color = Ink.amber, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    AnimatedRupees(Values.total(p, pending), MaterialTheme.typography.headlineSmall, Ink.ink, Modifier.doubleUnderline())
                }
            }
            val hasSlip = money != null && app.records.isNotEmpty()
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (hasSlip) slip(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                    if (!p.isTool) PrimaryButton("Add", { nav.navigate("record/${p.id}/new") }, Modifier.width(200.dp).breathe(app.records.isEmpty()).inkSheen(), icon = Icons.Rounded.Add, color = Ink.brand)
                }
            } else {
                if (hasSlip) { slip(Modifier.fillMaxWidth()); Spacer(Modifier.height(10.dp)) }
                if (!p.isTool) PrimaryButton("Add", { nav.navigate("record/${p.id}/new") }, Modifier.fillMaxWidth().breathe(app.records.isEmpty()).inkSheen(), icon = Icons.Rounded.Add, color = Ink.brand)
            }
        }
    }

    if (sitePanel) {
        var about by remember { mutableStateOf(p.siteAbout) }
        var phone by remember { mutableStateOf(p.sitePhone) }
        fun keep() {
            val a = store.get(p.id) ?: return
            store.save(a.copy(plan = a.plan.copy(site = true, siteAbout = about.trim(), sitePhone = phone.trim())))
        }
        AlertDialog(
            onDismissRequest = { sitePanel = false },
            title = { Text("Web page") },
            text = {
                Column {
                    Text("A page made from these entries. It's a file: it opens in any browser without internet, and you can send it on WhatsApp or Bluetooth.",
                        style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(about, { about = it }, Modifier.fillMaxWidth(), label = { Text("About (optional)") },
                        placeholder = { Text("Open 9 to 9, near the bus stand") }, maxLines = 3)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(phone, { phone = it.filter { c -> c.isDigit() || c == ' ' || c == '+' }.take(16) }, Modifier.fillMaxWidth(),
                        label = { Text("Phone to call (optional)") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                }
            },
            confirmButton = {
                Row {
                    TextButton({ keep(); sitePanel = false; handOn("html") }) { Text("Share page") }
                    TextButton({ keep(); sitePanel = false; handOn("open") }) { Text("Open page") }
                }
            },
            dismissButton = { TextButton({ sitePanel = false }) { Text("Cancel") } },
        )
    }

    if (separate) com.novarise.offgridstudio.ui.components.SeparateAppDialog(app) { separate = false }

    if (confirmDelete) {
        val copyPkg = remember(p.id) {
            com.novarise.offgridstudio.platform.Cloner.packageFor(ctx, app).takeIf { com.novarise.offgridstudio.platform.Cloner.isInstalled(ctx, it) }
        }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${p.name}?") },
            text = {
                Column {
                    Text("This removes the app and ${if (app.records.size == 1) "its 1 entry" else "its ${app.records.size} entries"} from this phone. It can't be undone.")
                    if (copyPkg != null) Text("It is also on the phone as its own app. You'll be asked to remove that too.", modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton({
                app.records.forEach { Reminders.cancel(ctx, it.id) }
                app.plan.columns.filter { it.type == com.novarise.offgridstudio.data.FieldType.PHOTO }.forEach { c -> app.records.forEach { com.novarise.offgridstudio.platform.Photos.file(ctx, it[c.key])?.delete() } }
                store.delete(p.id); confirmDelete = false; nav.back()
                // the separate app made with "Get app" works on its own: offer to take it off the phone as well
                copyPkg?.let { com.novarise.offgridstudio.platform.Cloner.uninstall(ctx, it) }
            }) { Text("Delete", color = Ink.red) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep") } },
        )
    }
}

/** The entry's photo as a small square, loaded off the main thread. */
@Composable
private fun RowPhoto(name: String) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bmp by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, name) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.novarise.offgridstudio.platform.Photos.thumb(ctx, name, 160) }
    }
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Ink.paper).border(1.dp, Ink.lineSoft, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        bmp?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
            ?: Icon(Icons.Rounded.PhotoCamera, null, tint = Ink.faint, modifier = Modifier.size(22.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecordRow(app: BuiltApp, r: Record, onOpen: () -> Unit, onToggleDone: (() -> Unit)?, onDelete: () -> Unit) {
    val p = app.plan
    val title = p.titleColumn; val sub = p.subtitleColumn; val money = p.column(p.totalKey); val date = p.dateColumn; val done = p.doneColumn
    val isDone = done?.let { r[it.key] == "yes" } ?: false
    var ask by remember { mutableStateOf(false) }
    // the stamp comes down only when it is marked here, not every time the list is shown
    var stampedNow by remember { mutableStateOf(false) }
    var was by remember { mutableStateOf(isDone) }
    // marked done or opened again: the page rocks on its spine and settles
    val rock = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(isDone) {
        if (isDone != was) { rock.snapTo(if (isDone) 1f else -1f); rock.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 220f)) }
        if (isDone && !was) stampedNow = true; was = isDone
    }
    Column(Modifier.fillMaxWidth()
        .graphicsLayer { cameraDistance = 12f * density; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f); rotationY = rock.value * 16f }
        .padding(vertical = 5.dp)
        .pressTilt(0.8f)
        .clip(RoundedCornerShape(18.dp)).background(Ink.card).border(1.dp, Ink.lineSoft, RoundedCornerShape(18.dp))
        .combinedClickable(onClick = onOpen, onLongClick = { ask = true })) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.Top) {
            if (onToggleDone != null) {
                Box(Modifier.padding(top = 1.dp).size(40.dp).clip(CircleShape).pressable(onToggleDone), contentAlignment = Alignment.TopStart) {
                    PenTick(isDone, Modifier.padding(top = 0.dp))
                }
                Spacer(Modifier.width(4.dp))
            }
            p.columns.firstOrNull { it.type == FieldType.PHOTO && r[it.key].isNotBlank() }?.let { pc ->
                RowPhoto(r[pc.key])
                Spacer(Modifier.width(12.dp))
            }
            if (p.isTool) Column(Modifier.weight(1f)) {
                // "Push Ups 3 · Squats 0": a bare 3 means nothing once it is saved
                val parts = p.columns.filter { it.key != date?.key && it.key != money?.key && r[it.key].isNotBlank() }
                    .map { "${com.novarise.offgridstudio.i18n.tr(it.name)} ${Values.display(it, r[it.key])}" }
                Text(parts.joinToString("  ·  ").ifBlank { "Untitled" }, style = MaterialTheme.typography.titleMedium, color = Ink.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (date != null && r[date.key].isNotBlank())
                    Text(Values.displayDate(r[date.key]), style = MaterialTheme.typography.bodySmall, color = Ink.faint)
            } else Column(Modifier.weight(1f)) {
                Text(title?.let { r[it.key] }.orEmpty().ifBlank { "Untitled" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (isDone) TextDecoration.LineThrough else null, color = if (isDone) Ink.faint else Ink.ink)
                val extra = p.columns.filter { it.key != title?.key && it.key != money?.key && it.key != date?.key && it.type != FieldType.CHECK && it.type != FieldType.PHOTO && r[it.key].isNotBlank() }
                    // a bare "50, 45" says nothing: counts and amounts carry their names
                    .take(2).joinToString(", ") { c -> if (c.type == FieldType.NUMBER || c.type == FieldType.MONEY) "${com.novarise.offgridstudio.i18n.tr(c.name)} ${Values.display(c, r[c.key])}" else Values.display(c, r[c.key]) }
                if (extra.isNotBlank()) Text(extra, style = MaterialTheme.typography.bodyMedium, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val due = date?.takeIf { p.datesAreDue }?.let { Values.dueLabel(r[it.key]) }
                if (Values.lowStock(p, r)) {
                    Spacer(Modifier.height(6.dp))
                    Tag(com.novarise.offgridstudio.i18n.tr("Low stock"), color = Ink.red, bg = Ink.redSoft)
                }
                if (due != null && !isDone) {
                    Spacer(Modifier.height(6.dp))
                    val (t, d) = due
                    Tag(t, color = if (d < 0) Ink.red else if (d <= 1) Ink.amber else Ink.soft, bg = if (d < 0) Ink.redSoft else if (d <= 1) Ink.amberSoft else Ink.paper)
                } else if (date != null && r[date.key].isNotBlank()) {
                    Text("${com.novarise.offgridstudio.i18n.tr(date.name)} ${Values.displayDate(r[date.key])}", style = MaterialTheme.typography.bodySmall, color = Ink.faint)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                money?.let { m -> Values.parseMoney(r[m.key])?.let { Text(Values.rupees(it), style = MaterialTheme.typography.titleMedium.merge(Numbers), color = if (isDone) Ink.faint else Ink.ink) } }
                if (isDone && done != null) {
                    Spacer(Modifier.height(8.dp))
                    Stamp(done.name, play = stampedNow)
                }
                if (r.tagId != null) Icon(Icons.Rounded.Nfc, com.novarise.offgridstudio.i18n.tr("Has NFC tag"), tint = Ink.faint, modifier = Modifier.size(16.dp).padding(top = 4.dp))
            }
        }
    }
    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("Delete this entry?") },
            text = { Text(p.columns.filter { r[it.key].isNotBlank() }.joinToString("\n") { "${it.name}: ${Values.display(it, r[it.key])}" }) },
            confirmButton = { TextButton({ ask = false; onDelete() }) { Text("Delete", color = Ink.red) } },
            dismissButton = { TextButton({ ask = false }) { Text("Keep") } },
        )
    }
}
