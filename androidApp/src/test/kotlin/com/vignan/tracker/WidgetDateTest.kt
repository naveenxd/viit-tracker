package com.vignan.tracker

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetDateTest {

    private val now: Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 14, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun fullPortalDateParsesToThatCalendarDay() {
        val parsed = parseLooseDate("14/12/2026", now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = parsed }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(14, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun bareDayMonthUsesTheSuppliedYear() {
        val parsed = parseLooseDate("31/12", now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = parsed }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(31, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun yesterdayDoesNotMatchToday() {
        val today = parseLooseDate("14/12/2026", now)!!
        val yesterday = parseLooseDate("13/12/2026", now)!!
        assertNotEquals(today, yesterday)
    }

    @Test
    fun garbageAndBlankDatesHaveNoEpochFallback() {
        assertNull(parseLooseDate("", now))
        assertNull(parseLooseDate("not a date", now))
        assertNull(parseLooseDate("99/99/2026", now))
    }
}
