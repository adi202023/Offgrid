package com.novarise.offgridstudio.platform

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.novarise.offgridstudio.engine.OcrWord
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.sqrt

/**
 * The speech and reading models that ship inside the APK (assets/models, assets/tessdata), so English, Hindi and
 * Kannada work the moment the app is installed, with no download and no internet:
 *  - hearing: Shruti (Udgam Labs, Apache-2.0) through sherpa-onnx; each model hears its language, English and the two mixed
 *  - speaking: Meta MMS voices (CC-BY-NC-4.0) through sherpa-onnx
 *  - Kannada text: Tesseract (Apache-2.0), because ML Kit has no Kannada
 * The phone's own engines are still used first when they cover the language; these are what makes it work when they don't.
 */
object Bundled {
    private const val TAG = "OffgridBundled"
    lateinit var app: Context
        private set

    fun init(context: Context) { app = context.applicationContext }

    /** Languages the APK can hear and speak by itself. */
    val LANGUAGES = listOf("en-IN", "hi-IN", "kn-IN")

    // ---- hearing ----

    /** Hindi's model also hears English (and the two mixed), so English uses it too. */
    private fun asrFolder(language: String) = if (language.startsWith("kn")) "models/asr/kn" else "models/asr/hi"

    private var recognizer: OfflineRecognizer? = null
    private var recognizerFolder: String? = null

    /** One model in memory at a time (each takes ~300 MB while it works); loading takes a second, so it's kept until the language changes. */
    @Synchronized
    fun recognizer(language: String): OfflineRecognizer {
        val dir = asrFolder(language)
        recognizer?.let { if (recognizerFolder == dir) return it }
        recognizer?.release(); recognizer = null
        val t = System.currentTimeMillis()
        val r = OfflineRecognizer(
            app.assets,
            OfflineRecognizerConfig(
                modelConfig = OfflineModelConfig(
                    moonshine = OfflineMoonshineModelConfig(
                        preprocessor = "models/asr/preprocess.onnx", // identical for Hindi and Kannada, so shipped once
                        encoder = "$dir/encode.onnx",
                        uncachedDecoder = "$dir/uncached_decode.onnx",
                        cachedDecoder = "$dir/cached_decode.onnx",
                    ),
                    tokens = "$dir/tokens.txt",
                    numThreads = threads(),
                ),
            ),
        )
        Log.i(TAG, "loaded $dir in ${System.currentTimeMillis() - t} ms")
        recognizer = r; recognizerFolder = dir
        return r
    }

    /** Words in 16 kHz mono audio. */
    fun transcribe(language: String, samples: FloatArray): String {
        val r = recognizer(language)
        val s = r.createStream()
        return try {
            s.acceptWaveform(samples, 16000)
            r.decode(s)
            r.getResult(s).text.trim()
        } finally { s.release() }
    }

    private fun threads() = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

    // ---- speaking ----

    private fun ttsFolder(lang: String) = when {
        lang.startsWith("kn") -> "models/tts/kan"
        lang.startsWith("hi") -> "models/tts/hin"
        else -> "models/tts/eng"
    }

    private var tts: OfflineTts? = null
    private var ttsDir: String? = null

    @Synchronized
    fun voice(lang: String): OfflineTts {
        val dir = ttsFolder(lang)
        tts?.let { if (ttsDir == dir) return it }
        tts?.release(); tts = null
        val v = OfflineTts(
            app.assets,
            OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(model = "$dir/model.onnx", tokens = "$dir/tokens.txt"),
                    numThreads = threads(),
                ),
                maxNumSentences = 1,
            ),
        )
        tts = v; ttsDir = dir
        return v
    }

    // ---- Kannada text ----

    private var tess: com.googlecode.tesseract.android.TessBaseAPI? = null

    @Synchronized
    private fun tesseract(): com.googlecode.tesseract.android.TessBaseAPI? {
        tess?.let { return it }
        return runCatching {
            // Tesseract reads its model from a file: copy it out of the APK once.
            val root = File(app.noBackupFilesDir, "ocr")
            val data = File(root, "tessdata/kan.traineddata")
            if (!data.exists() || data.length() == 0L) {
                data.parentFile?.mkdirs()
                app.assets.open("tessdata/kan.traineddata").use { i -> data.outputStream().use { i.copyTo(it) } }
            }
            com.googlecode.tesseract.android.TessBaseAPI().also {
                check(it.init(root.absolutePath, "kan")) { "tesseract init failed" }
                tess = it
            }
        }.onFailure { Log.w(TAG, "Kannada reader unavailable", it) }.getOrNull()
    }

    /** Kannada words on a page, in the same coordinates ML Kit uses for [image]. */
    @Synchronized
    fun readKannada(image: InputImage): List<OcrWord> {
        val api = tesseract() ?: return emptyList()
        val upright = uprightBitmap(image) ?: return emptyList()
        // Tesseract is slow on full camera frames; it reads a register line just as well at 1800 px.
        val k = minOf(1f, 1800f / max(upright.width, upright.height))
        val bmp = if (k < 1f) Bitmap.createScaledBitmap(upright, (upright.width * k).toInt(), (upright.height * k).toInt(), true) else upright
        val t = System.currentTimeMillis()
        api.setImage(bmp)
        api.getUTF8Text()
        val out = mutableListOf<OcrWord>()
        val level = com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_WORD
        api.resultIterator?.let { it ->
            it.begin()
            do {
                val text = it.getUTF8Text(level)?.trim().orEmpty()
                val r = it.getBoundingRect(level)
                if (text.isNotEmpty() && r != null)
                    out += OcrWord(text, r.left / k, r.top / k, r.right / k, r.bottom / k, it.confidence(level) / 100f)
            } while (it.next(level))
            it.delete()
        }
        api.clear()
        Log.i(TAG, "Kannada read: ${out.size} words in ${System.currentTimeMillis() - t} ms")
        return out
    }

    /** The picture ML Kit was given, the right way up. */
    private fun uprightBitmap(image: InputImage): Bitmap? = runCatching {
        val raw: Bitmap = image.bitmapInternal ?: image.mediaImage?.let { m ->
            if (m.format != ImageFormat.YUV_420_888 && m.format != ImageFormat.JPEG) return@let null
            if (m.format == ImageFormat.JPEG) {
                val b = m.planes[0].buffer; val bytes = ByteArray(b.remaining()); b.get(bytes)
                return@let BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
            val nv21 = yuvToNv21(m)
            val out = ByteArrayOutputStream()
            YuvImage(nv21, ImageFormat.NV21, m.width, m.height, null).compressToJpeg(Rect(0, 0, m.width, m.height), 92, out)
            BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
        } ?: return null
        // a bitmap input is already upright to ML Kit; camera frames carry their rotation
        if (image.bitmapInternal != null || image.rotationDegrees == 0) raw
        else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(image.rotationDegrees.toFloat()) }, true)
    }.getOrNull()

    private fun yuvToNv21(m: android.media.Image): ByteArray {
        val w = m.width; val h = m.height
        val out = ByteArray(w * h * 3 / 2)
        val y = m.planes[0]; val u = m.planes[1]; val v = m.planes[2]
        var p = 0
        for (row in 0 until h) {
            val base = row * y.rowStride
            for (col in 0 until w) out[p++] = y.buffer.get(base + col * y.pixelStride)
        }
        for (row in 0 until h / 2) for (col in 0 until w / 2) {
            out[p++] = v.buffer.get(row * v.rowStride + col * v.pixelStride)
            out[p++] = u.buffer.get(row * u.rowStride + col * u.pixelStride)
        }
        return out
    }
}

/**
 * Listens through the microphone and hears with the bundled model. The model hears a whole utterance at once, so this
 * finds where speech starts and ends itself, shows what it has so far every couple of seconds, and hears the whole
 * thing once the person stops.
 */
class BundledListener(
    private val language: String,
    /** Debug builds: raw 16 kHz mono 16-bit audio to hear instead of the microphone. */
    private val source: ParcelFileDescriptor?,
    private val onLevel: (Float) -> Unit,
    private val onVoiced: () -> Unit,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val stopNow = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)
    private val decoder = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)

    fun start() { Thread(::run, "offgrid-listen").start() }
    /** Stop listening and hear what was said. */
    fun stop() = stopNow.set(true)
    /** Stop listening and drop it. */
    fun cancel() { cancelled.set(true); stopNow.set(true) }

    @SuppressLint("MissingPermission")
    private fun run() {
        val rate = 16000
        val chunk = rate / 10 // 100 ms
        // load the model while the microphone opens: the first time takes a second or two
        decoder.execute { runCatching { Bundled.recognizer(language) }.onFailure { Log.e("OffgridSpeech", "model load", it) } }
        var rec: AudioRecord? = null
        val file = source?.let { FileInputStream(it.fileDescriptor) }
        if (file == null) {
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            rec = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, chunk * 4))
            }.getOrNull()
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                rec?.release()
                post { onError(if (rec == null) "Allow the microphone for Offgrid Studio." else "The microphone is busy. Close other apps using it and try again.") }
                return
            }
            rec.startRecording()
        }
        Log.i("OffgridSpeech", "listening in $language with the bundled model${if (file != null) " (from a recording)" else ""}")

        val audio = FloatArrayBuilder()
        val buf = ShortArray(chunk)
        val bytes = ByteArray(chunk * 2)
        var noise = 0.004f
        var voiced = false
        var firstVoice = -1          // sample where speech began
        var quietFor = 0             // ms of quiet since the last speech
        var sinceShown = 0           // ms of audio since the last partial
        var heardMs = 0
        try {
            while (!stopNow.get()) {
                val n = if (file != null) {
                    val got = file.read(bytes)
                    if (got <= 0) break
                    for (i in 0 until got / 2) buf[i] = ((bytes[2 * i].toInt() and 0xFF) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
                    Thread.sleep(100)  // as fast as someone talking
                    got / 2
                } else rec!!.read(buf, 0, chunk)
                if (n <= 0) continue
                var sum = 0.0
                for (i in 0 until n) { val f = buf[i] / 32768f; audio.add(f); sum += f * f }
                val rms = sqrt(sum / n).toFloat()
                heardMs += 100
                // a quiet room sets the bar; speech is well above it
                val loud = rms > max(noise * 3.2f, 0.012f)
                if (!loud) noise = noise * 0.95f + rms * 0.05f
                val level = ((20 * kotlin.math.log10(max(rms, 1e-5f)) + 55f) / 40f).coerceIn(0f, 1f)
                post { onLevel(level) }
                if (loud) {
                    if (!voiced) { voiced = true; firstVoice = max(0, audio.size - n - rate / 3); post { onVoiced() } }
                    quietFor = 0
                } else if (voiced) quietFor += 100
                if (voiced) sinceShown += 100
                // what it has so far, while the person is still talking
                if (voiced && sinceShown >= 1800 && busy.compareAndSet(false, true)) {
                    sinceShown = 0
                    val so = audio.copy(firstVoice)
                    decoder.execute {
                        try { val t = Bundled.transcribe(language, so); if (t.isNotBlank() && !stopNow.get()) post { onPartial(t) } }
                        catch (e: Throwable) { Log.w("OffgridSpeech", "partial", e) }
                        finally { busy.set(false) }
                    }
                }
                if (voiced && quietFor >= 2000) break          // finished talking
                if (!voiced && heardMs >= 8000) break           // never started
                if (heardMs >= 45_000) break                    // long enough
            }
        } finally {
            rec?.runCatching { stop() }; rec?.release()
            file?.close()
        }
        post { onLevel(0f) }
        if (cancelled.get()) { decoder.shutdown(); return }
        if (!voiced) { decoder.shutdown(); post { onFinal("") }; return }
        // drop the quiet tail, keep a little of it
        val end = max(firstVoice + rate / 2, audio.size - (quietFor - 400).coerceAtLeast(0) * rate / 1000)
        val all = audio.copy(firstVoice, end)
        decoder.execute {
            val t = System.currentTimeMillis()
            val text = runCatching { Bundled.transcribe(language, all) }.onFailure { Log.e("OffgridSpeech", "decode", it) }.getOrNull()
            Log.i("OffgridSpeech", "bundled model heard ${all.size / rate.toFloat()} s in ${System.currentTimeMillis() - t} ms")
            if (!cancelled.get()) post { if (text == null) onError("Speech stopped. Try again or type the request.") else onFinal(text) }
        }
        decoder.shutdown()
    }

    private fun post(f: () -> Unit) { main.post { if (!cancelled.get()) f() } }

    private class FloatArrayBuilder {
        private var a = FloatArray(16000 * 8)
        var size = 0; private set
        fun add(f: Float) { if (size == a.size) a = a.copyOf(a.size * 2); a[size++] = f }
        fun copy(from: Int = 0, to: Int = size): FloatArray = a.copyOfRange(from.coerceIn(0, size), to.coerceIn(0, size))
    }
}

/** Reads aloud with the bundled voice of a language, a sentence at a time so the first words come quickly. */
class BundledVoice {
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var generation = 0
    @Volatile private var track: AudioTrack? = null

    fun speak(lang: String, text: String) {
        val my = ++generation
        stopTrack()
        worker.execute {
            if (my != generation) return@execute
            runCatching {
                val tts = Bundled.voice(lang)
                val rate = tts.sampleRate()
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(max(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT), rate))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = t
                t.play()
                // MMS English knows lower-case letters only
                val said = if (lang.startsWith("en")) text.lowercase() else text
                tts.generateWithCallback(said, 0, 0.95f) { samples ->
                    if (my != generation) 0 else { t.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING); 1 }
                }
                if (my == generation) {
                    // let the end of the last sentence play out
                    Thread.sleep(300)
                }
            }.onFailure { Log.w("OffgridBundled", "speak", it) }
        }
    }

    fun stop() { generation++; stopTrack() }

    private fun stopTrack() {
        track?.let { runCatching { it.pause(); it.flush(); it.stop(); it.release() } }
        track = null
    }

    fun shutdown() { stop(); worker.shutdown() }
}
