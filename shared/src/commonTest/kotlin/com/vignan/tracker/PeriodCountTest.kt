package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
        assertEquals(
            (1..8).toList(),
            buildWeeklyTimetable(timetable, emptyList(), use24Hour = true)[1]
                ?.flatMap { it.slots }
        )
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
    fun repeatedWeekdayUsesSameVisibleDayAsTimetableScreen() {
        val timetable = listOf(
            TimetableDay(
                day = "Mon",
                periods = (1..7).map { period(it, subject = "Old Schedule") }
            ),
            TimetableDay(
                day = "Monday",
                periods = listOf(
                    period(2, subject = "Current OOPS"),
                    period(6, subject = "Current DBMS")
                )
            )
        )

        assertEquals(listOf(2, 6), timetablePeriodNumbers(timetable, mapIdx = 1))
        assertEquals(
            listOf(2, 6),
            buildWeeklyTimetable(timetable, emptyList(), use24Hour = false)[1]
                ?.flatMap { it.slots }
        )
    }

    @Test
    fun timetableUsesApiTimesAndKeepsPeriodEight() {
        val timetable = listOf(
            TimetableDay(
                day = "Mon",
                periods = listOf(
                    period(1, subject = "DMGT", time = "09.00-09.50"),
                    period(2, subject = "DMGT", time = "09.50-10.40"),
                    period(8, subject = "ES", time = "4.00-4.50")
                )
            )
        )

        val items = buildWeeklyTimetable(timetable, emptyList(), use24Hour = true)[1].orEmpty()

        assertEquals(2, items.size)
        assertEquals(listOf(1, 2), items[0].slots)
        assertEquals("09:00–10:40", items[0].timeLabel)
        assertEquals(listOf(8), items[1].slots)
        assertEquals(16 * 60, items[1].startMin)
        assertEquals(16 * 60 + 50, items[1].endMin)
        assertEquals("16:00–16:50", items[1].timeLabel)
    }

    @Test
    fun missingApiTimeDoesNotInventAHardcodedRange() {
        val timetable = listOf(
            TimetableDay(day = "Mon", periods = listOf(period(1)))
        )

        val item = buildWeeklyTimetable(
            timetable,
            emptyList(),
            use24Hour = true
        )[1]?.single()

        assertEquals("Time unavailable", item?.timeLabel)
        assertNull(item?.startMin)
        assertNull(item?.endMin)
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

    private fun period(
        slot: Int,
        subject: String = "Subject",
        time: String = ""
    ) = TimetablePeriod(
        slotNumber = slot,
        collegePeriod = slot.toString(),
        subject = subject,
        time = time
    )
}
