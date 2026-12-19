package com.novarise.offgridstudio.platform

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.novarise.offgridstudio.engine.OcrWord
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * On-device text reading with Google ML Kit. Both models ship inside the APK, so this works in airplane mode.
 * Each page is read twice (Latin and Devanagari models) in parallel; where both found a word,
 * the more confident reading wins.
 */
object OcrEngine {
    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val devanagari by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }

    suspend fun readFast(image: InputImage): List<OcrWord> = words(latin.process(image).await())

    suspend fun readCarefully(image: InputImage): List<OcrWord> = coroutineScope {
        val a = async { runCatching { words(latin.process(image).await()) }.getOrDefault(emptyList()) }
        val b = async { runCatching { words(devanagari.process(image).await()) }.getOrDefault(emptyList()) }
        val seen = merge(a.await(), b.await())
        // ML Kit has no Kannada. When the app is in Kannada, or the page gave ML Kit little it could read,
        // Tesseract's Kannada model (bundled) reads it too.
        val sure = seen.count { it.confidence >= 0.6f }
        if (com.novarise.offgridstudio.i18n.I18n.lang != com.novarise.offgridstudio.i18n.Lang.KN && sure >= 8) return@coroutineScope seen
        val kn = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Bundled.readKannada(image) } }.getOrDefault(emptyList())
        mergeKannada(seen, kn)
    }

    /** Kannada letters, not just digits: numbers stay ML Kit's, which reads them better ("9" is not "೨"). */
    internal fun isKannada(t: String): Boolean {
        val letters = t.count { it in '\u0C80'..'\u0CFF' && it !in '\u0CE6'..'\u0CEF' }
        val digits = t.count { it.isDigit() }
        return letters > 0 && letters >= digits
    }

    /** Kannada words take the place of what the other models made of the same spot; digits and Latin stay ML Kit's. */
    fun mergeKannada(seen: List<OcrWord>, kn: List<OcrWord>): List<OcrWord> {
        val good = kn.filter { isKannada(it.text) && it.confidence >= 0.45f }
        if (good.isEmpty()) return seen
        val out = seen.filter { w -> good.none { iou(it, w) > 0.3f } && !(w.confidence < 0.5f && good.any { k -> overlaps(k, w) }) }.toMutableList()
        out += good
        return out
    }

    private fun overlaps(a: OcrWord, b: OcrWord) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    suspend fun readBitmap(bitmap: Bitmap): List<OcrWord> = readCarefully(InputImage.fromBitmap(bitmap, 0))

    private fun words(t: Text): List<OcrWord> = t.textBlocks.flatMap { b -> b.lines }.flatMap { l ->
        l.elements.mapNotNull { e ->
            val r = e.boundingBox ?: return@mapNotNull null
            OcrWord(e.text, r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat(), e.confidence)
        }
    }

    private fun iou(a: OcrWord, b: OcrWord): Float {
        val ix = max(0f, min(a.right, b.right) - max(a.left, b.left))
        val iy = max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val inter = ix * iy
        val union = (a.right - a.left) * (a.bottom - a.top) + (b.right - b.left) * (b.bottom - b.top) - inter
        return if (union <= 0f) 0f else inter / union
    }

    fun merge(a: List<OcrWord>, b: List<OcrWord>): List<OcrWord> {
        val out = a.toMutableList()
        b.forEach { w ->
            val i = out.indexOfFirst { iou(it, w) > 0.4f }
            if (i < 0) out += w
            else if (w.confidence > out[i].confidence + 0.05f && w.text.any { it in '\u0904'..'\u0963' }) out[i] = w
        }
        return out
    }

    /** Frame quality from the camera's brightness plane: is the page blurred, or is there glare? */
    data class Quality(val blurry: Boolean, val glare: Boolean, val dark: Boolean)

    fun quality(y: ByteBuffer, width: Int, height: Int, rowStride: Int): Quality {
        val step = 4
        var bright = 0; var count = 0; var sum = 0L
        var lapSum = 0.0; var lapSq = 0.0; var lapN = 0
        fun px(x: Int, yy: Int) = y.get(yy * rowStride + x).toInt() and 0xFF
        var yy = step
        while (yy < height - step) {
            var x = step
            while (x < width - step) {
                val c = px(x, yy)
                sum += c; count++
                if (c > 250) bright++
                val lap = 4 * c - px(x - step, yy) - px(x + step, yy) - px(x, yy - step) - px(x, yy + step)
                lapSum += lap; lapSq += lap.toDouble() * lap; lapN++
                x += step
            }
            yy += step
        }
        if (count == 0) return Quality(false, false, false)
        val mean = lapSum / lapN
        val variance = lapSq / lapN - mean * mean
        return Quality(
            blurry = variance < 60.0,
            glare = bright.toFloat() / count > 0.08f,
            dark = sum.toFloat() / count < 45f,
        )
    }
}
