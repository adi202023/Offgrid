package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Column
import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.engine.Values
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A dropdown column: "replace the first column that is item and put a drop down name them short and t-shirt". */
class ChoiceColumnTest {
    private val stock = (Planner.build("track tshirt count sold remaining expenses with profit percentage") as Planner.Built).plan

    private fun changed(p: AppPlan, s: String) = (Planner.change(p, s) as? Planner.Changed)
        ?: throw AssertionError("\"$s\" was declined: " + (Planner.change(p, s) as Planner.Declined).reason)

    @Test fun replaceFirstColumnWithDropdown() {
        val first = stock.columns.first()
        val c = changed(stock, "Replace the first column that is item and put a drop down name them short and t-shirt")
        val col = c.plan.columns.first()
        assertEquals(first.key, col.key)            // old entries stay with the column
        assertEquals(FieldType.CHOICE, col.type)
        assertEquals(listOf("Short", "T-shirt"), col.options)
        assertEquals(stock.columns.size, c.plan.columns.size)  // nothing removed
    }

    @Test fun dropdownWordingsAllWork() {
        listOf(
            "make item a dropdown with short and t-shirt",
            "change the item column to a drop-down: short, t-shirt",
            "item should be a dropdown of short and t-shirt",
            "replace item with a dropdown of short or t-shirt",
            "convert the first column into a drop down list with options short and t-shirt",
        ).forEach { s ->
            val col = changed(stock, s).plan.columns.first()
            assertEquals(s, FieldType.CHOICE, col.type)
            assertEquals(s, listOf("Short", "T-shirt"), col.options)
        }
    }

    @Test fun ordinalsPickTheRightColumn() {
        val second = stock.columns[1]
        val c = changed(stock, "make the second column a dropdown with small, medium and large")
        val col = c.plan.columns.first { it.key == second.key }
        assertEquals(FieldType.CHOICE, col.type)
        assertEquals(listOf("Small", "Medium", "Large"), col.options)
    }

    @Test fun addANewDropdownColumn() {
        val c = changed(stock, "add a size dropdown with small, medium and large")
        val col = c.plan.columns.last()
        assertEquals("Size", col.name)
        assertEquals(FieldType.CHOICE, col.type)
        assertEquals(listOf("Small", "Medium", "Large"), col.options)
    }

    @Test fun addOptionsToAnExistingDropdown() {
        val p = changed(stock, "make item a dropdown with short and t-shirt").plan
        val c = changed(p, "add jeans to the item dropdown")
        assertEquals(listOf("Short", "T-shirt", "Jeans"), c.plan.columns.first().options)
    }

    @Test fun dropAColumnStillRemoves() {
        val c = changed(stock, "drop the expenses column")
        assertTrue(c.plan.columns.none { it.name == "Expenses" })
    }

    @Test fun dropdownNeedsOptions() {
        val r = Planner.change(stock, "make item a dropdown")
        assertTrue(r is Planner.Declined)
        assertTrue((r as Planner.Declined).reason.contains("choices"))
    }

    @Test fun valuesAndJson() {
        val col = Column("item", "Item", FieldType.CHOICE, options = listOf("Short", "T-shirt"))
        assertNull(Values.check(col, "T-shirt"))
        assertNull(Values.check(col, "t-shirt"))
        assertNotNull(Values.check(col, "Saree"))
        assertEquals("T-shirt", Values.clean(col, "t-shirt"))
        val back = Column.fromJson(JSONObject(col.toJson().toString()))
        assertEquals(col, back)
        // an old column without "options" still reads
        val old = Column.fromJson(JSONObject("""{"key":"item","name":"Item","type":"TEXT"}"""))
        assertEquals(emptyList<String>(), old.options)
    }
}

class MainColumnTest {
    private val stock = (Planner.build("track tshirt count sold remaining expenses with profit percentage") as Planner.Built).plan

    @Test fun removingTheOnlyNameColumnSaysHowToChangeIt() {
        listOf("remove the item column", "remove item", "delete item column").forEach { s ->
            val r = Planner.change(stock, s)
            assertTrue(s, r is Planner.Declined && r.reason.contains("dropdown") && r.reason.contains("Item"))
        }
    }

    @Test fun afterADropdownTheNameColumnCanGoWhenAnotherNamesEntries() {
        val p = (Planner.change(stock, "add a size dropdown with small and large") as Planner.Changed).plan
        val r = Planner.change(p, "remove the item column")
        assertTrue(r is Planner.Changed)
        assertEquals("Size", (r as Planner.Changed).plan.titleColumn?.name)
    }
}
