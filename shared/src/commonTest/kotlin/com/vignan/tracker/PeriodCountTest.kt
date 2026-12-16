package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertEquals

class PeriodCountTest {
    @Test
    fun timetableCountsDistinctPositiveSlotsWithoutSevenLimit() {
        val timetable = listOf(
            TimetableDay(
                day = "Monday",
                periods = (1..8).map { period(it) } + listOf(period(8), period(0))
            )
        )

        assertEquals((1..8).toList(), timetablePeriodNumbers(timetable, mapIdx = 1))
        assertEquals(emptyList(), timetablePeriodNumbers(timetable, mapIdx = 2))
    }

    @Test
    fun timetableIgnoresSevenPlaceholderCellsAndCountsOnlyTwoClasses() {
        val timetable = listOf(
            TimetableDay(
                day = "Mon",
                periods = listOf(
                    period(1),
                    period(2),
                    period(3, subject = " "),
                    period(4, subject = "-"),
                    period(5, subject = "Lunch Break"),
                    period(6, subject = "Free Period"),
                    period(7, subject = "Break")
                )
            )
        )

        assertEquals(listOf(1, 2), timetablePeriodNumbers(timetable, mapIdx = 1))
        assertEquals(
            listOf(1, 2),
            buildWeeklyTimetable(timetable, emptyList(), use24Hour = false)[1]
                ?.flatMap { it.slots }
        )
    }

    @Test
    fun customModeNormalizesCountAndIgnoresTimetableGaps() {
        val emptyTimetable = emptyList<TimetableDay>()

        assertEquals(
            (1..5).toList(),
            periodNumbersForDay(
                emptyTimetable,
                mapIdx = 1,
                mode = PeriodCountMode.CUSTOM,
                customPeriodCount = 5
            )
        )
        assertEquals(MIN_CUSTOM_PERIOD_COUNT, normalizeCustomPeriodCount(0))
        assertEquals(MAX_CUSTOM_PERIOD_COUNT, normalizeCustomPeriodCount(100))
    }

    @Test
    fun storedModeFallsBackToTimetable() {
        assertEquals(PeriodCountMode.CUSTOM, PeriodCountMode.fromId("custom"))
        assertEquals(PeriodCountMode.TIMETABLE, PeriodCountMode.fromId("unknown"))
        assertEquals(PeriodCountMode.TIMETABLE, PeriodCountMode.fromId(null))
    }

    private fun period(slot: Int, subject: String = "Subject") = TimetablePeriod(
        slotNumber = slot,
        collegePeriod = slot.toString(),
        subject = subject,
        time = ""
    )
}
