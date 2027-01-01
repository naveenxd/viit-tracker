package com.vignan.tracker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlin.math.abs

// ===================== Screen =====================

@Composable
fun TimetableScreen(
    liveResponse: LiveAttendanceResponse? = null,
    onOpenSettings: () -> Unit = {}
) {
    val attendance = liveResponse?.attendance
    val facultyList = remember(attendance) { attendance?.faculty.orEmpty() }
    val use24Hour = AppSettings.use24HourClock
    val weekly = remember(attendance?.timetable, facultyList, use24Hour) {
        buildWeeklyTimetable(attendance?.timetable.orEmpty(), facultyList, use24Hour)
    }

    // Live clock — keeps the NOW card and the current-period highlight fresh.
    val timeInfo by produceState(initialValue = getCurrentTimeInfo()) {
        while (true) {
            value = getCurrentTimeInfo()
            delay(30_000)
        }
    }
    val todayIdx = timeInfo.dayOfWeekIdx
    var selectedDay by rememberSaveable { mutableStateOf(todayIdx) }
    var showFacultyDialog by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 56.dp.toPx() }
    val maxDragVisualPx = with(density) { 36.dp.toPx() }
    val dragOffsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var dragAccumulator by remember { mutableFloatStateOf(0f) }

    val profile = liveResponse?.profile
    val semesterLabel = profile?.semester?.trim()?.takeIf { it.isNotEmpty() }
    val branchLabel = profile?.branch?.trim()?.takeIf { it.isNotEmpty() }

    Column(modifier = Modifier.fillMaxWidth()) {
        ScreenHeader(
            eyebrow = "TIMETABLE",
            title = branchLabel ?: "Weekly schedule",
            subtitle = if (semesterLabel != null) "VIGNAN'S IIT  ·  ${semesterLabel.uppercase()}" else "VIGNAN'S IIT",
            onSettingsClick = onOpenSettings,
            // The faculty trigger lives on the NOW card rather than here: as a
            // header chip it fought the title for width (which then ellipsised
            // names like "Computer Science and Engineering") and had to be
            // 44dp tall next to a 34dp gear. The header is title + gear only.
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (weekly.isEmpty()) {
            TimetableUnavailableCard()
        } else {
            RealTimeNowCard(
                timeInfo = timeInfo,
                weekly = weekly,
                use24Hour = use24Hour,
                facultyCount = facultyList.size,
                onFacultyClick = { showFacultyDialog = true }
            )

            Spacer(modifier = Modifier.height(16.dp))

            DaySelectorTabs(
                selectedDay = selectedDay,
                todayIdx = todayIdx,
                onSelect = { selectedDay = it }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Each day renders only its real class runs, including slots beyond 7.
            // Horizontal swipe follows the finger with gentle resistance and
            // springs cleanly when crossing days or snapping back.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(swipeThresholdPx, maxDragVisualPx) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                dragAccumulator = 0f
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAccumulator += dragAmount
                                val damped = (dragAccumulator * 0.34f)
                                    .coerceIn(-maxDragVisualPx, maxDragVisualPx)
                                scope.launch { dragOffsetX.snapTo(damped) }
                            },
                            onDragEnd = {
                                when {
                                    dragAccumulator <= -swipeThresholdPx -> {
                                        selectedDay = (selectedDay + 1) % 7
                                    }
                                    dragAccumulator >= swipeThresholdPx -> {
                                        selectedDay = (selectedDay + 6) % 7
                                    }
                                }
                                dragAccumulator = 0f
                                scope.launch {
                                    if (AppSettings.motionEnabled) {
                                        dragOffsetX.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.78f, stiffness = 420f)
                                        )
                                    } else {
                                        dragOffsetX.snapTo(0f)
                                    }
                                }
                            },
                            onDragCancel = {
                                dragAccumulator = 0f
                                scope.launch {
                                    if (AppSettings.motionEnabled) {
                                        dragOffsetX.animateTo(0f, motionSpring())
                                    } else {
                                        dragOffsetX.snapTo(0f)
                                    }
                                }
                            }
                        )
                    }
                    .graphicsLayer {
                        translationX = dragOffsetX.value
                        val progress = (kotlin.math.abs(dragOffsetX.value) / maxDragVisualPx).coerceIn(0f, 1f)
                        alpha = 1f - progress * 0.14f
                    }
            ) {
                AnimatedContent(
                    targetState = selectedDay,
                    transitionSpec = {
                        val forward = when {
                            initialState == 6 && targetState == 0 -> true
                            initialState == 0 && targetState == 6 -> false
                            else -> targetState > initialState
                        }
                        horizontalSwap(forward = forward, fraction = 0.06f)
                    },
                    label = "timetableDay"
                ) { day ->
                    val dayItems = weekly[day].orEmpty()
                    if (dayItems.isEmpty()) {
                        NoClassesCard(isSunday = day == 0)
                    } else {
                        SlotGrid(
                            dayItems = dayItems,
                            isToday = day == todayIdx,
                            nowMin = timeInfo.minutesOfDay
                        )
                    }
                }
            }
        }

    }

    if (showFacultyDialog) {
        FacultyDialog(facultyList = facultyList, onDismiss = { showFacultyDialog = false })
    }
}

// ===================== Dynamic class list =====================

/** Renders only API-provided class runs; no fixed slot count or invented free rows. */
@Composable
private fun SlotGrid(
    dayItems: List<TTItem>,
    isToday: Boolean,
    nowMin: Int
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SLOT_GAP)
    ) {
        dayItems.forEach { item ->
            val span = item.slots.size
            PeriodRowCard(
                timeLabel = item.timeLabel,
                name = item.name,
                color = item.color,
                tag = item.tag,
                facultyName = item.facultyName,
                isCurrent = isToday && item.contains(nowMin),
                height = SLOT_ROW_H * span + SLOT_GAP * (span - 1)
            )
        }
    }
}

@Composable
private fun PeriodRowCard(
    timeLabel: String,
    name: String,
    color: Color,
    tag: String?,
    facultyName: String?,
    isCurrent: Boolean,
    height: Dp
) {
    val look = LocalAppLook.current
    val spec = lookSpecOf(look)
    val rowShape = RoundedCornerShape(spec.insetRadius)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .then(
                if (isCurrent) {
                    Modifier
                        .clip(rowShape)
                        .background(TrackerColors.SurfaceElevated)
                        .border(1.dp, TrackerColors.WarningAmber, rowShape)
                } else {
                    Modifier.lookCard(tier = LookSurfaceTier.STANDARD, cornerOverride = spec.insetRadius, look = look)
                }
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(height * 0.5f)
                    .clip(CircleShape)
                    .background(color)
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Fixed time gutter — aligns across every day
            Row(
                modifier = Modifier.width(80.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCurrent) {
                    PulseDot(color = TrackerColors.WarningAmber)
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = timeLabel,
                    color = if (isCurrent) TrackerColors.TextSecondary else TrackerColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    color = TrackerColors.TextPrimary,
                    fontSize = if (look == ProfileStyle.POSTER) 13.sp else 14.sp,
                    fontWeight = if (look == ProfileStyle.POSTER) FontWeight.Black else FontWeight.SemiBold,
                    fontFamily = rememberLookFonts(look).body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (facultyName != null) {
                    Text(
                        text = facultyName,
                        color = TrackerColors.TextMuted,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (tag != null) {
                TagChip(text = tag, color = color)
            }
        }
    }
}

@Composable
private fun NoClassesCard(isSunday: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp)
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "NO CLASSES",
                color = TrackerColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isSunday) "It's Sunday — enjoy the day off." else "Nothing scheduled for this day.",
                color = TrackerColors.TextSubtle,
                fontSize = 11.sp,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PulseDot(color: Color) {
    val alpha = rememberShimmerAlpha(initial = 0.35f, target = 1f)
    Box(
        modifier = Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
private fun TagChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.2f))
            .border(1.dp, color, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
    }
}

// ===================== NOW card =====================

@Composable
private fun RealTimeNowCard(
    timeInfo: TimeInfo,
    weekly: Map<Int, List<TTItem>>,
    use24Hour: Boolean,
    facultyCount: Int = 0,
    onFacultyClick: () -> Unit = {}
) {
    val nowMin = timeInfo.minutesOfDay
    val items = weekly[timeInfo.dayOfWeekIdx].orEmpty()
    val current = items.firstOrNull { it.contains(nowMin) }
    val next = if (current == null) {
        items.firstOrNull { it.startMin?.let { start -> start > nowMin } == true }
    } else null

    var statusLabel = "TODAY"
    var statusTitle = "No classes"
    var statusTime = "Off"
    var statusColor = TimetableMuted
    var facultyInfo: String? = null

    if (items.isNotEmpty()) {
        when {
            current != null -> {
                statusLabel = "IN PROGRESS"
                statusTitle = current.name
                statusTime = current.timeLabel
                statusColor = current.color
                facultyInfo = current.facultyName
            }
            next != null -> {
                statusLabel = "UP NEXT"
                statusTitle = next.name
                statusTime = next.startMin?.let { start ->
                    "Starts ${formatClockTime(start, use24Hour)}"
                } ?: next.timeLabel
                statusColor = next.color
                facultyInfo = next.facultyName
            }
            else -> {
                statusLabel = "TODAY"
                statusTitle = "Done for the day"
                statusTime = "See you tomorrow"
                statusColor = TimetableMuted
            }
        }
    }

    val look = LocalAppLook.current
    LookFeatureCard(
        tag = statusLabel,
        headerTrailing = statusTime,
        look = look
    ) {
        val showInlineMeta = look == ProfileStyle.CLASSIC
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .heightIn(min = if (showInlineMeta) 56.dp else 36.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (showInlineMeta) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulseDot(color = statusColor)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusLabel,
                            color = TrackerColors.TextMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.2.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Text(
                    text = statusTitle,
                    color = TrackerColors.TextPrimary,
                    fontSize = if (look == ProfileStyle.POSTER) 20.sp else 18.sp,
                    fontWeight = if (look == ProfileStyle.CLASSIC) FontWeight.Bold else rememberLookFonts(look).displayWeight,
                    fontFamily = if (look == ProfileStyle.CLASSIC) FontFamily.SansSerif else rememberLookFonts(look).display,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (showInlineMeta) {
                    Text(
                        text = statusTime,
                        color = TrackerColors.TextMuted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (facultyInfo != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = facultyInfo,
                        color = TrackerColors.WarningAmber,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (facultyCount > 0) {
                Spacer(modifier = Modifier.width(12.dp))
                FacultyTrigger(count = facultyCount, onClick = onFacultyClick)
            }
        }
    }
}

// ===================== Day selector =====================

@Composable
private fun DaySelectorTabs(
    selectedDay: Int,
    todayIdx: Int,
    onSelect: (Int) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            (0..6).forEach { dayIdx ->
                val isSelected = dayIdx == selectedDay
                val isToday = dayIdx == todayIdx
                val dayShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(dayShape)
                        .background(
                            when {
                                isSelected -> TrackerColors.PrimaryWhite
                                isToday -> TrackerColors.SurfaceElevated
                                else -> TrackerColors.SurfaceDark
                            }
                        )
                        .border(
                            1.dp,
                            when {
                                isSelected -> TrackerColors.PrimaryWhite
                                isToday -> TrackerColors.HairlineBorderLight
                                else -> TrackerColors.HairlineBorder
                            },
                            dayShape
                        )
                        .pressClickable { onSelect(dayIdx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = DAY_LABELS[dayIdx],
                        color = if (isSelected) TrackerColors.PureBlack else TrackerColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            (0..6).forEach { dayIdx ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    dayIdx == todayIdx -> TrackerColors.WarningAmber
                                    dayIdx == selectedDay -> TrackerColors.TextSubtle
                                    else -> Color.Transparent
                                }
                            )
                    )
                }
            }
        }
    }
}

// ===================== Faculty dialog =====================

/**
 * Faculty entry point, carried on the NOW card rather than in the page header.
 *
 * In the header it competed with the title for width (long branch names
 * ellipsised earlier) and had to be 44dp tall next to a 34dp gear, so the two
 * never lined up. Here it is contextual — "who teaches today" — and costs no
 * extra vertical space, because the NOW card is already ~84dp tall.
 */
@Composable
private fun FacultyTrigger(count: Int, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .lookCard(tier = LookSurfaceTier.INSET)
            .pressClickable(onClick = onClick)
            .semantics { contentDescription = "Faculty and courses, $count allocations" }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PersonGlyph(color = TrackerColors.TextSecondary)

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "$count",
            color = TrackerColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/** Head + shoulders, same hairline weight as the nav bar's canvas glyphs. */
@Composable
private fun PersonGlyph(
    modifier: Modifier = Modifier,
    color: Color = TrackerColors.TextSecondary
) {
    Canvas(modifier = modifier.size(15.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.5.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)

        drawCircle(
            color = color,
            radius = w * 0.20f,
            center = Offset(w * 0.5f, h * 0.29f),
            style = stroke
        )

        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.17f, h * 0.54f),
            size = Size(w * 0.66f, h * 0.72f),
            style = stroke
        )
    }
}

@Composable
private fun FacultyDialog(
    facultyList: List<FacultyAllocation>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .dialogEnter()
                .lookCard(tier = LookSurfaceTier.HERO)
        ) {
            // Header reuses the page header's rhythm (mono eyebrow → sans title),
            // with the standard close button so it matches the settings page.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FACULTY",
                        color = TrackerColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "${facultyList.size} allocations",
                        color = TrackerColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = "Who teaches what, for your section",
                        color = TrackerColors.TextSubtle,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                HeaderIconButton(
                    onClick = onDismiss,
                    contentDescription = "Close faculty list"
                ) { CloseGlyph() }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TrackerColors.HairlineBorder)
            )

            // One grouped list with hairline rules — previously every row was its
            // own bordered card, which at 17 rows read as a wall of boxes.
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    itemsIndexed(facultyList) { index, fac ->
                        FacultyDialogRow(
                            faculty = fac,
                            modifier = Modifier.staggeredAppear(index)
                        )

                        if (index != facultyList.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp)
                                    .height(1.dp)
                                    .background(TrackerColors.HairlineBorder)
                            )
                        }
                    }
                }

                // 17 rows never fit, so the list always ends mid-row. Fade the cut
                // instead of letting it collide with the dialog's rounded corner.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, TrackerColors.SurfaceDark)
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun FacultyDialogRow(faculty: FacultyAllocation, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(resolveColor(faculty.subject))
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = faculty.subject,
                color = TrackerColors.TextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (faculty.code.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = faculty.code,
                    color = TrackerColors.TextSubtle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp,
                    maxLines = 1
                )
            }
        }

        if (faculty.faculty.isNotBlank()) {
            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = faculty.faculty,
                color = TrackerColors.TextSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 128.dp)
            )
        }
    }
}

// ===================== Empty state =====================

@Composable
private fun TimetableUnavailableCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .padding(horizontal = 20.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "TIMETABLE UNAVAILABLE",
                color = TrackerColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tap FETCH ATTENDANCE on the home tab to pull the latest schedule for your section.",
                color = TrackerColors.TextSubtle,
                fontSize = 11.sp,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center
            )
        }
    }
}
