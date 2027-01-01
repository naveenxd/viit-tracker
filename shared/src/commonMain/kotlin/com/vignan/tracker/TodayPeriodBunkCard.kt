package com.vignan.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private fun compactSubjectTag(raw: String): String {
    val cleaned = raw.substringBefore(" - ")
        .let { if (it.contains('-') && it.substringBefore('-').any(Char::isDigit)) it.substringAfter('-') else it }
        .trim()
        .uppercase()
    if (cleaned.isEmpty()) return ""
    val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        cleaned.length <= 5 -> cleaned
        words.size >= 2 -> words.mapNotNull { it.firstOrNull() }.joinToString("").take(5)
        else -> cleaned.take(5)
    }
}

/**
 * Today-only period picker: the fine-grained sibling of "mark leaves".
 *
 * The day-level calendar says "I will miss all of today". This card says "I
 * will miss periods 3 and 4". Only periods the portal has not already booked
 * are tappable. Timetable mode uses today's actual slots; custom mode overrides
 * an unreliable or missing timetable with a fixed count. Selected periods keep
 * counting as held but not attended, which flows straight into [ProjectionCard].
 */
@Composable
internal fun TodayPeriodBunkCard(
    liveResponse: LiveAttendanceResponse?,
    hasData: Boolean,
    modifier: Modifier = Modifier
) {
    // Period badges can land late, and the day can roll over while this card is
    // on screen. One refresh a minute keeps both the count and the day honest.
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            nowMillis = System.currentTimeMillis()
        }
    }

    val todayKey = projectionDateKey(nowMillis)
    LaunchedEffect(todayKey) { ProjectionMarks.ensurePeriodsDay(todayKey) }

    val isHoliday = todayKey in ProjectionMarks.holidayDates
    val isFullDayLeave = todayKey in ProjectionMarks.absentDates
    val sundayClasses = AppSettings.sundayClassesEnabled
    val periodCountMode = AppSettings.periodCountMode
    val customPeriodCount = AppSettings.customPeriodCount
    val isSunday = isSundayOffDay(
        java.util.Calendar.getInstance().apply { timeInMillis = nowMillis },
        sundayClasses
    )
    val blocked = isHoliday || isFullDayLeave || isSunday

    val bookedPeriods = remember(liveResponse, nowMillis) {
        liveResponse?.let { todayBookedPeriods(it, nowMillis) } ?: 0
    }
    val slots = remember(liveResponse, nowMillis, blocked, periodCountMode, customPeriodCount) {
        todayPeriodSlots(liveResponse, nowMillis, blocked, periodCountMode, customPeriodCount)
    }
    val periodSubjects = remember(liveResponse, nowMillis) {
        val dayIdx = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
            .get(java.util.Calendar.DAY_OF_WEEK) - 1
        liveResponse?.attendance?.timetable
            ?.let { timetableClassPeriodsByDay(it)[dayIdx].orEmpty() }
            ?.associate { it.slotNumber to compactSubjectTag(it.subject) }
            .orEmpty()
    }
    val showLabels = slots.any { !periodSubjects[it.number].isNullOrBlank() }
    val remaining = remember(liveResponse, nowMillis, periodCountMode, customPeriodCount) {
        todayRemainingPeriods(liveResponse, nowMillis, periodCountMode, customPeriodCount)
    }

    // A newer snapshot can prove a picked period has already been recorded, and
    // a full-day mark makes individual picks moot. Drop those, but do not drop
    // picks merely because the clock passed them: they still shape today's
    // forecast until fresh portal data says otherwise.
    LaunchedEffect(remaining, blocked) {
        ProjectionMarks.retainPeriodsToday(if (blocked) emptySet() else remaining)
    }

    val selected = ProjectionMarks.bunkedPeriodsToday
    val selectedValid = selected intersect remaining
    val summary = remember(
        liveResponse,
        selectedValid,
        blocked,
        todayKey,
        sundayClasses,
        periodCountMode,
        customPeriodCount
    ) {
        liveResponse?.let {
            todayBunkSummary(
                it,
                selectedValid,
                nowMillis,
                blocked,
                sundayClasses,
                periodCountMode,
                customPeriodCount
            )
        }
    }

    val anySelectable = slots.any { it.selectable }
    val statusText = when {
        isHoliday -> "Today is marked as a holiday."
        isFullDayLeave -> "Today is marked as a full-day leave."
        isSunday -> "Sunday · no classes to bunk."
        !hasData || liveResponse == null -> "Fetch attendance to pick today's periods."
        slots.isEmpty() -> "No periods found in today's timetable. Choose a custom count in Settings if needed."
        bookedPeriods >= slots.size -> "All ${slots.size} periods are already booked on the portal."
        selectedValid.isNotEmpty() -> buildString {
            append("${selectedValid.size} period")
            if (selectedValid.size != 1) append("s")
            append(" selected")
            summary?.let { append(" · after skip ${formatPercentage(it.percentage)}") }
        }
        !anySelectable -> "No periods left today."
        bookedPeriods == 0 -> "Tap any period to mark it as a bunk."
        else -> buildString {
            append("$bookedPeriods period")
            if (bookedPeriods != 1) append("s")
            append(" already booked · later periods stay open.")
        }
    }
    val statusColor = when {
        isHoliday || isFullDayLeave -> TrackerColors.WarningAmber
        selectedValid.isNotEmpty() -> summary
            ?.let { attendanceStatusColor(true, it.percentage) }
            ?: TrackerColors.TextSecondary
        else -> TrackerColors.TextMuted
    }

    val look = LocalAppLook.current
    LookStyledPanel(
        title = if (look == ProfileStyle.CLASSIC) "Select period to bunk today" else "Bunk periods today",
        index = if (look == ProfileStyle.POSTER) "04" else null,
        trailing = if (selectedValid.isNotEmpty() && summary != null) {
            {
                Text(
                    text = "after ${formatPercentage(summary.percentage)}",
                    color = statusColor,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        } else null,
        modifier = modifier.fillMaxWidth(),
        look = look,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Dynamically pick how many chips fit comfortably per row based on
            // screen width and system font scale so subject tags never squeeze
            // or clip on narrow / high-DPI devices.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val gap = 5.dp
                val minChipWidth = (42.dp * fontScale.coerceAtMost(1.35f))
                val maxCols = ((maxWidth + gap) / (minChipWidth + gap))
                    .toInt()
                    .coerceIn(3, 7)
                val rowSize = when {
                    slots.size <= maxCols -> slots.size.coerceAtLeast(1)
                    // Avoid an awkward single-chip orphan row when wrapping.
                    slots.size <= maxCols + 1 -> (slots.size + 1) / 2
                    else -> maxCols
                }

                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    slots.chunked(rowSize).forEach { rowSlots ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap)
                        ) {
                            rowSlots.forEach { slot ->
                                val isSelected = slot.number in selected
                                PeriodChip(
                                    slot = slot,
                                    subjectTag = periodSubjects[slot.number],
                                    showLabelSlot = showLabels,
                                    selected = isSelected,
                                    onClick = { ProjectionMarks.togglePeriodToday(slot.number) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(rowSize - rowSlots.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = statusText,
                color = statusColor,
                fontSize = 11.sp,
                fontFamily = if (look == ProfileStyle.WALLET || look == ProfileStyle.POSTER) FontFamily.Monospace else FontFamily.SansSerif,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun PeriodChip(
    slot: TodayPeriodSlot,
    subjectTag: String?,
    showLabelSlot: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // A booked period cannot be newly marked, but an already-marked one stays
    // tappable so the user can always take the mark back.
    val clickable = slot.selectable || selected
    val background = when {
        selected -> TrackerColors.PrimaryWhite
        slot.selectable -> TrackerColors.SurfaceElevated
        else -> TrackerColors.SurfaceInput
    }
    val foreground = when {
        selected -> TrackerColors.PureBlack
        slot.selectable -> if (TrackerColors.isLight) {
            TrackerColors.TextSecondary
        } else {
            TrackerColors.TextPrimary
        }
        else -> TrackerColors.TextMuted
    }
    val tagColor = when {
        selected -> TrackerColors.PureBlack.copy(alpha = 0.72f)
        slot.selectable -> TrackerColors.TextMuted
        else -> TrackerColors.TextSubtle
    }
    val borderColor = if (selected) {
        TrackerColors.PrimaryWhite
    } else {
        TrackerColors.HairlineBorderLight
    }
    val description = buildString {
        append("Period ${slot.number}")
        if (!subjectTag.isNullOrBlank()) append(", $subjectTag")
        when {
            selected -> append(", selected to bunk")
            slot.selectable -> append(", available")
            else -> append(", already booked on the portal")
        }
    }

    val look = LocalAppLook.current
    val chipShape = RoundedCornerShape(lookSpecOf(look).chipRadius)
    val isPoster = look == ProfileStyle.POSTER
    val isHolo = look == ProfileStyle.HOLO
    val chipBorderWidth = if (isPoster && selected) 1.5.dp else 1.dp
    val finalBorderColor = when {
        selected && isHolo -> TitaniumHighlight.copy(alpha = 0.7f)
        selected -> TrackerColors.PrimaryWhite
        isHolo && slot.selectable -> TitaniumBorderDark
        isPoster && slot.selectable -> TrackerColors.HairlineBorderLight
        else -> borderColor
    }
    Box(
        modifier = modifier
            .heightIn(min = if (showLabelSlot) 48.dp else 36.dp)
            .clip(chipShape)
            .background(background)
            .border(chipBorderWidth, finalBorderColor, chipShape)
            .then(if (clickable) Modifier.pressClickable(onClick = onClick) else Modifier)
            .padding(horizontal = 2.dp, vertical = if (showLabelSlot) 6.dp else 5.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = "${slot.number}",
                color = foreground,
                fontSize = 13.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            if (showLabelSlot && !subjectTag.isNullOrBlank()) {
                Text(
                    text = subjectTag,
                    color = tagColor,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    letterSpacing = 0.1.sp
                )
            }
        }
    }
}
