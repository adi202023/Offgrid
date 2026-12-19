package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.engine.Publish
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PublishTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun plan(s: String) = (Planner.build(s) as Planner.Built).plan

    private val shopPlan = plan("price list for my shop with item name, price, available and photo of each item").copy(siteAbout = "Fresh every morning\nOpen 7 to 9", sitePhone = "98450 12345")
    private fun k(n: String) = shopPlan.columns.first { it.name == n }.key
    private val shop = BuiltApp(shopPlan, listOf(
        Record(values = mapOf(k("Item") to "Bread", k("Price") to "40", k("Available") to "yes")),
        Record(values = mapOf(k("Item") to "Cake <script>alert(1)</script>", k("Price") to "350", k("Available") to "no")),
        Record(values = mapOf(k("Item") to "दूध", k("Price") to "28")),
    ))

    @Test fun packsAndUnpacksAnyText() {
        listOf("", "a", "Bread 40 ₹ दूध ಹಾಲು 😀", "x".repeat(100_000)).forEach { assertEquals(it, Publish.unpack(Publish.pack(it))) }
        assertTrue(Publish.pack("hello").all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test fun photosAndCustomerPhonesAreNotShownByDefault() {
        val credit = plan("customer name, phone number, amount due and due date, remind me")
        val d = Publish.defaults(credit)
        assertFalse(credit.columns.filter { it.type == FieldType.PHONE }.any { it.key in d })
        // what customers owe is the shop's business, not the public's
        assertFalse(credit.columns.first { it.type == FieldType.MONEY }.key in d)
        assertTrue(credit.titleColumn!!.key in d)
        assertFalse(shopPlan.columns.filter { it.type == FieldType.PHOTO }.any { it.key in Publish.defaults(shopPlan) })
        // a photo can't be put on the page even when asked for
        val photo = shopPlan.columns.first { it.type == FieldType.PHOTO }
        val all = shopPlan.columns.map { it.key }.toSet()
        assertFalse(Publish.json(shop, all, today = today).getJSONArray("k").toString().contains("\"i\""))
        assertFalse(Publish.json(shop, all, today = today).getJSONArray("h").toString().contains(photo.name))
    }

    @Test fun thePageHoldsWhatTheOwnerTicked() {
        val page = Publish.page(shop, Publish.defaults(shopPlan), today)
        assertTrue(page.link.startsWith(Publish.VIEWER_URL + "#d="))
        assertEquals(3, page.shown); assertEquals(0, page.left); assertTrue(page.fitsQr)
        val o = JSONObject(Publish.unpack(page.link.substringAfter("#d=")))
        assertEquals(1, o.getInt("v"))
        assertEquals("9845012345", o.getString("p"))
        assertEquals("Fresh every morning\nOpen 7 to 9", o.getString("a"))
        val h = o.getJSONArray("h"); val r = o.getJSONArray("r")
        assertEquals("Item", h.getString(o.getInt("ti"))); assertEquals("Price", h.getString(o.getInt("pi"))); assertEquals("Available", h.getString(o.getInt("ci")))
        // open entries first; values are as people read them; "not available" rows are marked
        val rows = (0 until r.length()).map { r.getJSONArray(it) }
        val bread = rows.first { it.getString(o.getInt("ti")) == "Bread" }
        assertEquals("₹40", bread.getString(o.getInt("pi"))); assertEquals(1, bread.getInt(h.length()))
        assertEquals(0, rows.first { it.getString(o.getInt("ti")).startsWith("Cake") }.getInt(h.length()))
        assertEquals(1, rows.first { it.getString(o.getInt("ti")) == "दूध" }.getInt(h.length()))
        // what is on offer comes first, in the order it was written
        assertEquals(listOf("Bread", "दूध"), rows.take(2).map { it.getString(o.getInt("ti")) })
        // a "Paid" tick is not an availability tick
        val paid = plan("customer name, amount and paid")
        val pk = paid.columns.first { it.type == FieldType.CHECK }
        assertEquals(-1, Publish.json(BuiltApp(paid, listOf(Record(values = mapOf(paid.titleColumn!!.key to "Ravi", pk.key to "no")))), paid.columns.map { it.key }.toSet(), today = today).getInt("ci"))
    }

    @Test fun aLongRegisterKeepsItsNewestEntries() {
        val p = plan("customer name, item, amount and date")
        fun key(n: String) = p.columns.first { it.name == n }.key
        val many = (1..3000).map { i ->
            Record(values = mapOf(key("Name") to "Customer number $i with a long name ${i * 7919}", key("Item") to "Item $i ${(i * 31).toString(16)}",
                key("Amount") to "${i * 13 % 997}", key("Date") to today.minusDays((i % 400).toLong()).toString()))
        }
        val page = Publish.page(BuiltApp(p, many), Publish.defaults(p), today)
        assertTrue(page.link.length <= Publish.MAX_LINK)
        assertTrue(page.left > 0); assertEquals(3000, page.shown + page.left)
        assertFalse(page.fitsQr)
        val o = JSONObject(Publish.unpack(page.link.substringAfter("#d=")))
        assertEquals(page.left, o.getInt("more")); assertEquals(page.shown, o.getJSONArray("r").length())
        // the newest entries are the ones kept, newest first, and the total still counts all 3000
        val di = (0 until o.getJSONArray("h").length()).first { o.getJSONArray("h").getString(it) == "Date" }
        assertTrue(o.getJSONArray("r").getJSONArray(0).getString(di).startsWith("19 Dec"))
        val all = many.sumOf { it[key("Amount")].toDouble() }
        assertTrue(o.getString("t").replace(",", "").endsWith(all.toLong().toString()))
    }

    @Test fun totalsAndFormulasArePublished() {
        val b = plan("Make an app for my bakery with item name, made, sold, wasted, cost price, selling price and profit")
        fun key(n: String) = b.columns.first { it.name == n }.key
        val recs = listOf(Formula.fill(b, Record(values = mapOf(key("Item") to "Bread", key("Made") to "50", key("Sold") to "40", key("Wasted") to "4", key("Cost price") to "20", key("Selling price") to "35"))))
        val o = Publish.json(BuiltApp(b, recs), Publish.defaults(b), today = today)
        assertEquals("Selling price", Publish.priceOf(b.columns)?.name)
        val h = o.getJSONArray("h"); val row = o.getJSONArray("r").getJSONArray(0)
        assertEquals("6", row.getString((0 until h.length()).first { h.getString(it) == "Remaining" }))
        assertEquals("Selling price", h.getString(o.getInt("pi")))
        val names = (0 until h.length()).map { h.getString(it) }
        assertFalse(names.contains("Cost price")); assertFalse(names.contains("Profit")); assertFalse(names.contains("Wasted"))
        assertTrue(names.containsAll(listOf("Item", "Made", "Sold", "Remaining")))
    }

    @Test fun anEmptyAppStillMakesAPage() {
        val page = Publish.page(BuiltApp(shopPlan, emptyList()), Publish.defaults(shopPlan), today)
        assertEquals(0, page.shown)
        assertEquals(0, JSONObject(Publish.unpack(page.link.substringAfter("#d="))).getJSONArray("r").length())
    }
}
