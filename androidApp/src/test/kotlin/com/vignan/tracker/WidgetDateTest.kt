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
        val parsed = parseLooseDate("10/12", now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = parsed }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(10, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun yesterdayDoesNotMatchToday() {
        val today = parseLooseDate("14/12/2026", now)!!
        val yesterday = parseLooseDate("13/12/2026", now)!!
        assertNotEquals(today, yesterday)
    }

    @Test
    fun bareDayMonthAfterTodayRollsBackToPreviousYear() {
        val jan2_2027 = Calendar.getInstance().apply {
            set(2027, Calendar.JANUARY, 2, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val dec31 = parseLooseDate("31/12", jan2_2027)!!
        val decCal = Calendar.getInstance().apply { timeInMillis = dec31 }
        assertEquals(2026, decCal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, decCal.get(Calendar.MONTH))
        assertEquals(31, decCal.get(Calendar.DAY_OF_MONTH))

        val jan2 = parseLooseDate("02/01", jan2_2027)!!
        val janCal = Calendar.getInstance().apply { timeInMillis = jan2 }
        assertEquals(2027, janCal.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, janCal.get(Calendar.MONTH))
        assertEquals(2, janCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun bareLeapDayUsesInferredPreviousYear() {
        val jan2_2029 = Calendar.getInstance().apply {
            set(2029, Calendar.JANUARY, 2, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val feb29 = parseLooseDate("29/02", jan2_2029)!!
        val cal = Calendar.getInstance().apply { timeInMillis = feb29 }
        assertEquals(2028, cal.get(Calendar.YEAR))
        assertEquals(Calendar.FEBRUARY, cal.get(Calendar.MONTH))
        assertEquals(29, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun garbageAndBlankDatesHaveNoEpochFallback() {
        assertNull(parseLooseDate("", now))
        assertNull(parseLooseDate("not a date", now))
        assertNull(parseLooseDate("99/99/2026", now))
        assertNull(parseLooseDate("31/02", now))
    }
}
