package com.novarise.offgridstudio.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns a short sound into a numeric "fingerprint" (its spectrum shape over about half a second)
 * and compares fingerprints. Everything runs on the phone; nothing is recorded to storage except the numbers.
 */
object SoundPrint {
    const val SAMPLE_RATE = 16000
    const val SEGMENT = (SAMPLE_RATE * 0.6).toInt()
    private const val FRAME = 512
    private const val HOP = 256
    private const val BANDS = 32

    private val window = FloatArray(FRAME) { (0.5 - 0.5 * cos(2 * PI * it / (FRAME - 1))).toFloat() }

    private val bandEdges: IntArray = run {
        val lo = 150.0; val hi = 7000.0
        IntArray(BANDS + 1) { i ->
            val f = lo * (hi / lo).pow(i.toDouble() / BANDS)
            (f / SAMPLE_RATE * FRAME).toInt().coerceIn(1, FRAME / 2)
        }
    }

    fun rms(x: FloatArray, from: Int = 0, to: Int = x.size): Float {
        var s = 0.0
        for (i in from until to) s += x[i] * x[i]
        return sqrt(s / (to - from).coerceAtLeast(1)).toFloat()
    }

    /** The loudest stretch of the clip, where the sound itself is. */
    fun loudestSegment(clip: FloatArray): FloatArray {
        if (clip.size <= SEGMENT) return clip.copyOf(SEGMENT)
        val step = SAMPLE_RATE / 50
        var best = 0; var bestE = -1f
        var start = 0
        while (start + SEGMENT <= clip.size) {
            // weight the first 0.2 s, where the strike or onset is
            val e = rms(clip, start, start + SEGMENT / 3)
            if (e > bestE) { bestE = e; best = start }
            start += step
        }
        val from = (best - step).coerceAtLeast(0)
        return clip.copyOfRange(from, (from + SEGMENT).coerceAtMost(clip.size)).copyOf(SEGMENT)
    }

    /** Energy in each band, frame by frame. */
    private fun bandEnergies(x: FloatArray): Array<DoubleArray> {
        val frames = ((x.size - FRAME) / HOP + 1).coerceAtLeast(1)
        val out = Array(frames) { DoubleArray(BANDS) }
        val re = DoubleArray(FRAME); val im = DoubleArray(FRAME)
        for (f in 0 until frames) {
            val off = f * HOP
            for (i in 0 until FRAME) { re[i] = (x.getOrElse(off + i) { 0f } * window[i]).toDouble(); im[i] = 0.0 }
            fft(re, im)
            for (b in 0 until BANDS) {
                var e = 0.0
                for (k in bandEdges[b] until maxOf(bandEdges[b + 1], bandEdges[b] + 1)) e += re[k] * re[k] + im[k] * im[k]
                out[f][b] = e
            }
        }
        return out
    }

    /** The room's background in each band: the quieter frames of a longer clip. */
    fun background(clip: FloatArray): DoubleArray {
        val e = bandEnergies(clip)
        return DoubleArray(BANDS) { b ->
            val v = e.map { it[b] }.sorted()
            v[(v.size * 0.2).toInt().coerceIn(0, v.size - 1)]
        }
    }

    /**
     * How far the sound stands above the room, in the band where it stands out most
     * (1 = nothing stood out). Measured per band so a high bell isn't drowned by a low fan hum.
     */
    fun clarity(clip: FloatArray): Float {
        val e = bandEnergies(clip)
        val span = 8 // about 130 ms, so one noisy frame can't pass for a sound
        if (e.size < span * 3) return 1f
        var best = 1.0
        for (g in 0 until BANDS / 2) {
            val raw = DoubleArray(e.size) { e[it][2 * g] + e[it][2 * g + 1] }
            val v = (0..e.size - span).map { f -> (f until f + span).sumOf { raw[it] } }.sorted()
            val quiet = v[(v.size * 0.2).toInt()].coerceAtLeast(1e-9)
            best = maxOf(best, Math.sqrt(v.last() / quiet))
        }
        return best.toFloat()
    }

    /**
     * The fingerprint: how many dB the sound rises above the background in each band,
     * averaged over the segment, plus how much that changes (a bell rings on, a knock stops dead).
     * With no background given, the quietest band level of the segment itself is used.
     */
    fun features(segment: FloatArray, background: DoubleArray? = null): FloatArray {
        val e = bandEnergies(segment)
        val bg = background ?: DoubleArray(BANDS) { b -> e.minOf { it[b] } }
        val db = Array(e.size) { f -> FloatArray(BANDS) { b -> (10 * kotlin.math.log10((e[f][b] + 1e-9) / (bg[b] + 1e-9))).toFloat().coerceIn(0f, 60f) } }
        val mean = FloatArray(BANDS) { b -> db.map { it[b] }.average().toFloat() }
        val std = FloatArray(BANDS) { b -> val m = mean[b]; sqrt(db.map { (it[b] - m).pow(2) }.average()).toFloat() }
        val v = FloatArray(BANDS * 2) { i -> if (i < BANDS) mean[i] else std[i - BANDS] * 0.5f }
        val norm = sqrt(v.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-6f)
        return FloatArray(v.size) { v[it] / norm }
    }

    /**
     * How alike two fingerprints are, from -1 to 1. Correlation, not a plain dot product: every band of a
     * sound sits at or above the room, so a plain dot product rates any loud sound close to any other.
     * Taking out the average level compares the shape of the spectrum, which is what tells a bell from a pop.
     */
    fun similarity(a: FloatArray, b: FloatArray): Float {
        val n = minOf(a.size, b.size)
        if (n == 0) return 0f
        var ma = 0.0; var mb = 0.0
        for (i in 0 until n) { ma += a[i]; mb += b[i] }
        ma /= n; mb /= n
        var sab = 0.0; var saa = 0.0; var sbb = 0.0
        for (i in 0 until n) { val x = a[i] - ma; val y = b[i] - mb; sab += x * y; saa += x * x; sbb += y * y }
        if (saa < 1e-12 || sbb < 1e-12) return 0f
        return (sab / Math.sqrt(saa * sbb)).toFloat()
    }

    data class Learned(val threshold: Float, val consistent: Boolean, val weakest: Int?)

    /** Checks that the examples sound alike and sets how close a new sound must be. */
    fun learn(examples: List<FloatArray>): Learned {
        if (examples.size < 2) return Learned(0.9f, false, null)
        val avg = examples.indices.map { i -> examples.indices.filter { it != i }.map { similarity(examples[i], examples[it]) }.average().toFloat() }
        val weakest = avg.indices.minBy { avg[it] }
        val minAvg = avg.min()
        // Close to how alike the examples are, and never so low that a different chime or pop passes (heard: bell 93%, pop 87%).
        val threshold = (minAvg - 0.06f).coerceIn(0.70f, 0.95f)
        return Learned(threshold, minAvg >= 0.72f, if (minAvg < 0.72f) weakest else null)
    }

    fun match(f: FloatArray, examples: List<FloatArray>): Float = examples.maxOfOrNull { similarity(f, it) } ?: 0f

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
                for (k in 0 until len / 2) {
                    val ur = re[i + k]; val ui = im[i + k]
                    val vr = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                    val vi = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                    val nr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = nr
                }
                i += len
            }
            len = len shl 1
        }
    }

    /** A synthetic tone, used by the unit tests. */
    fun tone(freqs: List<Double>, seconds: Double, decay: Double = 3.0, noise: Double = 0.0, seed: Int = 1): FloatArray {
        val n = (SAMPLE_RATE * seconds).toInt()
        val rnd = java.util.Random(seed.toLong())
        return FloatArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            (freqs.sumOf { sin(2 * PI * it * t) } / freqs.size * exp(-t * decay) * 0.5 + rnd.nextGaussian() * noise).toFloat()
        }
    }
}
