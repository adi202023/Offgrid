package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every request from the full check: what was said is what is built or changed, and nothing asked for is a blank box. */
class AuditTest {
    private fun built(r: String) = (Planner.build(r) as? Planner.Built)?.plan ?: error("not built: $r -> ${Planner.build(r)}")
    private fun changed(p: AppPlan, r: String) = (Planner.change(p, r) as? Planner.Changed)?.plan ?: error("not changed: $r -> ${Planner.change(p, r)}")
    private fun names(p: AppPlan) = p.columns.map { it.name }
    private fun live(p: AppPlan, vararg v: Pair<String, String>): Map<String, Double> {
        val out = Formula.live(p, v.associate { (n, x) -> p.columns.first { it.name == n }.key to x })
        return p.columns.filter { it.formula != null }.associate { it.name to (out[it.key]?.toDoubleOrNull() ?: Double.NaN) }
    }

    @Test fun gstOnExpensesIsWorkedOut() {
        listOf("gst on my expenses", "track my expenses with gst", "expense tracker with gst on each expense").forEach { r ->
            val p = built(r)
            assertEquals(r, 18.0, live(p, "Amount" to "100", "GST %" to "18")["GST"]!!, 0.01)
            assertTrue(r, p.columns.none { it.formula == null && it.name.contains("Gst", true) && it.name != "GST %" })
        }
        val exp = built("my daily expenses")
        listOf("add gst", "add gst on each expense", "add gst percent and total with gst").forEach { r ->
            val p = changed(exp, r)
            assertEquals(r, 118.0, live(p, "Amount" to "100", "GST %" to "18")["Total with GST"]!!, 0.01)
        }
        val g = changed(built("gst calculator"), "add gst on expenses")
        assertEquals(180.0, live(g, "Amount" to "1", "GST %" to "18", "Expenses" to "1000")["GST on expenses"]!!, 0.01)
    }

    @Test fun profitAfterGstAsAChange() {
        listOf("i want to see profit after gst", "add expenses and profit after gst").forEach { r ->
            val p = changed(built("gst calculator"), r)
            assertEquals(r, 1, names(p).count { it == "Expenses" })
            assertEquals(r, 410.0, live(p, "Amount" to "1500", "GST %" to "18", "Expenses" to "1000")["Profit after GST"]!!, 0.01)
        }
    }

    @Test fun profitInAnExpenseListUsesWhatCameIn() {
        val p = changed(built("my daily expenses"), "add profit")
        assertEquals(300.0, live(p, "Amount" to "700", "Income" to "1000")["Profit"]!!, 0.01)
        val b = built("make me a app for my prophet and expenses")
        assertEquals(300.0, live(b, "Expenses" to "700", "Income" to "1000")["Profit"]!!, 0.01)
    }

    @Test fun hindiAndKannadaFieldsAreAllKept() {
        listOf("ग्राहक का नाम फोन नंबर और बकाया", "ಗ್ರಾಹಕರ ಹೆಸರು ಫೋನ್ ಮತ್ತು ಬಾಕಿ").forEach { r ->
            val p = built(r)
            assertTrue(r, names(p).containsAll(listOf("Name", "Phone", "Balance")))
            assertTrue(r, p.name.none { it.code > 127 })
        }
        listOf("दर्जी के ऑर्डर नाप और डिलीवरी तारीख", "ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗಾಗಿ ಅಳತೆ ಮತ್ತು ಡೆಲಿವರಿ").forEach { r ->
            assertEquals(r, listOf("Name", "Item", "Balance", "Due", "Measurements"), names(built(r)))
        }
        assertEquals("Accounts", built("मेरी दुकान का हिसाब किताब").name)
        assertEquals("Medicine Doses", built("दवाई याद दिलाने वाला ऐप").name)
        assertEquals("Sales", built("ನನ್ನ ಅಂಗಡಿಯ ಮಾರಾಟ ಲೆಕ್ಕ").name)
        assertEquals("Shop Accounts", built("dukaan ka hisaab").name)
        assertEquals("Clothes Shop Stock", built("kapde ki dukaan stock bikri aur munafa").name)
    }

    @Test fun noColumnTwice() {
        assertEquals(listOf("Name", "Phone", "Balance", "Date", "Paid"), names(built("kirana shop udhaar khata with customer name phone and balance")))
        assertEquals(listOf("Dish", "Price", "Details", "Available"), names(built("a web page for my bakery menu with prices")))
        assertEquals(listOf("Name", "Device", "Problem", "Charge", "Due", "Phone"), names(built("mobile repair shop with customer phone problem and charges")))
        assertEquals(listOf("Name", "Phone", "Guests", "Coming"), names(built("event guest list with rsvp")))
        val sales = built("my shop sales register with item quantity price and total")
        assertEquals(listOf("Item", "Quantity", "Price", "Total", "Date"), names(sales))
        assertEquals(150.0, live(sales, "Quantity" to "3", "Price" to "50")["Total"]!!, 0.01)
        val wages = built("workers salary register with days worked and daily wage")
        assertEquals(6000.0, live(wages, "Days worked" to "12", "Daily wage" to "500")["Total pay"]!!, 0.01)
        assertTrue(names(built("bakery orders with cake flavour weight and delivery date")).containsAll(listOf("Flavour", "Weight")))
    }

    @Test fun calculatorsWithoutTheWord() {
        assertEquals("Bill Splitter", built("bill splitter").name)
        assertEquals("Km to Miles", built("km to miles").name)
        assertEquals("Temperature Converter", built("celsius to fahrenheit").name)
        assertEquals("Notes", built("notes").name)
        val p = built("profit percent calculator based on expenses")
        assertEquals(50.0, live(p, "Expenses" to "1000", "Selling price" to "1500")["Profit %"]!!, 0.01)
        // a log of km is still a register
        assertEquals("Vehicle Log", built("vehicle service log with km and cost").name)
    }

    @Test fun dropdownsHeardRight() {
        val orders = built("customer orders with name phone and amount")
        assertEquals(listOf("Cash", "UPI", "Card"), changed(orders, "payment mode dropdown cash upi card").columns.last().options)
        assertEquals(listOf("5", "12", "18", "28"), changed(built("gst calculator"), "make the gst percent a dropdown with 5 12 18 and 28").columns.first { it.name == "GST %" }.options)
        val r = Planner.change(built("i sell shirts and t-shirts track stock sold and profit"), "put a drop down for size")
        assertTrue(r is Planner.Declined && r.reason.contains("Size"))
    }

    @Test fun defaultsInEveryLanguage() {
        val g = built("gst calculator")
        listOf("set gst percent default to 18", "gst % default 18", "set default gst to 18", "जीएसटी परसेंट डिफ़ॉल्ट 18 करो", "ಜಿಎಸ್ಟಿ ಶೇಕಡಾ ಡೀಫಾಲ್ಟ್ 18 ಮಾಡಿ").forEach { r ->
            assertEquals(r, "18", changed(g, r).columns.first { it.name == "GST %" }.default)
        }
        val both = changed(g, "set gst default to 18 and add phone")
        assertEquals("18", both.columns.first { it.name == "GST %" }.default); assertEquals("Phone", both.columns.last().name)
        assertTrue(Planner.change(g, "make total default 5") is Planner.Declined)
        assertNull(changed(changed(g, "gst % default 18"), "no default for gst %").columns.first { it.name == "GST %" }.default)
        // kept when the app is saved and opened again
        val saved = changed(g, "gst % default 18")
        assertEquals("18", AppPlan.fromJson(saved.toJson()).columns.first { it.name == "GST %" }.default)
    }

    @Test fun defaultsSaidAsWordsAndCleared() {
        val g = built("gst calculator")
        mapOf("set gst percent default to twelve" to "12", "जीएसटी परसेंट डिफ़ॉल्ट बारह करो" to "12", "जीएसटी परसेंट डिफ़ॉल्ट अठारह कर दो" to "18",
            "ಜಿಎಸ್ಟಿ ಶೇಕಡಾ ಡೀಫಾಲ್ಟ್ ಐದು ಮಾಡಿ" to "5", "ಜಿಎಸ್ಟಿ ಶೇಕಡಾ ಡೀಫಾಲ್ಟ್ ಹನ್ನೆರಡಕ್ಕೆ ಮಾಡಿ" to "12").forEach { (r, v) ->
            assertEquals(r, v, changed(g, r).columns.first { it.name == "GST %" }.default)
        }
        val set = changed(g, "gst % default 18")
        listOf("जीएसटी परसेंट डिफॉल्ट बंद करो", "जीएसटी परसेंट का डिफ़ॉल्ट हटाओ", "ಜಿಎಸ್ಟಿ ಶೇಕಡಾ ಡೀಫಾಲ್ಟ್ ತೆಗೆಯಿರಿ", "ಜಿಎಸ್ಟಿ ಶೇಕಡಾ ಡೀಫಾಲ್ಟ್ ಬೇಡ",
            "turn off the default for gst %").forEach { r ->
            assertNull(r, changed(set, r).columns.first { it.name == "GST %" }.default)
        }
        // as the phone heard it: GST spelled out, the rest in two scripts
        listOf("g s d ಶೇಕಡಾ default ಹದಿನೆಂಟು ಮಾಡಿ", "जी एस टी परसेंट डिफॉल्ट 18 करो", "g s t percent default 18", "percent default 18").forEach { r ->
            assertEquals(r, "18", changed(g, r).columns.first { it.name == "GST %" }.default)
        }
        // a list of columns in a reply is all in the language, however long
        com.novarise.offgridstudio.i18n.I18n.use(com.novarise.offgridstudio.i18n.Lang.KN)
        try {
            val said = com.novarise.offgridstudio.i18n.tr("Say which column starts with a value, like: \"set GST % default to 18\". The columns are: Sale amount, Expenses, GST %, Profit, Profit %, GST to pay, Profit after GST, Profit % after GST.")
            assertTrue(said, listOf("Profit", "GST to pay", "after GST").none { said.contains(it) })
        } finally { com.novarise.offgridstudio.i18n.I18n.use(com.novarise.offgridstudio.i18n.Lang.EN) }
        // a tick box: "off" is where it starts, not clearing it
        val tick = changed(built("attendance register"), "add paid")
        val paid = tick.columns.first { it.type == FieldType.CHECK }
        assertEquals("no", changed(tick, "${paid.name.lowercase()} default off").columns.first { it.key == paid.key }.default)
    }

    /** Long requests said in one go, no commas, as the recogniser writes them: every column said, nothing extra, the sums worked out. */
    @Test fun longRequestsBuildWhatWasSaid() {
        fun cols(r: String) = built(r).columns.map { it.name + (it.formula?.let { "=" } ?: "") }
        val shop = built("make an app for my clothing shop with item name size dropdown small medium large quantity cost price selling price profit and gst remind me when stock is low")
        assertEquals(listOf("Small", "Medium", "Large"), shop.columns.first { it.name == "Size" }.options)
        assertTrue(shop.columns.any { it.name == "Reorder at" } && shop.reminder == null && shop.columns.any { it.name == "Profit after GST" })
        assertEquals(listOf("Name", "Phone", "Amount given", "Amount paid", "Balance=", "Payment mode", "Date"),
            cols("make a kirana credit book with customer name phone amount given amount paid balance payment mode dropdown cash upi card and remind me 2 days before due date"))
        assertEquals(listOf("Name", "Days worked", "Daily wage", "Total pay=", "Date"), cols("make a labour attendance app with worker name days worked daily wage and total pay"))
        assertEquals(listOf("Name", "Phone", "Price", "Due", "Flavour", "Weight", "Advance", "Balance="),
            cols("make a cake orders app with customer name phone cake flavour weight price advance balance and delivery date with reminder"))
        assertTrue(built("make a tailor orders app with customer name phone number cloth type measurements delivery date advance paid and balance").columns.none { it.name == "Paid" })
        assertEquals(listOf("Name", "Class", "Fee", "Due", "Paid", "Parent phone"), cols("make a tuition fees app with student name class parent phone monthly fee paid or not and remind me on due date"))
        assertEquals("Credit Book", built("ग्राहक का नाम फ़ोन नंबर और बकाया रकम के साथ उधार खाता बनाओ और नियत तारीख से 2 दिन पहले याद दिलाओ").name)
        assertEquals("Tailor Orders", built("ಟೈಲರ್ ಆರ್ಡರ್‌ಗಳಿಗೆ ಗ್ರಾಹಕರ ಹೆಸರು ಫೋನ್ ನಂಬರ್ ಬಟ್ಟೆ ಡೆಲಿವರಿ ದಿನಾಂಕ ಮತ್ತು ಬಾಕಿ ಇರುವ ಆ್ಯಪ್ ಮಾಡಿ").name)
        val hindi = cols("मेरी कपड़ों की दुकान के लिए ऐप बनाओ जिसमें सामान का नाम मात्रा खरीद कीमत बिक्री कीमत और मुनाफ़ा हो")
        assertTrue(hindi.toString(), hindi.containsAll(listOf("Item", "Cost price", "Selling price")) && hindi.none { n -> n.any { it in '\u0900'..'\u097F' } })
        assertEquals(listOf("Item", "Quantity", "Price", "Total=", "GST %", "GST=", "Total with GST=", "Date"), cols("dukaan ka hisaab banao jisme item quantity price total aur gst ho"))
    }

    @Test fun renamesReadLikeOtherNames() {
        assertEquals("Sale amount", changed(built("gst calculator"), "rename amount to sale amount").columns.first().name)
    }

    @Test fun theBestHearingIsChosen() {
        assertEquals("calculate profit after gst", Planner.bestOf(listOf("calculate profit after gst", "calculate prophet after just")))
    }
}
