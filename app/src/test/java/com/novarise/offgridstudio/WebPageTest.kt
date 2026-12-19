package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.BuiltApp
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.i18n.I18n
import com.novarise.offgridstudio.i18n.Lang
import com.novarise.offgridstudio.platform.Export
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Websites, made offline: a request for one gives an app whose entries become a one-page site. */
class WebPageTest {
    private fun built(r: String) = (Planner.build(r) as? Planner.Built)?.plan ?: error("not built: $r -> ${Planner.build(r)}")

    @Test fun websiteRequestsBuildAPageApp() {
        val kinds = mapOf(
            "make a website for my restaurant menu" to "Menu",
            "website for my salon" to "Services",
            "web page for my tuition classes" to "Timetable",
            "wedding website" to "Event Schedule",
            "website for my saree shop" to "Catalogue",
            "मेरे होटल के लिए वेबसाइट बनाओ" to "Menu",
            "मेरी दुकान की वेबसाइट" to "Catalogue",
            "ಮದುವೆಗೆ ವೆಬ್‌ಸೈಟ್ ಮಾಡಿ" to "Event Schedule",
            "ನಮ್ಮ ಹೋಟೆಲ್ ಮೆನು ವೆಬ್‌ಸೈಟ್" to "Menu",
        )
        kinds.forEach { (ask, kind) ->
            val p = built(ask)
            assertTrue("$ask makes a page", p.site)
            val cols = p.columns.map { it.name }
            val expect = when (kind) {
                "Menu" -> "Dish"; "Services" -> "Service"; "Timetable" -> "Class"; "Event Schedule" -> "Event"; else -> "Product"
            }
            assertTrue("$ask -> $cols", expect in cols)
            assertNull("$ask: a page lists prices, it doesn't add them up", p.totalKey)
        }
    }

    @Test fun ownNameKeptAndPlainListOtherwise() {
        val p = built("website for sharma bakery")
        assertEquals("Sharma Bakery", p.name)
        val q = built("make me a website")
        assertTrue(q.site)
        assertEquals(listOf("Item", "Price", "Details"), q.columns.map { it.name }.take(3))
    }

    @Test fun ordinaryAppsHaveNoPage() {
        assertFalse(built("tailoring orders with phone").site)
        assertFalse(built("salon appointments").site)
        assertEquals("Menu", built("restaurant menu").name)
    }

    @Test fun changeAddsAndRemovesThePage() {
        val p = built("tailoring orders")
        val c = Planner.change(p, "make a web page for this") as Planner.Changed
        assertTrue(c.plan.site)
        val d = Planner.change(c.plan, "remove the website") as Planner.Changed
        assertFalse(d.plan.site)
    }

    @Test fun pageSurvivesSaving() {
        val p = built("website for my salon").copy(siteAbout = "Open 9 to 9", sitePhone = "9845012345")
        val back = AppPlan.fromJson(JSONObject(p.toJson().toString()))
        assertTrue(back.site); assertEquals("Open 9 to 9", back.siteAbout); assertEquals("9845012345", back.sitePhone)
        assertTrue(p.parts().contains("Web page"))
    }

    private fun menuApp(): BuiltApp {
        val p = built("make a website for my restaurant menu").copy(siteAbout = "Near <bus> stand", sitePhone = "9845012345")
        fun k(n: String) = p.columns.first { it.name == n }.key
        val recs = listOf(
            Record(values = mapOf(k("Dish") to "Masala Dosa", k("Price") to "60", k("Details") to "With chutney and sambar", k("Available") to "yes")),
            Record(values = mapOf(k("Dish") to "Idli", k("Price") to "40", k("Available") to "no")),
        )
        return BuiltApp(p, recs)
    }

    @Test fun pageIsSelfContainedAndSafe() {
        I18n.use(Lang.EN)
        val h = Export.html(menuApp(), LocalDate.of(2026, 12, 18))
        assertTrue(h.startsWith("<!DOCTYPE html>"))
        assertTrue(h.contains("Masala Dosa")); assertTrue(h.contains("₹60"))
        assertTrue("phone is a call link", h.contains("href=\"tel:9845012345\""))
        assertTrue("text is escaped", h.contains("Near &lt;bus&gt; stand"))
        assertTrue("not available is marked", h.contains("class=\"off\"") && h.contains("Not available"))
        assertFalse("nothing loads from the internet", Regex("(src|href)=\"https?:").containsMatchIn(h) || h.contains("@import") || h.contains("url("))
    }

    @Test fun pageInHindiAndKannada() {
        try {
            I18n.use(Lang.HI)
            val h = Export.html(menuApp(), LocalDate.of(2026, 12, 18))
            assertTrue(h.contains("lang=\"hi\"")); assertTrue(h.contains("<title>मेनू</title>")); assertTrue(h.contains("₹६०")); assertTrue(h.contains("उपलब्ध नहीं"))
            I18n.use(Lang.KN)
            val k = Export.html(menuApp(), LocalDate.of(2026, 12, 18))
            assertTrue(k.contains("lang=\"kn\"")); assertTrue(k.contains("ಮೆನು")); assertTrue(k.contains("₹೬೦"))
        } finally { I18n.use(Lang.EN) }
    }

    @Test fun spreadsheetKeepsNumbersUsable() {
        try {
            I18n.use(Lang.HI)
            val p = built("milk delivery with phone")
            fun k(t: FieldType) = p.columns.first { it.type == t }.key
            val app = BuiltApp(p, listOf(
                Record(values = mapOf(p.titleColumn!!.key to "Ramesh, Jr", k(FieldType.MONEY) to "1,200", k(FieldType.PHONE) to "9845012345")),
                Record(values = mapOf(p.titleColumn!!.key to "Sita \"S\"", k(FieldType.MONEY) to "300")),
            ))
            val csv = Export.csv(app)
            assertTrue("BOM for Excel", csv.startsWith("﻿"))
            val lines = csv.removePrefix("﻿").trimEnd().split("\r\n")
            assertTrue("header translated: ${lines[0]}", lines[0].contains("नाम"))
            assertTrue("comma quoted", lines.any { it.startsWith("\"Ramesh, Jr\"") })
            assertTrue("quote doubled", lines.any { it.startsWith("\"Sita \"\"S\"\"\"") })
            assertTrue("amount plain: $lines", lines.any { it.contains(",1200") })
            assertTrue("total row", lines.last().startsWith("कुल") && lines.last().contains("1500"))
        } finally { I18n.use(Lang.EN) }
    }

    @Test fun fileNamesKeepTheirScript() {
        val p = built("website for my salon")
        assertEquals("Services.html", Export.fileName(p, "html"))
        try { I18n.use(Lang.KN); assertEquals("ಸೇವೆಗಳು.pdf", Export.fileName(p, "pdf")) } finally { I18n.use(Lang.EN) }
    }
}
