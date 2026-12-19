package com.novarise.offgridstudio.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

/**
 * Separate phone apps ("Get app") whose app was deleted here: they stay on the phone until Android removes them,
 * and only the owner can say yes to that. Shown again each time the home page comes back, so it clears as they go.
 */
@Composable
fun LeftoverCopies(apps: List<BuiltApp>, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    if (ctx.packageName.contains(".app.a")) return   // a copy has no copies of its own
    val prefs = remember { ctx.getSharedPreferences("leftovers", 0) }
    var left by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var kept by remember { mutableStateOf(prefs.getStringSet("kept", emptySet()).orEmpty()) }
    val owner = LocalLifecycleOwner.current
    val ids = apps.map { it.plan.id }
    LaunchedEffect(ids) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { left = Cloner.leftovers(ctx, ids) }
    }
    val shown = left.filter { it.first !in kept }
    if (shown.isEmpty()) return
    Surface(modifier.fillMaxWidth().padding(top = 18.dp), shape = RoundedCornerShape(14.dp), color = Ink.ink.copy(alpha = 0.05f)) {
        Column(Modifier.padding(16.dp)) {
            Text("Still on the phone after you deleted them here: {}".replace("{}", shown.joinToString { it.second }),
                style = MaterialTheme.typography.bodyLarge, color = Ink.ink)
            Spacer(Modifier.height(4.dp))
            Text("Each one keeps its own entries. Android asks before removing each.", style = MaterialTheme.typography.bodyMedium, color = Ink.soft)
            Row {
                TextButton({ shown.forEach { Cloner.uninstall(ctx, it.first) } }) { Text("Remove from phone") }
                TextButton({
                    kept = kept + shown.map { it.first }
                    prefs.edit().putStringSet("kept", kept).apply()
                }) { Text("Keep them") }
            }
        }
    }
}
