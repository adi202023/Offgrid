package com.novarise.offgridstudio.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.LocalSpeaker
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.i18n.Text
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.reducedMotion
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.delay
import java.time.LocalDate

/** The working part of a tool or practice app, shown above its saved entries. Nothing for a register. */
@Composable
fun KindPanel(app: BuiltApp) {
    when (app.plan.kind) {
        AppPlan.KIND_CALCULATOR -> CalculatorPanel(app)
        AppPlan.KIND_COUNTER -> CounterPanel(app)
        AppPlan.KIND_TIMER -> TimerPanel(app)
        AppPlan.KIND_QUIZ -> QuizPanel(app)
        AppPlan.KIND_CHECKLIST -> ChecklistPanel(app)
    }
}

private fun store(ctx: android.content.Context) = (ctx.applicationContext as OffgridApp).store
private fun today() = LocalDate.now().toString()

@Composable
private fun CalculatorPanel(app: BuiltApp) {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    val p = app.plan
    val inputs = p.columns.filter { it.formula == null }
    val outputs = p.columns.filter { it.formula != null }
    val starts = inputs.mapNotNull { c -> c.default?.let { c.key to it } }.toMap()
    var values by remember(p.id, starts) { mutableStateOf(starts) }
    val worked = Formula.live(p, values)
    val ready = inputs.all { values[it.key].orEmpty().isNotBlank() }
    Card(Modifier.fillMaxWidth()) {
        Column {
            inputs.forEach { c ->
                OutlinedTextField(values[c.key].orEmpty(), { v -> values = values + (c.key to v.filter { it.isDigit() || it == '.' || it == '-' }) },
                    Modifier.fillMaxWidth().padding(bottom = 8.dp), singleLine = true, label = { Text(c.name) },
                    prefix = if (c.type == FieldType.MONEY) ({ androidx.compose.material3.Text("₹") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ink.line))
            }
            Spacer(Modifier.height(6.dp))
            outputs.forEachIndexed { i, c ->
                val v = worked[c.key].orEmpty()
                val shown = when {
                    !ready || v.isBlank() -> "—"
                    c.type == FieldType.MONEY -> Values.rupees(v.toDoubleOrNull() ?: 0.0)
                    Formula.isPercent(c) -> "$v%"
                    else -> v
                }
                val last = i == outputs.lastIndex
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, style = MaterialTheme.typography.bodyLarge, color = Ink.soft, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Text(shown, style = if (last) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                        color = Ink.ink, fontWeight = if (last) FontWeight.Bold else FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Save this", {
                    store(ctx).upsertRecord(p.id, Record(values = worked))
                    Haptics.success(ctx); notify.show("Saved below")
                }, Modifier.weight(1f), enabled = ready, color = Ink.brand)
                TextButton({ values = starts }) { Text("Clear") }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun CounterPanel(app: BuiltApp) {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    val p = app.plan
    val prefs = remember { ctx.getSharedPreferences("counters", 0) }
    val things = p.columns.filter { it.type == FieldType.NUMBER }
    var counts by remember(p.id) { mutableStateOf(things.associate { it.key to prefs.getInt("${p.id}/${it.key}", 0) }) }
    val still = reducedMotion()
    fun set(k: String, v: Int) {
        val n = v.coerceAtLeast(0)
        counts = counts + (k to n); prefs.edit().putInt("${p.id}/$k", n).apply()
    }
    Card(Modifier.fillMaxWidth()) {
        Column {
            things.forEach { c ->
                val n = counts[c.key] ?: 0
                var bump by remember { mutableIntStateOf(0) }
                val pop by animateFloatAsState(if (bump % 2 == 1 && !still) 1.12f else 1f, tween(if (still) 0 else 120), label = "pop",
                    finishedListener = { if (bump % 2 == 1) bump++ })
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (things.size > 1 || c.name != "Count") Text(c.name, style = MaterialTheme.typography.titleMedium, color = Ink.soft)
                        androidx.compose.material3.Text("$n", fontSize = if (things.size == 1) 64.sp else 40.sp, fontWeight = FontWeight.Bold,
                            color = Ink.ink, modifier = Modifier.scale(pop))
                    }
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Ink.line).clickable { set(c.key, n - 1); Haptics.tick(ctx) },
                        contentAlignment = Alignment.Center) { androidx.compose.material3.Text("−", fontSize = 28.sp, color = Ink.ink) }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(if (things.size == 1) 96.dp else 72.dp).clip(CircleShape).background(Ink.brand)
                        .clickable { set(c.key, n + 1); bump++; Haptics.tick(ctx) },
                        contentAlignment = Alignment.Center) { androidx.compose.material3.Text("+", fontSize = 40.sp, color = androidx.compose.ui.graphics.Color.White) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Save count", {
                    val v = things.associate { it.key to (counts[it.key] ?: 0).toString() } +
                        (p.columns.firstOrNull { it.type == FieldType.DATE }?.let { mapOf(it.key to today()) } ?: emptyMap())
                    store(ctx).upsertRecord(p.id, Record(values = v))
                    things.forEach { set(it.key, 0) }
                    Haptics.success(ctx); notify.show("Saved below, counting from 0 again")
                }, Modifier.weight(1f), enabled = counts.values.any { it > 0 }, color = Ink.brand)
                TextButton({ things.forEach { set(it.key, 0) } }) { Text("Reset") }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun TimerPanel(app: BuiltApp) {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    val speaker = LocalSpeaker.current
    val p = app.plan
    val countdown = p.seconds > 0
    var running by remember(p.id) { mutableStateOf(false) }
    var elapsedMs by remember(p.id) { mutableLongStateOf(0L) }
    var startedAt by remember(p.id) { mutableLongStateOf(0L) }
    var rang by remember(p.id) { mutableStateOf(false) }
    val view = LocalView.current
    // the screen stays on only while it runs
    DisposableEffect(running) { view.keepScreenOn = running; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(running) {
        while (running) {
            elapsedMs = System.currentTimeMillis() - startedAt
            if (countdown && elapsedMs >= p.seconds * 1000L) {
                elapsedMs = p.seconds * 1000L; running = false; rang = true
                Haptics.alert(ctx); speaker.speak("${p.name}: time is up")
                store(ctx).upsertRecord(p.id, Record(values = mapOf("what" to "Finished", "time" to Values.clock(p.seconds), "date" to today())))
            }
            delay(100)
        }
    }
    val shownSecs = if (countdown) (p.seconds - (elapsedMs / 1000).toInt()).coerceAtLeast(0) else (elapsedMs / 1000).toInt()
    val tenths = ((elapsedMs / 100) % 10).toInt()
    Card(Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            androidx.compose.material3.Text(Values.clock(shownSecs) + if (!countdown) ".$tenths" else "", fontSize = 64.sp, fontWeight = FontWeight.Bold,
                color = if (rang) Ink.red else Ink.ink, textAlign = TextAlign.Center)
            if (countdown) LinearProgressIndicator(progress = { (elapsedMs / (p.seconds * 1000f)).coerceIn(0f, 1f) },
                Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Ink.brand, trackColor = Ink.line)
            if (rang) Text("Time is up", style = MaterialTheme.typography.titleMedium, color = Ink.red)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(if (running) "Pause" else if (elapsedMs > 0 && !rang) "Go on" else "Start", {
                    if (running) running = false
                    else {
                        if (rang) { elapsedMs = 0; rang = false }
                        startedAt = System.currentTimeMillis() - elapsedMs; running = true
                    }
                    Haptics.tick(ctx)
                }, Modifier.weight(1f), color = Ink.brand)
                if (!countdown) TextButton({
                    store(ctx).upsertRecord(p.id, Record(values = mapOf("what" to "Lap", "time" to Values.clock((elapsedMs / 1000).toInt()) + ".$tenths", "date" to today())))
                    Haptics.tick(ctx); notify.show("Kept below")
                }, enabled = elapsedMs > 0) { Text("Keep time") }
                TextButton({ running = false; elapsedMs = 0; rang = false }) { Text("Reset") }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun QuizPanel(app: BuiltApp) {
    val p = app.plan
    val q = p.columns.getOrNull(0) ?: return
    val a = p.columns.getOrNull(1) ?: return
    val cards = app.records.filter { it[q.key].isNotBlank() }
    var practising by remember(p.id) { mutableStateOf<List<Record>?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column {
            Text(if (cards.isEmpty()) "Add a question and its answer, then practise here." else "{} questions ready".replace("{}", "${cards.size}"),
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Practise", { practising = cards.shuffled() }, Modifier.fillMaxWidth(), enabled = cards.isNotEmpty(), color = Ink.brand)
        }
    }
    Spacer(Modifier.height(18.dp))
    practising?.let { deck -> QuizDialog(deck, q.key, a.key, onAgain = { missed -> practising = missed.shuffled() }) { practising = null } }
}

@Composable
private fun QuizDialog(deck: List<Record>, qKey: String, aKey: String, onAgain: (List<Record>) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var i by remember(deck) { mutableIntStateOf(0) }
    var shown by remember(deck) { mutableStateOf(false) }
    var missed by remember(deck) { mutableStateOf(listOf<Record>()) }
    val done = i >= deck.size
    AlertDialog(onDismissRequest = onClose,
        title = { Text(if (done) "Score: {} of {}".replace("{} of", "${deck.size - missed.size} of").replace("of {}", "of ${deck.size}") else "Question {} of {}".replace("{} of", "${i + 1} of").replace("of {}", "of ${deck.size}")) },
        text = {
            Column {
                if (!done) {
                    androidx.compose.material3.Text(deck[i][qKey], style = MaterialTheme.typography.headlineSmall, color = Ink.ink)
                    Spacer(Modifier.height(14.dp))
                    if (shown) androidx.compose.material3.Text(deck[i][aKey], style = MaterialTheme.typography.titleLarge, color = Ink.brand)
                } else Text(if (missed.isEmpty()) "All correct!" else if (missed.size == 1) "Practise the one you missed to learn it." else "Practise the {} you missed to learn them.".replace("{}", "${missed.size}"),
                    style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = {
            when {
                done && missed.isNotEmpty() -> TextButton({ onAgain(missed) }) { Text("Practise missed") }
                done -> TextButton(onClose) { Text("Done") }
                !shown -> TextButton({ shown = true }) { Text("Show answer") }
                else -> TextButton({ Haptics.success(ctx); i++; shown = false }) { Text("I knew it") }
            }
        },
        dismissButton = {
            when {
                done -> TextButton(onClose) { Text("Close") }
                shown -> TextButton({ Haptics.tick(ctx); missed = missed + deck[i]; i++; shown = false }) { Text("Not yet") }
                else -> TextButton(onClose) { Text("Stop") }
            }
        })
}

@Composable
private fun ChecklistPanel(app: BuiltApp) {
    val ctx = LocalContext.current
    val p = app.plan
    val d = p.doneColumn ?: return
    // A daily list starts each morning unticked; the tasks themselves stay.
    LaunchedEffect(p.id, p.daily) {
        if (!p.daily) return@LaunchedEffect
        val prefs = ctx.getSharedPreferences("checklists", 0)
        val day = today()
        if (prefs.getString(p.id, null) != day) {
            val s = store(ctx)
            s.get(p.id)?.records?.filter { it[d.key] == "yes" }?.forEach { r -> s.upsertRecord(p.id, r.copy(values = r.values + (d.key to "no"))) }
            prefs.edit().putString(p.id, day).apply()
        }
    }
    if (app.records.isEmpty()) return
    val ticked = app.records.count { it[d.key] == "yes" }
    val all = app.records.size
    Card(Modifier.fillMaxWidth()) {
        Column {
            Text((if (p.daily) "Today: {} of {} done" else "{} of {} done").replace("{} of", "$ticked of").replace("of {}", "of $all"), style = MaterialTheme.typography.titleMedium,
                color = if (ticked == all) Ink.green else Ink.ink)
            LinearProgressIndicator(progress = { ticked / all.toFloat() }, Modifier.fillMaxWidth().padding(top = 8.dp),
                color = if (ticked == all) Ink.green else Ink.brand, trackColor = Ink.line)
            if (p.daily) Text("Ticks clear every morning", style = MaterialTheme.typography.bodySmall, color = Ink.soft, modifier = Modifier.padding(top = 6.dp))
        }
    }
    Spacer(Modifier.height(14.dp))
}
