package com.novarise.offgridstudio.engine

/**
 * Watches a live stream of microphone samples and cuts out each sound that rises above the room,
 * the same way a taught example is cut: a second from just before it starts, trimmed to its loudest part.
 * Pure code, so it runs the same on the phone and in the tests.
 */
class SoundDetector {
    /** A sound that stood out: its fingerprint, measured against the room just before it. */
    class Heard(val features: FloatArray, val clip: FloatArray)

    private val rate = SoundPrint.SAMPLE_RATE
    private val past = FloatArray(rate)          // the last second before a sound starts
    private var pastAt = 0
    private var pastFilled = 0
    private val clip = FloatArray(rate)          // the sound being captured
    private val preroll = rate / 5
    private var capturing = -1
    private var bg: DoubleArray? = null
    private var floor = 0.01f
    private var hpFloor = 0.003f                 // the room with its low hum taken out, so a high bell stands out over a fan
    private var prev = 0f
    private var quietUntil = 0L                  // samples, not time: no new sound until this point
    private var clock = 0L

    /** Feeds the next block of samples; returns a sound when one has just been captured. */
    fun feed(frame: FloatArray): Heard? {
        clock += frame.size
        val e = SoundPrint.rms(frame)
        var hpSum = 0.0
        for (v in frame) { val d = v - prev; hpSum += d * d; prev = v }
        val hp = Math.sqrt(hpSum / frame.size.coerceAtLeast(1)).toFloat()
        if (clock == frame.size.toLong()) { floor = e; hpFloor = hp }

        if (capturing >= 0) {
            val take = minOf(frame.size, clip.size - capturing)
            System.arraycopy(frame, 0, clip, capturing, take)
            capturing += take
            if (capturing < clip.size) return null
            capturing = -1
            quietUntil = clock + rate / 4
            val seg = SoundPrint.loudestSegment(clip)
            return Heard(SoundPrint.features(seg, bg), clip.copyOf())
        }
        val warm = pastFilled >= rate
        if (warm && clock > quietUntil && (e > maxOf(floor * 4f, 0.02f) || hp > maxOf(hpFloor * 3f, 0.002f))) {
            bg = SoundPrint.background(FloatArray(past.size) { past[(pastAt + it) % past.size] })
            for (i in 0 until preroll) clip[i] = past[(pastAt - preroll + i + past.size) % past.size]
            val take = minOf(frame.size, clip.size - preroll)
            System.arraycopy(frame, 0, clip, preroll, take)
            capturing = preroll + take
            return null
        }
        floor = floor * 0.98f + e * 0.02f
        hpFloor = hpFloor * 0.98f + hp * 0.02f
        for (v in frame) { past[pastAt] = v; pastAt = (pastAt + 1) % past.size }
        pastFilled = minOf(past.size, pastFilled + frame.size)
        return null
    }

    /** Called after a match, so one ring isn't heard twice. */
    fun rest(seconds: Double) { quietUntil = clock + (rate * seconds).toLong() }
}
