package com.thread.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartialDateTest {
    @Test fun `full day range is a single day`() {
        val d = PartialDate.ofDay(2018, 3, 15)
        assertEquals(LocalDate.of(2018, 3, 15), d.rangeStart())
        assertEquals(LocalDate.of(2018, 3, 15), d.rangeEnd())
    }

    @Test fun `month range covers the month incl leap february`() {
        val d = PartialDate.ofMonth(2020, 2)
        assertEquals(LocalDate.of(2020, 2, 1), d.rangeStart())
        assertEquals(LocalDate.of(2020, 2, 29), d.rangeEnd())
    }

    @Test fun `year range covers the year`() {
        val d = PartialDate.ofYear(2018)
        assertEquals(LocalDate.of(2018, 1, 1), d.rangeStart())
        assertEquals(LocalDate.of(2018, 12, 31), d.rangeEnd())
    }

    @Test fun `summer is june to august`() {
        val d = PartialDate.ofSeason(2018, Season.SUMMER)
        assertEquals(LocalDate.of(2018, 6, 1), d.rangeStart())
        assertEquals(LocalDate.of(2018, 8, 31), d.rangeEnd())
    }

    @Test fun `winter spans december of previous year to february`() {
        val d = PartialDate.ofSeason(2020, Season.WINTER)
        assertEquals(LocalDate.of(2019, 12, 1), d.rangeStart())
        assertEquals(LocalDate.of(2020, 2, 29), d.rangeEnd())
        // sorts inside its labelled year, not into December 2019
        assertEquals(LocalDate.of(2020, 1, 1).toEpochDay(), d.sortKey())
    }

    @Test fun `unknown date has no range and no sort key`() {
        val d = PartialDate.Unknown
        assertNull(d.rangeStart()); assertNull(d.rangeEnd()); assertNull(d.sortKey())
    }

    @Test fun `less precise dates sort below precise ones of same period`() {
        val day = PartialDate.ofDay(2018, 3, 15).sortKey()!!
        val month = PartialDate.ofMonth(2018, 3).sortKey()!!
        val year = PartialDate.ofYear(2018).sortKey()!!
        assertTrue(day > month && month > year)
    }

    @Test fun `invalid dates are rejected`() {
        assertFailsWith<IllegalArgumentException> { PartialDate.ofDay(2019, 2, 29) }
        assertFailsWith<IllegalArgumentException> { PartialDate.ofMonth(2018, 13) }
        assertFailsWith<IllegalArgumentException> { PartialDate(DatePrecision.YEAR, year = 2018, month = 3) }
        assertFailsWith<IllegalArgumentException> { PartialDate(DatePrecision.UNKNOWN, year = 2018) }
        assertFailsWith<IllegalArgumentException> { PartialDate.ofYear(99) }
    }
}
