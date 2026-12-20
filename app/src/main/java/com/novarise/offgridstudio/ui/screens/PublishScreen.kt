package com.novarise.offgridstudio.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.OffgridApp
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Publish
import com.novarise.offgridstudio.i18n.Text
import com.novarise.offgridstudio.i18n.digits
import com.novarise.offgridstudio.i18n.tr
import com.novarise.offgridstudio.ui.back
import com.novarise.offgridstudio.ui.components.Card
import com.novarise.offgridstudio.ui.components.GhostButton
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.pressable
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Put an app online: a https link that opens as a web page on any phone or computer.
 * The owner ticks what the page shows. Nothing is uploaded: the entries travel inside the link.
 */
@Composable
fun PublishScreen(nav: NavHostController, appId: String) {
    val ctx = LocalContext.current
    val store = (ctx.applicationContext as OffgridApp).store
    val apps by store.apps.collectAsState()
    val app = apps.firstOrNull { it.plan.id == appId }
    val notify = LocalNotify.current

    if (app == null || app.plan.isTool) {
        Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding().padding(24.dp)) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back")) }
            Text("This app has no entries to put on a page.", style = MaterialTheme.typography.bodyLarge, color = Ink.soft)
        }
        return
    }
    val p = app.plan
    val prefs = remember { ctx.getSharedPreferences("publish", Context.MODE_PRIVATE) }
    var keys by remember(p.id) {
        mutableStateOf(prefs.getStringSet("cols-${p.id}", null)?.filter { k -> p.columns.any { it.key == k && Publish.shareable(it) } }?.toSet() ?: Publish.defaults(p))
    }
    var about by remember(p.id) { mutableStateOf(p.siteAbout) }
    var phone by remember(p.id) { mutableStateOf(p.sitePhone) }
    var page by remember { mutableStateOf<Publish.Page?>(null) }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }

    // the link follows every tick and every new entry; a short pause lets typing finish first
    LaunchedEffect(keys, about, phone, app.records) {
        delay(250)
        val shown = app.copy(plan = p.copy(siteAbout = about.trim(), sitePhone = phone.trim()))
        val made = withContext(Dispatchers.Default) { runCatching { Publish.page(shown, keys) }.getOrNull() }
        page = made
        qr = if (made != null && made.fitsQr) withContext(Dispatchers.Default) { runCatching { qrImage(made.link) }.getOrNull() } else null
    }

    fun keep() {
        prefs.edit().putStringSet("cols-${p.id}", keys).apply()
        val a = store.get(p.id) ?: return
        if (a.plan.siteAbout != about.trim() || a.plan.sitePhone != phone.trim())
            store.save(a.copy(plan = a.plan.copy(siteAbout = about.trim(), sitePhone = phone.trim())))
    }

    // leaving by the phone's own back gesture keeps the ticks and the words too
    DisposableEffect(p.id) { onDispose { keep() } }

    fun share(link: String) {
        keep()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tr(p.name))
            putExtra(Intent.EXTRA_TEXT, tr(p.name) + "\n" + link)
        }
        runCatching { ctx.startActivity(Intent.createChooser(send, tr("Share link"))) }
            .onFailure { notify.show("No app to share with. Copy the link instead.") }
    }

    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(bottom = 130.dp)) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ keep(); nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back")) }
                    Column(Modifier.weight(1f)) {
                        Text("Put online", style = MaterialTheme.typography.titleLarge, color = Ink.ink)
                        Text(p.name, style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                    }
                }
            }
            item(key = "what") {
                Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(Ink.brandSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Public, null, tint = Ink.brand)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("A web page anyone can open", style = MaterialTheme.typography.titleSmall, color = Ink.ink)
                            Text("Send the link or show the QR code. It opens as an https page in any browser, with no app to install. Only what you tick below is on it.",
                                style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                        }
                    }
                }
            }
            item(key = "page") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pageFocus = androidx.compose.ui.platform.LocalFocusManager.current
                    OutlinedTextField(about, { about = it.replace('\n', ' ').take(200) }, Modifier.fillMaxWidth(), label = { Text("About (optional)") }, maxLines = 3,
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { pageFocus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }))
                    OutlinedTextField(phone, { phone = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("Phone to call (optional)") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { pageFocus.clearFocus() }),
                        isError = phone.isNotBlank() && com.novarise.offgridstudio.engine.Values.parsePhone(phone) == null,
                        supportingText = if (phone.isNotBlank() && com.novarise.offgridstudio.engine.Values.parsePhone(phone) == null) ({ Text("A mobile number has 10 digits") }) else null)
                }
            }
            item(key = "cols-title") {
                Text("Show on the page", style = MaterialTheme.typography.titleSmall, color = Ink.soft, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 2.dp))
            }
            p.columns.forEach { c ->
                item(key = "col-${c.key}") {
                    val can = Publish.shareable(c)
                    val on = can && c.key in keys
                    Row(Modifier.fillMaxWidth().pressable({ if (can) keys = if (on) keys - c.key else keys + c.key }).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, { if (can) keys = if (it) keys + c.key else keys - c.key }, enabled = can,
                            colors = CheckboxDefaults.colors(checkedColor = Ink.brand))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.bodyLarge, color = if (can) Ink.ink else Ink.faint)
                            when {
                                !can -> Text("Photos stay on this phone", style = MaterialTheme.typography.bodySmall, color = Ink.faint)
                                c.type == FieldType.PHONE -> Text("Customers' numbers. Tick only if they agreed to be shown.", style = MaterialTheme.typography.bodySmall, color = Ink.amber)
                            }
                        }
                    }
                }
            }
            item(key = "result") {
                val pg = page
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        keys.isEmpty() -> Text("Tick at least one column to make the page.", style = MaterialTheme.typography.bodyMedium, color = Ink.red)
                        pg == null -> CircularProgressIndicator(Modifier.size(28.dp), color = Ink.brand, strokeWidth = 3.dp)
                        else -> {
                            qr?.let {
                                Card(Modifier.padding(bottom = 10.dp), color = androidx.compose.ui.graphics.Color.White) {
                                    Image(it, tr("QR code of the page"), Modifier.size(232.dp), filterQuality = FilterQuality.None)
                                }
                                Text("Scan with any phone camera to open the page", style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                            } ?: Text("Too many entries for a QR code. Share the link instead.", style = MaterialTheme.typography.bodySmall, color = Ink.soft)
                            Spacer(Modifier.height(8.dp))
                            Text(digits(tr(if (pg.shown == 1) "1 entry on the page" else "{} entries on the page").replace("{}", pg.shown.toString())),
                                style = MaterialTheme.typography.titleSmall, color = Ink.ink)
                            if (pg.left > 0) Text(digits(tr("The newest are shown. {} older entries stay on the phone.").replace("{}", pg.left.toString())),
                                style = MaterialTheme.typography.bodySmall, color = Ink.amber)
                            Text("After you add or change entries, share again: the link carries the page as it is now.",
                                style = MaterialTheme.typography.bodySmall, color = Ink.soft, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        val pg = page
        val ready = pg != null && keys.isNotEmpty()
        Column(Modifier.align(Alignment.BottomCenter).imePadding().fillMaxWidth().background(Ink.paper).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Share link", { pg?.let { share(it.link) } }, Modifier.fillMaxWidth(), enabled = ready, icon = Icons.Rounded.Share, color = Ink.brand)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("Copy link", {
                    pg?.let {
                        keep()
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(tr(p.name), it.link))
                        notify.show("Link copied")
                    }
                }, Modifier.weight(1f), icon = Icons.Rounded.ContentCopy)
                GhostButton("Open page", {
                    pg?.let {
                        keep()
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.link))) }
                            .onFailure { notify.show("No browser on this phone. Share the link instead.") }
                    }
                }, Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.OpenInNew)
            }
        }
    }
}

/** A QR code drawn one pixel a module; the Image scales it up without blurring. */
private fun qrImage(text: String): ImageBitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8"))
    val w = m.width; val h = m.height
    val px = IntArray(w * h) { i -> if (m[i % w, i / w]) 0xFF1F2A24.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}
