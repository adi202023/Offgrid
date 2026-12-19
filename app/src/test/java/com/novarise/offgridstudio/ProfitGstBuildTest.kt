package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Asking for profit with GST builds an app that shows the profit, in every way it is said. Never just Amount and GST. */
class ProfitGstBuildTest {
    private fun built(r: String) = (Planner.build(r) as? Planner.Built)?.plan ?: error("not built: $r -> ${Planner.build(r)}")
    private fun live(p: AppPlan, vararg v: Pair<String, String>): Map<String, Double> {
        val byName = v.associate { (n, x) -> p.columns.first { it.name == n }.key to x }
        val out = Formula.live(p, byName)
        return p.columns.filter { it.formula != null }.associate { it.name to (out[it.key]?.toDoubleOrNull() ?: Double.NaN) }
    }

    @Test fun theRequestFromThePhoneShowsProfitAfterGst() {
        listOf(
            "app to calculate the profit based on my expenses and after gst wt profit will i get",
            "app to calculate the profit based on my expenses and after gst what profit will i get",
            "calculate profit after gst", "profit calculator with gst", "gst profit calculator based on expenses",
            "profit after gst on my expenses", "i want to know my profit after gst", "expenses and profit with gst app",
            "मेरे खर्चे के हिसाब से मुनाफा और जीएसटी के बाद कितना मुनाफा होगा",
            "ನನ್ನ ಖರ್ಚಿನ ಆಧಾರದ ಮೇಲೆ ಲಾಭ ಮತ್ತು ಜಿಎಸ್ಟಿ ನಂತರ ಎಷ್ಟು ಲಾಭ",
            "profit hisaab with gst",
        ).forEach { r ->
            val p = built(r)
            assertEquals(r, listOf("Sale amount", "Expenses", "GST %", "Profit", "Profit %", "GST to pay", "Profit after GST", "Profit % after GST"), p.columns.map { it.name })
            val out = live(p, "Sale amount" to "1500", "Expenses" to "1000", "GST %" to "18")
            assertEquals(r, 500.0, out["Profit"]!!, 0.01)
            assertEquals(r, 50.0, out["Profit %"]!!, 0.01)
            assertEquals(r, 90.0, out["GST to pay"]!!, 0.01)
            assertEquals(r, 410.0, out["Profit after GST"]!!, 0.01)
        }
    }

    @Test fun aLossPaysNoGst() {
        val p = built("calculate profit after gst")
        val out = live(p, "Sale amount" to "800", "Expenses" to "1000", "GST %" to "18")
        assertEquals(-200.0, out["Profit"]!!, 0.01); assertEquals(0.0, out["GST to pay"]!!, 0.01); assertEquals(-200.0, out["Profit after GST"]!!, 0.01)
    }

    @Test fun otherCalculatorsStayAsTheyWere() {
        assertEquals(listOf("Amount", "GST %", "GST", "Total with GST"), built("gst calculator").columns.map { it.name })
        assertEquals("Profit Calculator", built("profit calculator").name)
        assertEquals("Stock & Profit", built("i sell shirts and t-shirts, track stock sold remaining expenses profit with gst").name)
    }

    @Test fun registersWorkProfitOutNeverABlankBox() {
        val sales = built("track my shop sales with gst and profit")
        val out = live(sales, "Amount" to "1500", "Expenses" to "1000", "GST %" to "18")
        assertEquals(500.0, out["Profit"]!!, 0.01); assertEquals(410.0, out["Profit after GST"]!!, 0.01)
        assertEquals("Date", sales.columns.last().name)
        val orders = built("track orders with amount and profit percentage")
        assertTrue(orders.columns.filter { it.name.contains("rofit") }.all { it.formula != null })
        assertEquals(50.0, live(orders, "Amount" to "1500", "Expenses" to "1000")["Profit %"]!!, 0.01)
        assertTrue(built("shop sales with profit").columns.first { it.name == "Profit" }.formula != null)
    }
}
