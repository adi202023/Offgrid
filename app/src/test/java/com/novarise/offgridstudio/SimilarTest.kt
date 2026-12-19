package com.novarise.offgridstudio

import com.novarise.offgridstudio.data.AppPlan
import com.novarise.offgridstudio.data.Record
import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.engine.Similar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SimilarTest {
    private fun plan(req: String): AppPlan = (Planner.build(req) as Planner.Built).plan

    @Test fun spokenExpenseRequestGetsRecall() {
        val p = plan("build a app to track my expenses and remind me of whatever I have paid when did similar transaction")
        assertTrue(p.recall)
        assertNull("a look back, not an alarm on a past date", p.reminder)
        assertNotNull(p.totalKey)
        val p2 = plan("expense tracker that reminds me what I paid last time")
        assertTrue(p2.recall)
        assertTrue(plan("खर्च का ऐप जो पिछली बार कितना दिया याद दिलाए").recall)
        assertTrue(plan("ಖರ್ಚು ಆಪ್ ಹಿಂದಿನ ಪಾವತಿ ನೆನಪಿಸು").recall)
    }

    @Test fun reminderWordsNeverBecomeColumns() {
        listOf(
            "expense tracker with amount, date and reminds me what I paid for similar transactions",
            "app to track expenses with remainder of previous payments",
            "track my expenses with amount and date, reminding me when i paid the same thing",
            "expenses app with remind me",
            "an app to track my expenses and remind me",
        ).forEach { q ->
            val p = plan(q)
            assertTrue(q, p.columns.none { Planner.normalise(it.name).let { n -> n.startsWith("remind") || n.startsWith("remain") || n.contains("similar") || n.contains("previous") } })
            assertTrue(q, p.recall)
            assertNull(q, p.reminder)
        }
    }

    @Test fun repeatPaymentRingsDayBeforeOnNewestOnly() {
        val p = plan("an app for my expenses, remind me of similar payments")
        val t = p.titleColumn!!.key; val m = p.totalKey!!
        val d = p.columns.first { it.type == com.novarise.offgridstudio.data.FieldType.DATE }.key
        val a = Record(values = mapOf(t to "Electricity", m to "1200", d to "2026-11-05"))
        val b = Record(values = mapOf(t to "electricity bill", m to "1300", d to "2026-12-05"))
        val app = com.novarise.offgridstudio.data.BuiltApp(plan = p, records = listOf(a, b))
        val today = LocalDate.of(2026, 12, 18)
        assertNull(com.novarise.offgridstudio.platform.Reminders.repeatFor(app, a, today))
        val (next, rc) = com.novarise.offgridstudio.platform.Reminders.repeatFor(app, b, today)!!
        assertEquals(LocalDate.of(2027, 1, 4), next)
        assertEquals(1300.0, rc.lastAmount!!, 0.0)
        assertTrue(com.novarise.offgridstudio.platform.Reminders.keyFor(app, b)!!.contains("again"))
    }

    @Test fun billRemindersStayAlarms() {
        val p = plan("an app for my bills, remind me 2 days before due")
        assertNotNull(p.reminder)
        assertFalse(p.recall)
        assertFalse(plan("an app for my expenses").recall)
    }

    @Test fun changeTurnsItOn() {
        val p = plan("an app for my expenses")
        val r = Planner.change(p, "show similar payments") as Planner.Changed
        assertTrue(r.plan.recall)
        assertNull(r.plan.reminder)
    }

    @Test fun mixedChangeDoesEachPart() {
        val base = plan("an app for my expenses")
        val withRemind = base.copy(columns = base.columns + com.novarise.offgridstudio.data.Column("remind", "Remind", com.novarise.offgridstudio.data.FieldType.TEXT))
        val r = Planner.change(withRemind, "remove the remind column and show similar payments") as Planner.Changed
        assertTrue(r.changes.toString(), r.plan.recall)
        assertTrue(r.changes.toString(), r.plan.columns.none { it.name == "Remind" })
        val off = Planner.change(r.plan, "stop showing similar payments") as Planner.Changed
        assertFalse(off.plan.recall)
        val off2 = Planner.change(r.plan, "remove similar payments") as Planner.Changed
        assertFalse(off2.plan.recall)
        assertEquals(r.plan.columns.size, off2.plan.columns.size)
        // The user's real app: no Remind column at all. Still turn on similar entries.
        val missing = Planner.change(base, "remove the remind column and show similar payments") as Planner.Changed
        assertTrue(missing.changes.toString(), missing.plan.recall)
        assertEquals(base.columns.size, missing.plan.columns.size)
        assertTrue(missing.changes.toString(), missing.changes.any { it.startsWith("No Remind column") })
        assertTrue(Planner.change(base, "remove the remind column") is Planner.Declined)
        // Already on: say so plainly, not "couldn't find which column".
        val on = Planner.change(missing.plan, "remove the remind column and show similar payments")
        assertTrue(on.toString(), on is Planner.Declined && on.reason.contains("already shows similar entries"))
        val on2 = Planner.change(missing.plan, "show similar payments")
        assertTrue(on2.toString(), on2 is Planner.Declined && on2.reason.contains("already shows similar entries"))
    }

    @Test fun findsEarlierLikeEntries() {
        val p = plan("an app for my expenses")
        val t = p.titleColumn!!.key
        val m = p.totalKey!!
        val d = p.columns.first { it.type == com.novarise.offgridstudio.data.FieldType.DATE }.key
        val recs = listOf(
            Record(values = mapOf(t to "Petrol", m to "500", d to "2026-10-05")),
            Record(values = mapOf(t to "Electricity bill", m to "1200", d to "2026-11-05")),
            Record(values = mapOf(t to "petrol bunk", m to "450", d to "2026-11-04")),
            Record(values = mapOf(t to "Petrol", m to "600", d to "2026-12-04")),
        )
        val r = Similar.recall(p, recs, "petrl", today = LocalDate.of(2026, 12, 18))!!
        assertEquals(3, r.matches.size)
        assertEquals(600.0, r.lastAmount!!, 0.0)
        assertEquals(LocalDate.of(2026, 12, 4), r.lastDate)
        assertEquals(1550.0, r.total, 0.0)
        assertEquals(30, r.everyDays)
        assertEquals(LocalDate.of(2027, 1, 3), r.nextDate)
        val lines = Similar.describe(r)
        assertTrue(lines[0], lines[0].startsWith("Last time: ₹600 on 4"))
        assertTrue(lines[1], lines[1].startsWith("3 times before, ₹1,550 in all. Usually every 30 days"))
        assertNull(Similar.recall(p, recs, "Groceries"))
        assertEquals(1, Similar.recall(p, recs, "electricity")!!.matches.size)
    }

    @Test fun sweep() {
        val reqs = listOf(
            "build a app to track my expenses and remind me of whatever I have paid when did similar transaction",
            "track my daily milk delivery and payment", "app for my gym members with fees due", "medicine reminder for my mother",
            "attendance for my tuition class", "todo list", "habit tracker for water and sleep", "loan given to friends",
            "my book library lending", "vehicle service record", "crop and fertiliser log for my farm", "wedding guest list with RSVP",
            "plant watering schedule", "recipe collection", "job applications tracker", "student marks", "subscription renewals",
            "notes app", "diary", "contacts with birthdays", "calculator", "weather app", "chat app", "password manager",
            "inventory with low stock alert", "salary of my workers", "savings goal", "mood tracker", "pet vaccination", "school fee",
        )
        reqs.forEach { q ->
            when (val r = Planner.build(q)) {
                is Planner.Built -> println("OK  $q => ${r.plan.name} | ${r.plan.columns.joinToString { it.name + ":" + it.type }} | total=${r.plan.totalKey} rem=${r.plan.reminder?.daysBefore} recall=${r.plan.recall}")
                else -> println("NO  $q => ${(r as? Planner.Declined)?.reason}")
            }
        }
    }
}
