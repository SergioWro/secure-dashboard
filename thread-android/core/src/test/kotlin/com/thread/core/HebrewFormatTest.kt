package com.thread.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HebrewFormatTest {
    @Test fun `formats each precision without inventing parts`() {
        assertEquals("15 במרץ 2018", HebrewFormat.date(PartialDate.ofDay(2018, 3, 15)))
        assertEquals("מרץ 2018", HebrewFormat.date(PartialDate.ofMonth(2018, 3)))
        assertEquals("2018", HebrewFormat.date(PartialDate.ofYear(2018)))
        assertEquals("קיץ 2018", HebrewFormat.date(PartialDate.ofSeason(2018, Season.SUMMER)))
        assertEquals("תאריך לא ידוע", HebrewFormat.date(PartialDate.Unknown))
    }

    @Test fun `approximate certainty is marked`() {
        assertEquals("בערך מרץ 2018", HebrewFormat.date(PartialDate.ofMonth(2018, 3), Certainty.APPROXIMATE))
        // unknown stays unknown, no "approximately unknown"
        assertEquals("תאריך לא ידוע", HebrewFormat.date(PartialDate.Unknown, Certainty.APPROXIMATE))
    }

    @Test fun `group header never exceeds data precision`() {
        val yearOnly = PartialDate.ofYear(2018)
        assertEquals("2018", HebrewFormat.groupHeader(yearOnly, TimelineGrouping.DAY))
        assertEquals("2018", HebrewFormat.groupHeader(yearOnly, TimelineGrouping.MONTH))
        assertEquals("מרץ 2018", HebrewFormat.groupHeader(PartialDate.ofDay(2018, 3, 15), TimelineGrouping.MONTH))
    }

    @Test fun `parses time`() {
        assertEquals(9 * 60 + 5, HebrewFormat.parseTime("9:05"))
        assertEquals(23 * 60 + 59, HebrewFormat.parseTime(" 23:59 "))
        assertNull(HebrewFormat.parseTime("24:00"))
        assertNull(HebrewFormat.parseTime("abc"))
        assertEquals("בערך 09:05", HebrewFormat.time(545, approximate = true))
    }

    @Test fun `content rule`() {
        assertTrue(EventRules.hasMeaningfulContent("כותרת", null))
        assertTrue(EventRules.hasMeaningfulContent(null, null, attachmentCount = 1))
        assertEquals(false, EventRules.hasMeaningfulContent("  ", "\n"))
        assertEquals("דנה כהן", EventRules.normalizeName("  דנה   כהן "))
        assertNull(EventRules.normalizeName("   "))
    }
}
