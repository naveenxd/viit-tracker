package com.vignan.tracker

/** Source used to decide which class periods exist on a working day. */
enum class PeriodCountMode(val id: String, val label: String) {
    TIMETABLE("timetable", "Timetable"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromId(raw: String?): PeriodCountMode =
            entries.firstOrNull { it.id == raw } ?: TIMETABLE
    }
}

const val DEFAULT_CUSTOM_PERIOD_COUNT = 7
const val MIN_CUSTOM_PERIOD_COUNT = 1
const val MAX_CUSTOM_PERIOD_COUNT = 20

private val NON_CLASS_SUBJECTS = setOf(
    "N/A", "NA", "NIL", "NULL",
    "FREE", "FREE PERIOD", "LUNCH", "LUNCH BREAK", "BREAK"
)

/** True only for a real class entry, not a blank/free/lunch timetable cell. */
internal fun TimetablePeriod.isClassPeriod(): Boolean {
    val subject = subject.trim()
    return slotNumber > 0 &&
        subject.any { it.isLetterOrDigit() } &&
        subject.uppercase() !in NON_CLASS_SUBJECTS
}

fun normalizeCustomPeriodCount(value: Int): Int =
    value.coerceIn(MIN_CUSTOM_PERIOD_COUNT, MAX_CUSTOM_PERIOD_COUNT)

/**
 * Real class cells grouped by weekday. Repeated weekday rows use the last row,
 * matching the timetable screen instead of merging stale and current schedules.
 */
internal fun timetableClassPeriodsByDay(
    timetable: List<TimetableDay>
): Map<Int, List<TimetablePeriod>> {
    val days = mutableMapOf<Int, List<TimetablePeriod>>()
    for (day in timetable) {
        val mapIdx = dayIndexOf(day.day) ?: continue
        days[mapIdx] = day.periods
            .filter { it.isClassPeriod() }
            .sortedBy { it.slotNumber }
            .distinctBy { it.slotNumber }
    }
    return days
}

/**
 * Actual period numbers scheduled for [mapIdx], without the display grid's
 * seven-slot limit. Duplicate slot numbers describe one physical period;
 * multi-period labs still contribute every distinct slot they occupy.
 */
internal fun timetablePeriodNumbers(
    timetable: List<TimetableDay>,
    mapIdx: Int
): List<Int> = timetableClassPeriodsByDay(timetable)[mapIdx].orEmpty()
    .map { it.slotNumber }
    .distinct()
    .sorted()

/**
 * Timetable mode follows each weekday separately and gives an empty/missing
 * day zero classes. Custom mode instead assumes the same contiguous period
 * universe on every working day, providing an override for unreliable data.
 */
internal fun periodNumbersForDay(
    timetable: List<TimetableDay>,
    mapIdx: Int,
    mode: PeriodCountMode = AppSettings.periodCountMode,
    customPeriodCount: Int = AppSettings.customPeriodCount
): List<Int> = when (mode) {
    PeriodCountMode.TIMETABLE -> timetablePeriodNumbers(timetable, mapIdx)
    PeriodCountMode.CUSTOM ->
        (1..normalizeCustomPeriodCount(customPeriodCount)).toList()
}
