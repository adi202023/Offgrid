package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.Planner
import com.novarise.offgridstudio.platform.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class MonthlyReminderTest {
    private fun plan(r: String) = (Planner.build(r) as Planner.Built).plan

    @Test fun dayOfMonthIsHeard() {
        assertEquals(5, Planner.monthDay("remind me on the 5th of every month"))
        assertEquals(10, Planner.monthDay("remind me every month on the 10th"))
        assertEquals(1, Planner.monthDay("remind me on the first of every month"))
        assertEquals(5, Planner.monthDay("हर महीने की 5 तारीख"))
        assertEquals(5, Planner.monthDay("ಪ್ರತಿ ತಿಂಗಳ 5ನೇ ತಾರೀಖು"))
        assertNull(Planner.monthDay("fee is 500 every month"))
        assertNull(Planner.monthDay("pay 50 every month"))
        assertNull(Planner.monthDay("remind me one day before due date"))
    }

    @Test fun tuitionRingsOnTheFifth() {
        val p = plan("make an app for my tuition classes with student name, class 8 9 10, monthly fee, paid or not and remind me on the 5th of every month")
        assertEquals(5, p.reminder?.monthDay)
        assertEquals(false, p.recall)
        val again = Planner.change(p, "remind me one day before the due date") as Planner.Changed
        assertEquals(0, again.plan.reminder?.monthDay)
        assertEquals(1, again.plan.reminder?.daysBefore)
    }

    @Test fun nextRingIsNineOnThatDay() {
        val z = ZoneId.of("Asia/Kolkata")
        fun at(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(z).toLocalDateTime().toString()
        assertEquals("2026-12-05T09:00", at(Reminders.nextMonthly(5, ZonedDateTime.of(2026, 12, 1, 10, 0, 0, 0, z))))
        assertEquals("2027-01-05T09:00", at(Reminders.nextMonthly(5, ZonedDateTime.of(2026, 12, 5, 9, 0, 1, 0, z))))
        assertEquals("2027-02-28T09:00", at(Reminders.nextMonthly(31, ZonedDateTime.of(2027, 2, 1, 8, 0, 0, 0, z))))
    }
}
