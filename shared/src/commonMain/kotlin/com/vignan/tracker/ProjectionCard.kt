package com.vignan.tracker

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * "Attendance as per data" projection: for today and each of the next N−1 days, what the
 * overall attendance WILL be at the end of that day if scheduled classes are attended,
 * plus the skippable buffer to stay above the configured target.
 *
 * Sundays and days the user marked as holidays are present but greyed out. Supports
 * simulated absences cascading forward.
 */
data class ProjectionRow(
    val dateMs: Long,
    val dateText: String,      // display-ready; formatted once per projection build
    val isSunday: Boolean = false, // true for Sundays (greyed out)
    val isHoliday: Boolean = false, // user-marked: same "no classes" effect as a Sunday
    val classesThatDay: Int,   // classes added to the tally by this day
    val attended: Int,         // cumulative at the END of this day
    val held: Int,
    val percentage: Double,
    val skippable: Int,        // periods that can still be skipped
    val isAbsent: Boolean = false, // user marked the whole day absent in simulation
    val bunkedPeriods: Int = 0 // specific periods picked to bunk today
) {
    /** Day with nothing scheduled: a Sunday, or a day the user marked as holiday. */
    val isOffDay: Boolean get() = isSunday || isHoliday

    /** Some, but not all, of today's classes are marked as skipped. */
    val isPartiallyBunked: Boolean get() = !isAbsent && bunkedPeriods > 0

    /** Any bunk mark at all: full day or selected periods. */
    val isBunked: Boolean get() = isAbsent || isPartiallyBunked
}

/**
 * The user's marks on the projection, shared by the card and the calendar sheets
 * above it, so marking a date in the calendar moves the forecast immediately.
 *
 * Session-scoped on purpose, like the absence simulation it grew out of: these
 * are "what if" marks, not real attendance records.
 *
 * The two sets are mutually exclusive — a day is either bunked (held but not
 * attended) or off (nothing added at all) — because a date cannot be read both
 * ways.
 */
internal object ProjectionMarks {
    /** Left swipe, or a date marked as leave in the calendar. */
    var absentDates by mutableStateOf(setOf<String>())
        private set

    /** Right swipe, or a date marked as a holiday in the calendar. */
    var holidayDates by mutableStateOf(setOf<String>())
        private set

    /**
     * Specific periods picked to bunk today, from the selected period-count source.
     * Session-scoped like the day marks: these shape the forecast, they are not
     * portal attendance records. The set is cleared when the date rolls over.
     */
    var bunkedPeriodsToday by mutableStateOf(setOf<Int>())
        private set

    /** Date the period picks belong to, so an overnight session starts clean. */
    private var periodsDayKey: String? = null

    val isEmpty: Boolean
        get() = absentDates.isEmpty() && holidayDates.isEmpty() && bunkedPeriodsToday.isEmpty()

    fun toggleAbsent(dateKey: String) {
        val wasMarked = dateKey in absentDates
        absentDates = if (wasMarked) absentDates - dateKey else absentDates + dateKey
        holidayDates = holidayDates - dateKey
        // A full-day leave supersedes period picks for that day.
        if (!wasMarked && dateKey == projectionDateKey(System.currentTimeMillis())) {
            bunkedPeriodsToday = emptySet()
        }
    }

    fun toggleHoliday(dateKey: String) {
        val wasMarked = dateKey in holidayDates
        holidayDates = if (wasMarked) holidayDates - dateKey else holidayDates + dateKey
        absentDates = absentDates - dateKey
        if (!wasMarked && dateKey == projectionDateKey(System.currentTimeMillis())) {
            bunkedPeriodsToday = emptySet()
        }
    }

    /** Replace the bunked dates wholesale, from the calendar's Apply. */
    fun setAbsent(dates: Set<String>) {
        absentDates = dates
        holidayDates = holidayDates - dates
        if (projectionDateKey(System.currentTimeMillis()) in dates) {
            bunkedPeriodsToday = emptySet()
        }
    }

    /** Replace the holiday dates wholesale, from the calendar's Apply. */
    fun setHolidays(dates: Set<String>) {
        holidayDates = dates
        absentDates = absentDates - dates
        if (projectionDateKey(System.currentTimeMillis()) in dates) {
            bunkedPeriodsToday = emptySet()
        }
    }

    /** Toggle one of today's periods. Callers gate this on [TodayPeriodSlot.selectable]. */
    fun togglePeriodToday(period: Int) {
        bunkedPeriodsToday = if (period in bunkedPeriodsToday) {
            bunkedPeriodsToday - period
        } else {
            bunkedPeriodsToday + period
        }
    }

    /**
     * Drop picks the portal no longer considers ahead. This is deliberately not
     * time-based: a period picked while it was ahead stays in the forecast until
     * a newer snapshot shows it has already been counted.
     */
    fun retainPeriodsToday(allowed: Set<Int>) {
        val kept = bunkedPeriodsToday intersect allowed
        if (kept != bunkedPeriodsToday) bunkedPeriodsToday = kept
    }

    /** Reset picks when the calendar day changes, without losing them on rotation. */
    fun ensurePeriodsDay(dateKey: String) {
        val known = periodsDayKey
        when {
            known == null -> periodsDayKey = dateKey
            known != dateKey -> {
                periodsDayKey = dateKey
                bunkedPeriodsToday = emptySet()
            }
        }
    }

    fun clear() {
        absentDates = emptySet()
        holidayDates = emptySet()
        bunkedPeriodsToday = emptySet()
    }
}

/** Row/mark key: "d MMM" (e.g. "23 Sep"). Shared by the rows and the mark calendar. */
internal const val PROJECTION_DATE_PATTERN = "d MMM"

/** [PROJECTION_DATE_PATTERN] applied to a millisecond instant, in device-local time. */
internal fun projectionDateKey(millis: Long): String =
    java.text.SimpleDateFormat(PROJECTION_DATE_PATTERN, java.util.Locale.US)
        .format(java.util.Date(millis))

/**
 * Periods that can still be missed while staying at or above [targetPct].
 *
 * `attended / (held + k) >= target / 100` solved for k, floored. At 75% this
 * is the old `(4·a − 3·h) / 3`; at 80% it becomes `(5·a − 4·h) / 4`.
 */
internal fun skippablePeriods(
    attended: Int,
    held: Int,
    targetPct: Double = AppSettings.targetPct
): Int {
    val target = normalizeTargetPct(targetPct)
    return kotlin.math.floor(attended * 100.0 / target - held)
        .toInt()
        .coerceAtLeast(0)
}

/** Calendar.DAY_OF_WEEK (1=Sun..7=Sat) → weekly-map index (0=Sun..6=Sat). */
private fun dayMapIndex(cal: java.util.Calendar): Int = cal.get(java.util.Calendar.DAY_OF_WEEK) - 1

/**
 * True when [cal] falls on a Sunday and the period picker is locked for it.
 * Working Sundays flips this for today's picker only; the projection card
 * always keeps Sunday as an off day.
 */
internal fun isSundayOffDay(
    cal: java.util.Calendar,
    sundayClassesEnabled: Boolean = AppSettings.sundayClassesEnabled
): Boolean =
    cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY &&
        !sundayClassesEnabled

/** Classes for a weekday from the selected period-count source; missing days → 0. */
private fun scheduledClasses(
    timetable: List<TimetableDay>,
    mapIdx: Int,
    mode: PeriodCountMode,
    customPeriodCount: Int
): Int = periodNumbersForDay(timetable, mapIdx, mode, customPeriodCount).size

/** Calendar time → stable "yyyy-MM-dd" key for detecting a day rollover. */
private fun dayKey(time: java.util.Date): String =
    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(time)

/** One of today's period chips from the selected period-count source. */
internal data class TodayPeriodSlot(
    val number: Int,
    val selectable: Boolean
)

/**
 * Today's badge rows, matched to the device's current date.
 *
 * The portal may also return an undated row; that is the best fallback when the
 * date format shifts. This mirrors the Today panel's selection so the picker
 * and the panel always talk about the same day.
 */
private fun todayBadgeEntry(
    live: LiveAttendanceResponse,
    nowMillis: Long
): TodayAttendance? {
    val entries = live.attendance.today
    if (entries.isEmpty()) return null
    val parsed = entries.map { it to parseLooseDate(it.date) }
    return parsed.firstOrNull { isSameCalendarDay(it.second, nowMillis) }?.first
        ?: parsed.lastOrNull { it.second == null }?.first
}

/** How many periods a portal badge says were already booked for that subject today. */
private fun Badge.bookedPeriods(): Int {
    val counted = presentCount + absentCount
    if (counted > 0) return counted
    val normalized = status.trim().uppercase()
    return normalized.count { it == 'P' || it == 'A' }
}

/**
 * Completed periods today, straight from the portal's today badges.
 *
 * Deliberately ignores the device clock and timetable: portal writes are often
 * delayed, and a timetable can be cached or wrong. The count stays uncapped;
 * the selected period universe decides how many later slots remain available.
 */
internal fun todayBookedPeriods(
    live: LiveAttendanceResponse,
    nowMillis: Long = System.currentTimeMillis()
): Int {
    val entry = todayBadgeEntry(live, nowMillis) ?: return 0
    return entry.badges.sumOf { it.bookedPeriods() }.coerceAtLeast(0)
}

/**
 * Chips for today. The selected source supplies the period universe; the
 * portal-booked class count decides how many leading scheduled periods are
 * already done. Dropping a count rather than comparing slot numbers also
 * handles timetables with free-period gaps such as 1, 2, 4 and 7.
 */
internal fun todayPeriodSlots(
    live: LiveAttendanceResponse?,
    nowMillis: Long = System.currentTimeMillis(),
    blocked: Boolean = false,
    mode: PeriodCountMode = AppSettings.periodCountMode,
    customPeriodCount: Int = AppSettings.customPeriodCount
): List<TodayPeriodSlot> {
    if (live == null) {
        if (mode == PeriodCountMode.TIMETABLE) return emptyList()
        return (1..normalizeCustomPeriodCount(customPeriodCount)).map {
            TodayPeriodSlot(number = it, selectable = false)
        }
    }
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
    val periods = periodNumbersForDay(
        live.attendance.timetable,
        dayMapIndex(cal),
        mode,
        customPeriodCount
    )
    val booked = todayBookedPeriods(live, nowMillis)
    return periods.mapIndexed { index, number ->
        TodayPeriodSlot(
            number = number,
            selectable = !blocked && index >= booked
        )
    }
}

/** Scheduled slots after today's portal-booked class count. */
private fun remainingTodaySlots(
    live: LiveAttendanceResponse,
    cal: java.util.Calendar,
    mode: PeriodCountMode,
    customPeriodCount: Int
): List<Int> {
    val booked = todayBookedPeriods(live, cal.timeInMillis)
    return periodNumbersForDay(
        live.attendance.timetable,
        dayMapIndex(cal),
        mode,
        customPeriodCount
    ).drop(booked)
}

/** Period numbers still open today, matching the chips and pruning rule. */
internal fun todayRemainingPeriods(
    live: LiveAttendanceResponse?,
    nowMillis: Long = System.currentTimeMillis(),
    mode: PeriodCountMode = AppSettings.periodCountMode,
    customPeriodCount: Int = AppSettings.customPeriodCount
): Set<Int> {
    if (live == null) return emptySet()
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
    val booked = todayBookedPeriods(live, nowMillis)
    return periodNumbersForDay(
        live.attendance.timetable,
        dayMapIndex(cal),
        mode,
        customPeriodCount
    ).drop(booked).toSet()
}

/** Attendance if the picked periods are bunked: held grows, attended does not. */
internal data class TodayBunkSummary(
    val remainingPeriods: Int,
    val bunkedPeriods: Int,
    val attended: Int,
    val held: Int,
    val percentage: Double
)

/**
 * What the picked periods cost: each bunk adds a held class without adding an
 * attended one. Other periods still ahead today are deliberately left out —
 * they are not attended yet, so counting them here would raise "after skip"
 * above the current percentage and hide the cost of the bunk. The projection
 * card remains the end-of-day forecast that assumes those classes are attended.
 */
internal fun todayBunkSummary(
    live: LiveAttendanceResponse,
    bunkedPeriods: Set<Int>,
    nowMillis: Long = System.currentTimeMillis(),
    blocked: Boolean = false,
    sundayClassesEnabled: Boolean = AppSettings.sundayClassesEnabled,
    mode: PeriodCountMode = AppSettings.periodCountMode,
    customPeriodCount: Int = AppSettings.customPeriodCount
): TodayBunkSummary? {
    val agg = live.profile.aggregate
    if (agg.held <= 0 || blocked) return null

    val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
    if (isSundayOffDay(cal, sundayClassesEnabled)) return null

    // Match the picker's selected period universe exactly. The projection card
    // stays Sunday-off, so this widget needs its own count for a working Sunday.
    val remaining = todayRemainingPeriods(live, nowMillis, mode, customPeriodCount)
    val picked = bunkedPeriods.count { it in remaining }
    val attended = agg.attended
    val held = agg.held + picked

    return TodayBunkSummary(
        remainingPeriods = remaining.size,
        bunkedPeriods = picked,
        attended = attended,
        held = held,
        percentage = if (held > 0) attended * 100.0 / held else 0.0
    )
}

/**
 * Builds the attendance projection list for the given number of days.
 * - Row 0 is TODAY at end-of-day: the portal snapshot plus the selected source's
 *   slots after the periods the portal has already booked — attended, or missed
 *   if today is in [absentDates] or individual periods are in [bunkedPeriodsToday].
 *   Completed periods are counted from today's portal badges, not the device clock.
 * - Future days (starting tomorrow) project attendance assuming scheduled classes
 *   are attended, or missed if included in [absentDates]. Timetable mode uses each
 *   day's actual distinct slots; custom mode uses one fixed count every working day.
 * - Sundays, and any day in [holidayDates], are present in sequence but marked as off days:
 *   0 classes, percentages carried forward, greyed out. A holiday is the user saying the
 *   college does not run that day, so nothing is added to either tally — unlike an absence,
 *   which still counts the classes as held. When a date is in both sets the holiday wins.
 *   Working Sundays never changes this: the period picker is a separate, today-only tool.
 */
fun buildAttendanceProjection(
    live: LiveAttendanceResponse,
    days: Int,
    absentDates: Set<String> = emptySet(),
    holidayDates: Set<String> = emptySet(),
    bunkedPeriodsToday: Set<Int> = emptySet(),
    nowMillis: Long = System.currentTimeMillis(),
    targetPct: Double = AppSettings.targetPct,
    mode: PeriodCountMode = AppSettings.periodCountMode,
    customPeriodCount: Int = AppSettings.customPeriodCount
): List<ProjectionRow> {
    val agg = live.profile.aggregate
    if (agg.held <= 0) return emptyList()
    val target = normalizeTargetPct(targetPct)

    val timetable = live.attendance.timetable
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
    // "d MMM" (e.g. "23 Sep") keeps dates compact and guarantees room for labels without clipping
    val dateFormat = java.text.SimpleDateFormat(PROJECTION_DATE_PATTERN, java.util.Locale.US)

    var attended = agg.attended
    var held = agg.held
    val rows = mutableListOf<ProjectionRow>()

    // Row 0 — TODAY at end-of-day: snapshot + the classes still ahead of the scrape
    val isTodaySunday = cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY
    val todayDateText = dateFormat.format(java.util.Date(cal.timeInMillis))
    val isTodayHoliday = !isTodaySunday && todayDateText in holidayDates

    if (isTodaySunday || isTodayHoliday) {
        rows += ProjectionRow(
            dateMs = cal.timeInMillis,
            dateText = todayDateText,
            isSunday = isTodaySunday,
            isHoliday = isTodayHoliday,
            classesThatDay = 0,
            attended = attended,
            held = held,
            percentage = if (held > 0) attended * 100.0 / held else 0.0,
            skippable = skippablePeriods(attended, held, target),
            isAbsent = false
        )
    } else {
        val remainingSlots = remainingTodaySlots(live, cal, mode, customPeriodCount)
        val todayClasses = remainingSlots.size
        val isTodayAbsent = todayDateText in absentDates
        val todayBunks = if (isTodayAbsent) {
            0
        } else {
            remainingSlots.count { it in bunkedPeriodsToday }
        }

        if (isTodayAbsent) {
            // Absent/Bunked: classes held increases, but attended does not!
            held += todayClasses
        } else {
            // Only the picked periods are missed; the rest are assumed attended.
            attended += todayClasses - todayBunks
            held += todayClasses
        }

        rows += ProjectionRow(
            dateMs = cal.timeInMillis,
            dateText = todayDateText,
            isSunday = false,
            classesThatDay = todayClasses,
            attended = attended,
            held = held,
            percentage = if (held > 0) attended * 100.0 / held else 0.0,
            skippable = skippablePeriods(attended, held, target),
            isAbsent = isTodayAbsent,
            bunkedPeriods = todayBunks
        )
    }

    // Future days: iterate starting tomorrow until we reach requested count of days
    while (rows.size < days) {
        cal.add(java.util.Calendar.DAY_OF_MONTH, 1)

        val isSunday = cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY
        val dateText = dateFormat.format(java.util.Date(cal.timeInMillis))
        val isHoliday = !isSunday && dateText in holidayDates

        if (isSunday || isHoliday) {
            // Off day: greyed out, 0 classes scheduled, stats carry forward from the
            // previous day. Same treatment either way — a holiday is the user telling
            // the projection the college is shut, so no classes are added at all.
            rows += ProjectionRow(
                dateMs = cal.timeInMillis,
                dateText = dateText,
                isSunday = isSunday,
                isHoliday = isHoliday,
                classesThatDay = 0,
                attended = attended,
                held = held,
                percentage = if (held > 0) attended * 100.0 / held else 0.0,
                skippable = skippablePeriods(attended, held, target),
                isAbsent = false
            )
        } else {
            val classes = scheduledClasses(timetable, dayMapIndex(cal), mode, customPeriodCount)
            val isAbsent = dateText in absentDates

            if (isAbsent) {
                // Absent/Bunked: classes held increases, but attended does not!
                held += classes
            } else {
                // Attended: both increase
                attended += classes
                held += classes
            }

            rows += ProjectionRow(
                dateMs = cal.timeInMillis,
                dateText = dateText,
                isSunday = false,
                classesThatDay = classes,
                attended = attended,
                held = held,
                percentage = if (held > 0) attended * 100.0 / held else 0.0,
                skippable = skippablePeriods(attended, held, target),
                isAbsent = isAbsent
            )
        }
    }
    return rows
}

// ---------------------------------------------------------------- card

private val PROJECTION_RANGES = listOf(10, 30, 60)

@Composable
fun ProjectionCard(
    liveResponse: LiveAttendanceResponse?,
    hasData: Boolean,
    modifier: Modifier = Modifier
) {
    var range by remember { mutableStateOf(10) }
    var showHelp by remember { mutableStateOf(false) }
    // The marks live in ProjectionMarks so the calendar sheets above the card
    // write straight into what the forecast reads.
    val absentDates = ProjectionMarks.absentDates
    val holidayDates = ProjectionMarks.holidayDates
    val bunkedPeriodsToday = ProjectionMarks.bunkedPeriodsToday
    // Recompute the projection when the calendar day rolls over, so the "today"
    // row and its remaining classes stay correct without a refetch.
    var dayStamp by remember { mutableStateOf(dayKey(java.util.Calendar.getInstance().time)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            val now = dayKey(java.util.Calendar.getInstance().time)
            if (now != dayStamp) {
                dayStamp = now
                break
            }
        }
    }

    val targetPct = AppSettings.targetPct
    val periodCountMode = AppSettings.periodCountMode
    val customPeriodCount = AppSettings.customPeriodCount
    val rows = remember(
        liveResponse,
        range,
        absentDates,
        holidayDates,
        bunkedPeriodsToday,
        dayStamp,
        targetPct,
        periodCountMode,
        customPeriodCount
    ) {
        liveResponse?.let {
            buildAttendanceProjection(
                it,
                range,
                absentDates,
                holidayDates,
                bunkedPeriodsToday,
                targetPct = targetPct,
                mode = periodCountMode,
                customPeriodCount = customPeriodCount
            )
        } ?: emptyList()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .padding(16.dp)
    ) {
        Column {
            // Header in two shared rows: the name and its "i" sit with the range
            // control up top, the hint (or the mark count) shares the second row
            // with Reset. Stacking the icon over the chips made the right side a
            // row taller than the left, which left the hint sitting in dead space.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ATTENDANCE PROJECTION",
                        color = TrackerColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    ProjectionInfoButton(onClick = { showHelp = true })
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    PROJECTION_RANGES.forEach { r ->
                        RangeChip(
                            label = "${r}D",
                            selected = range == r,
                            onClick = { range = r }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        absentDates.isEmpty() && holidayDates.isEmpty() && bunkedPeriodsToday.isEmpty() ->
                            "Swipe left to bunk, right for holiday"
                        else -> buildString {
                            if (bunkedPeriodsToday.isNotEmpty()) {
                                append("${bunkedPeriodsToday.size} period")
                                if (bunkedPeriodsToday.size != 1) append("s")
                                append(" today")
                            }
                            if (absentDates.isNotEmpty()) {
                                if (isNotEmpty()) append(" · ")
                                append("${absentDates.size} bunked")
                            }
                            if (holidayDates.isNotEmpty()) {
                                if (isNotEmpty()) append(" · ")
                                append("${holidayDates.size} holiday")
                            }
                        }
                    },
                    color = when {
                        absentDates.isNotEmpty() || bunkedPeriodsToday.isNotEmpty() -> TrackerColors.DangerRose
                        holidayDates.isNotEmpty() -> TrackerColors.WarningAmber
                        else -> TrackerColors.TextSubtle
                    },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (!ProjectionMarks.isEmpty) {
                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(TrackerColors.DangerRoseSubtle)
                            .pressClickable { ProjectionMarks.clear() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "RESET",
                            color = TrackerColors.DangerRose,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(11.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TrackerColors.HairlineBorder)
            )
            Spacer(modifier = Modifier.height(6.dp))

            when {
                !hasData -> Text(
                    text = "Fetch attendance to project the next $range days.",
                    color = TrackerColors.TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                rows.isEmpty() -> Text(
                    text = "Not enough data to project yet.",
                    color = TrackerColors.TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                else -> {
                    // Table Column Headers
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DATE",
                            color = TrackerColors.TextSubtle,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.weight(1.3f)
                        )
                        Text(
                            text = "PROJECTED",
                            color = TrackerColors.TextSubtle,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1.0f)
                        )
                        Text(
                            text = "CLASSES",
                            color = TrackerColors.TextSubtle,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "BUFFER",
                            color = TrackerColors.TextSubtle,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(44.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        rows.forEachIndexed { index, row ->
                            ProjectionLine(
                                row = row,
                                isToday = index == 0,
                                onSwipeBunk = { ProjectionMarks.toggleAbsent(row.dateText) },
                                onSwipeHoliday = { ProjectionMarks.toggleHoliday(row.dateText) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHelp) {
        ProjectionHelpSheet(onDismiss = { showHelp = false })
    }
}

/**
 * Info affordance beside the card's name: a drawn circled "i" at the app's glyph
 * weight. The 24dp target keeps it no taller than the range chips it shares a
 * row with, so the header stays two tight rows.
 */
@Composable
private fun ProjectionInfoButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(15.dp)) {
            val sw = 1.4.dp.toPx()
            val w = size.width
            val h = size.height

            drawCircle(
                color = TrackerColors.TextMuted,
                radius = (size.minDimension - sw) / 2f,
                style = Stroke(width = sw)
            )
            // Stem and dot, sized off the stroke so the mark stays optically even
            // with the ring at any size.
            drawLine(
                color = TrackerColors.TextMuted,
                start = Offset(w * 0.5f, h * 0.46f),
                end = Offset(w * 0.5f, h * 0.74f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = TrackerColors.TextMuted,
                radius = sw * 0.65f,
                center = Offset(w * 0.5f, h * 0.29f)
            )
        }
    }
}

@Composable
private fun RangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) TrackerColors.SurfaceElevated else Color.Transparent)
            .border(
                1.dp,
                if (selected) TrackerColors.HairlineBorderLight else Color.Transparent,
                shape
            )
            .pressClickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) TrackerColors.PrimaryWhite else TrackerColors.TextMuted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ProjectionLine(
    row: ProjectionRow,
    isToday: Boolean,
    onSwipeBunk: () -> Unit,
    onSwipeHoliday: () -> Unit
) {
    var dragOffset by remember { mutableStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dragOffset"
    )

    val rowBackground = when {
        row.isBunked -> TrackerColors.DangerRoseSubtle
        isToday -> TrackerColors.SurfaceElevated.copy(alpha = 0.5f)
        else -> Color.Transparent
    }

    val rowBorder = when {
        row.isBunked -> TrackerColors.DangerRose.copy(alpha = 0.3f)
        isToday -> TrackerColors.HairlineBorderLight
        else -> Color.Transparent
    }

    val pctColor = when {
        row.isOffDay -> TrackerColors.TextSubtle
        row.isAbsent -> TrackerColors.DangerRose
        else -> attendanceStatus(row.percentage).color
    }

    // Sundays are certainly off, so they recede furthest. A marked holiday is the
    // user's own call and stays a little more legible. Applied to the row's content
    // only: the row itself must stay opaque, or the drag reveal underneath would
    // show through its text.
    val rowAlpha = when {
        row.isSunday -> 0.35f
        row.isHoliday -> 0.6f
        else -> 1f
    }

    val rowShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
    ) {
        // Drag previews: left swipe offers BUNK on the right edge, right swipe offers
        // HOLIDAY on the left. An already-marked day offers the way back instead
        // ("RESTORE" / "CLEAR"), so a swipe never silently re-marks what is set.
        if (!row.isSunday && dragOffset < -8f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(rowShape)
                    .background(if (row.isAbsent) TrackerColors.SurfaceElevated else TrackerColors.DangerRoseSubtle)
                    .padding(end = 12.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = if (row.isAbsent) "RESTORE" else "BUNK",
                    color = if (row.isAbsent) TrackerColors.TextSecondary else TrackerColors.DangerRose,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
        }

        if (!row.isSunday && dragOffset > 8f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(rowShape)
                    .background(
                        if (row.isHoliday) TrackerColors.SurfaceInput else TrackerColors.SurfaceElevated
                    )
                    .padding(start = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = if (row.isHoliday) "CLEAR" else "HOLIDAY",
                    color = if (row.isHoliday) TrackerColors.TextSecondary else TrackerColors.PrimaryWhite,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
        }

        // Foreground content. Swipes only — a tap used to toggle a bunk, but the row
        // is also the thing being read, so an accidental tap could move the forecast
        // under the reader.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                .clip(rowShape)
                // Opaque base first: the reveal behind this row must never show
                // through, whether or not this row paints a tint of its own.
                .background(TrackerColors.SurfaceDark)
                .background(rowBackground)
                .border(1.dp, rowBorder, rowShape)
                .then(
                    // Sundays already have nothing scheduled; every other day — today
                    // included — takes the bunk (left) and holiday (right) swipes.
                    if (!row.isSunday) {
                        Modifier
                            .pointerInput(row.dateText, row.isAbsent, row.isHoliday) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        when {
                                            dragOffset < -50f -> onSwipeBunk()
                                            dragOffset > 50f -> onSwipeHoliday()
                                        }
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        dragOffset = 0f
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffset = (dragOffset + dragAmount).coerceIn(-100f, 100f)
                                    }
                                )
                            }
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(rowAlpha),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Date column with absent indicator, or the off-day marker
                Row(
                    modifier = Modifier.weight(1.3f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (row.isBunked) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(TrackerColors.DangerRose)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = when {
                            row.isSunday -> "${row.dateText} (Sun)"
                            row.isHoliday -> "${row.dateText} (Hol)"
                            else -> row.dateText
                        },
                        color = when {
                            row.isSunday -> TrackerColors.TextSubtle
                            row.isHoliday -> TrackerColors.TextMuted
                            row.isBunked -> TrackerColors.DangerRose
                            isToday -> TrackerColors.TextPrimary
                            else -> TrackerColors.TextSecondary
                        },
                        fontSize = if (row.isOffDay) 10.sp else 11.sp,
                        fontWeight = if (isToday || row.isBunked) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Projected percentage
                Text(
                    text = formatPercentage(row.percentage),
                    color = pctColor,
                    fontSize = if (row.isOffDay) 10.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1.0f)
                )

                // Attended / Held count
                Text(
                    text = if (row.isOffDay) "—" else "${row.attended}/${row.held}",
                    color = when {
                        row.isSunday -> TrackerColors.TextSubtle
                        row.isHoliday -> TrackerColors.TextMuted
                        row.isBunked -> TrackerColors.DangerRose.copy(alpha = 0.8f)
                        else -> TrackerColors.TextMuted
                    },
                    fontSize = if (row.isOffDay) 10.sp else 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.weight(1.1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                // Buffer Badge / Bunk Badge / Off-Day Badge
                Box(
                    modifier = Modifier.width(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        row.isOffDay -> {
                            Text(
                                text = "OFF",
                                // A holiday is the user's own mark, so it reads
                                // brighter than a Sunday nobody can change.
                                color = if (row.isHoliday) TrackerColors.TextSecondary
                                else TrackerColors.TextSubtle,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        row.isAbsent -> {
                            Text(
                                text = "BUNK",
                                color = TrackerColors.DangerRose,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        row.isPartiallyBunked -> {
                            Text(
                                text = "-${row.bunkedPeriods}",
                                color = TrackerColors.DangerRose,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        else -> {
                            SkippableBadge(count = row.skippable)
                        }
                    }
                }
            }
        }
    }
}

/** Minimal buffer text: periods that can still be skipped from this day on. */
@Composable
private fun SkippableBadge(count: Int) {
    Text(
        text = if (count > 0) "+$count" else "0",
        color = if (count > 0) TrackerColors.SafeEmerald else TrackerColors.TextSubtle,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        textAlign = TextAlign.Center
    )
}
