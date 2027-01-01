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
import androidx.compose.runtime.mutableStateMapOf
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
    refreshTrigger: Int = 0,
    onLoadingChange: (Boolean) -> Unit = {},
    previewReport: AttendanceReportResponse? = null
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
    LaunchedEffect(isReportLoading) { onLoadingChange(isReportLoading) }
    // Keep per-mode state isolated so switching MONTH ↔ TILL NOW ↔ FROM–TO
    // never shows another tab's stale report or error message.
    val modeReports = remember { mutableStateMapOf<ReportMode, AttendanceReportResponse>() }
    val modeQueries = remember { mutableStateMapOf<ReportMode, ReportQuery>() }
    val modeRanges = remember { mutableStateMapOf<ReportMode, String>() }
    val modeErrors = remember { mutableStateMapOf<ReportMode, String>() }
    var report by remember { mutableStateOf<AttendanceReportResponse?>(previewReport) }
    var reportQuery by remember { mutableStateOf<ReportQuery?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var requestedRange by remember { mutableStateOf("semester to date") }
    // Guards against an older request landing after the user switches ranges.
    var requestSeq by remember { mutableStateOf(0) }

    fun load(
        mode: ReportMode,
        from: String?,
        to: String?,
        rangeLabel: String,
        exclude: Boolean = excludeOthers,
        forceRefresh: Boolean = false
    ) {
        val query = ReportQuery(from, to, exclude)
        val seq = ++requestSeq
        modeErrors.remove(mode)
        modeRanges[mode] = rangeLabel
        error = null
        requestedRange = rangeLabel

        // Show this mode's own previous snapshot only if it matches the active query.
        if (modeQueries[mode] == query && modeReports[mode] != null) {
            report = modeReports[mode]
            reportQuery = query
        } else {
            reportQuery = null
            report = null
        }

        scope.launch {
            // Check in-memory + disk cache keyed by exact (from, to, excludeOthers).
            // Inside the 10m TTL, serve immediately with zero wasted portal request.
            val cached = repository.getCachedAttendanceReportEntry(query)
            if (seq != requestSeq) return@launch
            if (cached != null) {
                modeReports[mode] = cached.response
                modeQueries[mode] = query
                modeRanges[mode] = rangeLabel
                report = cached.response
                reportQuery = query
                if (!forceRefresh && isReportCacheFresh(cached.fetchedAtMs)) {
                    isReportLoading = false
                    return@launch
                }
            }

            isReportLoading = true
            val result = repository.fetchAttendanceReport(
                fromDate = query.fromDate,
                toDate = query.toDate,
                excludeOthers = query.excludeOthers
            )
            if (seq != requestSeq) return@launch

            result.fold(
                onSuccess = {
                    modeReports[mode] = it
                    modeQueries[mode] = query
                    modeRanges[mode] = rangeLabel
                    modeErrors.remove(mode)
                    report = it
                    reportQuery = query
                },
                onFailure = {
                    // Keep cached data on screen; only an empty section shows the failure.
                    val msg = it.toUserMessage()
                    if (report == null) {
                        modeErrors[mode] = msg
                        error = msg
                    }
                }
            )
            isReportLoading = false
        }
    }

    fun loadForMode(
        mode: ReportMode = selectedMode,
        exclude: Boolean = excludeOthers,
        forceRefresh: Boolean = false
    ) {
        when (mode) {
            ReportMode.PER_MONTH -> {
                // A whole month is requested by passing only its first day — the
                // backend fills in the end of the range, so no toDate is sent.
                load(mode, "01/$month/$year", null, "${monthName(month)} $year", exclude, forceRefresh)
            }
            // Semester to date: neither date is needed, just omit both.
            ReportMode.TILL_NOW -> load(mode, null, null, "semester to date", exclude, forceRefresh)
            ReportMode.FROM_TO -> {
                if (fromDate.isBlank() || toDate.isBlank()) {
                    requestSeq++
                    isReportLoading = false
                    val msg = "Pick both the from and to dates."
                    modeErrors[mode] = msg
                    error = msg
                    report = null
                    reportQuery = null
                    return
                }
                load(mode, fromDate, toDate, "$fromDate → $toDate", exclude, forceRefresh)
            }
        }
    }

    /** Re-runs the current query after the exclude-others option changes. */
    fun toggleExcludeOthers(value: Boolean) {
        if (value == excludeOthers) return
        excludeOthers = value
        val canLoad = selectedMode != ReportMode.FROM_TO ||
            (fromDate.isNotBlank() && toDate.isNotBlank())
        if (canLoad) loadForMode(mode = selectedMode, exclude = value)
    }

    fun selectMode(mode: ReportMode) {
        if (mode == selectedMode) return
        selectedModeName = mode.name
        error = null
        when (mode) {
            // Pass `mode` explicitly — `selectedMode` won't update until next recomposition.
            ReportMode.TILL_NOW -> loadForMode(mode = ReportMode.TILL_NOW)
            ReportMode.PER_MONTH -> loadForMode(mode = ReportMode.PER_MONTH)
            ReportMode.FROM_TO -> {
                if (fromDate.isNotBlank() && toDate.isNotBlank()) {
                    loadForMode(mode = ReportMode.FROM_TO)
                } else {
                    requestSeq++
                    isReportLoading = false
                    report = null
                    reportQuery = null
                    requestedRange = "PICK A RANGE"
                    error = null
                }
            }
        }
    }

    // Initial load: the current month (or restored selection) is loaded.
    LaunchedEffect(Unit) {
        if (previewReport == null &&
            (selectedMode != ReportMode.FROM_TO || (fromDate.isNotBlank() && toDate.isNotBlank()))
        ) {
            loadForMode()
        }
    }

    // Parent pull-to-refresh bumps refreshTrigger — always bypass TTL.
    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) loadForMode(forceRefresh = true)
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
            title = if (LocalAppLook.current == ProfileStyle.CLASSIC) "Subject-wise breakdown" else "Attendance report",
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
                        onClick = { loadForMode(forceRefresh = true) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ReportMode.TILL_NOW -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Every class from semester start through today.",
                            color = TrackerColors.TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isReportLoading) "SYNCING…" else "PULL TO REFRESH",
                            color = TrackerColors.TextSubtle,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.6.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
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
                        onClick = { loadForMode(forceRefresh = true) },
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
                ReportState.ERROR -> ReportErrorCard(error ?: "", onRetry = { loadForMode(forceRefresh = true) })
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
                    .heightIn(min = 34.dp)
                    .clip(spec.navPillShape)
                    .background(if (isSelected) TrackerColors.PrimaryWhite else Color.Transparent)
                    .pressClickable { onSelect(mode) }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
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
            .heightIn(min = 46.dp)
            .clip(fieldShape)
            .background(TrackerColors.SurfaceInput)
            .border(1.dp, TrackerColors.HairlineBorder, fieldShape)
            .pressClickable(pressedScale = 0.99f) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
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
                .heightIn(min = 46.dp)
                .clip(fieldShape)
                .background(TrackerColors.SurfaceInput)
                .border(
                    1.dp,
                    if (expanded) TrackerColors.BorderFocused else TrackerColors.HairlineBorder,
                    fieldShape
                )
                .pressClickable(pressedScale = 0.99f) { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius))
            .background(if (enabled) TrackerColors.PrimaryWhite else TrackerColors.SurfaceElevated)
            .pressClickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
internal fun reportStatusColor(percentage: Double): Color =
    attendanceStatus(percentage, AppSettings.targetPct).color

private fun statusLabel(percentage: Double): String =
    attendanceStatus(percentage, AppSettings.targetPct).label

/** Look-aware animated progress bar shared by Report summary, subject rows, and drill-down sheet. */
@Composable
internal fun ReportProgressBar(fraction: Double, color: Color, height: Int = 6) {
    val progress by animateFloatAsState(
        targetValue = fraction.coerceIn(0.0, 1.0).toFloat(),
        animationSpec = motionTween(Motion.Progress),
        label = "reportProgress"
    )
    LookProgressBar(
        progress = progress,
        color = color,
        height = height.dp,
        look = LocalAppLook.current
    )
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
    val pctColor = reportStatusColor(aggregate.percentage)
    val missed = (aggregate.held - aggregate.attended).coerceAtLeast(0)
    val look = LocalAppLook.current
    val fonts = rememberLookFonts(look)

    LookFeatureCard(
        tag = "OVERALL ATTENDANCE",
        headerTrailing = rangeLabel,
        look = look
    ) {
        if (look == ProfileStyle.CLASSIC) {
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
            Spacer(modifier = Modifier.height(14.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatPercentage(aggregate.percentage),
                    color = pctColor,
                    fontSize = if (look == ProfileStyle.POSTER) 48.sp else 36.sp,
                    fontWeight = if (look == ProfileStyle.CLASSIC) FontWeight.Black else fonts.numberWeight,
                    fontFamily = if (look == ProfileStyle.CLASSIC) FontFamily.Monospace else fonts.number
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (look == ProfileStyle.POSTER) "ATTENDANCE" else "attendance",
                    color = TrackerColors.TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(bottom = if (look == ProfileStyle.POSTER) 8.dp else 5.dp)
                )
            }
            if (look != ProfileStyle.CLASSIC) {
                ReportStatusPill(percentage = aggregate.percentage)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LookProgressBar(progress = (aggregate.percentage / 100.0).toFloat(), color = pctColor, height = 5.dp, look = look)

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
internal fun ReportStatusPill(percentage: Double) {
    val look = LocalAppLook.current
    val color = reportStatusColor(percentage)
    val label = lookStatusLabel(statusLabel(percentage), look)
    val shape = when (look) {
        ProfileStyle.POSTER -> RoundedCornerShape(2.dp)
        ProfileStyle.LANYARD, ProfileStyle.WALLET, ProfileStyle.FLIP -> RoundedCornerShape(6.dp)
        else -> CircleShape
    }
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (look == ProfileStyle.POSTER) TrackerColors.PrimaryWhite else color.copy(alpha = 0.14f))
            .border(1.dp, if (look == ProfileStyle.POSTER) TrackerColors.PrimaryWhite else color.copy(alpha = 0.45f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (look == ProfileStyle.POSTER) TrackerColors.PureBlack else color,
            fontSize = 8.sp,
            fontWeight = FontWeight.Black,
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
            val color = reportStatusColor(subject.percentage)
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
