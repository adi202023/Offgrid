package com.novarise.offgridstudio.platform

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.novarise.offgridstudio.engine.SoundDetector
import com.novarise.offgridstudio.engine.SoundPrint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Reads text aloud. The phone's own voice when it has one for the app's language that works offline;
 * otherwise the voice bundled in the APK ([BundledVoice]), so Hindi and Kannada are never read in an English voice.
 */
class Speaker(context: Context) {
    private var ready = false
    private val tts = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) pickVoice()
    }
    private val bundled = BundledVoice()
    /** The phone has no offline voice for the current language. */
    private var useBundled = false

    private var voiceFor: com.novarise.offgridstudio.i18n.Lang? = null

    /** An offline phone voice in the app's language, Indian if there is one; else the bundled voice. */
    private fun pickVoice() {
        val lang = com.novarise.offgridstudio.i18n.I18n.lang
        val offline = runCatching { tts.voices?.filter { !it.isNetworkConnectionRequired && it.locale.language == lang.tag && "notInstalled" !in it.features } }.getOrNull().orEmpty()
        val v = offline.firstOrNull { it.locale.country == "IN" } ?: offline.firstOrNull()
        useBundled = v == null
        if (v != null) tts.voice = v
        tts.setSpeechRate(0.92f)
        voiceFor = lang
        android.util.Log.i("OffgridBundled", "read-aloud in ${lang.tag}: ${v?.name ?: "bundled voice"}")
    }

    fun speak(text: String): Boolean {
        val lang = com.novarise.offgridstudio.i18n.I18n.lang
        if (ready && voiceFor != lang) pickVoice()
        if (!ready || useBundled) {
            if (ready) tts.stop()
            bundled.speak(lang.tag, text)
            return true
        }
        bundled.stop()
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "offgrid-" + System.nanoTime())
        return true
    }

    fun stop() { if (ready) tts.stop(); bundled.stop() }
    fun shutdown() { tts.shutdown(); bundled.shutdown() }
}

/** Tags tapped on the back of the phone, as hex ids. Fed by MainActivity's NFC reader mode. */
object NfcBus {
    val tags = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val enabled = MutableStateFlow<Boolean?>(null) // null: phone has no NFC
}

object Haptics {
    private fun vibrator(c: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= 31) (c.getSystemService(VibratorManager::class.java)).defaultVibrator
        else @Suppress("DEPRECATION") c.getSystemService(Vibrator::class.java)

    fun tick(c: Context) = runCatching { vibrator(c).vibrate(VibrationEffect.createOneShot(18, 120)) }
    fun success(c: Context) = runCatching { vibrator(c).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 30, 70, 45), intArrayOf(0, 160, 0, 220), -1)) }
    fun alert(c: Context) = runCatching { vibrator(c).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1)) }
    fun error(c: Context) = runCatching { vibrator(c).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 60, 60), -1)) }
}

/** Fingerprint (or the phone's screen lock as a fallback) through the system prompt. */
object Fingerprint {
    private fun authenticators() =
        if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK

    /** Null when ready; otherwise why the lock can't be used. */
    fun problem(c: Context): String? = when (BiometricManager.from(c).canAuthenticate(authenticators())) {
        BiometricManager.BIOMETRIC_SUCCESS -> null
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "Add a fingerprint in the phone's Settings first."
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE, BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "This phone's fingerprint sensor isn't available."
        else -> "The fingerprint lock isn't available on this phone right now."
    }

    fun ask(activity: FragmentActivity, title: String, subtitle: String, onResult: (ok: Boolean, message: String?) -> Unit) {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true, null)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false, errString.toString())
            override fun onAuthenticationFailed() {}
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(com.novarise.offgridstudio.i18n.tr(title))
            .setSubtitle(com.novarise.offgridstudio.i18n.tr(subtitle))
            .setAllowedAuthenticators(authenticators())
            .apply { if (Build.VERSION.SDK_INT < 30) setNegativeButtonText(com.novarise.offgridstudio.i18n.tr("Cancel")) }
            .build()
        prompt.authenticate(info)
    }
}

/**
 * Microphone access for "teach by example": records short examples and, while an app is open,
 * listens for the taught sounds. Audio stays in memory; only fingerprints are saved.
 */
class SoundListener {
    val level = MutableStateFlow(0f)
    val heard = MutableSharedFlow<Pair<String, Float>>(extraBufferCapacity = 4)

    private fun newRecord(): AudioRecord {
        val min = AudioRecord.getMinBufferSize(SoundPrint.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        @SuppressLint("MissingPermission") // callers check RECORD_AUDIO first
        val r = AudioRecord(MediaRecorder.AudioSource.MIC, SoundPrint.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 4096) * 2)
        return r
    }

    /** A recorded example: its fingerprint and how clearly it stood out from the room. */
    data class Example(val features: FloatArray, val clarity: Float) {
        /** The sound must be about 3x (10 dB) louder than the room to be learned. */
        val clear get() = clarity >= 3f
    }

    /** Records [seconds] of sound and fingerprints its loudest part against the room's background. */
    suspend fun recordExample(seconds: Double = 2.0): Example = withContext(Dispatchers.Default) {
        val total = (SoundPrint.SAMPLE_RATE * seconds).toInt()
        val pcm = FloatArray(total)
        val buf = ShortArray(1024)
        val rec = newRecord()
        check(rec.state == AudioRecord.STATE_INITIALIZED) { "Microphone unavailable" }
        rec.startRecording()
        var n = 0
        try {
            while (n < total && coroutineContext.isActive) {
                val got = rec.read(buf, 0, minOf(buf.size, total - n))
                if (got <= 0) break
                for (i in 0 until got) pcm[n + i] = buf[i] / 32768f
                level.value = (SoundPrint.rms(pcm, n, n + got) * 8f).coerceIn(0f, 1f)
                n += got
            }
        } finally { rec.stop(); rec.release(); level.value = 0f }
        val clip = pcm.copyOf(n)
        Example(SoundPrint.features(SoundPrint.loudestSegment(clip), SoundPrint.background(clip)), SoundPrint.clarity(clip))
    }

    data class Target(val id: String, val examples: List<FloatArray>, val threshold: Float)

    /** Listens until cancelled; emits (trigger id, closeness) when a taught sound is heard. */
    suspend fun listen(targets: List<Target>) = withContext(Dispatchers.Default) {
        if (targets.isEmpty()) return@withContext
        val rec = newRecord()
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return@withContext }
        val buf = ShortArray(512)
        val detector = SoundDetector()
        rec.startRecording()
        try {
            while (coroutineContext.isActive) {
                val got = rec.read(buf, 0, buf.size)
                if (got <= 0) continue
                val frame = FloatArray(got) { buf[it] / 32768f }
                level.value = (SoundPrint.rms(frame) * 8f).coerceIn(0f, 1f)
                val h = detector.feed(frame) ?: continue
                val best = targets.map { it to SoundPrint.match(h.features, it.examples) }.maxBy { it.second }
                if (best.second >= best.first.threshold) {
                    heard.tryEmit(best.first.id to best.second)
                    detector.rest(2.5)
                }
            }
        } finally { rec.stop(); rec.release(); level.value = 0f }
    }
}

val SoundListener.levelFlow: StateFlow<Float> get() = level
val SoundListener.heardFlow: SharedFlow<Pair<String, Float>> get() = heard
