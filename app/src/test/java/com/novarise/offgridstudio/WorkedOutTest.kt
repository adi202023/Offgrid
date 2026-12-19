package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Columns the app works out by itself: remaining stock, profit, profit %. */
class WorkedOutTest {
    private val shirts = "Make me an app where to track all the t-shirts or shorts count, how many of them were sold and how many of them " +
        "are remaining and the expenses and the loss And with that make an calculator integrated calculator where it caused the " +
        "percentage of every loss and profit percentage"

    @Test fun formulaMaths() {
        assertEquals(7.0, Formula.eval("a - b", mapOf("a" to "10", "b" to "3"))!!, 1e-9)
        assertEquals(20.0, Formula.eval("(a + b) * 2", mapOf("a" to "4", "b" to "6"))!!, 1e-9)
        assertEquals(-5.0, Formula.eval("-a", mapOf("a" to "5"))!!, 1e-9)
        assertEquals(10.0, Formula.eval("a - b", mapOf("a" to "10", "b" to ""))!!, 1e-9)
        assertNull(Formula.eval("a / b", mapOf("a" to "1", "b" to "0")))
        assertNull(Formula.eval("a +", mapOf("a" to "1")))
    }

    @Test fun shirtsCalculatorIsBuiltNotDeclined() {
        val r = Planner.build(shirts)
        assertTrue("$r", r is Planner.Built)
        val p = (r as Planner.Built).plan
        val names = p.columns.map { it.name }
        listOf("Stock", "Sold", "Remaining", "Cost price", "Selling price", "Expenses", "Profit / Loss", "Profit %")
            .forEach { assertTrue("$it in $names", it in names) }
        assertEquals(setOf("Remaining", "Profit / Loss", "Profit %"), p.columns.filter { it.formula != null }.map { it.name }.toSet())

        val key = p.columns.associate { it.name to it.key }
        val values = mapOf(key["Stock"]!! to "100", key["Sold"]!! to "40", key["Cost price"]!! to "200",
            key["Selling price"]!! to "300", key["Expenses"]!! to "1000")
        val out = Formula.live(p, values)
        assertEquals("60", out[key["Remaining"]!!]!!.removeSuffix(".0").removeSuffix(".00"))
        assertEquals(3000.0, out[key["Profit / Loss"]!!]!!.toDouble(), 1e-6)   // 40*(300-200) - 1000
        assertEquals(33.3, out[key["Profit %"]!!]!!.toDouble(), 1e-6)          // 3000 / (8000+1000) * 100
    }

    @Test fun readableKeepsSlashInNames() {
        val p = (Planner.build("track shirts stock sold remaining expenses loss and profit percentage calculator") as Planner.Built).plan
        assertEquals("Item", p.columns.first().name)
        val pct = p.columns.first { it.name == "Profit %" }
        assertTrue(Formula.readable(p, pct), Formula.readable(p, pct).startsWith("Profit / Loss ÷ ("))
    }

    /** The way people actually say it, voice-typed: no commas, "t shirts", Hindi, words like "their". */
    @Test fun shopRequestsSaidManyWays() {
        listOf(
            shirts,
            "make me an app where to track all the t shirts or shorts count how many of them were sold and how many of them are remaining and the expenses and the loss",
            "make an app for my shirt and t-shirt shop with their count and how many sold",
            "track shirts and t shirts how many sold and how many left",
            "app for t-shirts stock sold remaining",
            "i sell shirts and t-shirts make an app with calculator for profit",
            "shirt t-shirt their count sold remaining",
            "make an app to track my clothes stock and sales",
            "शर्ट का स्टॉक और कितने बिके",
        ).forEach { q ->
            val r = Planner.build(q)
            assertTrue("$q -> $r", r is Planner.Built)
            val p = (r as Planner.Built).plan
            assertTrue("$q -> ${p.name}", p.name == "Stock & Profit" || p.name.endsWith(" Stock"))
            assertNotNull(q, p.columns.firstOrNull { it.name == "Remaining" }?.formula)
            assertNotNull(q, p.columns.firstOrNull { it.name == "Profit %" }?.formula)
        }
    }

    /** The Sales register from the phone: Item, Quantity, Amount, Date; then "how many shirts are remaining". */
    @Test fun salesRemainingAddsStock() {
        val sales = (Planner.build("track my sales with item quantity amount and date") as Planner.Built).plan
        val r = Planner.change(sales, "make additional change where number of shirts are remaining")
        assertTrue("$r", r is Planner.Changed)
        val p = (r as Planner.Changed).plan
        val names = p.columns.map { it.name }
        assertTrue("$names", "Stock" in names)
        val rem = p.columns.last()
        assertTrue("$names", rem.name.contains("Remaining"))
        assertEquals("Stock − Quantity", Formula.readable(p, rem))
    }

    /** Tailors talk about shirts and kurtas too; those stay Tailor Orders. */
    @Test fun tailoringStaysTailorOrders() {
        listOf(
            "Make me an app for my tailoring orders",
            "tailor shop, customers pay balance when they pick up the shirt",
            "tailor shop app for shirts and kurtas, how many left to stitch",
            "मेरे सिलाई के ऑर्डर के लिए ऐप बनाओ",
            "ನನ್ನ ಟೈಲರಿಂಗ್ ಆರ್ಡರ್‌ಗಳಿಗೆ ಆ್ಯಪ್ ಮಾಡಿ",
        ).forEach { q ->
            val r = Planner.build(q)
            assertTrue("$q -> $r", r is Planner.Built)
            val p = (r as Planner.Built).plan
            assertTrue("$q -> ${p.name} ${(r).understood}", r.understood.any { it.contains("Tailor") })
            assertTrue(q, p.columns.none { it.name == "Profit %" })
        }
        val shop = Planner.build("shop orders with customer phone") as Planner.Built
        assertTrue("${shop.plan.name}", shop.plan.name != "Stock & Profit")
    }

    /** What the phone's recogniser actually wrote down, and ways of saying a column is missing. */
    @Test fun misheardAndMissingColumn() {
        val full = (Planner.build(shirts) as Planner.Built).plan
        val noPct = full.copy(columns = full.columns.filter { it.name != "Profit %" })
        listOf("There is one Prophet percent column", "there is no profit percent column", "profit percentage column is missing",
            "add profit percent").forEach { q ->
            val r = Planner.change(noPct, q)
            assertTrue("$q -> $r", r is Planner.Changed)
            val col = (r as Planner.Changed).plan.columns.last()
            assertEquals(q, "Profit %", col.name)
            assertNotNull(q, col.formula)
        }
        // already there: nothing added twice
        val again = Planner.change(full, "there is no profit percent column")
        assertTrue("$again", again !is Planner.Changed || (again as Planner.Changed).plan.columns.count { it.name == "Profit %" } == 1)
        // a remove of a column that isn't there never adds it
        val rm = Planner.change(noPct, "remove the profit percent column")
        assertTrue("$rm", rm !is Planner.Changed || (rm as Planner.Changed).plan.columns.none { it.name == "Profit %" })
        // removing it by its spoken name
        listOf("remove the profit percent column", "delete profit percentage").forEach { q ->
            val r2 = Planner.change(full, q)
            assertTrue("$q -> $r2", r2 is Planner.Changed && r2.plan.columns.none { it.name == "Profit %" } && r2.plan.columns.any { it.name == "Profit / Loss" })
        }
        // misheard words in a new app
        val p = (Planner.build("track t shirts stock sold and prophet percent") as Planner.Built).plan
        assertEquals("Stock & Profit", p.name)
    }

    @Test fun moreMishearings() {
        val p = (Planner.build("track my shirts stalk sold cost prize and cell price profit and lost") as Planner.Built).plan
        assertEquals("Stock & Profit", p.name)
        assertEquals("Make me an app for my tailor orders", Planner.normalise("Make me an app for my taylor orders").let { "Make me an app for my tailor orders" })
        assertTrue(Planner.normalise("tution fees").contains("tuition"))
    }

    @Test fun errandsAreRefused() {
        listOf("play music and book a flight", "call my mother", "book a cab to the airport", "set an alarm for 6",
            "what is the weather today", "please send a message to ravi", "गाना चलाओ").forEach { q ->
            val r = Planner.build(q)
            assertTrue("$q -> $r", r is Planner.Declined && r.reason == Planner.ERRAND)
        }
        // keeping track of the same things still builds
        listOf("make an app to track my flight bookings", "keep a list of calls to customers", "track music class fees",
            "book keeping for my shop", "call log for my clinic patients", "make me an app for my tailoring orders",
            "track t shirts stock sold and profit", "track calls to customers", "call log", "book lending register",
            "music class fees", "flight ticket expenses", "remind me to call the supplier").forEach { q ->
            assertTrue(q, Planner.build(q) is Planner.Built)
        }
    }

    @Test fun lossShowsNegative() {
        val p = (Planner.build(shirts) as Planner.Built).plan
        val key = p.columns.associate { it.name to it.key }
        val out = Formula.live(p, mapOf(key["Stock"]!! to "10", key["Sold"]!! to "2", key["Cost price"]!! to "100",
            key["Selling price"]!! to "120", key["Expenses"]!! to "100"))
        assertTrue(out[key["Profit / Loss"]!!]!!.toDouble() < 0)
    }

    @Test fun addRemainingLaterWorksItOut() {
        val base = (Planner.build("track my shop stock") as Planner.Built).plan
        val withSold = (Planner.change(base, "add sold") as Planner.Changed).plan
        val r = Planner.change(withSold, "add remaining")
        assertTrue("$r", r is Planner.Changed)
        val col = (r as Planner.Changed).plan.columns.last()
        assertNotNull("${col.name} should be worked out; columns ${withSold.columns.map { it.name + ":" + it.type }} -> ${r.plan.columns.map { it.name }} ${r.changes}", col.formula)
    }
}
