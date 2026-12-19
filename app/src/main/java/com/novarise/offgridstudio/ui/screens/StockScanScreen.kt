package com.novarise.offgridstudio.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.google.mlkit.vision.common.InputImage
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.engine.StockSync
import com.novarise.offgridstudio.engine.StockSync.Mode
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.i18n.Text
import com.novarise.offgridstudio.i18n.tr
import com.novarise.offgridstudio.platform.OcrEngine
import com.novarise.offgridstudio.platform.Photos
import com.novarise.offgridstudio.platform.Reminders
import com.novarise.offgridstudio.ui.back
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.GhostButton
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.pressable
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Update a stock app from a photo: a supplier's bill, a counted stock sheet or a list of what sold.
 * Nothing changes until the person has seen every line and pressed Update.
 */
@Composable
fun StockScanScreen(nav: NavHostController, appId: String) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val apps by store.apps.collectAsState()
    val app = apps.firstOrNull { it.plan.id == appId }
    val target = remember(app?.plan) { app?.let { StockSync.target(it.plan) } }
    val notify = LocalNotify.current
    val scope = rememberCoroutineScope()

    var modeIx by rememberSaveable { mutableStateOf(0) }
    val modes = remember(target) { listOfNotNull(Mode.ADD, Mode.SET, if (target?.sold != null) Mode.SOLD else null) }
    val mode = modes.getOrElse(modeIx) { Mode.ADD }
    var reading by remember { mutableStateOf(false) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    val lines = remember { mutableStateListOf<StockSync.Line>() }
    val skipped = remember { mutableStateListOf<Int>() }
    var pages by remember { mutableStateOf(0) }

    if (app == null || target == null) {
        Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding().padding(24.dp)) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back")) }
            Text("This app doesn't keep counts of things, so there is no stock to update.", style = MaterialTheme.typography.bodyLarge, color = Ink.soft)
        }
        return
    }

    fun take(found: List<StockSync.Line>, from: String) {
        reading = false
        if (found.isEmpty()) {
            notify.show(if (from == "typed") "Write one item a line, with how many: Bread 12" else "No items with numbers found. Hold the bill flat, in good light, with the item names and quantities in the frame.")
            return
        }
        // the same item on a second page adds up
        found.forEach { l ->
            val i = lines.indexOfFirst { StockSync.key(it.name) == StockSync.key(l.name) }
            if (i >= 0) lines[i] = lines[i].copy(qty = lines[i].qty + l.qty, price = lines[i].price ?: l.price) else lines += l
        }
        if (from != "typed") pages++
        typing = false
    }

    fun read(uri: android.net.Uri, after: () -> Unit = {}) {
        reading = true
        scope.launch {
            val words = runCatching { OcrEngine.readCarefully(InputImage.fromFilePath(ctx, uri)) }.getOrElse { emptyList() }
            after()
            take(StockSync.parse(StockSync.linesOf(words)), "photo")
        }
    }

    var shotPath by rememberSaveable { mutableStateOf<String?>(null) }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = shotPath?.let { java.io.File(it) }
        shotPath = null
        if (f != null && ok && f.length() > 0) read(androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)) { f.delete() } else f?.delete()
    }
    fun camera() {
        val (f, uri) = Photos.newShot(ctx)
        shotPath = f.path
        runCatching { shoot.launch(uri) }.onFailure { shotPath = null; f.delete(); notify.show("No camera app found. Pick a photo from the gallery instead.") }
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) camera() else notify.show("Allow the camera to scan a bill, or pick a photo from the gallery.")
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) read(uri) }

    val changes = remember(lines.toList(), mode, app.records) { StockSync.plan(app, lines.toList(), mode) }
    val chosen = changes.withIndex().filter { (i, c) -> c.include != (i in skipped) && c.column != null }.map { it.value }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back")) }
                    Column(Modifier.weight(1f)) {
                        Text("Update stock", style = MaterialTheme.typography.titleLarge, color = Ink.ink)
                        Text(app.plan.name, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                    }
                }
            }
            item(key = "modes") {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("What is on the page?", style = MaterialTheme.typography.titleSmall, color = Ink.soft, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                    modes.forEachIndexed { i, m ->
                        val (icon, head, body) = when (m) {
                            Mode.ADD -> Triple(Icons.Rounded.LocalShipping, "New goods came", tr("A supplier's bill. Its quantities are added to {}.").replace("{}", tr(target.count.name)))
                            Mode.SET -> Triple(Icons.Rounded.Checklist, "I counted the shelf", tr("Your stock count. What is left becomes exactly the number counted."))
                            Mode.SOLD -> Triple(Icons.Rounded.PointOfSale, "These were sold", tr("A list of what sold. It is added to {}.").replace("{}", tr(target.sold?.name ?: "Sold")))
                        }
                        ModeRow(icon, head, body, i == modeIx) { modeIx = i; skipped.clear() }
                    }
                }
            }
            item(key = "read") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                    if (reading) {
                        Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = Ink.brand, strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Reading the page on this phone…", color = Ink.soft)
                        }
                    } else {
                        PrimaryButton(if (pages == 0) "Scan with camera" else "Scan another page", {
                            if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) camera()
                            else askCamera.launch(android.Manifest.permission.CAMERA)
                        }, Modifier.fillMaxWidth(), icon = Icons.Rounded.CameraAlt, color = Ink.brand)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GhostButton("Pick a photo", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), icon = Icons.Rounded.Photo)
                            GhostButton("Type the list", { typing = !typing }, Modifier.weight(1f), icon = Icons.Rounded.EditNote)
                        }
                    }
                    if (typing && !reading) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), shape = RoundedCornerShape(12.dp),
                            placeholder = { Text("Bread 12\nMilk 5 ltr\nParle G 24 x 10 = 240", color = Ink.faint) })
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton("Read the list", { val found = StockSync.parse(typed.lines()); take(found, "typed"); if (found.isNotEmpty()) typed = "" }, Modifier.fillMaxWidth(), enabled = typed.isNotBlank())
                    }
                }
            }
            if (changes.isNotEmpty()) {
                item(key = "summary") {
                    val matched = changes.count { !it.isNew }
                    val fresh = changes.count { it.isNew }
                    Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${changes.size} ${if (changes.size == 1) "item" else "items"} read · $matched in your list · $fresh new", style = MaterialTheme.typography.titleSmall, color = Ink.ink, modifier = Modifier.weight(1f))
                        Text("Clear", color = Ink.brand, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable({ lines.clear(); skipped.clear(); pages = 0 }).padding(8.dp))
                    }
                }
                itemsIndexed(changes, key = { i, c -> "c$i-${c.line.name}" }) { i, c ->
                    val on = c.include != (i in skipped) && c.column != null
                    ChangeRow(c, on, target.item.key, { if (i in skipped) skipped.remove(i) else skipped.add(i) }) { q ->
                        if (i < lines.size) lines[i] = lines[i].copy(qty = q)
                    }
                }
            }
        }
        if (changes.isNotEmpty()) {
            Box(Modifier.align(Alignment.BottomCenter).imePadding().fillMaxWidth().background(Ink.paper).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                PrimaryButton(if (chosen.isEmpty()) "Nothing ticked" else "Update ${chosen.size} ${if (chosen.size == 1) "item" else "items"}", {
                    val before = store.get(app.plan.id) ?: return@PrimaryButton
                    val picked = changes.mapIndexed { i, c -> c.copy(include = c.include != (i in skipped)) }
                    store.save(before.copy(records = StockSync.apply(before, picked)))
                    store.get(app.plan.id)?.let { Reminders.scheduleApp(ctx, it) }
                    val n = chosen.size
                    notify.show(if (n == 1) "Stock updated: 1 item" else "Stock updated: $n items", "Undo") {
                        store.get(before.plan.id)?.let { now -> store.save(now.copy(records = before.records)); Reminders.scheduleApp(ctx, before) }
                    }
                    nav.back()
                }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty(), icon = Icons.Rounded.Check, color = Ink.brand)
            }
        }
    }
}

@Composable
private fun ModeRow(icon: ImageVector, head: String, body: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Ink.brandSoft else Ink.card)
        .border(if (on) 1.5.dp else 1.dp, if (on) Ink.brand else Ink.line, RoundedCornerShape(12.dp)).pressable(onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(if (on) Ink.brand else Ink.lineSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (on) Color.White else Ink.soft, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(head, style = MaterialTheme.typography.titleSmall, color = Ink.ink)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
        }
    }
}

@Composable
private fun ChangeRow(c: StockSync.Change, on: Boolean, itemKey: String, onToggle: () -> Unit, onQty: (Double) -> Unit) {
    // the box keeps what is typed (and where the cursor is); it follows the line only when the line changed from elsewhere (a second page)
    var qty by remember(c.line.name) { mutableStateOf(Values.plain(c.line.qty)) }
    androidx.compose.runtime.LaunchedEffect(c.line.qty) { if (Values.parseNumber(qty) != c.line.qty) qty = Values.plain(c.line.qty) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), padding = PaddingValues(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        color = if (on) Ink.card else Ink.paper) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(on, { onToggle() }, enabled = c.column != null, colors = CheckboxDefaults.colors(checkedColor = Ink.brand))
            Column(Modifier.weight(1f)) {
                Text(c.line.name, style = MaterialTheme.typography.titleSmall, color = if (on) Ink.ink else Ink.faint,
                    textDecoration = if (on) null else TextDecoration.LineThrough)
                val existing = c.record?.get(itemKey)
                when {
                    c.isNew && c.include -> Text("New item", style = MaterialTheme.typography.bodySmall, color = Ink.green)
                    c.isNew -> Text("Not in your list", style = MaterialTheme.typography.bodySmall, color = Ink.amber)
                    existing != null && StockSync.key(existing) != StockSync.key(c.line.name) -> Text(tr("Matched to {}").replace("{}", existing), style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                }
                c.column?.let { col ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(col.name) + " ", style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                        if (c.before != null) {
                            Text(Values.plain(c.before), style = MaterialTheme.typography.bodySmall, color = Ink.faint, textDecoration = TextDecoration.LineThrough)
                            Text("  →  ", style = MaterialTheme.typography.bodySmall, color = Ink.faint)
                        }
                        Text(Values.plain(c.after), style = MaterialTheme.typography.bodyMedium, color = if (on) Ink.brand else Ink.faint, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            OutlinedTextField(qty, { v ->
                qty = v.filter { it.isDigit() || it == '.' }.take(7)
                Values.parseNumber(qty)?.takeIf { it > 0 }?.let(onQty)
            }, Modifier.width(84.dp), singleLine = true, shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.bodyLarge, label = { Text("Qty") })
        }
    }
}
