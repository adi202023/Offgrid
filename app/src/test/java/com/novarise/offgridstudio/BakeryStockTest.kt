package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.Formula
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "made, sold, wasted, cost price, selling price and profit": one profit column, Made is the stock, waste costs money. */
class BakeryStockTest {
    private fun built(r: String) = (Planner.build(r) as Planner.Built).plan

    @Test fun bakeryGetsExactlyTheColumnsSaid() {
        listOf(
            "Make an app for my bakery with item name, made, sold, wasted, cost price and selling price, and profit",
            "Make an app for my bakery with item name, made, sold, wasted, cost price and selling price, profit",
        ).forEach { q ->
            val p = built(q)
            assertEquals(q, "Bakery Stock", p.name)
            assertEquals(q, listOf("Item", "Made", "Sold", "Wasted", "Remaining", "Cost price", "Selling price", "Profit / Loss", "Date"), p.columns.map { it.name })
            assertEquals(1, p.columns.count { it.name.startsWith("Profit") })
            // 50 made, 40 sold, 4 wasted, cost 20, sell 35: 6 left, profit 40 × 15 − 4 × 20 = 520
            val k = p.columns.associate { it.name to it.key }
            val v = Formula.live(p, mapOf(k["Made"]!! to "50", k["Sold"]!! to "40", k["Wasted"]!! to "4", k["Cost price"]!! to "20", k["Selling price"]!! to "35"))
            assertEquals("6", v[k["Remaining"]]); assertEquals("520", v[k["Profit / Loss"]])
            assertEquals(k["Profit / Loss"], p.totalKey)
        }
    }

    @Test fun percentOnlyWhenAsked() {
        val p = built("make an app for my sweet shop with item name, produced, sold, cost price, selling price and profit margin")
        val names = p.columns.map { it.name }
        assertTrue("$names", "Profit %" in names && "Made" in names && "Stock" !in names && "Expenses" !in names)
    }
}
