package com.vignan.tracker

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodayBunkSummaryTest {

    /** Monday, 2 Nov 2026, 10:00 local — a normal working day for the projection. */
    private val monday = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 2, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Sunday, 1 Nov 2026, 10:00 local — off unless Working Sundays is enabled. */
    private val sunday = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, 1, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun pickedPeriodLowersPercentageInsteadOfAddingFutureAttendance() {
        val live = liveWithSevenPeriods(monday, attended = 80, held = 100)

        val summary = todayBunkSummary(live, setOf(5), monday)

        assertEquals(80, summary?.attended)
        assertEquals(101, summary?.held)
        assertTrue(summary!!.percentage < 80.0)
    }

    @Test
    fun noPicksLeavesTheCurrentPercentageAlone() {
        val live = liveWithSevenPeriods(monday, attended = 80, held = 100)

        val summary = todayBunkSummary(live, emptySet(), monday)

        assertEquals(80, summary?.attended)
        assertEquals(100, summary?.held)
        assertEquals(80.0, summary?.percentage)
    }

    @Test
    fun everyPickAddsExactlyOneHeldPeriod() {
        val live = liveWithSevenPeriods(monday, attended = 80, held = 100)

        val onePick = todayBunkSummary(live, setOf(5), monday)!!
        val twoPicks = todayBunkSummary(live, setOf(5, 6), monday)!!

        assertEquals(102, twoPicks.held)
        assertTrue(twoPicks.percentage < onePick.percentage)
    }

    @Test
    fun sundayIsOffUntilWorkingSundaysIsEnabled() {
        val live = liveWithSevenPeriods(sunday, attended = 80, held = 100)
        val cal = Calendar.getInstance().apply { timeInMillis = sunday }

        assertTrue(isSundayOffDay(cal, sundayClassesEnabled = false))
        assertNull(todayBunkSummary(live, setOf(1), sunday, sundayClassesEnabled = false))

        assertFalse(isSundayOffDay(cal, sundayClassesEnabled = true))
        assertEquals(101, todayBunkSummary(live, setOf(1), sunday, sundayClassesEnabled = true)?.held)
    }

    @Test
    fun projectionKeepsSundayOffEvenWhenWorkingSundaysIsEnabled() {
        val live = liveWithSevenPeriods(sunday, attended = 80, held = 100)

        val row = buildAttendanceProjection(
            live = live,
            days = 1,
            nowMillis = sunday
        ).single()

        assertTrue(row.isSunday)
        assertEquals(0, row.classesThatDay)
    }

    @Test
    fun workingSundaySummaryUsesCustomPeriodsWithoutASundayTimetableRow() {
        // The timetable has no Sunday row, only Monday. Custom mode provides an
        // explicit seven-slot universe for the working Sunday.
        val live = liveWithSevenPeriods(
            nowMillis = sunday,
            attended = 80,
            held = 100,
            timetableDay = "Mon"
        )

        val summary = todayBunkSummary(
            live = live,
            bunkedPeriods = (1..7).toSet(),
            nowMillis = sunday,
            sundayClassesEnabled = true,
            mode = PeriodCountMode.CUSTOM,
            customPeriodCount = 7
        )

        assertEquals(7, summary?.bunkedPeriods)
        assertEquals(80, summary?.attended)
        assertEquals(107, summary?.held)
    }

    @Test
    fun timetableTodayHandlesSparseSlotsAndPeriodEight() {
        val live = liveWithSevenPeriods(
            nowMillis = monday,
            attended = 80,
            held = 100,
            slots = listOf(1, 2, 4, 8),
            booked = 2
        )

        val remaining = todayRemainingPeriods(live, monday)
        val summary = todayBunkSummary(live, setOf(4, 8), monday)

        assertEquals(setOf(4, 8), remaining)
        assertEquals(2, summary?.bunkedPeriods)
        assertEquals(102, summary?.held)
        assertEquals(listOf(1, 2, 4, 8), todayPeriodSlots(live, monday).map { it.number })
    }

    @Test
    fun timetableProjectionPreservesPeriodEight() {
        val live = liveWithSevenPeriods(
            nowMillis = sunday,
            attended = 80,
            held = 100,
            timetableDay = "Mon",
            slots = (1..8).toList()
        )

        val rows = buildAttendanceProjection(live, days = 2, nowMillis = sunday)

        assertEquals(0, rows[0].classesThatDay)
        assertEquals(8, rows[1].classesThatDay)
        assertEquals(88, rows[1].attended)
        assertEquals(108, rows[1].held)
    }

    @Test
    fun customCountOverridesShortAndMissingTimetableDays() {
        val live = liveWithSevenPeriods(
            nowMillis = monday,
            attended = 80,
            held = 100,
            slots = (1..3).toList()
        )

        val rows = buildAttendanceProjection(
            live = live,
            days = 2,
            nowMillis = monday,
            mode = PeriodCountMode.CUSTOM,
            customPeriodCount = 6
        )

        assertEquals(listOf(6, 6), rows.map { it.classesThatDay })
        assertEquals(listOf(86, 92), rows.map { it.attended })
        assertEquals(listOf(106, 112), rows.map { it.held })
        assertEquals(
            (1..6).toList(),
            todayPeriodSlots(
                live,
                monday,
                mode = PeriodCountMode.CUSTOM,
                customPeriodCount = 6
            ).map { it.number }
        )
    }

    @Test
    fun missingTimetableDayDoesNotInventSevenPeriods() {
        val live = liveWithSevenPeriods(
            nowMillis = monday,
            attended = 80,
            held = 100,
            timetableDay = "Tue"
        )

        val row = buildAttendanceProjection(live, days = 1, nowMillis = monday).single()

        assertEquals(0, row.classesThatDay)
        assertEquals(80, row.attended)
        assertEquals(100, row.held)
        assertTrue(todayPeriodSlots(live, monday).isEmpty())
        assertTrue(todayRemainingPeriods(live, monday).isEmpty())
    }

    @Test
    fun unloadedTimetableDoesNotInventSevenPlaceholders() {
        assertTrue(todayPeriodSlots(null, monday).isEmpty())
    }

    private fun liveWithSevenPeriods(
        nowMillis: Long,
        attended: Int,
        held: Int,
        timetableDay: String = SimpleDateFormat("EEE", Locale.US).format(nowMillis),
        slots: List<Int> = (1..7).toList(),
        booked: Int = 0
    ): LiveAttendanceResponse {
        val dayName = timetableDay
        val periods = slots.map { slot ->
            TimetablePeriod(
                slotNumber = slot,
                collegePeriod = slot.toString(),
                subject = "22CSB3103-OOPS",
                time = ""
            )
        }
        return LiveAttendanceResponse(
            profile = ProfileInfo(
                name = "Test",
                rollNo = "22CSB3103",
                branch = "CSE",
                semester = "5",
                aggregate = Aggregate(
                    held = held,
                    attended = attended,
                    percentage = attended * 100.0 / held
                ),
                subjects = emptyList()
            ),
            attendance = AttendanceSection(
                subjects = emptyList(),
                today = if (booked > 0) {
                    listOf(
                        TodayAttendance(
                            date = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(nowMillis),
                            badges = listOf(
                                Badge(
                                    subject = "22CSB3103-OOPS",
                                    status = "",
                                    presentCount = booked,
                                    absentCount = 0
                                )
                            )
                        )
                    )
                } else emptyList(),
                timetable = listOf(TimetableDay(day = dayName, periods = periods))
            ),
            intelligence = Intelligence(
                targetPct = 75.0,
                safeSkips = SkipsInfo(
                    periods = 0,
                    days = 0,
                    remainingPeriods = 0,
                    projectedPercentage = 0.0,
                    status = "Safe",
                    classesNeededToRecover = 0
                )
            ),
            scrapedAt = ""
        )
    }
}
