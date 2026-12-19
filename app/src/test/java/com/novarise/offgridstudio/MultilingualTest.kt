package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.i18n.I18n
import com.novarise.offgridstudio.i18n.Lang
import com.novarise.offgridstudio.i18n.tr
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultilingualPlannerTest {
    private fun built(request: String): Planner.Built {
        val r = Planner.build(request)
        assertTrue("\"$request\" was not understood: $r", r is Planner.Built)
        return r as Planner.Built
    }

    private fun changed(request: String, base: String = "an app for my tailoring orders"): Planner.Changed {
        val r = Planner.change(built(base).plan, request)
        assertTrue("\"$request\" was not understood: $r", r is Planner.Changed)
        return r as Planner.Changed
    }

    @Test fun hindiBuildExamples() {
        assertEquals("Tailor Orders", built("मेरे सिलाई के ऑर्डर के लिए ऐप बनाओ").plan.name)
        assertEquals("Milk Deliveries", built("दूध वालों का हिसाब रखना है").plan.name)
        assertEquals("Credit Book", built("किसने कितना उधार लिया, कब से").plan.name)
        val fees = built("ट्यूशन फ़ीस का ऐप, 2 दिन पहले याद दिलाओ").plan
        assertEquals("Tuition Fees", fees.name)
        assertEquals(2, fees.reminder?.daysBefore)
        val credit = built("उधार का ऐप जिसमें फ़ोन नंबर हो").plan
        assertEquals("Credit Book", credit.name)
        assertTrue(credit.columns.any { it.type == FieldType.PHONE })
    }

    @Test fun kannadaBuildExamples() {
        assertEquals("Tailor Orders", built("ನನ್ನ ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಆ್ಯಪ್ ಮಾಡಿ").plan.name)
        assertEquals("Milk Deliveries", built("ಹಾಲಿನ ಲೆಕ್ಕ ಇಡಬೇಕು").plan.name)
        assertEquals("Milk Deliveries", built("ಹಾಲಿನ ಲೆಕ್ಕಕ್ಕೆ ಆ್ಯಪ್ ಮಾಡಿ").plan.name)
        assertEquals("Tuition Fees", built("ಟ್ಯೂಷನ್ ಮಕ್ಕಳ ಶುಲ್ಕದ ಲೆಕ್ಕ").plan.name)
        assertEquals("Credit Book", built("ಯಾರು ಎಷ್ಟು ಸಾಲ ಕೊಡಬೇಕು").plan.name)
        val fees = built("ಟ್ಯೂಷನ್ ಶುಲ್ಕಕ್ಕೆ ಆ್ಯಪ್, 2 ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ").plan
        assertEquals("Tuition Fees", fees.name)
        assertEquals(2, fees.reminder?.daysBefore)
        val credit = built("ಫೋನ್ ನಂಬರ್ ಇರುವ ಸಾಲದ ಆ್ಯಪ್ ಮಾಡಿ").plan
        assertEquals("Credit Book", credit.name)
        assertTrue(credit.columns.any { it.type == FieldType.PHONE })
        assertTrue(built("ಬೆರಳಚ್ಚು ಲಾಕ್ ಇರುವ ಖರ್ಚಿನ ಆ್ಯಪ್").plan.lock)
    }

    @Test fun kannadaWordsWithoutATemplateStillMakeAnApp() {
        val p = built("ನನ್ನ ಕುಂಬಾರಿಕೆ ಅಂಗಡಿಗೆ ಆ್ಯಪ್ ಮಾಡಿ").plan
        assertTrue(p.name, p.name.contains("ಅಂಗಡಿ"))
        assertFalse(p.name.contains("ಅಂಗಡಿಗೆ"))
        assertTrue(p.columns.isNotEmpty())
        assertTrue(Planner.build("ಆ್ಯಪ್ ಮಾಡಿ") is Planner.Declined)
        assertTrue(Planner.build("ವಾಟ್ಸಾಪ್ ಆ್ಯಪ್ ಮಾಡಿ") is Planner.Declined)
    }

    @Test fun hindiChangeExamples() {
        assertTrue(changed("फ़ोन नंबर का कॉलम जोड़ो").plan.columns.any { it.type == FieldType.PHONE })
        assertEquals(2, changed("2 दिन पहले याद दिलाओ").plan.reminder?.daysBefore)
        val lock = changed("फ़िंगरप्रिंट लॉक लगाओ").plan
        assertTrue(lock.lock)
    }

    @Test fun kannadaChangeExamples() {
        val phone = changed("ಫೋನ್ ನಂಬರ್ ಕಾಲಮ್ ಸೇರಿಸಿ").plan
        assertTrue(phone.columns.any { it.type == FieldType.PHONE })
        assertEquals(3, changed("3 ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ").plan.reminder?.daysBefore)
        assertEquals(2, changed("ಎರಡು ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ").plan.reminder?.daysBefore)
        val lock = changed("ಬೆರಳಚ್ಚು ಲಾಕ್ ಹಾಕಿ")
        assertTrue(lock.plan.lock)
        assertEquals(built("an app for my tailoring orders").plan.columns.size, lock.plan.columns.size)
        val removed = changed("ಐಟಂ ಕಾಲಮ್ ತೆಗೆದುಹಾಕಿ").plan
        assertTrue(removed.columns.none { it.name == "Item" })
        assertNotNull(changed("ರಿಮೈಂಡರ್ ನಿಲ್ಲಿಸಿ", "an app for tuition fees").plan.let { if (it.reminder == null) it else null })
    }

    @Test fun addingAFeatureDoesNotAddAColumn() {
        val before = built("an app for my tailoring orders").plan.columns.size
        val c = changed("add a fingerprint lock")
        assertTrue(c.plan.lock)
        assertEquals(before, c.plan.columns.size)
        assertEquals(before, changed("add a reminder 2 days before").plan.columns.size)
    }

    @Test fun kannadaColumnKeysKeepTheirLetters() {
        val key = com.novarise.offgridstudio.data.Column.keyFor("ಹೆಸರು ಸಂಖ್ಯೆ", emptyList())
        assertTrue(key, key.contains("ಹ"))
    }
}

class TranslationTest {
    @After fun back() = I18n.use(Lang.EN)

    @Test fun englishIsUnchanged() {
        I18n.use(Lang.EN)
        assertEquals("Due in 3 days", tr("Due in 3 days"))
    }

    @Test fun everyEntryHasAllThreeLanguagesAndFillsValues() {
        for (l in listOf(Lang.HI, Lang.KN)) {
            I18n.use(l)
            for (s in listOf("Say it", "Due today", "Due in 3 days", "4 days late", "Tailor Orders", "Phone",
                "Kind of app: Tailor Orders", "App language", "Offline speech packs", "Download the missing packs")) {
                val t = tr(s)
                assertNotEquals("$l has no text for \"$s\"", s, t)
            }
            assertTrue(tr("Due in 3 days").contains(com.novarise.offgridstudio.i18n.digits("3")))
            assertTrue(tr("4 days late").contains(com.novarise.offgridstudio.i18n.digits("4")))
            assertTrue(tr("Kind of app: Tailor Orders"), !tr("Kind of app: Tailor Orders").contains("Tailor"))
        }
    }

    @Test fun unknownTextIsLeftAlone() {
        I18n.use(Lang.KN)
        assertEquals("Fatima Begum", tr("Fatima Begum"))
        assertEquals("", tr(""))
    }
}

class BulletTranslationTest {
    @After fun back() = I18n.use(Lang.EN)

    @Test fun reminderLineWithBulletTranslatesWhole() {
        I18n.use(Lang.KN)
        val t = tr("•  Reminder 1 day(s) before Due")
        assertTrue(t, t.startsWith("•  "))
        assertFalse(t, t.contains("Reminder"))
        assertTrue(t, t.contains("ಜ್ಞಾಪನೆ"))
    }
}

class ReminderOnceTest {
    @Test fun aPassedReminderRingsOnlyWhenTheEntryWasJustSaved() {
        val plan = (Planner.build("an app for my tailoring orders") as Planner.Built).plan
        val due = plan.column(plan.reminder!!.dateKey)!!
        val today = java.time.LocalDate.now()
        val r = com.novarise.offgridstudio.data.Record(values = mapOf(plan.titleColumn!!.key to "Ramesh", due.key to today.toString()))
        val app = com.novarise.offgridstudio.data.BuiltApp(plan, listOf(r))
        // reminder time (the day before, 9 am) has passed, the due date hasn't
        assertEquals(null, com.novarise.offgridstudio.platform.Reminders.whenFor(app, r, today))
        assertNotNull(com.novarise.offgridstudio.platform.Reminders.whenFor(app, r, today, catchUp = true))
    }
}

class NativeDigitsTest {
    @org.junit.After fun back() = com.novarise.offgridstudio.i18n.I18n.use(com.novarise.offgridstudio.i18n.Lang.EN)

    @org.junit.Test fun digitsFollowTheLanguage() {
        val i = com.novarise.offgridstudio.i18n.I18n

        i.use(com.novarise.offgridstudio.i18n.Lang.HI)
        org.junit.Assert.assertEquals("₹१,२००", com.novarise.offgridstudio.i18n.digits("₹1,200"))
        org.junit.Assert.assertFalse(com.novarise.offgridstudio.i18n.tr("Due in 3 days").any { it in '0'..'9' })
        i.use(com.novarise.offgridstudio.i18n.Lang.KN)
        org.junit.Assert.assertEquals("೨೦೨೬", com.novarise.offgridstudio.i18n.digits("2026"))
        i.use(com.novarise.offgridstudio.i18n.Lang.EN)
        org.junit.Assert.assertEquals("₹1,200", com.novarise.offgridstudio.i18n.digits("₹1,200"))
    }

    @org.junit.Test fun plannerReadsNativeDigits() {
        val hi = com.novarise.offgridstudio.engine.Planner.build("ट्यूशन फ़ीस का ऐप, २ दिन पहले याद दिलाओ")
        org.junit.Assert.assertTrue(hi is com.novarise.offgridstudio.engine.Planner.Built)
        org.junit.Assert.assertEquals(2, (hi as com.novarise.offgridstudio.engine.Planner.Built).plan.reminder?.daysBefore)
        val kn = com.novarise.offgridstudio.engine.Planner.build("ಟ್ಯೂಷನ್ ಶುಲ್ಕಕ್ಕೆ ಆ್ಯಪ್, ೨ ದಿನ ಮುಂಚೆ ನೆನಪಿಸಿ")
        org.junit.Assert.assertEquals(2, (kn as com.novarise.offgridstudio.engine.Planner.Built).plan.reminder?.daysBefore)
    }
}
