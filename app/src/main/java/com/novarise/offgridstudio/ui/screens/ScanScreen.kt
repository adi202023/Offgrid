package com.novarise.offgridstudio.ui.screens

import com.novarise.offgridstudio.ui.back

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.novarise.offgridstudio.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import com.google.mlkit.vision.common.InputImage
import com.novarise.offgridstudio.LocalNotify
import com.novarise.offgridstudio.Session
import com.novarise.offgridstudio.engine.OcrWord
import com.novarise.offgridstudio.engine.RegisterReader
import com.novarise.offgridstudio.platform.Haptics
import com.novarise.offgridstudio.platform.OcrEngine
import com.novarise.offgridstudio.ui.components.OfflinePill
import com.novarise.offgridstudio.ui.components.PrimaryButton
import com.novarise.offgridstudio.ui.components.pressable
import com.novarise.offgridstudio.ui.theme.Ink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private data class Live(val words: List<OcrWord> = emptyList(), val imgW: Int = 1, val imgH: Int = 1, val hint: String = "Fit the page inside the frame")

@Composable
fun ScanScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val notify = LocalNotify.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

    val scope = rememberCoroutineScope()
    val pending by Session.pendingScan.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf(Live()) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(2400, 1800), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .build()
    }

    fun finish(words: List<OcrWord>) {
        val page = RegisterReader.read(words)
        if (page.isEmpty) {
            Haptics.error(ctx)
            notify.show(if (words.isEmpty()) "No writing found. Move closer and keep the page flat." else "I found writing but no table. Fit the whole page, with its column names, in the frame.")
            busy = false
            return
        }
        Haptics.success(ctx)
        Session.pendingScan.value = pending?.plus(page) ?: page
        busy = false
        nav.navigate("review") { popUpTo("scan") { inclusive = true } }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val words = runCatching { OcrEngine.readCarefully(InputImage.fromFilePath(ctx, uri)) }.getOrElse { emptyList() }
                finish(words)
            }
        }
    }

    com.novarise.offgridstudio.ui.components.DarkStatusBar()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraPreview(capture, onCamera = { camera = it }, onLive = { if (!busy) live = it })
            WordOverlay(live)
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("The camera is needed to read your register.", color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Allow camera", { ask.launch(Manifest.permission.CAMERA) }, color = Ink.brand)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Pick a photo instead", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, color = Color(0xFF2A3342))
            }
        }

        // top bar
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, com.novarise.offgridstudio.i18n.tr("Back"), tint = Color.White) }
            Column {
                Text("Scan your register", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(if ((pending?.pages ?: 0) > 0) "Page ${(pending?.pages ?: 0) + 1}, ${pending?.rows?.size} rows so far" else "Page 1",
                    color = Color(0xB3FFFFFF), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.weight(1f))
            if (camera?.cameraInfo?.hasFlashUnit() == true) {
                IconButton({ torch = !torch; camera?.cameraControl?.enableTorch(torch) }) {
                    Icon(if (torch) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, com.novarise.offgridstudio.i18n.tr("Torch"), tint = Color.White)
                }
            }
        }

        // live hint
        AnimatedContent(live.hint, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp), label = "hint",
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }) { h ->
            val warn = h.startsWith("Too") || h.startsWith("Glare") || h.startsWith("Too dark")
            val bg by animateColorAsState(if (warn) Color(0xE6B45309) else Color(0xCC0E131B), label = "hintbg")
            Text(h, color = Color.White, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 14.dp, vertical = 8.dp))
        }

        // bottom controls
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                .navigationBarsPadding().padding(horizontal = 28.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0x33FFFFFF)).pressable({ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }),
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PhotoLibrary, com.novarise.offgridstudio.i18n.tr("Pick a photo"), tint = Color.White) }
            Box(
                Modifier.size(78.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(7.dp).clip(CircleShape).background(Color.White)
                    .pressable({
                        if (busy || !granted) return@pressable
                        busy = true
                        Haptics.tick(ctx)
                        scope.launch {
                            val words = runCatching { takeAndRead(capture, ctx) }.getOrElse { emptyList() }
                            finish(words)
                        }
                    }),
            )
            OfflinePill(dark = true)
        }

        AnimatedVisibility(busy, enter = fadeIn(), exit = fadeOut()) { ReadingOverlay() }
    }
}

@OptIn(ExperimentalGetImage::class)
private suspend fun takeAndRead(capture: ImageCapture, ctx: android.content.Context): List<OcrWord> {
    val proxy: ImageProxy = suspendCancellableCoroutine { cont ->
        capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) = cont.resume(image)
            override fun onError(exception: ImageCaptureException) = cont.resumeWithException(exception)
        })
    }
    return try {
        val media = proxy.image ?: return emptyList()
        OcrEngine.readCarefully(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
    } finally { proxy.close() }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraPreview(capture: ImageCapture, onCamera: (Camera) -> Unit, onLive: (Live) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scope = remember { CoroutineScope(Dispatchers.Main) }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    AndroidView(factory = { c ->
        val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
        val future = ProcessCameraProvider.getInstance(c)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            var last = 0L
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { proxy ->
                val now = System.currentTimeMillis()
                val media = proxy.image
                if (media == null || now - last < 650) { proxy.close(); return@setAnalyzer }
                last = now
                val rot = proxy.imageInfo.rotationDegrees
                val plane = proxy.planes[0]
                val q = OcrEngine.quality(plane.buffer, proxy.width, proxy.height, plane.rowStride)
                val (w, h) = if (rot == 90 || rot == 270) proxy.height to proxy.width else proxy.width to proxy.height
                scope.launch {
                    val words = runCatching { withContext(Dispatchers.Default) { OcrEngine.readFast(InputImage.fromMediaImage(media, rot)) } }.getOrDefault(emptyList())
                    proxy.close()
                    val hint = when {
                        q.dark -> "Too dark — turn on the torch"
                        q.glare -> "Glare on the page — tilt it a little"
                        q.blurry && words.size < 6 -> "Too blurry — hold the phone still"
                        words.isEmpty() -> "Fit the page inside the frame"
                        words.size < 8 -> "Move a little closer"
                        else -> "Found ${words.size} words — tap to read the page"
                    }
                    onLive(Live(words, w, h, hint))
                }
            }
            runCatching {
                provider.unbindAll()
                val cam = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, capture)
                onCamera(cam)
            }
        }, ContextCompat.getMainExecutor(c))
        view
    }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun WordOverlay(live: Live) {
    val t = rememberInfiniteTransition(label = "corners")
    val pulse by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
    Canvas(Modifier.fillMaxSize()) {
        val scale = maxOf(size.width / live.imgW, size.height / live.imgH)
        val dx = (size.width - live.imgW * scale) / 2
        val dy = (size.height - live.imgH * scale) / 2
        live.words.forEach { w ->
            val tl = Offset(dx + w.left * scale, dy + w.top * scale)
            val sz = GSize((w.right - w.left) * scale, (w.bottom - w.top) * scale)
            val sure = w.confidence >= 0.55f
            drawRoundRect(if (sure) Color(0x332E6BFF) else Color(0x44F59E0B), tl, sz, CornerRadius(6f))
            drawRoundRect(if (sure) Color(0xCC7FA6FF) else Color(0xCCF59E0B), tl, sz, CornerRadius(6f), style = Stroke(2f))
        }
        // page frame corners
        val m = size.width * 0.07f
        val top = size.height * 0.17f; val bottom = size.height * 0.80f
        val len = size.width * 0.09f
        val c = Color.White.copy(alpha = pulse)
        val sw = 5.dp.toPx()
        listOf(Offset(m, top) to 1f, Offset(size.width - m, top) to -1f).forEach { (p, s) ->
            drawLine(c, p, Offset(p.x + len * s, p.y), sw, StrokeCap.Round); drawLine(c, p, Offset(p.x, p.y + len), sw, StrokeCap.Round)
        }
        listOf(Offset(m, bottom) to 1f, Offset(size.width - m, bottom) to -1f).forEach { (p, s) ->
            drawLine(c, p, Offset(p.x + len * s, p.y), sw, StrokeCap.Round); drawLine(c, p, Offset(p.x, p.y - len), sw, StrokeCap.Round)
        }
    }
}

@Composable
private fun ReadingOverlay() {
    val t = rememberInfiniteTransition(label = "read")
    val y by t.animateFloat(0.12f, 0.86f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "y")
    Box(Modifier.fillMaxSize().background(Color(0x99000000))) {
        Canvas(Modifier.fillMaxSize()) {
            val yy = size.height * y
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x553B82F6)), startY = yy - 160f, endY = yy), Offset(0f, yy - 160f), GSize(size.width, 160f))
            drawLine(Color(0xFF7FA6FF), Offset(size.width * 0.06f, yy), Offset(size.width * 0.94f, yy), 4f)
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Reading every row", color = Color.White, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text("Twice, with two reading models, on this phone", color = Color(0xB3FFFFFF), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(1.dp))
        }
    }
}
