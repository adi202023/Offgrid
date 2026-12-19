package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewKindsTest {
    private fun built(r: String) = (Planner.build(r) as? Planner.Built)?.plan ?: error("not built: $r -> ${Planner.build(r)}")

    @Test fun oldPlansStillLoadAsRecords() {
        val o = built("tailor orders").toJson().apply { remove("kind"); remove("seconds"); remove("daily") }
        val p = AppPlan.fromJson(org.json.JSONObject(o.toString()))
        assertEquals(AppPlan.KIND_RECORDS, p.kind); assertEquals(0, p.seconds); assertEquals(false, p.daily)
        assertEquals(AppPlan.KIND_TIMER, AppPlan.fromJson(built("set a timer for 5 minutes").toJson()).kind)
    }

    @Test fun recordRequestsAreNotTakenOver() {
        listOf("track tshirt count sold remaining", "shop stock with total and time", "count of customers per day register",
            "stock and profit for shirts with a calculator").forEach { assertEquals(it, AppPlan.KIND_RECORDS, built(it).kind) }
    }

    @Test fun calculators() {
        listOf("gst calculator", "emi calculator", "bmi calculator", "a calculator").forEach { assertEquals(it, AppPlan.KIND_CALCULATOR, built(it).kind) }
    }

    @Test fun timersAndCounters() {
        val t = built("set a timer for 5 minutes"); assertEquals(AppPlan.KIND_TIMER, t.kind); assertEquals(300, t.seconds)
        assertEquals(AppPlan.KIND_TIMER, built("stopwatch for my runs").kind)
        val c = built("counter for push ups and squats"); assertEquals(AppPlan.KIND_COUNTER, c.kind)
        assertEquals(AppPlan.KIND_COUNTER, built("tally counter").kind)
    }

    @Test fun quizAndChecklist() {
        assertEquals(AppPlan.KIND_QUIZ, built("flashcards for my science exam").kind)
        val d = built("daily checklist for my shop opening"); assertEquals(AppPlan.KIND_CHECKLIST, d.kind); assertTrue(d.daily)
    }

    @Test fun powerOrder() {
        assertEquals(512.0, Formula.eval("2^3^2", emptyMap())!!, 0.0)
        assertEquals(-4.0, Formula.eval("-2^2", emptyMap())!!, 0.0)
        assertNull(Formula.eval("10^400", emptyMap()))
        assertNull(Formula.eval("1/0", emptyMap()))
    }

    @Test fun namesSayWhatTheAppIsFor() {
        assertEquals("Push Ups & Squats Counter", built("counter for push ups and squats").name)
        assertEquals("Shop Opening Checklist", built("daily checklist for my shop opening").name)
        assertEquals(true, built("daily checklist for my shop opening").daily)
        assertEquals("Daily Checklist", built("daily checklist").name)
        assertEquals("Science Exam Quiz", built("flashcards for my science exam").name)
    }

    @Test fun stockWithGstOnProfit() {
        val p = built("make me an app to track the number of shirts I sold the number of t-shirts which are unsold and how many are unsold and how many profit percentage and the GST calculator for the GST calculation of profit")
        assertEquals(AppPlan.KIND_RECORDS, p.kind)
        val item = p.columns.first()
        assertEquals(com.novarise.offgridstudio.data.FieldType.CHOICE, item.type)
        assertEquals(listOf("Shirt", "T-shirt"), item.options)
        val names = p.columns.map { it.name }
        listOf("Stock", "Sold", "Remaining", "Profit / Loss", "Profit %", "GST %", "GST on profit", "Profit after GST").forEach { assertTrue("$it in $names", it in names) }
        // 45 of 50 sold, bought at 300, sold at 400, 4000 spent: profit 500, 18% GST on it 90, 410 left
        val k = p.columns.associate { it.name to it.key }
        val v = Formula.live(p, mapOf(k["Stock"]!! to "50", k["Sold"]!! to "45", k["Cost price"]!! to "300", k["Selling price"]!! to "400", k["Expenses"]!! to "4000", k["GST %"]!! to "18"))
        assertEquals("5", v[k["Remaining"]]); assertEquals("500", v[k["Profit / Loss"]]); assertEquals("90", v[k["GST on profit"]]); assertEquals("410", v[k["Profit after GST"]])
        assertEquals(k["Profit after GST"], p.totalKey)
        // a loss pays no GST
        val loss = Formula.live(p, mapOf(k["Sold"]!! to "1", k["Cost price"]!! to "300", k["Selling price"]!! to "400", k["Expenses"]!! to "4000", k["GST %"]!! to "18"))
        assertEquals("0", loss[k["GST on profit"]])
        assertEquals(listOf("Shirt"), Planner.goodsNamed("track shirts sold and remaining"))
        assertEquals(listOf("T-shirt", "Jeans"), Planner.goodsNamed("t shirts and jeans stock"))
    }
}
