package com.novarise.offgridstudio.platform

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * The microphone, held open for a whole request. The phone's recogniser ends at every pause and needs a moment
 * to start again; words said in that moment were lost. Here the sound never stops: each new hearing is fed the
 * sound from the pause onwards, then the live sound, so a sentence said in pieces arrives whole.
 */
class MicTap(private val onLevel: (Float) -> Unit) {
    private var rec: AudioRecord? = null
    @Volatile private var running = false
    private val ring = ArrayDeque<Pair<Long, ByteArray>>()
    @Volatile private var sink: Sink? = null

    /** One hearing's feed: chunks queue here and a thread of its own writes them, so a slow reader never stalls the mic. */
    private class Sink(private val out: OutputStream) {
        private val q = LinkedBlockingQueue<ByteArray>()
        @Volatile var open = true
        private val end = ByteArray(0)
        init {
            Thread {
                try {
                    while (true) { val c = q.take(); if (c === end) break; out.write(c) }
                } catch (_: IOException) {} catch (_: InterruptedException) {}
                open = false
                runCatching { out.close() }
            }.apply { isDaemon = true; name = "mic-feed" }.start()
        }
        fun put(c: ByteArray) { if (open) q.offer(c) }
        fun close() { open = false; q.offer(end) }
    }

    fun start(): Boolean {
        if (running) return true
        return try {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE * 2 / 2))
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
            r.startRecording()
            rec = r
            running = true
            Thread {
                val buf = ByteArray(RATE * 2 / 50) // 20 ms
                while (running) {
                    val n = r.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    val c = buf.copyOf(n)
                    synchronized(ring) { ring.addLast(System.currentTimeMillis() to c); while (ring.size > KEEP) ring.removeFirst() }
                    sink?.put(c)
                    var sum = 0.0
                    var i = 0
                    while (i + 1 < n) { val s = ((c[i + 1].toInt() shl 8) or (c[i].toInt() and 0xff)).toShort().toDouble(); sum += s * s; i += 2 }
                    val db = 10 * log10(sum / maxOf(1, n / 2) + 1e-9)
                    onLevel(((db - 45) / 30).toFloat().coerceIn(0f, 1f))
                }
            }.apply { isDaemon = true; name = "mic-tap" }.start()
            true
        } catch (_: SecurityException) { false } catch (_: Exception) { false }
    }

    /** A new feed for the recogniser: the sound since [since] (0 = none), then live. */
    fun source(since: Long): ParcelFileDescriptor? = runCatching {
        endSink()
        val (read, write) = ParcelFileDescriptor.createPipe()
        val s = Sink(ParcelFileDescriptor.AutoCloseOutputStream(write))
        if (since > 0) synchronized(ring) { ring.filter { it.first >= since }.forEach { s.put(it.second) } }
        sink = s
        read
    }.getOrNull()

    /** The hearing is over: stop feeding it, so nothing waits on a reader that has gone. */
    fun endSink() { sink?.close(); sink = null }

    fun release() {
        running = false
        endSink()
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        rec = null
        synchronized(ring) { ring.clear() }
    }

    companion object {
        const val RATE = 16000
        /** 6 seconds of sound kept for the next hearing. */
        private const val KEEP = 300
    }
}
