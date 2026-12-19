package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.SoundDetector
import com.novarise.offgridstudio.engine.SoundPrint
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Runs the live detector over raw audio recorded on a real phone (16 kHz mono, 16-bit little-endian).
 * Skipped unless -Dmic.pcm=<file> and -Dmic.order=<file listing the sounds played, one per line> are given.
 */
class PhoneRecordingTest {
    @Test fun analyse() {
        val path = System.getProperty("mic.pcm") ?: ""
        assumeTrue(path.isNotEmpty() && File(path).exists())
        val order = File(System.getProperty("mic.order")).readLines().filter { it.isNotBlank() }
        val bytes = File(path).readBytes()
        val pcm = FloatArray(bytes.size / 2) { ((bytes[2 * it].toInt() and 0xff) or (bytes[2 * it + 1].toInt() shl 8)).toShort() / 32768f }
        val det = SoundDetector()
        val heard = mutableListOf<Pair<Double, SoundDetector.Heard>>()
        var i = 0
        while (i + 512 <= pcm.size) {
            det.feed(pcm.copyOfRange(i, i + 512))?.let { heard += i / 16000.0 to it }
            i += 512
        }
        println("recording ${"%.1f".format(pcm.size / 16000.0)} s, ${heard.size} sounds caught, ${order.size} played")
        heard.forEachIndexed { k, (t, h) -> println("  #$k at ${"%.1f".format(t)} s  clarity=${"%.1f".format(SoundPrint.clarity(h.clip))}") }
        // each play's first catch is its sound; later catches in the same window are the tail ringing on
        val plays = File(System.getProperty("mic.times")).readLines().filter { it.isNotBlank() }.map { it.split(" ").let { p -> p[0] to p[1].toDouble() } }
        val first = plays.map { (name, t) -> name to heard.firstOrNull { it.first in (t - 1.0)..(t + 2.0) } }
        val extra = heard.size - first.count { it.second != null }
        val examples = first.filter { it.first == "Glass" }.mapNotNull { it.second?.second?.features }.take(5)
        val l = SoundPrint.learn(examples)
        println("learned from ${examples.size}: threshold=${l.threshold} consistent=${l.consistent}; extra catches=$extra")
        heard.forEach { (t, h) -> println("  all ${"%.1f".format(t)} -> ${"%.3f".format(SoundPrint.match(h.features, examples))}") }
        first.forEachIndexed { k, (name, c) ->
            if (c == null) { println("  $name: not caught"); return@forEachIndexed }
            val m = SoundPrint.match(c.second.features, examples)
            println("  ${if (k < 5) "(taught) " else ""}$name ${"%.1f".format(c.first)} s -> ${"%.3f".format(m)} ${if (m >= l.threshold) "MATCH" else "-"}")
        }
    }
}
