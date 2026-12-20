package com.novarise.offgridstudio.platform

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SpeechState(
    val listening: Boolean = false,
    val partial: String = "",
    val final: String? = null,
    /** Every way the recogniser heard the sentence, best guess first. */
    val alternatives: List<String> = emptyList(),
    val level: Float = 0f,
    val error: String? = null,
    val onDevice: Boolean = false,
    /** Heard in one unbroken session (pauses included): nothing more to listen for. */
    val continuous: Boolean = false,
    /** What was heard before a pause, while it listens for the rest ("Build me an app" … "for my bakery"). */
    val carried: String = "",
    /** Goes up with every finished hearing, so the same words twice still count as a new answer. */
    val turn: Int = 0,
    /** The microphone has picked up a voice since listening began (before any words are made out). */
    val voiced: Boolean = false,
)

/**
 * Speech to text on the phone. Uses the phone's own on-device recogniser when it holds the language's pack;
 * otherwise the model bundled in the APK ([Bundled]), so English, Hindi and Kannada are heard offline from install.
 */
class Speech(private val context: Context) {
    private val _state = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = _state.asStateFlow()
    private var recognizer: SpeechRecognizer? = null
    private var triedFallback = false
    private var lang = "en-IN"
    /** The language asked for; [lang] may be a stand-in pack of the same language (en-GB for en-IN). */
    private var wanted = "en-IN"
    private var carry = ""
    /** Words and phrases to expect; the on-device recogniser leans towards them (Android 13+). */
    var hints: List<String> = emptyList()
    private var turns = 0
    /** Hearing with the model inside the APK instead of the phone's recogniser. */
    private var useBundled = false
    private var bundled: BundledListener? = null
    /** Debug builds only: recorded audio to hear instead of the microphone, so tests make no sound. */
    var audioSource: android.os.ParcelFileDescriptor? = null
    /** The microphone held open across pauses (Android 13+, on-device recogniser), and the feed of the current hearing. */
    private var tap: MicTap? = null
    private var liveRead: android.os.ParcelFileDescriptor? = null
    /** When the last hearing heard the voice stop: the next hearing starts from here, so nothing said in between is lost. */
    private var endAt = 0L
    private var beganAt = 0L
    private var tapGen = 0
    private var lastWordsAt = 0L
    private var watchGen = 0
    /** Sentences already finished in this unbroken session; the recogniser starts each new one afresh. */
    private var segs = ""
    private var segmented = false

    // One request is one listening session. The phone's recogniser stops at every short pause; inside a session it is
    // started again at once, out of sight, and the words are joined, so a breath never ends or restarts the request.
    private var session = false
    private var ending = false
    private var sessionAt = 0L
    private var lastHeardAt = 0L
    private var restartPending = false
    private fun openSession() { session = true; ending = false; sessionAt = System.currentTimeMillis(); lastHeardAt = sessionAt }

    /** Listens on after a pause within the session; false when the session is over. */
    private fun keepGoing(heard: String): Boolean {
        if (!session || ending || useBundled || audioSource != null) return false
        val now = System.currentTimeMillis()
        if (now - sessionAt > 90_000) return false
        // a pause of up to 4 seconds is thinking; longer, with words already said, is the end
        if (heard.isNotBlank() && now - lastHeardAt > 4000) return false
        if (heard.isBlank() && now - sessionAt > 10_000) return false
        carry = heard
        restartPending = true
        recognizer?.destroy(); recognizer = null
        main.postDelayed({ if (restartPending && session && !ending) { restartPending = false; begin(preferOnDevice = true, quiet = true) } }, 60)
        return true
    }

    /** Ends a held-open session: closing the audio lets the recogniser give what it has left, then stop. */
    private fun endLive() {
        tap?.endSink()
        val g = watchGen
        main.postDelayed({ if (g == watchGen && _state.value.listening) recognizer?.stopListening() }, 1500)
    }

    /** With the mic held open the recogniser never hears an end; words that stop changing for a while are the end. */
    private fun watch() {
        val g = ++watchGen
        fun tick() {
            if (g != watchGen || liveRead == null || !_state.value.listening) return
            val now = System.currentTimeMillis()
            val words = _state.value.partial.removePrefix(carry).isNotBlank()
            if ((words && now - lastWordsAt > 3000) || (!words && now - beganAt > 9000)) { if (segmented) endLive() else recognizer?.stopListening(); return }
            main.postDelayed({ tick() }, 300)
        }
        main.postDelayed({ tick() }, 300)
    }
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun liveSource(): android.os.ParcelFileDescriptor? {
        if (Build.VERSION.SDK_INT < 33 || audioSource != null) return null
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val t = tap ?: MicTap { l -> main.post { if (_state.value.listening) _state.value = _state.value.copy(level = l, voiced = _state.value.voiced || l > 0.55f) } }
            .takeIf { it.start() } ?: return null
        tap = t
        return t.source(if (carry.isNotBlank()) endAt else 0L)
    }

    private fun releaseTap() { tap?.release(); tap = null; runCatching { liveRead?.close() }; liveRead = null }

    /** The request is finished unless a new hearing starts soon (the screen may listen on for the rest). */
    private fun releaseTapSoon() { val g = ++tapGen; main.postDelayed({ if (g == tapGen) releaseTap() }, 1500) }

    private fun join(a: String, b: String) = listOf(a, b).filter { it.isNotBlank() }.joinToString(" ").trim()

    /** Always: the APK carries its own models. */
    val available get() = true

    fun start(language: String) {
        lang = language
        wanted = language
        triedFallback = false
        carry = ""
        openSession()
        useBundled = false
        bundled?.cancel(); bundled = null
        if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            // no recogniser on the phone that works offline: hear with the bundled model
            useBundled = true
            beginBundled()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            // Ask the phone which offline packs it already holds. If the exact one (say en-IN) is missing
            // but another of the same language is there (en-US), use that one instead of failing.
            _state.value = SpeechState(listening = true, onDevice = true)
            val probe = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            var done = false
            val go = { installed: List<String> ->
                main.post {
                    if (!done) {
                        done = true
                        probe.destroy()
                        if (installed.isNotEmpty() && !covers(installed, language)) {
                            // the phone has no pack for this language (Kannada on most phones): the APK's own model hears it
                            useBundled = true
                            beginBundled()
                        } else {
                            lang = pickInstalled(language, installed)
                            begin(preferOnDevice = true)
                        }
                    }
                }
                Unit
            }
            probe.checkRecognitionSupport(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, language),
                context.mainExecutor,
                object : android.speech.RecognitionSupportCallback {
                    override fun onSupportResult(s: android.speech.RecognitionSupport) { go(s.installedOnDeviceLanguages) }
                    override fun onError(error: Int) { go(emptyList()) }
                })
            main.postDelayed({ go(emptyList()) }, 1500)
            return
        }
        begin(preferOnDevice = true)
    }

    /** The requested language if its pack is on the phone, else an installed pack of the same language, else the request. */
    private fun pickInstalled(wanted: String, installed: List<String>): String {
        if (installed.any { it.equals(wanted, true) }) return wanted
        val base = wanted.substringBefore('-')
        return installed.firstOrNull { it.substringBefore('-').equals(base, true) } ?: wanted
    }

    private fun beginBundled() {
        recognizer?.destroy(); recognizer = null
        bundled?.cancel()
        val src = audioSource
        audioSource = null
        val heard = carry
        _state.value = SpeechState(listening = true, onDevice = true, carried = carry, partial = carry, turn = turns)
        bundled = BundledListener(
            language = lang, source = src,
            onLevel = { l -> _state.value = _state.value.copy(level = l, voiced = _state.value.voiced || l > 0.55f) },
            onVoiced = { _state.value = _state.value.copy(voiced = true) },
            onPartial = { t -> if (_state.value.listening) _state.value = _state.value.copy(partial = join(heard, t)) },
            onFinal = { t ->
                bundled = null
                val all = listOf(join(heard, t)).filter { it.isNotBlank() }
                finish(all.firstOrNull().orEmpty(), all)
            },
            onError = { msg -> bundled = null; _state.value = _state.value.copy(listening = false, level = 0f, error = msg) },
        ).also { it.start() }
    }

    private fun begin(preferOnDevice: Boolean, quiet: Boolean = false) {
        recognizer?.destroy()
        val onDevice = preferOnDevice && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        val r = when {
            onDevice -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)
            else -> { _state.value = SpeechState(error = "This phone has no speech recogniser. Type the request instead."); return }
        }
        recognizer = r
        tapGen++
        runCatching { liveRead?.close() }
        // the phone's own microphone path hears most clearly: its noise handling is tuned for its recogniser
        val live: android.os.ParcelFileDescriptor? = null
        liveRead = live
        beganAt = System.currentTimeMillis()
        segs = ""
        segmented = live != null
        r.setRecognitionListener(listener(onDevice))
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // On the phone first; the system recogniser may go online for a language with no offline pack (Kannada on many phones).
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            // Give people time to think between words; many recognisers honour these, the rest ignore them.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
            if (Build.VERSION.SDK_INT >= 33 && hints.isNotEmpty()) putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(hints.take(80)))
            if (Build.VERSION.SDK_INT >= 33) (audioSource ?: live)?.let { src ->
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, src)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
                // One session across pauses: the recogniser hands over each sentence and keeps listening until the audio ends.
                if (live != null) putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
                if (!onDevice && live == null) audioSource = null   // kept for the fallback when the phone has no pack
            }
        }
        android.util.Log.i("OffgridSpeech", "listening in $lang, on device: $onDevice, live: ${live != null}, carry: \"$carry\"")
        // a silent restart keeps the screen as it was: same words, still listening, nothing flickers
        _state.value = if (quiet) _state.value.copy(listening = true, onDevice = onDevice, partial = carry, error = null)
            else SpeechState(listening = true, onDevice = onDevice, carried = carry, partial = carry, turn = turns)
        r.startListening(intent)
        lastWordsAt = System.currentTimeMillis()
        if (live != null) watch()
    }

    /**
     * People pause after "make me an app" before saying what it is for, and the recogniser takes the pause as the end.
     * This listens again and joins the two parts into one request.
     */
    fun continueAfter(heard: String) {
        carry = heard
        openSession()
        triedFallback = false
        // Show that it is still listening at once, but give the microphone a moment to be released and reopened.
        _state.value = SpeechState(listening = true, onDevice = _state.value.onDevice, carried = carry, partial = carry, turn = turns)
        recognizer?.destroy(); recognizer = null
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (carry.isNotBlank()) { if (useBundled) beginBundled() else begin(preferOnDevice = true) }
        }, 60)
    }

    fun stop() {
        ending = true
        // tapped between two hearings: what was said so far is the request
        if (restartPending || recognizer == null && !useBundled) {
            restartPending = false
            if (carry.isNotBlank()) { finish(carry, listOf(carry), continuous = true); return }
            // nothing said and nothing listening: just stop, never leave the mic showing as on
            if (restartPending.not() && recognizer == null && bundled == null) { session = false; _state.value = _state.value.copy(listening = false, level = 0f); return }
        }
        if (segmented && liveRead != null) endLive() else recognizer?.stopListening()
        bundled?.stop()
    }

    fun cancel() {
        session = false; restartPending = false
        recognizer?.cancel()
        releaseTap()
        bundled?.cancel(); bundled = null
        _state.value = _state.value.copy(listening = false, level = 0f)
    }

    fun reset() { carry = ""; session = false; restartPending = false; _state.value = SpeechState(turn = turns) }

    fun destroy() { session = false; restartPending = false; releaseTap(); recognizer?.destroy(); recognizer = null; bundled?.cancel(); bundled = null }

    /** Asks the system to fetch the offline pack for the language (Android 13+). The system does the download. */
    fun downloadOfflinePack(language: String): Boolean = downloadOfflinePacks(listOf(language))

    /**
     * Asks the system to fetch each pack. The recogniser is kept for a while: destroying it at once
     * drops the request before it reaches the system.
     */
    fun downloadOfflinePacks(languages: List<String>): Boolean {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context) || languages.isEmpty()) return false
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        languages.forEach { l ->
            android.util.Log.i("OffgridSpeech", "asking the phone to download $l")
            r.triggerModelDownload(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, l))
        }
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ r.destroy() }, 20_000)
        return true
    }

    private fun fetchOnce(language: String) {
        if (!fetched.add(language)) return
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { downloadOfflinePacks(listOf(language)) } }, 800)
    }

    companion object {
        /** Packs already asked for while the app runs: the phone is asked once, not at every tap of the mic. */
        private val fetched = mutableSetOf<String>()
        val LANGUAGES = listOf("en-IN", "hi-IN", "kn-IN")

        /**
         * Which of English, Hindi and Kannada the phone can recognise offline now ([installed]), and which it
         * could download ([supported]). Calls back on the main thread; empty lists if the phone can't say.
         */
        fun packs(context: Context, done: (installed: List<String>, supported: List<String>) -> Unit) {
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            // English, Hindi and Kannada are always on the phone: their models ship inside the APK.
            if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) { main.post { done(Bundled.LANGUAGES, Bundled.LANGUAGES) }; return }
            main.post {
                val probe = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                var answered = false
                fun answer(i: List<String>, s: List<String>) {
                    if (answered) return
                    answered = true
                    probe.destroy()
                    android.util.Log.i("OffgridSpeech", "installed: $i supported: ${s.filter { it.substringBefore('-') in setOf("en", "hi", "kn") }} (+ bundled ${Bundled.LANGUAGES})")
                    done((i + Bundled.LANGUAGES).distinct(), (s + Bundled.LANGUAGES).distinct())
                }
                probe.checkRecognitionSupport(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN"),
                    context.mainExecutor,
                    object : android.speech.RecognitionSupportCallback {
                        override fun onSupportResult(r: android.speech.RecognitionSupport) =
                            main.post { answer(r.installedOnDeviceLanguages + r.pendingOnDeviceLanguages.map { "$it…" }, r.supportedOnDeviceLanguages + r.onlineLanguages) }.let { }
                        override fun onError(error: Int) = main.post { answer(emptyList(), emptyList()) }.let { }
                    })
                main.postDelayed({ answer(emptyList(), emptyList()) }, 3000)
            }
        }

        /** True if [installed] holds a pack for the language of [tag] ("hi-IN" is covered by "hi-IN" or "hi"). */
        fun covers(installed: List<String>, tag: String): Boolean =
            installed.any { it.equals(tag, true) || it.substringBefore('-').equals(tag.substringBefore('-'), true) && !it.endsWith("…") }
    }

    private fun finish(text: String, all: List<String>, continuous: Boolean = false) {
        android.util.Log.i("OffgridSpeech", "heard in $lang: \"$text\" alternatives: $all")
        // Heard with a stand-in pack or the bundled model: that is enough. Never ask the phone to fetch a pack
        // on its own (it pops a "download English update" prompt); packs are fetched only from the download button.
        turns++
        carry = ""
        val wasSession = session
        session = false; ending = false; restartPending = false
        releaseTapSoon()
        _state.value = _state.value.copy(listening = false, level = 0f, partial = text, final = text, alternatives = all, carried = "", continuous = continuous || wasSession,
            turn = turns, error = if (text.isBlank()) "I didn't catch that. Tap the mic and speak again." else null)
    }

    private fun listener(onDevice: Boolean) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() { _state.value = _state.value.copy(voiced = true) }
        override fun onRmsChanged(rmsdB: Float) {
            if (liveRead != null) return // the held-open microphone gives the level
            val l = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.value = _state.value.copy(level = l, voiced = _state.value.voiced || l > 0.55f)
        }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { endAt = System.currentTimeMillis(); _state.value = _state.value.copy(level = 0f) }
        override fun onError(error: Int) {
            android.util.Log.i("OffgridSpeech", "error $error in $lang, on device: $onDevice")
            if (endAt < beganAt) endAt = System.currentTimeMillis() - 400
            tap?.endSink()
            val langMissing = error == 12 || error == 13 // language not supported / unavailable on device
            // The phone can't hear this language offline after all: the APK's own model can.
            val unreachable = langMissing || error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_NETWORK ||
                error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || error == SpeechRecognizer.ERROR_SERVER
            // stopped by the person: never start the bundled model behind their back
            if (ending && _state.value.partial.removePrefix(carry).isBlank() && carry.isBlank()) { session = false; ending = false; _state.value = _state.value.copy(listening = false, level = 0f); return }
            if (unreachable && !triedFallback && !(error == SpeechRecognizer.ERROR_CLIENT && (carry.isNotBlank() || liveRead != null)) && _state.value.partial.removePrefix(carry).isBlank()) {
                triedFallback = true
                useBundled = true
                beginBundled()
                return
            }
            // Timed out after hearing something: what it heard is the answer, not an error.
            val heard = join(carry, _state.value.partial.removePrefix(carry).trim())
            // a pause within the session (nothing new heard yet): listen on, out of sight
            if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) && keepGoing(heard)) return
            if (error == SpeechRecognizer.ERROR_CLIENT && ending && heard.isNotBlank()) { finish(heard, listOf(heard)); return }
            // Stopped while listening on for more (code 5 from a held-open mic): what was heard is the answer too.
            if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    (error == SpeechRecognizer.ERROR_CLIENT && (carry.isNotBlank() || liveRead != null))) && heard.isNotBlank()) {
                finish(heard, listOf(heard)); return
            }
            // The held-open mic was closed with nothing heard: that is silence, not a fault.
            val quiet = error == SpeechRecognizer.ERROR_CLIENT && (carry.isNotBlank() || liveRead != null)
            val msg = if (quiet) "I didn't catch that. Tap the mic and speak again, or type it." else when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that. Tap the mic and speak again."
                SpeechRecognizer.ERROR_AUDIO -> "The microphone is busy. Close other apps using it and try again."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow the microphone for Offgrid Studio."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, 12, 13 ->
                    "The offline speech pack for this language isn't on the phone yet. Download it once (button below), or type the request."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech is busy. Try again in a moment."
                else -> "Speech stopped (code $error). Try again or type the request."
            }
            _state.value = _state.value.copy(listening = false, level = 0f, error = msg)
        }
        override fun onResults(results: Bundle?) {
            if (endAt < beganAt) endAt = System.currentTimeMillis() - 400
            tap?.endSink()
            val all = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
            // The offline recogniser sometimes ends with a shorter sentence than it showed while listening
            // ("Put" after showing "Build me an app for my bakery orders"), or with nothing. Trust the fuller hearing.
            val live = _state.value.partial.removePrefix(carry).trim()
            val got = fullerHearing(live, all)
            val joined = got.map { join(carry, it) }.ifEmpty { listOf(carry).filter { it.isNotBlank() } }
            if (got.isNotEmpty()) lastHeardAt = System.currentTimeMillis()
            if (keepGoing(joined.firstOrNull().orEmpty())) return
            finish(joined.firstOrNull().orEmpty(), joined)
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isNotBlank()) {
                val now = join(join(carry, segs), text)
                if (now != _state.value.partial) { lastWordsAt = System.currentTimeMillis(); lastHeardAt = lastWordsAt }
                _state.value = _state.value.copy(partial = now)
            }
        }
        // A pause inside a held-open session: that sentence is done, and listening goes on with no restart.
        override fun onSegmentResults(segmentResults: Bundle) {
            val seg = segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
            if (seg.isNotBlank()) {
                segs = join(segs, seg)
                lastWordsAt = System.currentTimeMillis()
                _state.value = _state.value.copy(partial = join(carry, segs))
            }
        }
        override fun onEndOfSegmentedSession() {
            watchGen++
            tap?.endSink()
            val shown = _state.value.partial.trim()
            val heard = join(carry, segs).let { h -> if (shown.length > h.length && shown.startsWith(h)) shown else h }
            android.util.Log.i("OffgridSpeech", "session ended")
            finish(heard, listOf(heard).filter { it.isNotBlank() }, continuous = true)
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}

/** The live transcript first when it says more than the final answer; the recogniser's guesses after it. */
internal fun fullerHearing(live: String, finals: List<String>): List<String> {
    fun words(x: String) = x.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    val top = finals.firstOrNull()
    return when {
        live.isBlank() -> finals
        top == null -> listOf(live)
        words(live).size > words(top).size -> (listOf(live) + finals).distinct()
        else -> (finals + live).distinct()
    }
}
