package com.vignan.tracker

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// ===================== Timetable data (built from the backend) =====================

/** One rendered class run; [slots] may span multiple consecutive periods. */
data class TTItem(
    val slots: List<Int>,
    val name: String,
    val color: Color,
    val tag: String? = null,
    val startMin: Int?,
    val endMin: Int?,
    val timeLabel: String,
    val facultyName: String? = null,
) {
    fun contains(minuteOfDay: Int): Boolean {
        val start = startMin ?: return false
        val end = endMin ?: return false
        return minuteOfDay >= start && minuteOfDay < end
    }
}

/** Two-letter compact labels for the tighter day selector pills. */
internal val DAY_LABELS = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")

/** Base row height; a multi-period class grows by its actual slot span. */
internal val SLOT_ROW_H = 56.dp
internal val SLOT_GAP = 6.dp

// Muted accent clears WCAG non-text contrast against both surface themes.
internal val TimetableMuted: Color
    get() = if (TrackerColors.isLight) Color(0xFF7C8798) else Color(0xFF5F6B85)

private val SUBJECT_PALETTE = listOf(
    Color(0xFF3B7DD8), Color(0xFF4FAE6B), Color(0xFFE79A68), Color(0xFF8FB4E0),
    Color(0xFFC99A2E), Color(0xFFC2643A), Color(0xFF8C5FC4), Color(0xFF2FA3A0),
    Color(0xFFD95F8C), Color(0xFFA9CF9B)
)

private val LAB_RX = Regex("""\blab\b""", RegexOption.IGNORE_CASE)
private val TEST_RX = Regex("""\btest\b""", RegexOption.IGNORE_CASE)
private val CERT_RX = Regex("""\bcertif""", RegexOption.IGNORE_CASE)
private val TIME_RX = Regex("""(\d{1,2})[.:](\d{2})(?:\s*([AaPp])\.?\s*[Mm]\.?)?""")
private const val HALF_DAY_MINUTES = 12 * 60

internal fun dayIndexOf(name: String): Int? = when (name.trim().uppercase().take(3)) {
    "MON" -> 1
    "TUE" -> 2
    "WED" -> 3
    "THU" -> 4
    "FRI" -> 5
    "SAT" -> 6
    "SUN" -> 0
    else -> null
}

/** Strips a leading course code like "22CSB3103-OOPS" down to the readable name. */
private fun prettySubject(raw: String): String {
    val s = raw.trim()
    if (s.contains('-')) {
        val parts = s.split("-", limit = 2)
        if (parts[0].any { it.isDigit() }) return parts[1].trim()
    }
    return s
}

private fun detectTag(subject: String): String? = when {
    LAB_RX.containsMatchIn(subject) -> "LAB"
    TEST_RX.containsMatchIn(subject) -> "TEST"
    CERT_RX.containsMatchIn(subject) -> "CERT"
    else -> null
}

/** Distinct color per subject; stable across days via a hash of the subject name. */
internal fun resolveColor(name: String): Color = when (detectTag(name)) {
    "LAB" -> Color(0xFF8C5FC4)
    "TEST" -> Color(0xFFE0574F)
    "CERT" -> Color(0xFFA9CF9B)
    else -> SUBJECT_PALETTE[abs(name.trim().uppercase().hashCode()) % SUBJECT_PALETTE.size]
}

/** Parses portal ranges such as "8.45-9.35", "08:45-09:35", or "2.20 PM-3.10 PM". */
private fun parseTimeRange(time: String?): Pair<Int, Int>? {
    if (time.isNullOrBlank()) return null
    val matches = TIME_RX.findAll(time).toList()
    if (matches.size < 2) return null
    return clockMinutes(matches.first())?.let { start ->
        clockMinutes(matches.last())?.let { end -> start to end }
    }
}

private fun clockMinutes(match: MatchResult): Int? {
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    if (minute !in 0..59) return null
    return when (match.groupValues[3].uppercase()) {
        "A" -> if (hour in 1..12) (hour % 12) * 60 + minute else null
        "P" -> if (hour in 1..12) ((hour % 12) + 12) * 60 + minute else null
        "" -> if (hour in 0..23) hour * 60 + minute else null
        else -> null
    }
}

/**
 * Resolves the published 12-hour clock into minutes-of-day. A run uses its
 * first period's start and its last period's end. Bare 1–7 starts are treated
 * as afternoon when no earlier class establishes the day's chronology.
 */
private fun resolvePublishedRange(
    run: List<TimetablePeriod>,
    previousStartMin: Int?
): Pair<Int, Int>? {
    val first = parseTimeRange(run.first().time) ?: return null
    val last = parseTimeRange(run.last().time) ?: return null
    val firstMatch = TIME_RX.find(run.first().time) ?: return null
    val firstHour = firstMatch.groupValues[1].toIntOrNull() ?: return null

    var startMin = first.first
    if (previousStartMin == null &&
        firstMatch.groupValues[3].isBlank() &&
        firstHour in 1..7
    ) {
        startMin += HALF_DAY_MINUTES
    }
    if (previousStartMin != null) {
        while (startMin < previousStartMin) startMin += HALF_DAY_MINUTES
    }

    var endMin = last.second + (startMin - first.first)
    while (endMin <= startMin) endMin += HALF_DAY_MINUTES
    return startMin to endMin
}

/** Finds the faculty allocation for a subject: code containment first, then word overlap. */
private fun resolveFaculty(subject: String, faculty: List<FacultyAllocation>): String? {
    if (faculty.isEmpty()) return null
    val target = prettySubject(subject).trim().uppercase()
    if (target.isEmpty()) return null

    faculty.firstOrNull { f ->
        val code = f.code.trim().uppercase()
        code.length >= 3 && (target.contains(code) || code.contains(target))
    }?.let { return it.faculty.trim().ifBlank { null } }

    val targetWords = target.split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
    if (targetWords.isEmpty()) return null
    return faculty.firstOrNull { f ->
        f.subject.trim().uppercase()
            .split(Regex("\\W+"))
            .any { it.length >= 4 && it in targetWords }
    }?.faculty?.trim()?.ifBlank { null }
}

private fun buildItem(
    run: List<TimetablePeriod>,
    faculty: List<FacultyAllocation>,
    use24Hour: Boolean,
    previousStartMin: Int?
): TTItem {
    val first = run.first()
    val name = prettySubject(first.subject).ifBlank { "Class" }
    val publishedRange = resolvePublishedRange(run, previousStartMin)
    val timeLabel = publishedRange?.let { (startMin, endMin) ->
        "${formatClockTime(startMin, use24Hour)}–${formatClockTime(endMin, use24Hour)}"
    } ?: first.time.trim().ifBlank { "Time unavailable" }

    return TTItem(
        slots = run.map { it.slotNumber },
        name = name,
        color = resolveColor(name),
        tag = detectTag(name),
        startMin = publishedRange?.first,
        endMin = publishedRange?.second,
        timeLabel = timeLabel,
        facultyName = resolveFaculty(first.subject, faculty)
    )
}

/** Maps the backend's weekly timetable into renderable rows keyed by weekday index (0=Sun..6=Sat). */
fun buildWeeklyTimetable(
    timetable: List<TimetableDay>,
    faculty: List<FacultyAllocation>,
    use24Hour: Boolean = AppSettings.use24HourClock
): Map<Int, List<TTItem>> {
    if (timetable.isEmpty()) return emptyMap()
    val built = mutableMapOf<Int, List<TTItem>>()
    for ((dayIdx, periods) in timetableClassPeriodsByDay(timetable)) {
        val items = mutableListOf<TTItem>()
        var previousStartMin: Int? = null
        var i = 0
        while (i < periods.size) {
            var j = i
            while (j + 1 < periods.size &&
                periods[j + 1].slotNumber == periods[j].slotNumber + 1 &&
                periods[j + 1].subject.trim().equals(periods[j].subject.trim(), ignoreCase = true)
            ) j++
            val item = buildItem(periods.subList(i, j + 1), faculty, use24Hour, previousStartMin)
            items += item
            previousStartMin = item.startMin ?: previousStartMin
            i = j + 1
        }
        built[dayIdx] = items
    }
    return built
}

