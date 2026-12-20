package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exactly what the phone's offline Hindi recogniser wrote for a spoken request. */
class HeardHindiTest {
    @Test fun heardHindiKeepsPhoneAndReminder() {
        val r = Planner.build("दूध की डिलीवरी के लिए एप बनाओ फोन नंबर के साथ दो दिन पहले याद दिल")
        assertTrue(r.toString(), r is Planner.Built)
        val p = (r as Planner.Built).plan
        assertTrue(p.columns.map { it.name }.toString(), p.columns.any { it.name == "Phone" })
        assertTrue(p.reminder?.daysBefore == 2)
    }

    /** "उधार खाता" is often written back as "उधर खता": still a credit book. */
    @Test fun heardUdharKhataIsACreditBook() {
        val p = (Planner.build("मेरी दुकान का उधर खता बनाओ ग्राहक का नाम फोन नंबर राशि और तारीख के साथ") as Planner.Built).plan
        assertTrue(p.name, p.name == "Credit Book")
        assertTrue(p.columns.map { it.name }.containsAll(listOf("Name", "Phone", "Amount", "Date")))
    }
}

class HindiOrderTest {
    private fun cols(r: String) = (Planner.build(r) as Planner.Built).plan.columns.map { it.name }
    @Test fun columnBeforePostposition() {
        assertTrue(cols("ट्यूशन फीस का ऐप बनाओ मोबाइल नंबर के साथ").toString(), "Phone" in cols("ट्यूशन फीस का ऐप बनाओ मोबाइल नंबर के साथ"))
        // English order still works, and an unknown word before के साथ makes no column
        assertTrue("Phone" in cols("milk delivery app with phone number"))
        val c = cols("दूध के साथ ऐप बनाओ")
        assertTrue(c.toString(), c.none { it.contains("दूध") })
    }
}
