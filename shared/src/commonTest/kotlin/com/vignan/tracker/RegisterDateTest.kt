package com.vignan.tracker

import java.util.Calendar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegisterDateTest {

    private fun localMillis(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            set(year, month - 1, day, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun dec2026EntriesShowActualWeekdaysInJan2027() {
        val jan2_2027 = localMillis(2027, 1, 2)
        val dates = listOf("26/12", "28/12", "29/12", "30/12", "31/12", "02/01")
        val years = inferDateYears(dates, todayYear = 2027, todayMonth = 1, todayDay = 2)

        assertEquals(listOf(2026, 2026, 2026, 2026, 2026, 2027), years)

        val labels = dates.zip(years) { date, year -> weekdayLabel(date, year, jan2_2027) }
        assertEquals(listOf("SAT", "MON", "TUE", "WED", "THU", "SAT"), labels)
    }

    @Test
    fun standaloneWeekdayLabelRollsBackYearWhenAfterToday() {
        val jan2_2027 = localMillis(2027, 1, 2)
        assertEquals("THU", weekdayLabel("31/12", nowMs = jan2_2027))
        assertEquals("SAT", weekdayLabel("02/01", nowMs = jan2_2027))
    }

    @Test
    fun inferDateYearsHandlesMultiplePreviousYears() {
        val dates = listOf("15/12", "02/01", "15/12", "02/01")
        val years = inferDateYears(dates, todayYear = 2027, todayMonth = 1, todayDay = 2)
        assertEquals(listOf(2025, 2026, 2026, 2027), years)
    }

    @Test
    fun leapDayValidatesAgainstInferredYear() {
        val jan2_2029 = localMillis(2029, 1, 2)
        // 29/02/2028 is a Tuesday (valid leap day).
        assertEquals("TUE", weekdayLabel("29/02", nowMs = jan2_2029))

        val jan2_2028 = localMillis(2028, 1, 2)
        // 29/02/2027 does not exist.
        assertEquals("", weekdayLabel("29/02", nowMs = jan2_2028))
    }

    @Test
    fun invalidAndMalformedDatesReturnBlank() {
        val jan2_2027 = localMillis(2027, 1, 2)
        assertEquals("", weekdayLabel("31/02", nowMs = jan2_2027))
        assertEquals("", weekdayLabel("99/13", nowMs = jan2_2027))
        assertEquals("", weekdayLabel("", nowMs = jan2_2027))
        assertEquals("", weekdayLabel("bad", nowMs = jan2_2027))
    }

    @Test
    fun dashboardParseLooseDateRollsBackBareDayMonthAfterToday() {
        val jan2_2027 = localMillis(2027, 1, 2)
        val dec31 = parseLooseDate("31/12", jan2_2027)!!
        val cal = Calendar.getInstance().apply { timeInMillis = dec31 }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(31, cal.get(Calendar.DAY_OF_MONTH))

        val jan2 = parseLooseDate("02/01", jan2_2027)!!
        val todayCal = Calendar.getInstance().apply { timeInMillis = jan2 }
        assertEquals(2027, todayCal.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, todayCal.get(Calendar.MONTH))
        assertEquals(2, todayCal.get(Calendar.DAY_OF_MONTH))

        assertNull(parseLooseDate("31/02", jan2_2027))
    }
}
