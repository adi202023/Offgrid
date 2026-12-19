package com.novarise.offgridstudio.ui.screens

import com.novarise.offgridstudio.ui.back

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.engine.AppTester
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.Reminders
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.Eyebrow
import com.novarise.offgridstudio.ui.components.GhostButton
import com.novarise.offgridstudio.ui.components.KeyValue
import com.novarise.offgridstudio.ui.components.Tag
import com.novarise.offgridstudio.ui.theme.Ink
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(nav: NavHostController, id: String) {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    val store = (ctx.applicationContext as OffgridApp).store
    val apps by store.apps.collectAsState()
    val app = apps.firstOrNull { it.plan.id == id }
    if (app == null) { LaunchedEffect(Unit) { if (nav.currentDestination?.route == "report/{id}") nav.popBackStack() }; return }
    val p = app.plan
    val next = Reminders.nextReminder(app)

    Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back")) }
            Text("Test report for ${p.name}", style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            val passed = app.lastReport.count { it.passed }
            AnimatedContent(app.lastReport, label = "report", transitionSpec = { fadeIn() togetherWith fadeOut() }) { report ->
                Card(Modifier.fillMaxWidth()) {
                    Column {
                        Eyebrow("Built-in tester", color = Ink.brand)
                        Text(if (report.isEmpty()) "Not tested yet" else "$passed of ${report.size} checks passed", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        report.forEach { r ->
                            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                Text(if (r.passed) "✓" else "✕", color = if (r.passed) Ink.green else Ink.red, modifier = Modifier.width(20.dp), style = MaterialTheme.typography.titleSmall)
                                Column {
                                    Text(r.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(r.detail, style = MaterialTheme.typography.bodySmall, color = if (r.passed) Ink.faint else Ink.red)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            GhostButton("Run the tests again on today's data", {
                val o = AppTester.run(p, app.records)
                store.save(app.copy(plan = o.plan, lastReport = o.results))
                if (o.passed) Haptics.success(ctx) else Haptics.error(ctx)
                notify.show("${o.results.count { it.passed }} of ${o.results.size} checks passed")
            }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Replay)

            Spacer(Modifier.height(20.dp))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    Eyebrow("This app")
                    KeyValue("Made", if (p.source == "scan") "From a scanned register" else "By voice")
                    KeyValue("Entries", app.records.size.toString())
                    KeyValue("Earlier versions kept", app.history.size.toString())
                    KeyValue("NFC tags linked", app.records.count { it.tagId != null }.toString())
                    KeyValue("Sounds taught", p.triggers.size.toString())
                    next?.let { (r, at) ->
                        KeyValue("Next reminder", SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).format(Date(at)) + ", " + r[p.titleColumn?.key])
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Eyebrow("Ready-made parts")
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                p.parts().forEach { Tag(it, color = Ink.brandDeep, bg = Ink.brandSoft) }
            }
            Spacer(Modifier.height(14.dp))
            Eyebrow("The app plan")
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.Text(p.planText(), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ink.card).horizontalScroll(rememberScrollState()).padding(12.dp))
            Spacer(Modifier.height(8.dp))
            Text("The language engine only fills this short plan. The phone builds the app from tested parts, so it can't produce broken code.",
                style = MaterialTheme.typography.bodySmall, color = Ink.soft)
            Spacer(Modifier.height(24.dp).navigationBarsPadding())
        }
    }
}
