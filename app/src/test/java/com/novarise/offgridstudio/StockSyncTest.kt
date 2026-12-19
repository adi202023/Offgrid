package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.OcrWord
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.engine.StockSync
import com.novarise.offgridstudio.engine.StockSync.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StockSyncTest {
    private val bakery = (Planner.build("Make an app for my bakery with item name, made, sold, wasted, cost price, selling price and profit") as Planner.Built).plan
    private fun key(n: String) = bakery.columns.first { it.name == n }.key
    private fun rec(item: String, made: Int, sold: Int, wasted: Int = 0) = Formula.fill(bakery, Record(values = mapOf(key("Item") to item, key("Made") to "$made", key("Sold") to "$sold", key("Wasted") to "$wasted", key("Cost price") to "20", key("Selling price") to "35")))
    private val app = BuiltApp(bakery, listOf(rec("Bread", 50, 40, 4), rec("Bun", 30, 10), rec("Milk", 20, 5)))
    private val today = LocalDate.of(2026, 12, 19)

    @Test fun findsTheColumnsOfAStockApp() {
        val t = StockSync.target(bakery)!!
        assertEquals("Item", t.item.name); assertEquals("Made", t.count.name); assertEquals("Remaining", t.remaining?.name)
        assertEquals("Sold", t.sold?.name); assertEquals("Cost price", t.price?.name); assertEquals("Date", t.date?.name)
        val shop = (Planner.build("track tshirt count sold remaining expenses with profit percentage") as Planner.Built).plan
        assertNotNull(StockSync.target(shop))
        assertNull(StockSync.target((Planner.build("make a counter for push ups") as Planner.Built).plan))
        for (ask in listOf("attendance app for my class with student name, roll number and days present", "attendance register for my staff", "marks of my students"))
            assertNull(ask, StockSync.target((Planner.build(ask) as Planner.Built).plan))
    }

    @Test fun readsBillLines() {
        fun l(s: String) = StockSync.parseLine(s)
        l("Bread 12 x 20 = 240")!!.let { assertEquals("Bread", it.name); assertEquals(12.0, it.qty, 0.0); assertEquals(20.0, it.price!!, 0.0) }
        l("2. Milk - 5 ltr")!!.let { assertEquals("Milk", it.name); assertEquals(5.0, it.qty, 0.0) }
        l("Sugar 5kg 45 225")!!.let { assertEquals("Sugar", it.name); assertEquals(5.0, it.qty, 0.0); assertEquals(45.0, it.price!!, 0.0) }
        l("Parle G 24")!!.let { assertEquals("Parle G", it.name); assertEquals(24.0, it.qty, 0.0) }
        l("Rice 25.5 kg")!!.let { assertEquals(25.5, it.qty, 0.0) }
        l("दूध १०")!!.let { assertEquals("दूध", it.name); assertEquals(10.0, it.qty, 0.0) }
        l("BRITANNIA CAKE 6")!!.let { assertEquals("Britannia Cake", it.name) }
        assertNull(l("TOTAL 1200")); assertNull(l("Grand Total: 1,240")); assertNull(l("CGST 9% 54")); assertNull(l("Bill No 123"))
        assertNull(l("Date 19/12/2026")); assertNull(l("Thank you visit again")); assertNull(l("Item Qty Rate Amount"))
    }

    @Test fun groupsWordsIntoLinesAndAddsRepeats() {
        val w = listOf(OcrWord("Bread", 10f, 100f, 80f, 120f), OcrWord("12", 200f, 102f, 230f, 121f),
            OcrWord("Bun", 10f, 150f, 60f, 170f), OcrWord("6", 200f, 151f, 215f, 169f), OcrWord("Breads", 10f, 200f, 90f, 220f), OcrWord("3", 200f, 201f, 215f, 219f))
        assertEquals(listOf("Bread 12", "Bun 6", "Breads 3"), StockSync.linesOf(w))
        val lines = StockSync.parse(StockSync.linesOf(w))
        assertEquals(2, lines.size); assertEquals(15.0, lines[0].qty, 0.0)
    }

    @Test fun billAddsToStock() {
        val ch = StockSync.plan(app, StockSync.parse(listOf("Bread 12", "Cake 8 x 25 = 200")), Mode.ADD)
        assertEquals(62.0, ch[0].after, 0.0); assertEquals(50.0, ch[0].before!!, 0.0)
        assertTrue(ch[1].isNew)
        val recs = StockSync.apply(app, ch, today).map { Formula.fill(bakery, it) }
        val bread = recs.first { it[key("Item")] == "Bread" }
        assertEquals("62", bread[key("Made")]); assertEquals("18", bread[key("Remaining")]); assertEquals("2026-12-19", bread[key("Date")])
        val cake = recs.first { it[key("Item")] == "Cake" }
        assertEquals("8", cake[key("Made")]); assertEquals("0", cake[key("Sold")]); assertEquals("8", cake[key("Remaining")]); assertEquals("25", cake[key("Cost price")])
        assertEquals(4, recs.size)
    }

    @Test fun countMakesRemainingExact() {
        // Bread: made 50, sold 40, wasted 4 → 6 left; the shelf has 3
        val ch = StockSync.plan(app, StockSync.parse(listOf("bread 3", "Buns 20")), Mode.SET)
        val recs = StockSync.apply(app, ch, today).map { Formula.fill(bakery, it) }
        assertEquals("3", recs.first { it[key("Item")] == "Bread" }[key("Remaining")])
        assertEquals("20", recs.first { it[key("Item")] == "Bun" }[key("Remaining")])
        assertEquals("15", recs.first { it[key("Item")] == "Milk" }[key("Remaining")])
    }

    @Test fun soldListAddsToSold() {
        val ch = StockSync.plan(app, StockSync.parse(listOf("Bread 5", "Samosa 4")), Mode.SOLD)
        assertEquals(45.0, ch[0].after, 0.0)
        assertTrue(!ch[1].include)
        val recs = StockSync.apply(app, ch, today)
        assertEquals(3, recs.size)
        assertEquals("45", recs.first { it[key("Item")] == "Bread" }[key("Sold")])
    }

    @Test fun soldItemNotInListCannotBeTicked() {
        val ch = StockSync.plan(app, StockSync.parse(listOf("Samosa 4")), Mode.SOLD)
        assertEquals(null, ch[0].column)
        val forced = ch.map { it.copy(include = true) }
        assertEquals(3, StockSync.apply(app, forced, today).size)
    }

    @Test fun twoEqualLinesAreTwoLines() {
        // the same line from two pages, kept apart: each is matched on its own, never both to one entry
        val l = StockSync.Line("Bread", 2.0)
        val ch = StockSync.plan(app, listOf(l, l), Mode.ADD)
        assertEquals(2, ch.size)
        assertTrue(ch.count { !it.isNew } == 1)
    }

    @Test fun namesMatchWithSlipsButNotOtherThings() {
        assertTrue(StockSync.likeness("Parle-G biscuit", "parle g") >= StockSync.MATCH_AT)
        assertTrue(StockSync.likeness("Bred", "Bread") >= StockSync.MATCH_AT)
        assertTrue(StockSync.likeness("Tomatoes", "tomato") >= StockSync.MATCH_AT)
        assertTrue(StockSync.likeness("Silk", "Milk") < StockSync.MATCH_AT)
        assertTrue(StockSync.likeness("Bun", "Bread") < StockSync.MATCH_AT)
        assertTrue(StockSync.likeness("Rice", "Rice flour") < 1.0)
    }
}
