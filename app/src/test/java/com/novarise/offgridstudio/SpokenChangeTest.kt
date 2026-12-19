package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spoken changes find the column meant, however it is said, and name new columns cleanly. */
class SpokenChangeTest {
    private val gst = (Planner.build("gst calculator") as Planner.Built).plan
    /** The calculator as it was on the phone: an earlier request left a "Profit % Based" box. */
    private val withBad = gst.copy(columns = gst.columns + Column("profit_based", "Profit % Based", FieldType.TEXT))

    private fun changed(p: AppPlan, r: String) = (Planner.change(p, r) as? Planner.Changed)?.plan ?: error("not changed: $r -> ${Planner.change(p, r)}")
    private fun names(p: AppPlan) = p.columns.map { it.name }
    private fun live(p: AppPlan, vararg v: Pair<String, String>): Map<String, String> {
        val byName = v.associate { (n, x) -> p.columns.first { it.name == n }.key to x }
        val out = Formula.live(p, byName)
        return p.columns.filter { it.formula != null }.associate { it.name to (out[it.key] ?: "") }
    }

    @Test fun theSentenceFromThePhone() {
        val p = changed(withBad, "Remove the profit percentage column and add up a new column for profit percent let it calculate by itself based on my expenses")
        assertEquals(listOf("Amount", "GST %", "Expenses", "GST", "Total with GST", "Profit", "Profit %"), names(p))
        val pct = p.columns.first { it.name == "Profit %" }
        assertEquals(FieldType.NUMBER, pct.type); assertNotNull(pct.formula)
        val out = live(p, "Amount" to "1500", "GST %" to "18", "Expenses" to "1000")
        assertEquals(500.0, out["Profit"]!!.toDouble(), 0.01)
        assertEquals(50.0, out["Profit %"]!!.toDouble(), 0.01)
    }

    @Test fun percentSaidAnyWayFindsTheColumn() {
        listOf("remove profit percentage", "delete the profit % column", "remove the profit percent column", "remove profit per cent",
            "remove the profit percentage based column", "drop profit pct", "प्रॉफिट परसेंट कॉलम हटाओ", "मुनाफा प्रतिशत हटाओ", "ಲಾಭ ಶೇಕಡಾ ಕಾಲಮ್ ತೆಗೆದುಹಾಕಿ").forEach {
            assertTrue(it, "Profit % Based" !in names(changed(withBad, it)))
        }
    }

    @Test fun shortNamesFindLongColumns() {
        assertTrue("Total with GST" !in names(changed(gst, "remove total column")))
        assertTrue("Total with GST" !in names(changed(gst, "कुल हटाओ")))
        val two = gst.copy(columns = gst.columns + Column("p1", "Profit", FieldType.MONEY) + Column("p2", "Profit %", FieldType.NUMBER))
        assertEquals(listOf("Profit %"), names(changed(two, "remove profit")).filter { it.startsWith("Profit") })
        assertEquals(listOf("Profit"), names(changed(two, "remove profit percentage")).filter { it.startsWith("Profit") })
    }

    @Test fun newColumnNamesLeaveOutHowTheyAreWorkedOut() {
        listOf("add profit percentage based on my expenses", "add a profit percent column that calculates by itself from my expenses",
            "add up a new column for profit percent let it calculate by itself based on my expenses", "add profit % automatically").forEach {
            val n = names(changed(gst, it))
            assertTrue("$it -> $n", "Profit %" in n && n.none { c -> c.contains("Based") || c == "Up" || c.contains("Itself") })
        }
    }

    @Test fun replaceSwapsTheColumn() {
        val p = changed(withBad, "replace profit percentage with profit percent based on expenses")
        assertTrue("Profit % Based" !in names(p)); assertNotNull(p.columns.first { it.name == "Profit %" }.formula)
    }

    @Test fun renameByChange() {
        val p = changed(gst, "change the amount column to price")
        assertTrue("Price" in names(p) && "Amount" !in names(p))
    }

    @Test fun columnsOthersNeedGoOnWithout() {
        // without GST % there is no GST to work out: it goes too, and the total is just the amount
        val p = changed(gst, "remove gst percent column")
        assertEquals(listOf("Amount", "Total with GST"), names(p))
        assertEquals("1000", live(p, "Amount" to "1000")["Total with GST"]!!.removeSuffix(".0"))
    }

    @Test fun compoundRequestsDoEveryPart() {
        val rec = (Planner.build("customer orders with name phone and amount") as Planner.Built).plan
        val p = changed(rec, "remove phone and add address")
        assertTrue("Phone" !in names(p) && names(p).any { it.contains("Address") })
        // a list of things to add is one change, not several
        val q = changed(rec, "add email and address")
        assertTrue(names(q).any { it.contains("Address") })
    }

    @Test fun profitOnSalesWhenAsked() {
        val p = changed(gst, "add profit margin percent based on sales")
        assertTrue(p.columns.first { it.name.endsWith("%") && it.name.contains("Margin", true) || it.name == "Profit %" }.formula!!.contains("amount"))
    }

    @Test fun noFalseMatch() {
        val rec = (Planner.build("customer orders with name phone and amount") as Planner.Built).plan
        assertTrue(Planner.change(rec, "remove gst column") is Planner.Declined)
    }

    private val stock = (Planner.build("i sell shirts and t-shirts, track stock sold remaining expenses profit with gst") as Planner.Built).plan
    private val orders = (Planner.build("customer orders with name phone and amount") as Planner.Built).plan

    @Test fun everydayWaysToRemove() {
        assertTrue("Phone" !in names(changed(orders, "get rid of phone")))
        assertTrue("Date" !in names(changed(orders, "take out the date column")))
        assertEquals(orders.columns.size - 1, changed(orders, "remove the last column").columns.size)
        assertTrue("Profit after GST" !in names(changed(stock, "remove profit after gst")))
        // words that name something else are not ignored: no "GST on profit" in a plain GST calculator
        assertTrue(Planner.change(gst, "remove the gst on profit") is Planner.Declined)
        assertTrue(Planner.change(gst, "remove profit after gst") is Planner.Declined)
    }

    @Test fun percentStaysAPercent() {
        val d = changed(orders, "add discount percent").columns.last()
        assertEquals("Discount %", d.name); assertEquals(FieldType.NUMBER, d.type); assertNull(d.formula)
        assertNull(changed(stock, "add discount percent").columns.last().formula)
    }

    @Test fun addingDoesNotMoveTheTotal() {
        assertEquals(stock.totalKey, changed(stock, "add total profit").totalKey)
    }

    @Test fun profitIsWorkedOutWhenAsked() {
        val p = changed(orders, "i want a profit column")
        assertEquals("amount - expenses", p.columns.first { it.name == "Profit" }.formula)
        val r = Planner.change(stock, "i want a profit column")
        assertTrue(r is Planner.Declined && (r as Planner.Declined).reason.contains("Profit / Loss"))
    }

    @Test fun replaceKeepsCalculationsWorking() {
        val p = changed(stock, "replace expenses with cost price")
        assertTrue("Expenses" !in names(p) && "Profit / Loss" in names(p))
        assertTrue(p.columns.none { it.formula?.contains("expenses") == true })
        val q = changed(orders, "replace amount with price")
        assertEquals(listOf("Name", "Item", "Price", "Date", "Phone"), names(q))
        val r = Planner.change(orders, "replace expenses with cost price")
        assertTrue(r is Planner.Declined && (r as Planner.Declined).reason.contains("no \"expenses\" column"))
    }

    @Test fun whichPriceIsKept() {
        val p = changed(gst, "add cost price")
        assertEquals("Cost price", p.columns.last().name)
        assertEquals("Selling price", changed(orders, "add selling price").columns.last().name)
    }

    private val people = (Planner.build("customer orders with name phone and amount") as Planner.Built).plan
    private val register = (Planner.build("i sell shirts and t-shirts, track stock sold remaining expenses profit with gst") as Planner.Built).plan

    @Test fun theSentenceInHindiKannadaAndHinglish() {
        listOf(
            "प्रॉफिट परसेंटेज कॉलम हटाओ और प्रॉफिट परसेंट का नया कॉलम जोड़ो जो मेरे खर्चे के हिसाब से अपने आप निकले",
            "मुनाफा प्रतिशत हटाओ और मेरे खर्चे के हिसाब से मुनाफा प्रतिशत जोड़ो",
            "ಲಾಭ ಶೇಕಡಾ ಕಾಲಮ್ ತೆಗೆದುಹಾಕಿ ಮತ್ತು ನನ್ನ ಖರ್ಚಿನ ಆಧಾರದ ಮೇಲೆ ಲಾಭ ಶೇಕಡಾ ಕಾಲಮ್ ಸೇರಿಸಿ",
            "profit percent hatao aur expenses ke hisaab se profit percent jodo",
        ).forEach { r ->
            val p = changed(withBad, r)
            assertEquals(r, listOf("Amount", "GST %", "Expenses", "GST", "Total with GST", "Profit", "Profit %"), names(p))
            val out = live(p, "Amount" to "1500", "GST %" to "18", "Expenses" to "1000")
            assertEquals(r, 50.0, out["Profit %"]!!.toDouble(), 0.01)
        }
    }

    @Test fun newColumnsSaidInHindiOrKannadaGetEnglishNames() {
        mapOf("प्रॉफिट परसेंट जोड़ो" to "Profit %", "मुनाफा प्रतिशत का कॉलम जोड़ो" to "Profit %", "ಲಾಭ ಶೇಕಡಾ ಸೇರಿಸಿ" to "Profit %",
            "डिस्काउंट परसेंट जोड़ो" to "Discount %", "मुनाफा जोड़ो" to "Profit").forEach { (r, n) ->
            val p = changed(gst, r)
            assertEquals(r, n, p.columns.last().name)
            assertTrue(r, p.columns.all { c -> c.key.all { it.code < 128 } })
        }
        assertEquals("Notes", changed(people, "नोट्स का कॉलम जोड़ो").columns.last().name)
        assertEquals(FieldType.NUMBER, changed(people, "ಡಿಸ್ಕೌಂಟ್ ಶೇಕಡಾ ಸೇರಿಸಿ").columns.last().type)
        // on sales when that is what was said
        val s = changed(people, "मेरी बिक्री के हिसाब से मुनाफा प्रतिशत जोड़ो")
        assertEquals("profit / amount * 100", s.columns.last().formula)
    }

    @Test fun replaceAndRenameInEveryLanguage() {
        val hi = changed(register, "खर्चे की जगह लागत कर दो")
        assertTrue(names(hi).contains("Cost") && !names(hi).contains("Expenses"))
        assertEquals(FieldType.MONEY, hi.columns.first { it.name == "Cost" }.type)
        assertEquals("Price", changed(people, "amount ki jagah price daalo").columns[2].name)
        listOf("आइटम का नाम बदलो प्रोडक्ट", "आइटम का नाम बदलकर प्रोडक्ट कर दो", "ಐಟಂ ಹೆಸರನ್ನು ಪ್ರಾಡಕ್ಟ್ ಎಂದು ಬದಲಿಸಿ", "item ka naam badal ke product karo").forEach {
            assertEquals(it, listOf("Name", "Product", "Amount", "Date", "Phone"), names(changed(people, it)))
        }
    }

    @Test fun removingInEveryLanguage() {
        val noPhone = listOf("Name", "Item", "Amount", "Date")
        listOf("फोन हटाओ", "ಫೋನ್ ತೆಗೆದುಹಾಕಿ", "आखिरी कॉलम हटाओ", "ಕೊನೆಯ ಕಾಲಮ್ ತೆಗೆದುಹಾಕಿ", "last column hatao", "phone number delete kar do", "ग्राहक का फोन नंबर हटाओ")
            .forEach { assertEquals(it, noPhone, names(changed(people, it))) }
        listOf("दूसरा कॉलम हटाओ", "ಎರಡನೇ ಕಾಲಮ್ ತೆಗೆದುಹಾಕಿ").forEach { assertEquals(it, listOf("Name", "Amount", "Date", "Phone"), names(changed(people, it))) }
        listOf("कुल हटाओ", "ಒಟ್ಟು ತೆಗೆದುಹಾಕಿ").forEach { assertEquals(it, listOf("Amount", "GST %", "GST"), names(changed(gst, it))) }
        listOf("फोन हटाओ और पता जोड़ो", "ಫೋನ್ ತೆಗೆದುಹಾಕಿ ಮತ್ತು ವಿಳಾಸ ಸೇರಿಸಿ", "phone hatao aur address jodo")
            .forEach { assertEquals(it, noPhone + "Address", names(changed(people, it))) }
    }

    @Test fun dropdownVerbIsNotAChoice() {
        val p = changed(people, "आइटम को ड्रॉपडाउन बना दो शर्ट और पैंट")
        assertEquals(listOf("शर्ट", "पैंट"), p.columns.first { it.name == "Item" }.options)
        assertTrue(Planner.change(people, "अमाउंट को ड्रॉपडाउन कर दो") is Planner.Declined)
    }
}
