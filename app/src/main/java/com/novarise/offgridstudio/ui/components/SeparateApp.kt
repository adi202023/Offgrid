package com.novarise.offgridstudio.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.i18n.Text
import com.novarise.offgridstudio.platform.Cloner
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.launch

/**
 * "Install as separate app": explains, asks once for permission to install apps, makes the copy with
 * a progress bar, and opens the new app when the phone has installed it.
 */
@Composable
fun SeparateAppDialog(app: BuiltApp, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pkg = remember(app.plan.id) { Cloner.packageFor(ctx, app) }
    var stage by remember { mutableStateOf(if (Cloner.isInstalled(ctx, pkg)) "installed" else "ask") }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }

    // back from the "allow installs" settings page: carry on if it was allowed
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(stage) {
        if (stage == "permission") lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (Cloner.canInstall(ctx)) stage = "ask"
        }
    }

    fun start() {
        stage = "working"; progress = 0f; error = null
        scope.launch {
            when (val r = Cloner.install(ctx, app) { progress = it }) {
                is Cloner.Outcome.Installed -> stage = "done"
                Cloner.Outcome.NeedsPermission -> stage = "permission"
                Cloner.Outcome.Cancelled -> stage = "ask"
                is Cloner.Outcome.Failed -> { error = r.reason; stage = "failed" }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (stage != "working") onClose() },
        title = {
            Text(
                when (stage) {
                    "done" -> "${app.plan.name} is installed"
                    "failed" -> "Couldn't install ${app.plan.name}"
                    else -> "Install ${app.plan.name} as a separate app"
                },
            )
        },
        text = {
            Column {
                if (stage == "ask" || stage == "installed" || stage == "done") {
                    val icon = remember(app.plan.id) { com.novarise.offgridstudio.platform.AppIcon.preview(app.plan, 288).asImageBitmap() }
                    androidx.compose.foundation.Image(icon, null, Modifier.size(96.dp).align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(12.dp))
                }
                when (stage) {
                    "ask" -> Text("${app.plan.name} gets its own icon on the phone, opens on its own, and is changed from inside itself. Your entries so far go with it. No internet is used.")
                    "installed" -> Text("${app.plan.name} is already on this phone as its own app. Install again to update it with the latest changes from here.")
                    "permission" -> Text("To put the app on the phone, allow Offgrid Studio to install apps. This is asked only once.")
                    "working" -> {
                        Text(if (progress < 0.85f) "Making ${app.plan.name}…" else "Installing…")
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), color = Ink.brand)
                    }
                    "done" -> Text("Find it in your apps. It keeps its own entries.")
                    "failed" -> Text(error.orEmpty())
                }
            }
        },
        confirmButton = {
            when (stage) {
                "ask", "failed" -> TextButton({ start() }) { Text("Install") }
                "installed" -> TextButton({ start() }) { Text("Update") }
                "permission" -> TextButton({ ctx.startActivity(Cloner.permissionIntent(ctx)) }) { Text("Allow") }
                "done" -> TextButton({ Cloner.launch(ctx, pkg); onClose() }) { Text("Open") }
                else -> {}
            }
        },
        dismissButton = {
            when (stage) {
                "working" -> {}
                "installed" -> TextButton({ Cloner.launch(ctx, pkg); onClose() }) { Text("Open") }
                "done" -> TextButton(onClose) { Text("Close") }
                else -> TextButton(onClose) { Text("Cancel") }
            }
        },
    )
}
