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
    val isSyncing: Boolean = false
) {
    fun asSyncing(): WidgetData = copy(isSyncing = true)

    companion object {
        fun syncing() = WidgetData(isSyncing = true)

        fun from(response: LiveAttendanceResponse): WidgetData {
            val skips = response.intelligence.safeSkips
            val aggregate = response.profile.aggregate
            val nowMs = System.currentTimeMillis()
            val entries = response.attendance.today
            val todayEntry = entries.firstOrNull { isSameCalendarDay(it.date, nowMs) }
                ?: entries.lastOrNull { parseLooseDate(it.date) == null }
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
                todayNoRecords = todayEntry != null && todayEntry.badges.isEmpty()
            )
        }

        private fun shortSubjectCode(raw: String): String =
            raw.substringBefore(" - ")
                .substringBefore('-')
                .trim()
                .uppercase()
                .ifBlank { "SUB" }

        private fun isSameCalendarDay(raw: String?, nowMs: Long): Boolean {
            val epoch = parseLooseDate(raw) ?: return false
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = epoch }
            val now = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
            return cal.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
                    cal.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR)
        }

        private fun parseLooseDate(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
            val cleaned = raw.trim().uppercase()
            if (cleaned.length == 5 && cleaned[2] == '/') {
                val dd = cleaned.substring(0, 2).toIntOrNull()
                val mm = cleaned.substring(3, 5).toIntOrNull()
                if (dd != null && mm != null && dd in 1..31 && mm in 1..12) {
                    val cal = java.util.Calendar.getInstance()
                    cal.set(java.util.Calendar.MONTH, mm - 1)
                    cal.set(java.util.Calendar.DAY_OF_MONTH, dd)
                    return cal.timeInMillis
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
    }
}

internal object WidgetDataLoader {
    suspend fun loadCached(context: Context): WidgetData? {
        val repository = AttendanceRepository()
        val creds = repository.getStoredCredentials() ?: return null
        if (!repository.isSessionValid(creds, System.currentTimeMillis())) return null
        val cached = repository.getCachedAttendanceResponse() ?: return null
        return WidgetData.from(cached)
    }
}
