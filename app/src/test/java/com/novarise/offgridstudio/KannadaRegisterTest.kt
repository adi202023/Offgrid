package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.OcrWord
import com.novarise.offgridstudio.engine.RegisterReader
import org.junit.Assert.assertEquals
import org.junit.Test

/** A Kannada milk register as the phone's readers return it: a title, headings, four rows and "ಒಟ್ಟು". */
class KannadaRegisterTest {
    private fun w(t: String, x: Float, y: Float, wd: Float = 120f) = OcrWord(t, x, y, x + wd, y + 44f, 0.9f)

    @Test fun readsKannadaHeadingsAndTotal() {
        val words = listOf(
            w("ಹಾಲಿನ", 150f, 160f), w("ಲೆಕ್ಕ", 290f, 160f, 90f), w("ಡಿಸೆಂಬರ್", 420f, 160f, 160f),
            w("ಹೆಸರು", 172f, 272f), w("ಫೋನ್‌", 456f, 272f), w("ಬಾಕಿ", 798f, 272f, 88f), w("ದಿನಾಂಕ", 930f, 272f, 146f),
            w("ರಮೇಶ್‌", 172f, 362f), w("9845012345", 456f, 362f, 232f), w("450", 812f, 362f, 74f), w("12-12", 930f, 362f, 92f),
            w("ಸುನೀತಾ", 172f, 452f), w("9900123456", 456f, 452f, 232f), w("1200", 796f, 452f, 90f), w("14-12", 930f, 452f, 92f),
            w("ಮಂಜುನಾಥ್‌", 172f, 542f, 226f), w("9741234567", 456f, 542f, 218f), w("300", 810f, 542f, 76f), w("15-12", 930f, 542f, 92f),
            w("ಲಕ್ಷ್ಮಿ", 172f, 632f, 80f), w("9886543210", 456f, 632f, 232f), w("750", 814f, 632f, 72f), w("16-12", 930f, 632f, 92f),
            w("ಒಟ್ಟು", 172f, 726f, 96f), w("2700", 784f, 726f, 102f),
        )
        val r = RegisterReader.read(words)
        assertEquals(listOf(FieldType.TEXT, FieldType.PHONE, FieldType.MONEY, FieldType.DATE), r.columns.map { it.type })
        assertEquals(4, r.rows.size)
        assertEquals(2700.0, r.writtenTotal!!, 0.01)
        assertEquals(2700.0, r.computedTotal!!, 0.01)
    }
}
