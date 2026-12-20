package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.FieldType
import com.novarise.offgridstudio.engine.Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every request here once built the wrong app. Each check is what the person said, kept exactly. */
class SpokenListRegressionTest {
    private fun plan(a: String) = (Planner.build(a) as? Planner.Built)?.plan ?: error("not built: $a -> ${Planner.build(a)}")
    private fun col(a: String, n: String) = plan(a).columns.firstOrNull { it.name.equals(n, true) } ?: error("$a: no $n in ${plan(a).columns.map { it.name }}")
    private fun names(a: String) = plan(a).columns.map { it.name }
    private val N = FieldType.NUMBER; private val M = FieldType.MONEY

    @Test fun aListThatFitsNoKindKeepsOnlyWhatWasSaid() {
        val laundry = "laundry app with customer name, clothes count, rate per cloth, total and ready date"
        assertTrue(names(laundry).none { it in setOf("Stock", "Cost price", "Selling price", "Profit / Loss") })
        val loan = "track my car loan EMI with month, emi amount, paid on date and remaining balance"
        assertTrue(names(loan).none { it in setOf("Service", "Odometer (km)") })
        assertFalse(plan(loan).name.contains("Vehicle"))
        assertEquals("Fish Market Sales", plan("fish market sales with fish type, weight in kg, rate per kg and amount").name)
    }

    @Test fun savingsWorkItselfOut() {
        val a = "track my savings with month, income, expenses and savings which is income minus expenses"
        assertEquals("Savings", plan(a).name)
        assertEquals(M, col(a, "Income").type); assertEquals(M, col(a, "Expenses").type)
        assertEquals("income - expenses", col(a, "Savings").formula)
        assertTrue(names(a).none { it == "Paid" })
    }

    @Test fun spokenChoicesStayWhole() {
        assertEquals(listOf("Push-ups", "Squats", "Pull-ups"), col("gym workout log with exercise push ups squats pull ups, sets, reps and date", "Exercise").options)
        assertEquals(listOf("A", "B", "C"), col("hostel room allotment with student name, room number, block a b c, rent and joining date", "Block").options)
        assertEquals(listOf("Present", "Absent", "Half day"), col("construction site labour attendance with worker name, date, present absent half day and daily wage", "Attendance").options)
        val books = "my reading list with book title, author, status reading finished want to read, and rating out of five"
        assertEquals(listOf("Reading", "Finished", "Want to read"), col(books, "Status").options)
        assertTrue(names(books).none { it in setOf("Five", "Out of", "Finished") })
        val flowers = "flower shop orders with customer, flower type rose lily marigold, bunches, price per bunch, total and delivery time"
        assertEquals(listOf("Rose", "Lily", "Marigold"), col(flowers, "Flower type").options)
        assertEquals(N, col(flowers, "Bunches").type)
        assertEquals("price * bunches", col(flowers, "Total").formula)
        assertTrue(names(flowers).none { it == "Bunch" })
    }

    @Test fun countsAndMarksAreNumbers() {
        val marks = "school marks app with student name, maths, science, english, total and percentage"
        listOf("Maths", "Science", "English").forEach { assertEquals(N, col(marks, it).type) }
        assertEquals("maths + science + english", col(marks, "Total").formula)
        assertEquals("total / 3", col(marks, "Percentage").formula)
        val bp = "a blood pressure log with date, morning reading, evening reading and notes"
        assertEquals(N, col(bp, "Morning reading").type)
        assertEquals(N, col("water intake tracker with date, glasses of water and goal eight glasses", "Goal").type)
    }

    @Test fun sumsUseOnlyWhatBelongs() {
        assertEquals("price * quantity", col("petrol expense with date, litres, price per litre, total cost and odometer", "Total cost").formula)
        assertEquals("amount / people", col("an app to split bills with item, amount and number of people and share per person", "Share per person").formula)
        val cows = "app to record my cows milk with cow name, morning litres, evening litres and total litres"
        assertEquals("morning_litres + evening_litres", col(cows, "Total litres").formula)
        val veg = "vegetable stall daily sales with vegetable, kg sold, rate, amount"
        assertEquals("sold * rate", col(veg, "Amount").formula)
        assertTrue("Quantity" !in names(veg))
    }

    @Test fun sentencesWithoutWithStillBuild() {
        val sweets = "book my sweet shop orders customer name phone sweet type ladoo barfi jalebi quantity in kg price per kg total and delivery date"
        assertEquals("Sweet Shop Orders", plan(sweets).name)
        assertEquals(listOf("Ladoo", "Barfi", "Jalebi"), col(sweets, "Sweet type").options)
        assertTrue("Orders" !in names(sweets))
        val kirana = "um I want an app for my kirana shop where I can write customer name, phone, items, amount and whether he paid or not"
        assertTrue(names(kirana).none { it == "Write" })
        assertTrue("Phone" in names(kirana) && "Paid" in names(kirana))
    }

    @Test fun nothingTwice() {
        assertTrue("Done" !in names("I need a dropdown for status pending done cancelled and a task name and a deadline"))
        assertTrue("Tiffins" !in names("Tiffin service with customer name, number of tiffins, price per tiffin and total amount, paid tick box"))
        val dog = "dog vaccination record with dog name vaccine date and next due date"
        assertTrue("Next" !in names(dog))
    }

    @Test fun aCountedThingIsOneNumber() {
        val a = "Laundry shop with customer name, phone, clothes count, service wash iron dry clean, amount, paid and delivery date"
        assertEquals(N, col(a, "Clothes").type)
        assertFalse("Quantity" in names(a))
        assertEquals(FieldType.DATE, col(a, "Ready by").type)
        assertEquals(listOf("Wash", "Iron", "Dry clean"), col(a, "Service").options)
    }

    @Test fun aListedSplitBillIsABookNotACalculator() {
        val a = "split bill with date, item, amount and number of people"
        assertEquals(listOf("Item", "Amount", "People", "Share per person", "Date").sorted(), names(a).sorted())
        assertEquals("amount / people", col(a, "Share per person").formula)
        assertEquals(null, plan(a).reminder)
        assertTrue(Planner.build("split bill") !is Planner.Built || (Planner.build("split bill") as Planner.Built).plan.isTool)
    }
}
