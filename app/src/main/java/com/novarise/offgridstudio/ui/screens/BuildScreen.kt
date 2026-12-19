package com.novarise.offgridstudio.ui.screens

import com.novarise.offgridstudio.ui.back

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.Session
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.TestResult
import com.novarise.offgridstudio.engine.AppTester
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.Reminders
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.Eyebrow
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.StepMark
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun partIcon(p: String): ImageVector = when (p) {
    "List" -> Icons.Rounded.ViewList; "Form" -> Icons.Rounded.Edit; "Date" -> Icons.Rounded.CalendarMonth
    "Total" -> Icons.Rounded.Calculate; "Reminder" -> Icons.Rounded.NotificationsActive; "NFC tag" -> Icons.Rounded.Nfc
    "Fingerprint" -> Icons.Rounded.Fingerprint; "Phone" -> Icons.Rounded.Phone; "Sound trigger" -> Icons.Rounded.GraphicEq
    "Search" -> Icons.Rounded.Search; else -> Icons.Rounded.Widgets
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val job = remember { Session.pendingBuild }
    if (job == null) { LaunchedEffect(Unit) { if (nav.currentDestination?.route == "build") nav.popBackStack() }; return }

    var step by remember { mutableIntStateOf(0) }       // 0..4 working on, 5 done
    var planChars by remember { mutableIntStateOf(0) }
    var partsShown by remember { mutableIntStateOf(0) }
    val shownResults = remember { mutableStateListOf<TestResult>() }
    var outcome by remember { mutableStateOf<AppTester.Outcome?>(null) }
    var savedId by remember { mutableStateOf<String?>(null) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(Unit) {
        Session.pendingScan.value = null
        // the real work: run the tester (and its corrections) on a scratch copy
        val previous = if (job.source == "change") job.records else null
        val o = withContext(Dispatchers.Default) { AppTester.run(job.plan, job.records, previous, job.scan) }
        outcome = o
        delay(450); step = 1
        val text = o.plan.planText()
        val per = (900L / text.length.coerceAtLeast(1)).coerceAtLeast(2L)
        while (planChars < text.length) { planChars = (planChars + 3).coerceAtMost(text.length); delay(per * 3) }
        delay(250); step = 2
        val parts = o.plan.parts()
        while (partsShown < parts.size) { partsShown++; Haptics.tick(ctx); delay(130) }
        delay(250); step = 3
        o.results.forEach { shownResults += it; delay(170) }
        delay(300)

        // save
        val id: String
        if (job.source == "change" && job.appId != null) {
            store.applyPlan(job.appId, o.plan, o.results)
            id = job.appId
        } else {
            val app = BuiltApp(o.plan, job.records, lastReport = o.results)
            store.save(app)
            id = o.plan.id
        }
        store.get(id)?.let { Reminders.scheduleApp(ctx, it) }
        if (o.plan.reminder != null && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        savedId = id
        step = 5
        if (o.passed) Haptics.success(ctx) else Haptics.error(ctx)
        Session.pendingBuild = null
    }

    val o = outcome
    val isChange = job.source == "change"
    Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(20.dp))
            Eyebrow(if (isChange) "Changing ${job.plan.name}" else "Building on this phone", color = Ink.brand)
            Spacer(Modifier.height(4.dp))
            Text(if (step < 5) (if (isChange) "Making the change…" else "Building ${job.plan.name}…") else if (isChange) "Change made" else "${o?.plan?.name} is ready",
                style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            // a page drops onto the register for every part, and the cover swings shut when it is tested
            com.novarise.offgridstudio.ui.components.BindingRegister(
                pages = if (step >= 3) 99 else partsShown,
                total = (o?.plan?.parts()?.size ?: 5).coerceIn(3, 9),
                closed = step >= 5,
                name = o?.plan?.name ?: job.plan.name,
            )
            Spacer(Modifier.height(12.dp))

            StepRow(if (step >= 1) 2 else 1, when (job.source) {
                "scan" -> "Read the register"; "change" -> "Understood the change"; else -> "Understood the request"
            }) {
                Text(if (job.source == "scan") job.request else "“${job.request}”", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
                job.changes.forEach { val (mark, tint) = changeMark(it); Text("$mark $it", style = MaterialTheme.typography.bodyMedium, color = tint) }
            }
            StepRow(if (step >= 2) 2 else if (step == 1) 1 else 0, if (isChange) "Updated the app plan" else "Wrote the app plan") {
                AnimatedVisibility(step >= 1, enter = expandVertically() + fadeIn()) {
                    val text = o?.plan?.planText().orEmpty()
                    androidx.compose.material3.Text(text.take(planChars), style = MaterialTheme.typography.bodySmall, color = Ink.ink,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ink.card).horizontalScroll(rememberScrollState()).padding(12.dp))
                }
            }
            StepRow(if (step >= 3) 2 else if (step == 2) 1 else 0, "Assembled ready-made parts") {
                AnimatedVisibility(step >= 2, enter = expandVertically() + fadeIn()) {
                    FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        o?.plan?.parts()?.forEachIndexed { i, p -> PartTile(p, i < partsShown) }
                    }
                }
            }
            StepRow(if (step >= 5) (if (o?.passed == true) 2 else 3) else if (step >= 3) 1 else 0,
                if (o == null || step < 3) "Testing it like a user" else "Tested: ${o.results.count { it.passed }} of ${o.results.size} checks passed") {
                Column {
                    shownResults.forEach { r ->
                        var shown by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { shown = true }
                        AnimatedVisibility(shown, enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 2 }) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                                Text(if (r.passed) "✓" else "✕", color = if (r.passed) Ink.green else Ink.red, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(20.dp))
                                Column {
                                    Text(r.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(r.detail, style = MaterialTheme.typography.bodySmall, color = if (r.passed) Ink.faint else Ink.red)
                                }
                            }
                        }
                    }
                    if (step >= 3 && o != null && o.fixes.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        o.fixes.forEach { Text("Corrected by the tester: $it", style = MaterialTheme.typography.bodySmall, color = Ink.brand) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            AnimatedVisibility(step >= 5, enter = fadeIn(tween(300)) + scaleIn(initialScale = 0.96f)) {
                Card(Modifier.fillMaxWidth(), color = if (o?.passed == true) Ink.greenSoft else Ink.amberSoft, border = Color.Transparent) {
                    Column {
                        if (o?.passed == true) {
                            com.novarise.offgridstudio.ui.components.Stamp(if (isChange) "Changed" else "Tested", Modifier.padding(start = 4.dp, bottom = 10.dp))
                        }
                        Text(
                            if (o?.passed == true) (if (isChange) "Done. ${job.records.size} entries kept." else "Your app is saved on this phone.")
                            else "Saved, with ${o?.results?.count { !it.passed }} check(s) to look at.",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            when {
                                o?.plan?.reminder != null -> "Reminders are set on the phone's alarm clock and work with no internet."
                                isChange -> "You can undo this change from the app's menu."
                                else -> "Add entries, change it by voice any time."
                            },
                            style = MaterialTheme.typography.bodyMedium, color = Ink.soft,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryButton(if (isChange) "Back to the app" else "Open the app", {
                savedId?.let { id ->
                    if (isChange) nav.back()
                    else nav.navigate("app/$id") { popUpTo("build") { inclusive = true } }
                }
            }, Modifier.fillMaxWidth(), enabled = step >= 5, color = Ink.brand)
        }
    }
}

@Composable
private fun StepRow(state: Int, title: String, content: @Composable () -> Unit) {
    val alpha by animateFloatAsState(if (state == 0) 0.45f else 1f, label = "stepAlpha")
    Row(Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha }.padding(bottom = 18.dp)) {
        StepMark(state)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            if (state > 0) content()
        }
    }
}

@Composable
private fun PartTile(name: String, landed: Boolean) {
    // each part flips over onto the table like a card turned face up
    val f by animateFloatAsState(if (landed) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "tile")
    val a by animateFloatAsState(if (landed) 1f else 0.25f, tween(220), label = "tileA")
    val s = 0.85f + 0.15f * f
    val y = (1f - f) * -18f
    Row(
        Modifier.graphicsLayer { scaleX = s; scaleY = s; alpha = a; translationY = y; cameraDistance = 10f * density; rotationY = (1f - f) * -100f; rotationX = (1f - f) * 20f }
            .clip(RoundedCornerShape(12.dp)).background(if (landed) Ink.card else Ink.lineSoft)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(partIcon(name), null, tint = if (landed) Ink.brand else Ink.faint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, color = if (landed) Ink.ink else Ink.faint)
    }
}
