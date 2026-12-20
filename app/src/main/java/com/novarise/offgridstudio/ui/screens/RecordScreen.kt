package com.novarise.offgridstudio.ui.screens

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.automirrored.rounded.List

import com.novarise.offgridstudio.ui.components.openPage
import com.novarise.offgridstudio.ui.back

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.animation.core.snap
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.novarise.offgridstudio.ui.components.PaperCosmos
import com.novarise.offgridstudio.ui.components.PenEase
import com.novarise.offgridstudio.ui.components.inkSheen
import com.novarise.offgridstudio.ui.components.reducedMotion
import com.novarise.offgridstudio.ui.theme.Display
import com.novarise.offgridstudio.ui.theme.Handwriting
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.novarise.offgridstudio.i18n.Text
import com.novarise.offgridstudio.engine.Similar
import com.novarise.offgridstudio.i18n.tr
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.LocalSpeaker
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.Session
import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.NfcBus
import com.novarise.offgridstudio.platform.Reminders
import com.novarise.offgridstudio.ui.components.GhostButton
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.Stagger
import com.novarise.offgridstudio.ui.theme.Ink
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** What the phone says when it reads an entry aloud: "Priya. Blouse. Balance, 300 rupees. Due 19 December." */
fun spokenEntry(p: AppPlan, r: Record): String = p.columns.filter { r[it.key].isNotBlank() }.joinToString(" ") { c ->
    val v = r[c.key]
    val name = tr(c.name)
    when {
        c.key == p.titleColumn?.key || c.key == p.subtitleColumn?.key -> "$v."
        c.type == FieldType.MONEY -> "$name, ${Values.parseMoney(v)?.let { Values.plain(it) } ?: v} ${tr("rupees")}."
        c.type == FieldType.DATE -> "$name ${Values.spokenDate(v)}."
        c.type == FieldType.PHONE -> "$name, ${v.toCharArray().joinToString(" ")}."
        c.type == FieldType.CHECK -> "$name: ${tr(if (v == "yes") "yes" else "no")}."
        else -> "$name: $v."
    }
}

@Composable
fun RecordScreen(nav: NavHostController, appId: String, recordId: String) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val apps by store.apps.collectAsState()
    val app = apps.firstOrNull { it.plan.id == appId }
    if (app == null) { LaunchedEffect(Unit) { if (nav.currentDestination?.route == "record/{appId}/{recordId}") nav.popBackStack() }; return }
    LockGate(app.plan, { nav.back() }) { RecordBody(nav, app.plan, app.records.firstOrNull { it.id == recordId }, app.records) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordBody(nav: NavHostController, p: AppPlan, existing: Record?, all: List<Record> = emptyList()) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val notify = LocalNotify.current
    val speaker = LocalSpeaker.current
    val values = remember(existing?.id) {
        mutableStateMapOf<String, String>().apply {
            p.columns.forEach { c ->
                val v = if (existing == null) c.default.orEmpty() else existing.get(c.key).orEmpty()
                put(c.key, if (c.type == FieldType.DATE && v.isNotEmpty()) Values.displayDate(v) else v)
            }
        }
    }
    var errors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var picking by remember { mutableStateOf<Column?>(null) }
    var linking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val nfcOn by NfcBus.enabled.collectAsState()
    val scope = rememberCoroutineScope()
    val still = reducedMotion()
    val enter = remember { Animatable(if (still) 1f else 0f) }
    val leave = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 150f)) }

    // the entry may get a tag while the sheet is open
    LaunchedEffect(existing?.tagId) { if (linking && existing?.tagId != null) { linking = false } }

    fun save() {
        val form = p.copy(columns = p.columns.map { c ->
            val old = existing?.get(c.key).orEmpty()
            if (c.type == FieldType.CHOICE && old.isNotBlank() && Values.option(c, old) == null) c.copy(options = c.options + old) else c
        })
        val e = Values.validate(form, values)
        errors = e
        if (e.isNotEmpty()) {
            Haptics.error(ctx)
            scope.launch { shake.snapTo(0f); shake.animateTo(0f, keyframes { durationMillis = 460; -1f at 60; 1f at 140; -0.7f at 220; 0.4f at 300; -0.15f at 380 }) }
            return
        }
        if (saving) return
        saving = true
        val clean = form.columns.associate { it.key to Values.clean(it, values[it.key].orEmpty()) }
        // keep values of hidden columns (removed by voice) so undo can bring them back
        val rec = existing?.copy(values = existing.values + clean) ?: Record(values = clean)
        store.upsertRecord(p.id, rec)
        store.get(p.id)?.let { if (p.recall) Reminders.scheduleApp(ctx, it) else Reminders.schedule(ctx, it, rec, catchUp = true) }
        if (p.recall && existing == null) {
            val r = Similar.recall(p, all, rec[p.titleColumn?.key])
            notify.show(if (r != null) Similar.describe(r).first() else "Saved. Next time you pay for something like this, you'll see what you paid and when.")
        }
        // "remind me when stock is low": the moment a save takes it to the reorder level
        if (Values.lowStock(p, rec) && (existing == null || !Values.lowStock(p, existing))) {
            val what = rec[p.titleColumn?.key].ifBlank { p.name }
            val left = rec[(p.columns.firstOrNull { it.name == "Remaining" } ?: p.columns.first { it.name == "Reorder at" }).key]
            val msg = com.novarise.offgridstudio.i18n.tr("Low stock: $left left of $what")
            notify.show(msg)
            if (android.os.Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                runCatching {
                    androidx.core.app.NotificationManagerCompat.from(ctx).notify(("low" + rec.id).hashCode(),
                        androidx.core.app.NotificationCompat.Builder(ctx, com.novarise.offgridstudio.platform.Reminders.CHANNEL)
                            .setSmallIcon(com.novarise.offgridstudio.R.drawable.ic_notify).setContentTitle(com.novarise.offgridstudio.i18n.tr(p.name))
                            .setContentText(msg).setAutoCancel(true).build())
                }
        }
        Haptics.success(ctx)
        // the slip folds back up into the receipt book, then the page closes
        if (still) nav.back() else scope.launch { leave.animateTo(1f, tween(360, easing = FastOutLinearInEasing)); nav.back() }
    }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
    // the desk: a few slips and coins drifting far behind the entry slip
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back")) }
            Text(p.name, style = MaterialTheme.typography.titleSmall, color = Ink.soft, modifier = Modifier.weight(1f))
            if (existing != null) {
                IconButton({ if (!speaker.speak(spokenEntry(p, existing))) notify.show("The phone's voice isn't ready yet. Try again in a moment.") }) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, com.novarise.offgridstudio.i18n.tr("Read aloud"), tint = Ink.brand)
                }
                IconButton({ confirmDelete = true }) { Icon(Icons.Rounded.Delete, com.novarise.offgridstudio.i18n.tr("Delete"), tint = Ink.soft) }
            }
        }

        val board = hasBoard(p)
        val live = if (board) com.novarise.offgridstudio.engine.Formula.live(p, values.toMap()) else emptyMap()
        if (board) LiveBoard(p, live, Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp)
            .graphicsLayer { val e = enter.value; alpha = e.coerceIn(0f, 1f); translationY = -(1f - e) * 24.dp.toPx() })
        // what was written on the newest slip, offered as a tap on the new one
        val newest = remember(all) { all.maxByOrNull { it.createdAt } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            // the entry slip: torn from a receipt book, it swings down from its top edge
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 18.dp)
                    .graphicsLayer {
                        cameraDistance = 16f * density
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        val e = enter.value
                        val l = leave.value
                        rotationX = -(1f - e) * 24f + l * 30f
                        translationY = -(1f - e) * 30.dp.toPx() - l * 90.dp.toPx()
                        translationX = shake.value * 12.dp.toPx()
                        rotationZ = shake.value * 0.8f
                        alpha = e.coerceIn(0f, 1f) * (1f - l)
                        shadowElevation = (2f + 8f * (1f - e).coerceAtLeast(0f) + 6f * l).dp.toPx()
                        shape = SlipShape
                        clip = true
                    }
                    .background(Ink.card)
                    .border(1.dp, Ink.line, SlipShape)
                    .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (existing == null) "New entry" else existing[p.titleColumn?.key].ifBlank { "Entry" },
                            style = MaterialTheme.typography.headlineSmall, color = Ink.ink,
                        )
                        Text(Values.displayDate(LocalDate.now().toString()), style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
                    }
                    val no = (all.indexOfFirst { it.id == existing?.id }.takeIf { it >= 0 } ?: all.size) + 1
                    androidx.compose.material3.Text(
                        com.novarise.offgridstudio.i18n.tr("No.") + " " + com.novarise.offgridstudio.i18n.digits(no.toString()),
                        style = MaterialTheme.typography.labelLarge, color = Ink.soft,
                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50)).background(Ink.paper).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                val field: @Composable (Int, Column) -> Unit = { i, c ->
                    Stagger(i, 45) {
                        Column(Modifier.padding(bottom = 2.dp)) {
                            if (c.formula != null) {
                                CalcField(p, c, com.novarise.offgridstudio.engine.Formula.live(p, values.toMap())[c.key].orEmpty())
                            } else if (c.type == FieldType.CHECK) {
                                StampToggle(c.name, values[c.key] == "yes") { values[c.key] = if (it) "yes" else "no"; Haptics.tick(ctx) }
                            } else if (c.type == FieldType.PHOTO) {
                                PhotoField(c, values[c.key].orEmpty(), errors[c.key]) { values[c.key] = it; Haptics.tick(ctx); if (errors.containsKey(c.key)) errors = errors - c.key }
                            } else if (c.type == FieldType.CHOICE && c.options.isNotEmpty()) {
                                val old = existing?.get(c.key).orEmpty()
                                val shown = if (old.isNotBlank() && Values.option(c, old) == null) c.options + old else c.options
                                ChoiceTags(c.name, shown, values[c.key].orEmpty(), errors[c.key]) {
                                    values[c.key] = it; Haptics.tick(ctx); if (errors.containsKey(c.key)) errors = errors - c.key
                                }
                            } else {
                                val set: (String) -> Unit = { values[c.key] = it; if (errors.containsKey(c.key)) errors = errors - c.key }
                                LedgerField(c, values[c.key].orEmpty(), set, errors[c.key],
                                    trailing = if (board && c.type == FieldType.NUMBER && !com.novarise.offgridstudio.engine.Formula.isPercentName(c.name)) {
                                        { Nudge(values[c.key].orEmpty()) { set(it); Haptics.tick(ctx) } }
                                    } else null) { picking = c }
                                if (c.type == FieldType.MONEY || c.type == FieldType.NUMBER)
                                    QuickFills(c, values[c.key].orEmpty(), if (existing == null) newest?.get(c.key) else null) { set(it); Haptics.tick(ctx) }
                            }
                            if (p.recall && c.key == p.titleColumn?.key) {
                                val title = values[c.key].orEmpty()
                                val recall = remember(title, all) { Similar.recall(p, all, title, except = existing?.id) }
                                AnimatedVisibility(recall == null && existing == null && title.trim().length >= 3, enter = fadeIn(), exit = fadeOut()) {
                                    Text("Nothing like this before. Next time, you'll see what you paid and when.",
                                        style = MaterialTheme.typography.bodySmall, color = Ink.soft, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                                }
                                AnimatedVisibility(recall != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                    recall?.let { r ->
                                        // an older slip, pinned under this one
                                        Column(
                                            Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)
                                                .background(Ink.register, RoundedCornerShape(10.dp))
                                                .drawBehind { drawLine(Ink.green, Offset(0f, 0f), Offset(0f, size.height), 6.dp.toPx()) }
                                                .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                        ) {
                                            Similar.describe(r).forEach { line -> Text(line, style = MaterialTheme.typography.bodySmall, color = Ink.green, fontWeight = FontWeight.SemiBold) }
                                            r.matches.take(3).forEach { m ->
                                                Text(
                                                    listOfNotNull(m[c.key], p.totalKey?.let { k -> m[k].takeIf { it.isNotBlank() }?.let { v -> Values.rupees(Values.parseMoney(v) ?: 0.0) } },
                                                        p.dateColumn?.let { d -> m[d.key].takeIf { it.isNotBlank() }?.let { Values.displayDate(it) } }).joinToString("  ·  "),
                                                    style = Handwriting.copy(fontSize = 17.sp, lineHeight = 22.sp), color = Ink.ink, modifier = Modifier.padding(top = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (board) {
                    // the answers are on the board above; the slip is what it is, how many, and how much
                    val groups = p.columns.filter { it.formula == null }.groupBy { partOf(it) }
                    var i = 0
                    Part.entries.filter { groups[it] != null }.forEachIndexed { n, part ->
                        if (groups.size > 1) PartHeading(n + 1, part)
                        groups.getValue(part).forEach { field(i++, it) }
                    }
                } else p.columns.forEachIndexed { i, c -> field(i, c) }
                if (existing != null && p.nfc) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().background(Ink.brandSoft.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Nfc, null, tint = Ink.brand)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (existing.tagId != null) "NFC tag linked" else "No NFC tag yet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (existing.tagId != null) "Tag ••${existing.tagId.takeLast(4)} opens this entry from anywhere in the app"
                                else "Stick a tag on the customer's bag; tapping it opens this entry",
                                style = MaterialTheme.typography.bodySmall, color = Ink.soft,
                            )
                        }
                        TextButton({
                            when (nfcOn) {
                                null -> notify.show("This phone has no NFC.")
                                false -> notify.show("Turn on NFC in the phone's Settings first.")
                                true -> { Session.linkTag.value = p.id to existing.id; linking = true }
                            }
                        }) { Text(if (existing.tagId != null) "Change" else "Link") }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Cancel", { nav.back() }, Modifier.weight(1f))
            PrimaryButton(if (existing == null) "Save entry" else "Save changes", ::save, Modifier.weight(1.5f).inkSheen(), color = Ink.brand)
        }
    }
    }

    picking?.let { c ->
        val start = Values.parseDate(values[c.key].orEmpty()) ?: LocalDate.now()
        val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = { TextButton({
                state.selectedDateMillis?.let { ms -> values[c.key] = Values.displayDate(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                errors = errors - c.key; picking = null
            }) { Text("Set") } },
            dismissButton = { TextButton({ picking = null }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }

    if (linking) {
        ModalBottomSheet({ linking = false; Session.linkTag.value = null }, containerColor = Ink.card) {
            Column(Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                NfcWaves(Modifier.size(150.dp))
                Spacer(Modifier.height(12.dp))
                Text("Hold a tag to the back of the phone", style = MaterialTheme.typography.titleLarge)
                Text("Near the camera on most phones", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this entry?") },
            text = { Text("It will be removed from ${p.name}.") },
            confirmButton = { TextButton({
                confirmDelete = false
                store.deleteRecord(p.id, existing.id)?.let { (rec, idx) ->
                    Reminders.cancel(ctx, rec.id)
                    store.get(p.id)?.takeIf { it.plan.recall }?.let { Reminders.scheduleApp(ctx, it) }
                    notify.show("Entry deleted", "Undo") { store.restoreRecord(p.id, rec, idx); store.get(p.id)?.let { Reminders.scheduleApp(ctx, it) } }
                }
                nav.back()
            }) { Text("Delete", color = Ink.red) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Keep") } },
        )
    }
}

/** A slip with its corners rounded. */
private val SlipShape = RoundedCornerShape(24.dp)

private val BoxShape = RoundedCornerShape(14.dp)

/** A worked-out column: shown as an answer, not a box to type in. */
@Composable
private fun CalcField(p: com.novarise.offgridstudio.data.AppPlan, c: Column, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(BoxShape).background(Ink.brandSoft.copy(alpha = 0.55f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.name, style = MaterialTheme.typography.labelLarge, color = Ink.brandDeep, modifier = Modifier.weight(1f))
            androidx.compose.material3.Text(
                if (value.isEmpty()) "—" else Values.display(c, value),
                style = MaterialTheme.typography.titleLarge.merge(com.novarise.offgridstudio.ui.theme.Numbers),
                color = if (value.startsWith("-")) Ink.red else Ink.ink,
            )
        }
        androidx.compose.material3.Text(
            com.novarise.offgridstudio.i18n.tr("Worked out:") + " " + com.novarise.offgridstudio.engine.Formula.readable(p, c),
            style = MaterialTheme.typography.labelSmall, color = Ink.soft,
        )
    }
}

/** The label over a field, with a star when it must be filled. */
@Composable
private fun FieldLabel(name: String, required: Boolean, tone: Color) {
    Text(com.novarise.offgridstudio.i18n.tr(name) + if (required) " *" else "", style = MaterialTheme.typography.labelLarge, color = tone,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
}

/**
 * A photo column: take one with the camera or pick one from the gallery. It is kept inside the app, shown here,
 * and can be retaken or removed. Works without internet; the camera app the phone already has takes the picture.
 */
@Composable
private fun PhotoField(c: Column, value: String, error: String?, onChange: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = com.novarise.offgridstudio.platform.Photos
    // where the camera app is writing: kept across the app being closed while the camera is open
    var shotPath by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var thumb by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(value) {
        thumb = if (value.isBlank()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { photos.thumb(ctx, value, 900)?.asImageBitmapSafe() }
    }
    fun keep(uri: android.net.Uri, after: () -> Unit = {}) {
        busy = true
        scope.launch {
            val name = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { photos.keep(ctx, uri).also { after(); photos.tidy(ctx) } }
            busy = false
            if (name != null) onChange(name) else android.widget.Toast.makeText(ctx, tr("Couldn't keep that photo. Try again."), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val take = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val f = shotPath?.let { java.io.File(it) }
        shotPath = null
        if (f != null && ok && f.length() > 0) keep(androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)) { f.delete() } else f?.delete()
    }
    fun shoot() {
        val (f, uri) = photos.newShot(ctx)
        shotPath = f.path
        runCatching { take.launch(uri) }.onFailure {
            shotPath = null; f.delete()
            android.widget.Toast.makeText(ctx, tr("No camera app found. Pick a photo from the gallery instead."), android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val askCamera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) shoot() else android.widget.Toast.makeText(ctx, tr("Allow the camera to take a photo, or pick one from the gallery."), android.widget.Toast.LENGTH_LONG).show()
    }
    fun camera() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) shoot()
        else askCamera.launch(android.Manifest.permission.CAMERA)
    }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) keep(uri) }
    fun gallery() = pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))

    val tone = if (error != null) Ink.red else Ink.soft
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        FieldLabel(c.name, c.required, tone)
        val shown = thumb
        if (shown != null) {
            Box(Modifier.fieldBox(false, error != null)) {
                androidx.compose.foundation.Image(shown, tr(c.name), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(200.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ camera() }, enabled = !busy) { Text("Retake") }
                TextButton({ gallery() }, enabled = !busy) { Text("Choose another") }
                Spacer(Modifier.weight(1f))
                TextButton({ onChange("") }, enabled = !busy) { Text("Remove", color = Ink.red) }
            }
        } else {
            Row(Modifier.fieldBox(false, error != null).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniGlyph(FieldType.PHOTO, Ink.faint)
                Spacer(Modifier.width(10.dp))
                if (busy) Text("Keeping the photo…", style = MaterialTheme.typography.titleMedium, color = Ink.soft, modifier = Modifier.weight(1f))
                else if (value.isNotBlank()) Text("Photo not found on this phone", style = MaterialTheme.typography.titleMedium, color = Ink.soft, modifier = Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                TextButton({ camera() }, enabled = !busy) {
                    Icon(Icons.Rounded.PhotoCamera, null, tint = Ink.brand, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text("Take photo", color = Ink.brand)
                }
                TextButton({ gallery() }, enabled = !busy) {
                    Icon(Icons.Rounded.PhotoLibrary, null, tint = Ink.brand, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text("Gallery", color = Ink.brand)
                }
            }
        }
        AnimatedVisibility(error != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Text(error.orEmpty(), color = Ink.red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }
    }
}

private fun android.graphics.Bitmap.asImageBitmapSafe(): androidx.compose.ui.graphics.ImageBitmap = this.asImageBitmap()

/** The look every field shares: a soft filled box, outlined in blue while in use and in red when something needs fixing. */
private fun Modifier.fieldBox(focused: Boolean, error: Boolean): Modifier = this
    .fillMaxWidth().heightIn(min = 54.dp).clip(BoxShape)
    .background(if (focused) Ink.card else Ink.paper)
    .border(if (focused || error) 1.8.dp else 1.dp, when { error -> Ink.red; focused -> Ink.brand; else -> Ink.line }, BoxShape)

/** One field: label, then a box to type in. Money gets ₹, dates a calendar button, counts − and +. */
@Composable
private fun LedgerField(c: Column, value: String, onChange: (String) -> Unit, error: String?, trailing: (@Composable () -> Unit)? = null, onPickDate: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val tone = when { error != null -> Ink.red; focused -> Ink.brand; else -> Ink.soft }
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        FieldLabel(c.name, c.required, tone)
        Row(Modifier.fieldBox(focused, error != null).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniGlyph(c.type, if (focused) Ink.brand else Ink.faint)
            Spacer(Modifier.width(10.dp))
            val nextFocus = androidx.compose.ui.platform.LocalFocusManager.current
            BasicTextField(
                value, onChange,
                Modifier.weight(1f).onFocusChanged { focused = it.isFocused }.padding(vertical = 14.dp),
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink.ink, fontWeight = FontWeight.Medium),
                singleLine = true,
                cursorBrush = SolidColor(Ink.brand),
                keyboardOptions = KeyboardOptions(
                    keyboardType = when (c.type) {
                        FieldType.MONEY, FieldType.NUMBER -> KeyboardType.Decimal
                        FieldType.PHONE -> KeyboardType.Phone
                        else -> KeyboardType.Text
                    },
                    capitalization = if (c.type == FieldType.TEXT) KeyboardCapitalization.Words else KeyboardCapitalization.None,
                    // the keyboard's Next key walks to the following field, so a whole entry can be typed without reaching up
                    imeAction = androidx.compose.ui.text.input.ImeAction.Next,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = {
                    if (!nextFocus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)) nextFocus.clearFocus()
                }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            val hint = when (c.type) { FieldType.DATE -> "18-12 or 18 Dec"; FieldType.PHONE -> "98450 12345"; FieldType.MONEY, FieldType.NUMBER -> "0"; else -> "Type here" }
                            Text(hint, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = Ink.faint.copy(alpha = 0.75f))
                        }
                        inner()
                    }
                },
            )
            trailing?.invoke()
            if (c.type == FieldType.DATE) IconButton(onPickDate, Modifier.size(44.dp).focusProperties { canFocus = false }) {
                Icon(Icons.Rounded.CalendarMonth, com.novarise.offgridstudio.i18n.tr("Pick a date"), tint = Ink.brand)
            }
        }
        AnimatedVisibility(error != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Text(error.orEmpty(), color = Ink.red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }
    }
}

/** A small sign of what goes in a field: ₹, #, a phone, a calendar, a list, or Aa. */
@Composable
private fun MiniGlyph(type: FieldType, tint: Color) {
    when (type) {
        FieldType.DATE -> Icon(Icons.Rounded.CalendarMonth, null, tint = tint, modifier = Modifier.size(19.dp))
        FieldType.PHONE -> Icon(Icons.Rounded.Call, null, tint = tint, modifier = Modifier.size(19.dp))
        FieldType.CHECK -> Icon(Icons.Rounded.Check, null, tint = tint, modifier = Modifier.size(19.dp))
        FieldType.CHOICE -> Icon(Icons.AutoMirrored.Rounded.List, null, tint = tint, modifier = Modifier.size(19.dp))
        FieldType.PHOTO -> Icon(Icons.Rounded.PhotoCamera, null, tint = tint, modifier = Modifier.size(19.dp))
        else -> androidx.compose.material3.Text(
            when (type) { FieldType.MONEY -> "₹"; FieldType.NUMBER -> "#"; else -> "Aa" },
            color = tint, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = if (type == FieldType.TEXT) 13.sp else 16.sp,
        )
    }
}

/**
 * A dropdown column: a box showing what is picked, with a ▾. Tap it and the list of options drops down under it.
 * A value from before the column became a dropdown shows as one more option.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceTags(name: String, options: List<String>, value: String, error: String?, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val picked = options.firstOrNull { it.equals(value.trim(), true) }
    val tone = when { error != null -> Ink.red; open -> Ink.brand; else -> Ink.soft }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "turn")
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        FieldLabel(name, false, tone)
        androidx.compose.material3.ExposedDropdownMenuBox(open, { open = it }) {
            Row(
                Modifier.menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryNotEditable).fieldBox(open, error != null)
                    .semantics { contentDescription = com.novarise.offgridstudio.i18n.tr(name) }
                    .padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniGlyph(FieldType.CHOICE, if (open || picked != null) Ink.brand else Ink.faint)
                Spacer(Modifier.width(10.dp))
                androidx.compose.material3.Text(
                    picked?.let { com.novarise.offgridstudio.i18n.tr(it) } ?: com.novarise.offgridstudio.i18n.tr("Choose…"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (picked != null) FontWeight.Medium else FontWeight.Normal),
                    color = if (picked != null) Ink.ink else Ink.faint.copy(alpha = 0.75f),
                    modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                )
                Icon(Icons.Rounded.ArrowDropDown, null, tint = Ink.brand, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = turn })
            }
            ExposedDropdownMenu(open, { open = false }, containerColor = Ink.card) {
                options.forEach { o ->
                    val on = o == picked
                    DropdownMenuItem(
                        text = { androidx.compose.material3.Text(com.novarise.offgridstudio.i18n.tr(o), style = MaterialTheme.typography.titleMedium,
                            color = if (on) Ink.brand else Ink.ink, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal) },
                        onClick = { onPick(o); open = false },
                        trailingIcon = if (on) { { Icon(Icons.Rounded.Check, null, tint = Ink.brand) } } else null,
                    )
                }
                if (picked != null) DropdownMenuItem(
                    text = { Text("Clear", style = MaterialTheme.typography.titleMedium, color = Ink.soft) },
                    onClick = { onPick(""); open = false },
                )
            }
        }
        if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = Ink.red, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    }
}

/** A yes/no column: the name and a switch, in the same box as the other fields. */
@Composable
private fun StampToggle(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.padding(vertical = 5.dp).fieldBox(false, false).clickable(role = androidx.compose.ui.semantics.Role.Switch) { onChange(!on) }
            .padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniGlyph(FieldType.CHECK, if (on) Ink.green else Ink.faint)
        Spacer(Modifier.width(10.dp))
        Text(name, style = MaterialTheme.typography.titleMedium, color = Ink.ink, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
        Text(if (on) "Yes" else "No", style = MaterialTheme.typography.labelLarge, color = if (on) Ink.green else Ink.faint, modifier = Modifier.padding(end = 8.dp))
        androidx.compose.material3.Switch(on, onChange, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Ink.green))
    }
}

@Composable
private fun NfcWaves(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "nfc")
    val ph by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "ph")
    val bob by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "bob")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0..2) {
                val p = (ph + i / 3f) % 1f
                drawCircle(Ink.brand.copy(alpha = (1 - p) * 0.5f), radius = size.minDimension * (0.18f + p * 0.32f), style = Stroke(3.dp.toPx()))
            }
            // phone outline
            val w = size.width * 0.28f; val h = size.height * 0.5f
            drawRoundRect(Ink.ink, Offset((size.width - w) / 2, (size.height - h) / 2 + bob), androidx.compose.ui.geometry.Size(w, h),
                androidx.compose.ui.geometry.CornerRadius(18f), style = Stroke(4.dp.toPx()))
        }
    }
}
