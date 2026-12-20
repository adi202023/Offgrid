package com.novarise.offgridstudio

import com.novarise.offgridstudio.i18n.I18n
import com.novarise.offgridstudio.i18n.Lang
import com.novarise.offgridstudio.i18n.tr
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNameLanguageTest {
    @After fun back() = I18n.use(Lang.EN)

    @Test fun madeUpNamesAreTranslated() {
        val names = listOf("Gym Members", "Meter Readings", "Pet Clinic Patients", "GST Calculator", "Bakery Stock",
            "Flower Shop Orders", "Kirana Shop Credit Book", "Push Ups & Squats Counter", "Daily Checklist",
            "Science Exam Quiz", "5:00 Timer", "Vegetable Stall", "Temperature Converter", "Bill Splitter")
        for (l in listOf(Lang.HI, Lang.KN)) {
            I18n.use(l)
            for (n in names) assertFalse("$l $n -> ${tr(n)}", Regex("[A-Za-z]").containsMatchIn(tr(n)))
        }
    }

    @Test fun ownNamesStayAsTheyAre() {
        I18n.use(Lang.HI)
        assertEquals("Sharma Bakery", tr("Sharma Bakery"))
        assertEquals("Fatima Begum", tr("Fatima Begum"))
    }

    /** Whatever the planner names an app it builds is shown in the chosen language too, never half English. */
    @Test fun everyBuiltAppNameIsTranslated() {
        val asks = javaClass.classLoader!!.getResource("corpus/names.txt")!!.readText().lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val bad = mutableListOf<String>()
        for (l in listOf(Lang.HI, Lang.KN)) {
            I18n.use(l)
            asks.mapNotNull { (com.novarise.offgridstudio.engine.Planner.build(it) as? com.novarise.offgridstudio.engine.Planner.Built)?.plan?.name }.distinct()
                .forEach { n -> if (Regex("[A-Za-z]").containsMatchIn(tr(n))) bad += "$l $n -> ${tr(n)}" }
        }
        I18n.use(Lang.EN)
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** Each column a built app shows is read in the chosen language too: "Previous reading" never stays English in Kannada. */
    @Test fun everyBuiltColumnNameIsTranslated() {
        val asks = javaClass.classLoader!!.getResource("corpus/names.txt")!!.readText().lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val bad = sortedSetOf<String>()
        for (l in listOf(Lang.HI, Lang.KN)) {
            I18n.use(l)
            asks.flatMap { (com.novarise.offgridstudio.engine.Planner.build(it) as? com.novarise.offgridstudio.engine.Planner.Built)?.plan?.columns.orEmpty() }
                .map { it.name }.distinct()
                .forEach { n -> if (Regex("[A-Za-z]{2,}").containsMatchIn(tr(n).replace(Regex("\\b(?:EMI|IMEI|PAN|BP|kg|km|GST|UPI|ID|PIN|NFC|OTP)\\b"), ""))) bad += "$l $n -> ${tr(n)}" }
        }
        I18n.use(Lang.EN)
        assertTrue(bad.size.toString() + "\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
