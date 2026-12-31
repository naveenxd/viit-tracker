package com.vignan.tracker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlin.math.ceil
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Range selector modes, top to bottom on the screen. */
private enum class ReportMode(val label: String) {
    PER_MONTH("MONTH"),
    TILL_NOW("TILL NOW"),
    FROM_TO("FROM - TO")
}

/** Month choices for the MONTH dropdown: value = "MM" (as the portal expects). */
private val MONTH_OPTIONS: List<Pair<String, String>> = listOf(
    "01" to "January",
    "02" to "February",
    "03" to "March",
    "04" to "April",
    "05" to "May",
    "06" to "June",
    "07" to "July",
    "08" to "August",
    "09" to "September",
    "10" to "October",
    "11" to "November",
    "12" to "December"
)

/**
 * Attendance screen (portal ATTENDANCE REPORT / ShowAttendance):
 * per-month breakdown, semester-to-date, or an arbitrary from-to range.
 */
@Composable
fun ReportScreen(
    onOpenSettings: () -> Unit = {},
    refreshTrigger: Int = 0
) {
    val repository = remember { AttendanceRepository() }
    val scope = rememberCoroutineScope()

    val now = remember { java.util.Calendar.getInstance() }
    val monthOptions = remember { MONTH_OPTIONS }
    // Current year first, then a few previous ones (reports are historical).
    val yearOptions = remember {
        val current = now.get(java.util.Calendar.YEAR)
        (current downTo current - 4).map { it.toString() }
    }

    var selectedModeName by rememberSaveable { mutableStateOf(ReportMode.PER_MONTH.name) }
    val selectedMode = remember(selectedModeName) {
        ReportMode.entries.firstOrNull { it.name == selectedModeName } ?: ReportMode.PER_MONTH
    }
    var month by rememberSaveable { mutableStateOf((now.get(java.util.Calendar.MONTH) + 1).toString().padStart(2, '0')) }
    var year by rememberSaveable { mutableStateOf(now.get(java.util.Calendar.YEAR).toString()) }
    var fromDate by rememberSaveable { mutableStateOf("") } // DD/MM/YYYY
    var toDate by rememberSaveable { mutableStateOf("") }   // DD/MM/YYYY
    var showFromPicker by remember { mutableStateOf(false) }
    var showToPicker by remember { mutableStateOf(false) }
    var excludeOthers by rememberSaveable { mutableStateOf(false) }
    var selectedSubject by remember { mutableStateOf<ReportSubject?>(null) }

    var isReportLoading by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<AttendanceReportResponse?>(null) }
    var reportQuery by remember { mutableStateOf<ReportQuery?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var requestedRange by remember { mutableStateOf("semester to date") }
    // Guards against an older request landing after the user switches ranges.
    var requestSeq by remember { mutableStateOf(0) }

    fun load(from: String?, to: String?, rangeLabel: String) {
        val query = ReportQuery(from, to, excludeOthers)
        val seq = ++requestSeq
        isReportLoading = true
        error = null
        requestedRange = rangeLabel

        // A different range must not render the previous range's numbers
        // under the new label while its own cache/network result is pending.
        if (reportQuery != query) {
            reportQuery = null
            report = null
        }

        scope.launch {
            // Cache first so revisiting a range paints immediately; the network
            // refresh then replaces it in place.
            if (reportQuery != query) {
                repository.getCachedAttendanceReport(query)?.let { cached ->
                    if (seq == requestSeq) {
                        report = cached
                        reportQuery = query
                    }
                }
            }

            val result = repository.fetchAttendanceReport(
                fromDate = query.fromDate,
                toDate = query.toDate,
                excludeOthers = query.excludeOthers
            )
            if (seq != requestSeq) return@launch

            result.fold(
                onSuccess = {
                    report = it
                    reportQuery = query
                },
                onFailure = {
                    // Keep cached data on screen; only an empty screen shows
                    // the failure.
                    if (report == null) error = it.toUserMessage()
                }
            )
            isReportLoading = false
        }
    }

    fun loadForMode() {
        when (selectedMode) {
            ReportMode.PER_MONTH -> {
                // A whole month is requested by passing only its first day — the
                // backend fills in the end of the range, so no toDate is sent.
                load("01/$month/$year", null, "${monthName(month)} $year")
            }
            // Semester to date: neither date is needed, just omit both.
            ReportMode.TILL_NOW -> load(null, null, "semester to date")
            ReportMode.FROM_TO -> {
                if (fromDate.isBlank() || toDate.isBlank()) {
                    requestSeq++
                    isReportLoading = false
                    error = "Pick both the from and to dates."
                    report = null
                    reportQuery = null
                    return
                }
                load(fromDate, toDate, "$fromDate → $toDate")
            }
        }
    }

    /** Re-runs the current query after the exclude-others option changes. */
    fun toggleExcludeOthers(value: Boolean) {
        if (value == excludeOthers) return
        excludeOthers = value
        val canLoad = selectedMode != ReportMode.FROM_TO ||
            (fromDate.isNotBlank() && toDate.isNotBlank())
        if (canLoad) loadForMode()
    }

    fun selectMode(mode: ReportMode) {
        if (mode == selectedMode) return
        selectedModeName = mode.name
        error = null
        when (mode) {
            // Till now needs no input, so load it straight away.
            ReportMode.TILL_NOW -> loadForMode()
            // Monthly is fully driven by the dropdowns — load the current selection.
            ReportMode.PER_MONTH -> loadForMode()
            // From-to waits for the user to pick dates.
            ReportMode.FROM_TO -> {
                requestSeq++
                isReportLoading = false
                report = null
                reportQuery = null
            }
        }
    }

    // Initial load: the current month (or restored selection) is loaded.
    LaunchedEffect(Unit) {
        if (selectedMode != ReportMode.FROM_TO || (fromDate.isNotBlank() && toDate.isNotBlank())) {
            loadForMode()
        }
    }

    // Parent pull-to-refresh bumps refreshTrigger.
    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) loadForMode()
    }

    // Currently selected range — also the header's live detail line.
    val pendingRange = when (selectedMode) {
        ReportMode.PER_MONTH -> "${monthName(month)} $year"
        ReportMode.TILL_NOW -> "SEMESTER → TODAY"
        ReportMode.FROM_TO -> if (fromDate.isBlank() || toDate.isBlank()) "PICK A RANGE" else "$fromDate  →  $toDate"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var showShare by remember { mutableStateOf(false) }
        ScreenHeader(
            eyebrow = "ATTENDANCE",
            title = "Subject-wise breakdown",
            subtitle = pendingRange,
            onSettingsClick = onOpenSettings,
            trailing = {
                if (report != null) {
                    HeaderIconButton(onClick = { showShare = true }, contentDescription = "Share") { ShareGlyph() }
                }
            }
        )
        if (showShare && report != null) {
            ShareSheet(
                title = "Attendance report",
                subtitle = pendingRange,
                fileBase = "attendance-report",
                csvText = reportCsv(report!!),
                jsonText = reportJson(report!!),
                buildPdf = { reportPdf(report!!, pendingRange) },
                onDismiss = { showShare = false }
            )
        }

        ReportModeSelector(selected = selectedMode, onSelect = { selectMode(it) })

        // ── Range panel ──────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .lookCard(tier = LookSurfaceTier.STANDARD)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RANGE",
                    color = TrackerColors.TextMuted,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = pendingRange,
                    color = TrackerColors.TextSecondary,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when (selectedMode) {
                ReportMode.PER_MONTH -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportDropdownField(
                            value = month,
                            displayValue = monthName(month),
                            options = monthOptions,
                            onSelect = { month = it },
                            modifier = Modifier.weight(1.15f)
                        )
                        ReportDropdownField(
                            value = year,
                            displayValue = year,
                            options = yearOptions.map { it to it },
                            onSelect = { year = it },
                            modifier = Modifier.weight(0.85f)
                        )
                    }
                    ReportLoadButton(
                        enabled = !isReportLoading,
                        onClick = { loadForMode() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ReportMode.TILL_NOW -> {
                    Text(
                        text = "Every class from the start of the semester through today.",
                        color = TrackerColors.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    ReportLoadButton(
                        enabled = !isReportLoading,
                        onClick = { loadForMode() },
                        label = "Reload",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ReportMode.FROM_TO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            FieldLabel("FROM")
                            Spacer(modifier = Modifier.height(6.dp))
                            ReportDatePickerField(
                                value = fromDate,
                                onClick = { showFromPicker = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            FieldLabel("TO")
                            Spacer(modifier = Modifier.height(6.dp))
                            ReportDatePickerField(
                                value = toDate,
                                onClick = { showToPicker = true },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    ReportLoadButton(
                        enabled = !isReportLoading,
                        onClick = { loadForMode() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(pressedScale = 0.99f) { toggleExcludeOthers(!excludeOthers) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CleanCheckbox(
                    checked = excludeOthers,
                    onCheckedChange = { toggleExcludeOthers(it) }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Exclude others",
                        color = TrackerColors.TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                    Text(
                        text = "Drop subjects outside your core set",
                        color = TrackerColors.TextSubtle,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // ── Result ───────────────────────────────────────────────────────
        // Keyed on which state is showing rather than on the report itself, so a
        // re-query that lands on the same card does not re-animate it.
        val currentReport = report
        val resultState = when {
            // Cached data stays visible while the background refresh runs.
            currentReport != null && currentReport.subjects.isEmpty() -> ReportState.EMPTY
            currentReport != null -> ReportState.RESULT
            isReportLoading -> ReportState.LOADING
            error != null -> ReportState.ERROR
            else -> ReportState.IDLE
        }

        // AnimatedContent keeps rendering the outgoing state while it fades out,
        // so the RESULT exit frame can still run after `report` is cleared (e.g.
        // switching to FROM-TO). Hold the last report for that frame instead of
        // force-unwrapping a value that is already null.
        var lastReport by remember { mutableStateOf<AttendanceReportResponse?>(null) }
        LaunchedEffect(currentReport) {
            if (currentReport != null) lastReport = currentReport
        }

        AnimatedContent(
            targetState = resultState,
            transitionSpec = { contentSwap() },
            label = "reportResult"
        ) { state ->
            when (state) {
                ReportState.LOADING -> ReportSkeleton()
                ReportState.ERROR -> ReportErrorCard(error ?: "", onRetry = { loadForMode() })
                ReportState.EMPTY -> ReportEmptyCard(requestedRange)
                ReportState.RESULT -> {
                    val snapshot = currentReport ?: lastReport
                    if (snapshot != null) {
                        ReportResultCard(
                            report = snapshot,
                            rangeLabel = requestedRange,
                            onSubjectClick = { selectedSubject = it }
                        )
                    }
                }
                ReportState.IDLE -> Spacer(modifier = Modifier.height(0.dp))
            }
        }
    }

    // ── Date pickers (FROM-TO) ───────────────────────────────────────────
    if (showFromPicker) {
        ReportDatePickerDialog(
            initialMillis = parseDdMmYyyyMillis(fromDate),
            onDismiss = { showFromPicker = false },
            onConfirm = { fromDate = it }
        )
    }
    if (showToPicker) {
        ReportDatePickerDialog(
            initialMillis = parseDdMmYyyyMillis(toDate),
            onDismiss = { showToPicker = false },
            onConfirm = { toDate = it }
        )
    }

    // ── Subject drill-down sheet ─────────────────────────────────────────
    selectedSubject?.let { subject ->
        ReportSubjectDetailSheet(
            subject = subject,
            repository = repository,
            onDismiss = { selectedSubject = null }
        )
    }
}

// ---------------------------------------------------------------- controls

/** Segmented control: one hairline container with a filled highlight for the active mode. */
@Composable
private fun ReportModeSelector(selected: ReportMode, onSelect: (ReportMode) -> Unit) {
    val spec = lookSpecOf(LocalAppLook.current)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lookSegmentedTrack()
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ReportMode.entries.forEach { mode ->
            val isSelected = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(spec.navPillShape)
                    .background(if (isSelected) TrackerColors.PrimaryWhite else Color.Transparent)
                    .pressClickable { onSelect(mode) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    color = if (isSelected) TrackerColors.PureBlack else TrackerColors.TextMuted,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/** "01" → "January"; falls back to the raw value for anything unexpected. */
private fun monthName(mm: String): String =
    MONTH_OPTIONS.firstOrNull { it.first == mm }?.second ?: mm

/** DatePickerState millis are UTC midnight — format in UTC so the day never shifts. */
private fun formatDdMmYyyy(utcMillis: Long): String {
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcMillis
    }
    val dd = cal.get(java.util.Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
    val mm = (cal.get(java.util.Calendar.MONTH) + 1).toString().padStart(2, '0')
    val yyyy = cal.get(java.util.Calendar.YEAR).toString()
    return "$dd/$mm/$yyyy"
}

/** Inverse of [formatDdMmYyyy]; null when the field is empty or malformed. */
private fun parseDdMmYyyyMillis(raw: String): Long? {
    val parts = raw.split("/")
    if (parts.size != 3) return null
    val dd = parts[0].toIntOrNull() ?: return null
    val mm = parts[1].toIntOrNull() ?: return null
    val yyyy = parts[2].toIntOrNull() ?: return null
    if (dd !in 1..31 || mm !in 1..12) return null
    return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(yyyy, mm - 1, dd)
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportDatePickerDialog(
    initialMillis: Long?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onConfirm(formatDdMmYyyy(it)) }
                    onDismiss()
                }
            ) {
                Text("OK", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL") }
        }
    ) {
        DatePicker(state = state, showModeToggle = false)
    }
}

/** Read-only date field that opens the picker instead of the keyboard. */
@Composable
private fun ReportDatePickerField(
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fieldShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius)
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(fieldShape)
            .background(TrackerColors.SurfaceInput)
            .border(1.dp, TrackerColors.HairlineBorder, fieldShape)
            .pressClickable(pressedScale = 0.99f) { onClick() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = value.ifBlank { "DD/MM/YYYY" },
            color = if (value.isBlank()) TrackerColors.TextMuted else TrackerColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center
        ) {
            CaretDown(tint = TrackerColors.TextMuted)
        }
    }
}

/** Tappable field that opens a dropdown of [options] (value to label). */
@Composable
private fun ReportDropdownField(
    value: String,
    displayValue: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val selectedIndex = options.indexOfFirst { it.first == value }

    // On open, bring the current selection into view: the list scrolls
    // proportionally to where the selection sits, so early months show the top,
    // later months the bottom, and the middle (Jun/Jul) lands centred.
    LaunchedEffect(expanded, scrollState.maxValue) {
        if (!expanded) {
            scrollState.scrollTo(0)
            return@LaunchedEffect
        }
        val max = scrollState.maxValue
        if (max == 0) return@LaunchedEffect
        val count = options.size
        val target = if (count <= 1) 0 else (selectedIndex.coerceAtLeast(0) * max) / (count - 1)
        scrollState.scrollTo(target)
    }

    val caretRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionTween(Motion.Medium),
        label = "reportCaretRotation"
    )

    BoxWithConstraints(modifier = modifier) {
        val menuWidth = maxWidth
        val fieldShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(fieldShape)
                .background(TrackerColors.SurfaceInput)
                .border(
                    1.dp,
                    if (expanded) TrackerColors.BorderFocused else TrackerColors.HairlineBorder,
                    fieldShape
                )
                .pressClickable(pressedScale = 0.99f) { expanded = !expanded }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayValue,
                color = TrackerColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (expanded) TrackerColors.SurfaceElevated else Color.Transparent)
                    .graphicsLayer { rotationZ = caretRotation },
                contentAlignment = Alignment.Center
            ) {
                CaretDown(tint = if (expanded) TrackerColors.TextSecondary else TrackerColors.TextMuted)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = TrackerColors.SurfaceElevated,
            shape = fieldShape,
            border = BorderStroke(1.dp, TrackerColors.HairlineBorderLight),
            offset = DpOffset(0.dp, 0.dp),
            modifier = Modifier.width(menuWidth)
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 264.dp)
                    .verticalScroll(scrollState)
            ) {
                options.forEach { (optValue, optLabel) ->
                    val isSelected = optValue == value
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = optLabel,
                                color = if (isSelected) TrackerColors.PrimaryWhite else TrackerColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        onClick = {
                            onSelect(optValue)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

/** Small rounded chevron used as the dropdown affordance. */
@Composable
private fun CaretDown(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(9.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.30f)
            lineTo(w * 0.5f, h * 0.70f)
            lineTo(w * 0.88f, h * 0.30f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        color = TrackerColors.TextMuted,
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 0.8.sp
    )
}

@Composable
private fun ReportLoadButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Load attendance"
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius))
            .background(if (enabled) TrackerColors.PrimaryWhite else TrackerColors.SurfaceElevated)
            .pressClickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) TrackerColors.PureBlack else TrackerColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.6.sp
        )
    }
}

// ---------------------------------------------------------------- results

/** Canonical status, shared by the hero and the subject rows. */
private fun statusColor(percentage: Double): Color =
    attendanceStatus(percentage, AppSettings.targetPct).color

private fun statusLabel(percentage: Double): String =
    attendanceStatus(percentage, AppSettings.targetPct).label

/** Thin rounded progress bar, animated into place. */
@Composable
private fun ReportProgressBar(fraction: Double, color: Color, height: Int = 6) {
    val progress by animateFloatAsState(
        targetValue = fraction.coerceIn(0.0, 1.0).toFloat(),
        animationSpec = motionTween(Motion.Progress),
        label = "reportProgress"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(CircleShape)
            .background(TrackerColors.HairlineBorder)
    ) {
        // fillMaxWidth(fraction) needs a positive fraction, so a 0% bar (or a
        // still-animating 0) just leaves the empty track showing.
        if (progress > 0.001f) {
            Box(
                modifier = Modifier
                    .height(height.dp)
                    .fillMaxWidth(progress)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun ReportResultCard(
    report: AttendanceReportResponse,
    rangeLabel: String,
    onSubjectClick: (ReportSubject) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReportSummaryCard(report, rangeLabel)
        ReportSubjectList(report, onSubjectClick = onSubjectClick)
    }
}

@Composable
private fun ReportSummaryCard(report: AttendanceReportResponse, rangeLabel: String) {
    val aggregate = report.aggregate
    val pctColor = statusColor(aggregate.percentage)
    val missed = (aggregate.held - aggregate.attended).coerceAtLeast(0)
    val look = LocalAppLook.current

    LookFeatureCard(
        tag = "OVERALL ATTENDANCE",
        headerTrailing = rangeLabel,
        look = look
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "OVERALL",
                    color = TrackerColors.TextMuted,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = rangeLabel,
                    color = TrackerColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ReportStatusPill(percentage = aggregate.percentage)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = formatPercentage(aggregate.percentage),
                color = pctColor,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "attendance",
                color = TrackerColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        ReportProgressBar(fraction = aggregate.percentage / 100.0, color = pctColor)

        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            ReportStat(label = "HELD", value = aggregate.held.toString(), modifier = Modifier.weight(1f))
            ReportStat(label = "ATTENDED", value = aggregate.attended.toString(), modifier = Modifier.weight(1f))
            ReportStat(label = "MISSED", value = missed.toString(), modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ReportStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = TrackerColors.TextMuted,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = TrackerColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ReportStatusPill(percentage: Double) {
    val color = statusColor(percentage)
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = statusLabel(percentage),
            color = color,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun ReportSubjectList(
    report: AttendanceReportResponse,
    onSubjectClick: (ReportSubject) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lookCard(tier = LookSurfaceTier.STANDARD)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SUBJECTS",
                color = TrackerColors.TextMuted,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp
            )
            Text(
                text = report.subjects.size.toString().padStart(2, '0'),
                color = TrackerColors.TextSubtle,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        report.subjects.forEachIndexed { index, subject ->
            val color = statusColor(subject.percentage)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredAppear(index)
                    .pressClickable(pressedScale = 0.99f) { onSubjectClick(subject) }
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = subject.subject.uppercase(),
                        color = TrackerColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "${subject.attended}/${subject.held}",
                        color = TrackerColors.TextSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = formatPercentage(subject.percentage),
                        color = color,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                ReportProgressBar(fraction = subject.percentage / 100.0, color = color, height = 4)
            }
            if (index != report.subjects.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(1.dp)
                        .background(TrackerColors.HairlineBorder)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- subject drill-down sheet

internal fun classesNeededForTarget(
    attended: Int,
    held: Int,
    targetPct: Double = AppSettings.targetPct
): Int {
    val target = normalizeTargetPct(targetPct)
    if (held <= 0 || attended * 100.0 / held >= target) return 0
    if (target >= 100.0) return 0
    val needed = ceil((target * held - 100.0 * attended) / (100.0 - target)).toInt()
    return needed.coerceAtLeast(0)
}

private fun matchRegisterSubject(
    subjectName: String,
    register: AttendanceRegisterResponse
): RegisterSubjectLog? {
    val norm = subjectName.trim().uppercase()
    val short = norm.split(" - ").first().trim()
    return register.subjects.firstOrNull { log ->
        val logNorm = log.subject.trim().uppercase()
        val logShort = logNorm.split(" - ").first().trim()
        logNorm == norm ||
            (short.length >= 2 && logShort == short) ||
            (norm.length >= 4 && (logNorm.contains(norm) || norm.contains(logNorm)))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportSubjectDetailSheet(
    subject: ReportSubject,
    repository: AttendanceRepository,
    onDismiss: () -> Unit
) {
    val target = normalizeTargetPct(AppSettings.targetPct)
    val baseColor = statusColor(subject.percentage)
    val skippable = skippablePeriods(subject.attended, subject.held, target)
    val needed = classesNeededForTarget(subject.attended, subject.held, target)

    // Mini interactive simulator: miss or attend next N classes
    var simulateAttend by remember(subject.subject) { mutableStateOf(needed > 0) }
    var simCount by remember(subject.subject) { mutableIntStateOf(if (needed > 0) 1 else 1) }

    val simAttended = if (simulateAttend) subject.attended + simCount else subject.attended
    val simHeld = subject.held + simCount
    val simPct = if (simHeld > 0) simAttended * 100.0 / simHeld else 0.0
    val simColor = statusColor(simPct)
    val simDelta = simPct - subject.percentage

    // Hydrate register history from in-memory cache or durable cache
    var register by remember { mutableStateOf(RegisterCache.cached) }
    LaunchedEffect(subject.subject) {
        if (register == null) {
            repository.getCachedRegister()?.let {
                register = it
                RegisterCache.cached = it
            }
        }
    }
    val history = remember(register, subject.subject) {
        register?.let { reg ->
            matchRegisterSubject(subject.subject, reg)
                ?.log
                ?.filter { it.held > 0 }
                ?.reversed()
                ?.take(18)
        }.orEmpty()
    }

    TrackerSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SUBJECT BREAKDOWN",
                        color = TrackerColors.TextMuted,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                    ReportStatusPill(percentage = subject.percentage)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subject.subject,
                    color = TrackerColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Current numbers + target buffer/recovery
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.INSET)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "${formatPercentage(subject.percentage)}%",
                        color = baseColor,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${subject.attended} / ${subject.held}",
                            color = TrackerColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "missed ${(subject.held - subject.attended).coerceAtLeast(0)}",
                            color = TrackerColors.TextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                ReportProgressBar(fraction = subject.percentage / 100.0, color = baseColor, height = 5)
                Text(
                    text = when {
                        subject.held <= 0 -> "No classes recorded yet."
                        needed > 0 -> "Attend the next $needed consecutive class${if (needed == 1) "" else "es"} to reach ${target.toInt()}%."
                        skippable > 0 -> "You can safely skip $skippable class${if (skippable == 1) "" else "es"} and stay at ≥ ${target.toInt()}%."
                        else -> "Right on the ${target.toInt()}% line — missing the next class drops you below target."
                    },
                    color = if (needed > 0) TrackerColors.DangerRose else TrackerColors.TextSecondary,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }

            // Mini simulator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.INSET)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "WHAT IF I...",
                    color = TrackerColors.TextMuted,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SimToggleChip(
                        label = "MISS NEXT",
                        selected = !simulateAttend,
                        accent = TrackerColors.DangerRose,
                        onClick = { simulateAttend = false },
                        modifier = Modifier.weight(1f)
                    )
                    SimToggleChip(
                        label = "ATTEND NEXT",
                        selected = simulateAttend,
                        accent = TrackerColors.SafeEmerald,
                        onClick = { simulateAttend = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1, 2, 3, 5).forEach { count ->
                        val active = simCount == count
                        val simChipShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(simChipShape)
                                .background(if (active) TrackerColors.PrimaryWhite else TrackerColors.SurfaceDark)
                                .border(
                                    1.dp,
                                    if (active) TrackerColors.PrimaryWhite else TrackerColors.HairlineBorder,
                                    simChipShape
                                )
                                .pressClickable { simCount = count },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+$count",
                                color = if (active) TrackerColors.PureBlack else TrackerColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$simAttended / $simHeld classes",
                        color = TrackerColors.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sign = if (simDelta >= 0) "+" else ""
                        Text(
                            text = "$sign${formatPercentage(simDelta)}%",
                            color = if (simDelta >= 0) TrackerColors.SafeEmerald else TrackerColors.DangerRose,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${formatPercentage(simPct)}%",
                            color = simColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Recent Register history
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.INSET)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RECENT HISTORY",
                        color = TrackerColors.TextMuted,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = if (history.isNotEmpty()) "${history.size} days" else "FROM REGISTER",
                        color = TrackerColors.TextSubtle,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (history.isEmpty()) {
                    Text(
                        text = "Open the Register tab once to cache day-by-day history for this subject.",
                        color = TrackerColors.TextSubtle,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        history.forEach { day ->
                            val token = day.status.trim().uppercase().replace(" ", "")
                            val hasAbsent = token.contains('A')
                            val accent = if (hasAbsent) TrackerColors.DangerRose else TrackerColors.SafeEmerald
                            val histShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
                            Box(
                                modifier = Modifier
                                    .clip(histShape)
                                    .background(accent.copy(alpha = 0.13f))
                                    .border(1.dp, accent.copy(alpha = 0.42f), histShape)
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${day.date} · $token",
                                    color = accent,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimToggleChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else TrackerColors.SurfaceDark)
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.6f) else TrackerColors.HairlineBorder,
                shape
            )
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else TrackerColors.TextMuted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.6.sp
        )
    }
}

// ---------------------------------------------------------------- states

/** Which of the five result surfaces the panel is showing. */
private enum class ReportState { IDLE, LOADING, ERROR, EMPTY, RESULT }

/** Placeholder card while the attendance request is in flight. */
@Composable
private fun ReportSkeleton() {
    val alpha = rememberShimmerAlpha()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .lookCard(tier = LookSurfaceTier.HERO)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SkeletonBar(widthFraction = 0.30f, barHeight = 10, alpha = alpha)
            SkeletonBar(widthFraction = 0.55f, barHeight = 30, alpha = alpha)
            SkeletonBar(widthFraction = 1f, barHeight = 6, alpha = alpha)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(3) {
                    SkeletonBar(
                        widthFraction = 1f,
                        barHeight = 16,
                        alpha = alpha,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .lookCard(tier = LookSurfaceTier.STANDARD)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            for (i in 0 until 4) {
                SkeletonBar(widthFraction = 0.85f - i * 0.12f, barHeight = 12, alpha = alpha)
            }
        }
    }
}

@Composable
private fun SkeletonBar(
    widthFraction: Float,
    barHeight: Int,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(barHeight.dp)
            .clip(CircleShape)
            .background(TrackerColors.SurfaceElevated.copy(alpha = alpha))
    )
}

@Composable
private fun ReportErrorCard(message: String, onRetry: () -> Unit) {
    val errShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).cardRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(errShape)
            .background(TrackerColors.SurfaceDark)
            .border(1.dp, TrackerColors.DangerRose.copy(alpha = 0.5f), errShape)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(TrackerColors.DangerRose)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "COULD NOT LOAD",
                color = TrackerColors.DangerRose,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            color = TrackerColors.TextSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.height(12.dp))
        ReportLoadButton(
            enabled = true,
            onClick = onRetry,
            label = "Try again",
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReportEmptyCard(rangeLabel: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .padding(14.dp)
    ) {
        Text(
            text = "NO CLASSES RECORDED",
            color = TrackerColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Nothing logged for $rangeLabel. Try a different range.",
            color = TrackerColors.TextMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
