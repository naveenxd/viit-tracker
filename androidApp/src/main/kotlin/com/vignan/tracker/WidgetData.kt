package com.vignan.tracker

import android.content.Context

/** Snapshot loading shared by the home widgets. */
internal enum class WidgetChipTone { SAFE, WARNING, DANGER, NEUTRAL }

internal data class WidgetTodayChip(
    val subject: String,
    val present: Int,
    val absent: Int
) {
    val countLabel: String
        get() = when {
            present > 0 && absent > 0 -> "${present}P ${absent}A"
            present > 0 -> "${present}P"
            absent > 0 -> "${absent}A"
            else -> "—"
        }

    val label: String get() = "$subject $countLabel"

    val tone: WidgetChipTone
        get() = when {
            present > 0 && absent == 0 -> WidgetChipTone.SAFE
            absent > 0 && present == 0 -> WidgetChipTone.DANGER
            present > 0 && absent > 0 -> WidgetChipTone.WARNING
            else -> WidgetChipTone.NEUTRAL
        }

    val contentDescription: String
        get() = buildString {
            append(subject)
            if (present > 0) append(", $present present")
            if (absent > 0) append(", $absent absent")
        }
}

/** Transient status-line confirmation shown in the widget after a tap-to-refresh. */
internal data class WidgetFlash(val text: String, val ok: Boolean)

/** Everything a tap-to-refresh produces: new snapshot, toast text, status-line text. */
internal data class WidgetRefreshOutcome(
    val data: WidgetData,
    val toast: String,
    val flash: WidgetFlash?
)

internal data class WidgetData(
    val studentName: String = "",
    val rollNumber: String = "",
    val overallPercentage: Double = 0.0,
    val attended: Int = 0,
    val conducted: Int = 0,
    val targetPct: Double = DEFAULT_TARGET_PCT,
    val safeSkipPeriods: Int = 0,
    val classesNeededToRecover: Int = 0,
    val todayChips: List<WidgetTodayChip> = emptyList(),
    val todayNoClasses: Boolean = false,
    val todayNoRecords: Boolean = false,
    val isSyncing: Boolean = false,
    /** Local time the payload was fetched; 0 when restored from an old cache. */
    val fetchedAt: Long = 0L
) {
    fun asSyncing(): WidgetData = copy(isSyncing = true)

    fun isStale(now: Long = System.currentTimeMillis()): Boolean =
        fetchedAt <= 0L || now - fetchedAt > ATTENDANCE_STALE_AFTER_MS

    companion object {
        fun syncing() = WidgetData(isSyncing = true)

        fun from(
            response: LiveAttendanceResponse,
            fetchedAt: Long = System.currentTimeMillis()
        ): WidgetData {
            val skips = response.intelligence.safeSkips
            val aggregate = response.profile.aggregate
            val nowMs = System.currentTimeMillis()
            val entries = response.attendance.today
            // Only a row whose date actually resolves to today may be labelled
            // as today. The old fallback grabbed the last undated row and could
            // show an arbitrary historical day as current.
            val todayEntry = entries.firstOrNull { isSameCalendarDay(it.date, nowMs) }
            val chips = todayEntry?.badges.orEmpty().map { badge ->
                val run = badge.status.uppercase().replace(" ", "")
                WidgetTodayChip(
                    subject = shortSubjectCode(badge.subject),
                    present = badge.presentCount.takeIf { it > 0 }
                        ?: run.count { it == 'P' },
                    absent = badge.absentCount.takeIf { it > 0 }
                        ?: run.count { it == 'A' }
                )
            }
            return WidgetData(
                studentName = response.profile.name,
                rollNumber = response.profile.rollNo,
                overallPercentage = aggregate.percentage,
                attended = aggregate.attended,
                conducted = aggregate.held,
                targetPct = normalizeTargetPct(response.intelligence.targetPct),
                safeSkipPeriods = skips.periods,
                classesNeededToRecover = skips.classesNeededToRecover,
                todayChips = chips,
                todayNoClasses = todayEntry == null,
                todayNoRecords = todayEntry != null && todayEntry.badges.isEmpty(),
                fetchedAt = fetchedAt
            )
        }

        private fun shortSubjectCode(raw: String): String =
            raw.substringBefore(" - ")
                .substringBefore('-')
                .trim()
                .uppercase()
                .ifBlank { "SUB" }

        private fun isSameCalendarDay(raw: String?, nowMs: Long): Boolean {
            val epoch = parseLooseDate(raw, nowMs) ?: return false
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = epoch }
            val now = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
            return cal.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
                    cal.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR)
        }
    }
}

/**
 * Best-effort parse of the date shapes the portal sends. [nowMs] supplies the
 * year for the bare `dd/MM` form, so a December cache is not re-read as this
 * year's January when the process restarts in January.
 */
internal fun parseLooseDate(
    raw: String?,
    nowMs: Long = System.currentTimeMillis()
): Long? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim().uppercase()
    if (cleaned.length == 5 && cleaned[2] == '/') {
        val dd = cleaned.substring(0, 2).toIntOrNull()
        val mm = cleaned.substring(3, 5).toIntOrNull()
        if (dd != null && mm != null && dd in 1..31 && mm in 1..12) {
            val today = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
            val ty = today.get(java.util.Calendar.YEAR)
            val tm = today.get(java.util.Calendar.MONTH) + 1
            val td = today.get(java.util.Calendar.DAY_OF_MONTH)
            val year = if (mm > tm || (mm == tm && dd > td)) ty - 1 else ty
            val cal = java.util.Calendar.getInstance().apply {
                timeInMillis = nowMs
                isLenient = false
                set(year, mm - 1, dd)
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            return runCatching { cal.timeInMillis }.getOrNull()
        }
    }
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd",
        "dd/MM/yyyy, hh:mm:ss a",
        "dd/MM/yyyy, hh:mm a",
        "dd/MM/yyyy"
    )
    for (pattern in patterns) {
        val parsed = runCatching {
            val format = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
            format.isLenient = false
            format.parse(cleaned)
        }.getOrNull()
        if (parsed != null) return parsed.time
    }
    return null
}

internal object WidgetDataLoader {
    suspend fun loadCached(context: Context): WidgetData? {
        val repository = AttendanceRepository()
        val creds = repository.getStoredCredentials() ?: return null
        if (!repository.isSessionValid(creds, System.currentTimeMillis())) return null
        val snapshot = AttendanceCache.load() ?: return null
        return WidgetData.from(snapshot.response, snapshot.fetchedAt)
    }
}
