package com.novarise.offgridstudio

import com.novarise.offgridstudio.engine.Values
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** A date far from today shows its year, and editing the entry reads it back unchanged. */
class DateDisplayTest {
    @Test fun farDateKeepsItsYearThroughAnEdit() {
        val old = LocalDate.of(2010, 1, 2)
        val shown = Values.displayDate(old.toString())
        assertEquals("2 Jan 2010", shown)
        assertEquals(old, Values.parseDate(shown))
    }

    @Test fun nearDateStaysShort() {
        val soon = LocalDate.now().plusDays(10)
        val shown = Values.displayDate(soon.toString())
        assertEquals(false, shown.contains(soon.year.toString()))
        assertEquals(soon, Values.parseDate(shown))
    }
}
