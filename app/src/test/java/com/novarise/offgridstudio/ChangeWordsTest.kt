package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Typed or spoken changes the way people actually say them, not only "add a X column". */
class ChangeWordsTest {
    private val base = (Planner.build("track fees for my tuition students") as Planner.Built).plan

    private fun added(q: String): List<Pair<String, FieldType>> {
        val r = Planner.change(base, q)
        assertTrue("$q -> $r", r is Planner.Changed)
        val c = r as Planner.Changed
        return c.plan.columns.drop(base.columns.size).map { it.name to it.type }
    }

    @Test fun paidByInManyWays() {
        listOf("fees paid by", "face paid by", "add fees paid by", "add who paid the fees", "add a column for fees paid by",
            "add paid by", "i want to know who paid the fee", "put fees paid by column", "फीस किसने दी")
            .forEach { assertEquals(it, listOf("Paid by" to FieldType.TEXT), added(it)) }
    }

    @Test fun fieldsWithoutTheWordAdd() {
        assertEquals(listOf("Subject" to FieldType.TEXT), added("i also need subject"))
        assertEquals(listOf("Late fine" to FieldType.MONEY), added("need a column for late fine"))
        assertEquals(listOf("Late fine" to FieldType.MONEY), added("late fee"))
        assertEquals(listOf("Payment mode" to FieldType.TEXT), added("track payment method cash or upi"))
        assertEquals(listOf("Email" to FieldType.TEXT), added("include email"))
        assertEquals(listOf("Paid on" to FieldType.DATE), added("add a paid on date"))
    }

    @Test fun longRequestNamesAShortColumn() {
        assertEquals(listOf("Shirts Remaining" to FieldType.NUMBER), added("add a column and make additional change where number of shirts are remaining"))
        assertEquals(listOf("Shirts Left" to FieldType.NUMBER), added("add a column that shows how many shirts are left"))
        assertEquals(listOf("Fee Pending" to FieldType.MONEY), added("add a column to show how much fee amount is pending"))
    }

    @Test fun severalFieldsAtOnce() {
        assertEquals(listOf("Guardian name" to FieldType.TEXT, "Guardian phone" to FieldType.PHONE), added("add the guardian name and phone"))
        assertEquals(listOf("Section" to FieldType.TEXT), added("add class and section"))
        assertEquals(listOf("Parent name" to FieldType.TEXT), added("add parent name"))
    }

    @Test fun weeksAndOtherKinds() {
        val r = Planner.change(base, "remind me a week before due") as Planner.Changed
        assertEquals(7, r.plan.reminder?.daysBefore)
        assertTrue(Planner.change(base, "make it blue") is Planner.Declined)
        assertTrue(Planner.change(base, "hello") is Planner.Declined)
        assertTrue(Planner.change(base, "tuition") is Planner.Declined)
        val total = Planner.change(base, "show how much is pending")
        assertTrue(total is Planner.Declined && total.reason.contains("total"))
    }
}
