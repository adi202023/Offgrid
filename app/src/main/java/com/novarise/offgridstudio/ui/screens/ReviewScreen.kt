package com.novarise.offgridstudio.ui.screens

import com.novarise.offgridstudio.ui.back

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.Session
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Factory
import com.novarise.offgridstudio.engine.ScanColumn
import com.novarise.offgridstudio.engine.ScanResult
import com.novarise.offgridstudio.engine.Values
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.Eyebrow
import com.novarise.offgridstudio.ui.components.GhostButton
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.Stagger
import com.novarise.offgridstudio.ui.theme.Ink
import com.novarise.offgridstudio.ui.theme.Numbers

private fun widthFor(t: FieldType): Dp = when (t) {
    FieldType.TEXT -> 132.dp; FieldType.MONEY -> 104.dp; FieldType.DATE -> 96.dp; FieldType.PHONE -> 128.dp
    FieldType.NUMBER -> 84.dp; FieldType.CHECK -> 72.dp
    FieldType.CHOICE -> 112.dp
    FieldType.PHOTO -> 96.dp
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(nav: NavHostController) {
    val scanState by Session.pendingScan.collectAsState()
    val scan = scanState
    if (scan == null) { LaunchedEffect(Unit) { if (nav.currentDestination?.route == "review") nav.popBackStack() }; return }

    var name by remember { mutableStateOf(com.novarise.offgridstudio.i18n.tr(Factory.suggestName(scan))) }
    var remind by remember { mutableStateOf(scan.columns.any { it.type == FieldType.DATE }) }
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var editingColumn by remember { mutableStateOf<Int?>(null) }
    var removing by remember { mutableStateOf<Int?>(null) }
    var confirmMismatch by remember { mutableStateOf(false) }
    var editTotal by remember { mutableStateOf(false) }

    fun update(s: ScanResult) { Session.pendingScan.value = s }

    fun build() {
        val (plan, records) = Factory.fromScan(scan, name, remind)
        val summary = "${scan.pages} page${if (scan.pages > 1) "s" else ""}, ${scan.rows.size} rows, ${scan.columns.size} columns"
        Session.pendingBuild = Session.PendingBuild(plan, records, "scan", summary, listOf("Read $summary"), scan = scan)
        nav.navigate("build") { popUpTo("review") { inclusive = true } }
    }

    Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ Session.pendingScan.value = null; nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back")) }
            Column {
                Text("Check what was read", style = MaterialTheme.typography.titleMedium)
                Text("${scan.pages} page${if (scan.pages > 1) "s" else ""}, ${scan.rows.size} rows, ${scan.columns.size} columns",
                    style = MaterialTheme.typography.bodySmall, color = Ink.soft)
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(6.dp))
            // totals check
            AnimatedContent(Triple(scan.totalsMatch, scan.computedTotal, scan.writtenTotal), label = "totals",
                transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }) { (match, computed, written) ->
                val (bg, fg, icon) = when (match) {
                    true -> Triple(Ink.greenSoft, Ink.green, Icons.Rounded.CheckCircle)
                    false -> Triple(Ink.redSoft, Ink.red, Icons.Rounded.WarningAmber)
                    null -> Triple(Ink.lineSoft, Ink.soft, Icons.Rounded.Info)
                }
                Card(Modifier.fillMaxWidth().combinedClickable(onClick = { editTotal = true }), color = bg, border = bg) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                when (match) {
                                    true -> "Matches the written total"
                                    false -> "Doesn't match the written total"
                                    null -> "No written total found"
                                }, style = MaterialTheme.typography.titleSmall, color = fg, fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                when (match) {
                                    true -> "The page says ${Values.rupees(written!!)} and the entries add up to ${Values.rupees(computed!!)}."
                                    false -> "The page says ${Values.rupees(written!!)}, but the entries add up to ${Values.rupees(computed ?: 0.0)}. Check the highlighted amounts."
                                    null -> if (computed != null) "The entries add up to ${Values.rupees(computed)}. Tap to type the total written on the page." else "Tap to type the total written on the page."
                                }, style = MaterialTheme.typography.bodyMedium, color = Ink.ink,
                            )
                        }
                    }
                }
            }
            if (scan.unclearCount > 0) {
                Spacer(Modifier.height(8.dp))
                Text("${scan.unclearCount} ${if (scan.unclearCount == 1) "cell was" else "cells were"} hard to read — tap to check. Nothing is saved until you build.",
                    style = MaterialTheme.typography.bodyMedium, color = Ink.amber)
            }

            Spacer(Modifier.height(16.dp))
            // the table
            Card(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    Row(Modifier.background(Ink.lineSoft).padding(vertical = 10.dp, horizontal = 8.dp)) {
                        scan.columns.forEachIndexed { c, col ->
                            Column(Modifier.width(widthFor(col.type)).clip(RoundedCornerShape(6.dp)).combinedClickable(onClick = { editingColumn = c }).padding(horizontal = 6.dp)) {
                                Text(col.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(col.type.label, style = MaterialTheme.typography.bodySmall, color = Ink.faint, maxLines = 1)
                            }
                        }
                    }
                    scan.rows.forEachIndexed { r, row ->
                        Stagger(r, 40) {
                            Row(
                                Modifier.combinedClickable(onClick = {}, onLongClick = { removing = r })
                                    .border(width = 0.5.dp, color = Ink.lineSoft).padding(vertical = 4.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                scan.columns.forEachIndexed { c, col ->
                                    val cell = row.getOrNull(c)
                                    val bg by animateColorAsState(if (cell?.unclear == true) Ink.amberSoft else Color.Transparent, label = "cell")
                                    Column(
                                        Modifier.width(widthFor(col.type)).padding(2.dp).clip(RoundedCornerShape(8.dp)).background(bg)
                                            .combinedClickable(onClick = { editing = r to c }, onLongClick = { removing = r })
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                    ) {
                                        Text(cell?.text?.ifBlank { "—" } ?: "—", style = MaterialTheme.typography.bodyLarge.merge(Numbers), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            color = if (cell?.text.isNullOrBlank()) Ink.faint else Ink.ink)
                                        cell?.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Ink.amber, maxLines = 2) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text("Tap a cell to correct it, a column name to rename it, or hold a row to remove it.",
                style = MaterialTheme.typography.bodySmall, color = Ink.faint, modifier = Modifier.padding(top = 8.dp))

            Spacer(Modifier.height(20.dp))
            Eyebrow("Your app")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(name, { name = it }, label = { Text("App name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            if (scan.columns.any { it.type == FieldType.DATE }) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Remind me a day before", style = MaterialTheme.typography.titleSmall)
                        Text("Uses the ${scan.columns.first { it.type == FieldType.DATE }.name} column", style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                    }
                    Switch(remind, { remind = it }, colors = SwitchDefaults.colors(checkedTrackColor = Ink.brand))
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("Next page", { nav.navigate("scan") { popUpTo("review") { inclusive = true } } }, Modifier.weight(1f), icon = Icons.Rounded.AddAPhoto)
            PrimaryButton("Build app", { if (scan.totalsMatch == false) confirmMismatch = true else build() }, Modifier.weight(1.3f), enabled = scan.rows.isNotEmpty())
        }
    }

    editing?.let { (r, c) ->
        val col = scan.columns[c]
        var text by remember(r, c) { mutableStateOf(scan.rows[r].getOrNull(c)?.text.orEmpty()) }
        val err = if (text.isBlank()) null else when (col.type) {
            FieldType.MONEY -> if (Values.parseMoney(text) == null) "Write the amount in numbers" else null
            FieldType.DATE -> if (Values.parseDate(text) == null) "Write a date like 18-12" else null
            FieldType.PHONE -> if (Values.parsePhone(text) == null) "10 digit mobile number" else null
            else -> null
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("${col.name}, row ${r + 1}") },
            text = {
                Column {
                    scan.rows[r].getOrNull(c)?.note?.let { Text(it, color = Ink.amber, style = MaterialTheme.typography.bodyMedium); Spacer(Modifier.height(8.dp)) }
                    OutlinedTextField(text, { text = it }, singleLine = true, isError = err != null, supportingText = { err?.let { Text(it) } },
                        keyboardOptions = KeyboardOptions(keyboardType = if (col.type == FieldType.MONEY || col.type == FieldType.NUMBER) KeyboardType.Number else if (col.type == FieldType.PHONE) KeyboardType.Phone else KeyboardType.Text))
                }
            },
            confirmButton = { TextButton({ update(scan.withCell(r, c, text)); editing = null }, enabled = err == null) { Text("Save") } },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel") } },
        )
    }

    editingColumn?.let { c ->
        var n by remember(c) { mutableStateOf(scan.columns[c].name) }
        var t by remember(c) { mutableStateOf(scan.columns[c].type) }
        var open by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editingColumn = null },
            title = { Text("Column ${c + 1}") },
            text = {
                Column {
                    OutlinedTextField(n, { n = it }, label = { Text("Name") }, singleLine = true)
                    Spacer(Modifier.height(10.dp))
                    ExposedDropdownMenuBox(open, { open = it }) {
                        OutlinedTextField(t.label, {}, readOnly = true, label = { Text("Holds") }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) })
                        ExposedDropdownMenu(open, { open = false }) {
                            FieldType.entries.forEach { ft -> DropdownMenuItem({ Text(ft.label) }, { t = ft; open = false }) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({
                    val cols = scan.columns.mapIndexed { i, col -> if (i == c) ScanColumn(n.trim().ifBlank { col.name }, t) else col }
                    val totalCol = if (t == FieldType.MONEY && scan.totalColumn == null) c else scan.totalColumn?.takeIf { cols[it].type == FieldType.MONEY }
                    update(scan.copy(columns = cols, totalColumn = totalCol)); editingColumn = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton({ editingColumn = null }) { Text("Cancel") } },
        )
    }

    removing?.let { r ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove row ${r + 1}?") },
            text = { Text(scan.rows[r].joinToString(", ") { it.text }.ifBlank { "Empty row" }) },
            confirmButton = { TextButton({ update(scan.withoutRow(r)); removing = null }) { Text("Remove", color = Ink.red) } },
            dismissButton = { TextButton({ removing = null }) { Text("Keep") } },
        )
    }

    if (editTotal) {
        var t by remember { mutableStateOf(scan.writtenTotal?.let { Values.plain(it) }.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editTotal = false },
            title = { Text("Total written on the page") },
            text = { OutlinedTextField(t, { t = it }, singleLine = true, placeholder = { Text("e.g. 2300") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) },
            confirmButton = { TextButton({ update(scan.withWrittenTotal(Values.parseMoney(t))); editTotal = false }) { Text("Save") } },
            dismissButton = { TextButton({ editTotal = false }) { Text("Cancel") } },
        )
    }

    if (confirmMismatch) {
        AlertDialog(
            onDismissRequest = { confirmMismatch = false },
            title = { Text("Build with the difference?") },
            text = { Text("The entries add up to ${Values.rupees(scan.computedTotal ?: 0.0)} but the page says ${Values.rupees(scan.writtenTotal ?: 0.0)}. The app's tester will record this difference in its report.") },
            confirmButton = { TextButton({ confirmMismatch = false; build() }) { Text("Build anyway") } },
            dismissButton = { TextButton({ confirmMismatch = false }) { Text("Check again") } },
        )
    }
}
