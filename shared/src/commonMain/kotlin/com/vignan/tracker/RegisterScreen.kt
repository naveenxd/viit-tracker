package com.vignan.tracker

import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How the register matrix is presented. */
private enum class RegisterView(val label: String) {
    PARSED("PARSED"),
    RAW("RAW")
}

/**
 * Last successful register payload, kept for the process lifetime.
 *
 * The screen is composed only while its tab is selected, so leaving the tab
 * throws the local state away and a return trip would otherwise start from a
 * blank screen + full network fetch. [ResponseCache] backs this up across
 * process restarts, so the first open after a cold start is fast too.
 */
internal object RegisterCache {
    var cached: AttendanceRegisterResponse? = null
    var fetchedAtMs: Long = 0L

    fun update(response: AttendanceRegisterResponse, fetchedAtMs: Long) {
        cached = response
        this.fetchedAtMs = fetchedAtMs
    }

    fun clear() {
        cached = null
        fetchedAtMs = 0L
    }
}

/**
 * Academic register screen — the full day-by-day attendance matrix.
 *
 * PARSED: one card per recorded day, listing every subject with its P/A token.
 * RAW: the untouched matrix — subjects down the rows, dates across the columns.
 *
 * Owns its own lazy scroll containers (rather than living inside the dashboard's
 * LazyColumn) so both views compose only what is on screen and switching never
 * spikes on a full-matrix rebuild.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    previewRegister: AttendanceRegisterResponse? = null
) {
    val repository = remember { AttendanceRepository() }
    val scope = rememberCoroutineScope()

    var viewName by rememberSaveable { mutableStateOf(RegisterView.PARSED.name) }
    val view = remember(viewName) { RegisterView.entries.firstOrNull { it.name == viewName } ?: RegisterView.PARSED }
    // Seed from the cache so a revisit paints instantly instead of flashing the
    // skeleton while the network round-trip runs.
    var register by remember { mutableStateOf(previewRegister ?: RegisterCache.cached) }
    var isLoading by remember { mutableStateOf(previewRegister == null && RegisterCache.cached == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showShare by remember { mutableStateOf(false) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var absentOnly by rememberSaveable { mutableStateOf(false) }
    var selectedSubject by rememberSaveable { mutableStateOf("") }
    var selectedMonth by rememberSaveable { mutableStateOf("") }

    fun load(forceRefresh: Boolean = false) {
        error = null
        scope.launch {
            // 1. In-memory TTL check: revisiting the Register tab inside the
            //    10-minute window paints instantly with zero network request.
            if (!forceRefresh && RegisterCache.cached != null &&
                isRegisterCacheFresh(RegisterCache.fetchedAtMs)
            ) {
                register = RegisterCache.cached
                isLoading = false
                return@launch
            }

            // 2. Durable disk cache check on cold start.
            if (register == null || RegisterCache.fetchedAtMs <= 0L) {
                repository.getCachedRegisterEntry()?.let { entry ->
                    register = entry.response
                    RegisterCache.update(entry.response, entry.fetchedAtMs)
                    if (!forceRefresh && isRegisterCacheFresh(entry.fetchedAtMs)) {
                        isLoading = false
                        return@launch
                    }
                }
            }

            isLoading = true
            repository.fetchRegister().fold(
                onSuccess = {
                    val now = System.currentTimeMillis()
                    register = it
                    RegisterCache.update(it, now)
                },
                onFailure = {
                    // Keep any cached data on screen; only an empty screen shows the error.
                    if (register == null) {
                        error = it.toUserMessage()
                    }
                }
            )
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { if (previewRegister == null) load(forceRefresh = false) }

    Column(modifier = modifier.fillMaxSize().appBackdrop()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScreenHeader(
                eyebrow = "REGISTER",
                title = when (LocalAppLook.current) {
                    ProfileStyle.CLASSIC -> "Day-by-day history"
                    ProfileStyle.POSTER -> "History"
                    else -> "Daily history"
                },
                subtitle = register?.latestDate
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "latest entry  $it" }
                    ?: "No entries yet",
                onSettingsClick = onOpenSettings,
                trailing = {
                    if (isLoading && register != null) {
                        Box(
                            modifier = Modifier.size(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = TrackerColors.TextMuted,
                                strokeWidth = 1.5.dp
                            )
                        }
                    }
                    if (register != null) {
                        HeaderIconButton(onClick = { showShare = true }, contentDescription = "Share") { ShareGlyph() }
                    }
                }
            )
            RegisterViewSelector(selected = view, onSelect = { viewName = it.name })
            if (showShare && register != null) {
                ShareSheet(
                    title = if (view == RegisterView.PARSED) "Register" else "Register matrix",
                    subtitle = register!!.latestDate.takeIf { it.isNotBlank() }?.let { "Latest entry  $it" } ?: "Day-by-day history",
                    fileBase = if (view == RegisterView.PARSED) "register-parsed" else "register-matrix",
                    csvText = registerCsv(register!!),
                    jsonText = registerJson(register!!),
                    buildPdf = {
                        if (view == RegisterView.PARSED) registerParsedPdf(register!!)
                        else registerRawMatrixPdf(register!!)
                    },
                    onDismiss = { showShare = false }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // weight(1f): the views own exactly the height the header leaves over.
        // Measured against the full screen instead (plain fillMaxSize Column
        // child), their bottoms sit below the fold and the matrix could not
        // scroll the hidden rows into view.
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = isLoading && register != null,
            onRefresh = { if (!isLoading) load(forceRefresh = true) },
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isLoading && register != null,
                    containerColor = TrackerColors.SurfaceElevated,
                    color = TrackerColors.PrimaryWhite,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val contentState = when {
                isLoading && register == null -> RegisterState.LOADING
                error != null -> RegisterState.ERROR
                register == null || register!!.datesTracked.isEmpty() -> RegisterState.EMPTY
                view == RegisterView.PARSED -> RegisterState.PARSED
                else -> RegisterState.RAW
            }

            AnimatedContent(
                targetState = contentState,
                // PARSED ↔ RAW are the two sibling views of one dataset, so they
                // slide with the segmented control above them. Loading/error/empty
                // are states of the same view, so those just dissolve.
                transitionSpec = {
                    if (initialState.isView && targetState.isView) {
                        horizontalSwap(forward = targetState == RegisterState.RAW, fraction = 0.06f)
                    } else {
                        contentSwap()
                    }
                },
                label = "registerContent"
            ) { state ->
                when (state) {
                    RegisterState.LOADING -> RegisterSkeleton()
                    RegisterState.ERROR -> RegisterErrorCard(error ?: "", onRetry = { load(forceRefresh = true) })
                    RegisterState.EMPTY -> RegisterEmptyCard()
                    RegisterState.PARSED -> RegisterParsedView(
                        register = register!!,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        absentOnly = absentOnly,
                        onToggleAbsentOnly = { absentOnly = !absentOnly },
                        selectedSubject = selectedSubject,
                        onSelectSubject = { selectedSubject = if (selectedSubject == it) "" else it },
                        selectedMonth = selectedMonth,
                        onSelectMonth = { selectedMonth = if (selectedMonth == it) "" else it },
                        onClearFilters = {
                            searchQuery = ""
                            absentOnly = false
                            selectedSubject = ""
                            selectedMonth = ""
                        }
                    )
                    RegisterState.RAW -> RegisterRawView(register!!)
                }
            }
        }
    }
}

/** Which register surface is showing; see the swap in [RegisterScreen]. */
private enum class RegisterState(val isView: Boolean) {
    LOADING(false), ERROR(false), EMPTY(false), PARSED(true), RAW(true)
}

// ---------------------------------------------------------------- view switch

/** Segmented control: one hairline container with a filled highlight for the active view. */
@Composable
private fun RegisterViewSelector(selected: RegisterView, onSelect: (RegisterView) -> Unit) {
    val spec = lookSpecOf(LocalAppLook.current)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lookSegmentedTrack()
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        RegisterView.entries.forEach { mode ->
            val isSelected = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 34.dp)
                    .clip(spec.navPillShape)
                    .background(if (isSelected) TrackerColors.PrimaryWhite else Color.Transparent)
                    .pressClickable { onSelect(mode) }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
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

// ---------------------------------------------------------------- parsed view

/** A single day's cells, ready to render as a card. */
private data class DayEntry(val subject: String, val status: String, val held: Int, val attended: Int)

/** date -> its recorded subject cells, in subject order. Blank days never appear. */
private fun registerByDate(register: AttendanceRegisterResponse): List<Pair<String, List<DayEntry>>> =
    register.subjects
        .flatMap { s -> s.log.map { it to s.subject } }
        .filter { (log, _) -> log.held > 0 }
        .groupBy({ it.first.date }, { DayEntry(it.second, it.first.status, it.first.held, it.first.attended) })
        // Newest day first: datesTracked is oldest -> newest.
        .let { byDate -> register.datesTracked.reversed().mapNotNull { d -> byDate[d]?.let { d to it } } }

@Composable
private fun RegisterParsedView(
    register: AttendanceRegisterResponse,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    absentOnly: Boolean,
    onToggleAbsentOnly: () -> Unit,
    selectedSubject: String,
    onSelectSubject: (String) -> Unit,
    selectedMonth: String,
    onSelectMonth: (String) -> Unit,
    onClearFilters: () -> Unit
) {
    val allDays = remember(register) { registerByDate(register) }
    val yearByDate = remember(register) {
        val today = java.util.Calendar.getInstance()
        val inferred = inferDateYears(
            dates = register.datesTracked,
            todayYear = today.get(java.util.Calendar.YEAR),
            todayMonth = today.get(java.util.Calendar.MONTH) + 1,
            todayDay = today.get(java.util.Calendar.DAY_OF_MONTH)
        )
        buildMap {
            register.datesTracked.forEachIndexed { index, date ->
                inferred[index]?.let { put(date, it) }
            }
        }
    }
    val monthOptions = remember(allDays) {
        allDays.mapNotNull { (date, _) -> dateMonthKey(date) }
            .distinct()
    }
    val subjectOptions = remember(register) {
        register.subjects.map { it.subject }
            .filter { it.isNotBlank() }
            .distinct()
    }
    val normalizedQuery = searchQuery.trim().lowercase()
    val hasActiveFilter = normalizedQuery.isNotEmpty() || absentOnly ||
        selectedSubject.isNotEmpty() || selectedMonth.isNotEmpty()

    val filteredDays = remember(allDays, yearByDate, normalizedQuery, absentOnly, selectedSubject, selectedMonth) {
        allDays.mapNotNull { (date, entries) ->
            if (selectedMonth.isNotEmpty() && dateMonthKey(date) != selectedMonth) return@mapNotNull null

            val dateMatches = normalizedQuery.isNotEmpty() &&
                (date.lowercase().contains(normalizedQuery) ||
                    weekdayLabel(date, yearByDate[date]).lowercase().contains(normalizedQuery))

            val matchingEntries = entries.filter { entry ->
                val subjectMatch = selectedSubject.isEmpty() || entry.subject == selectedSubject
                val absentMatch = !absentOnly || entry.status.uppercase().contains('A')
                val queryMatch = normalizedQuery.isEmpty() || dateMatches ||
                    entry.subject.lowercase().contains(normalizedQuery) ||
                    registerShortName(entry.subject).lowercase().contains(normalizedQuery)
                subjectMatch && absentMatch && queryMatch
            }

            if (matchingEntries.isEmpty()) null else date to matchingEntries
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            bottom = 96.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "register-filters") {
            RegisterFilterBar(
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                absentOnly = absentOnly,
                onToggleAbsentOnly = onToggleAbsentOnly,
                months = monthOptions,
                selectedMonth = selectedMonth,
                onSelectMonth = onSelectMonth,
                subjects = subjectOptions,
                selectedSubject = selectedSubject,
                onSelectSubject = onSelectSubject,
                hasActiveFilter = hasActiveFilter,
                resultCount = filteredDays.size,
                totalCount = allDays.size,
                onClearFilters = onClearFilters
            )
        }

        if (filteredDays.isEmpty()) {
            item(key = "register-filter-empty") {
                RegisterFilterEmptyCard(onClearFilters = onClearFilters)
            }
        } else {
            itemsIndexed(filteredDays, key = { _, day -> day.first }) { index, (date, entries) ->
                RegisterDayCard(
                    date = date,
                    weekday = weekdayLabel(date, yearByDate[date]),
                    entries = entries,
                    modifier = Modifier.staggeredAppear(index)
                )
            }
        }
    }
}

@Composable
private fun RegisterFilterBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    absentOnly: Boolean,
    onToggleAbsentOnly: () -> Unit,
    months: List<String>,
    selectedMonth: String,
    onSelectMonth: (String) -> Unit,
    subjects: List<String>,
    selectedSubject: String,
    onSelectSubject: (String) -> Unit,
    hasActiveFilter: Boolean,
    resultCount: Int,
    totalCount: Int,
    onClearFilters: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Search box
        val searchShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clip(searchShape)
                .background(TrackerColors.SurfaceInput)
                .border(
                    1.dp,
                    if (searchQuery.isNotEmpty()) TrackerColors.BorderFocused else TrackerColors.HairlineBorder,
                    searchShape
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search subject, date, or day…",
                        color = TrackerColors.TextSubtle,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = TrackerColors.TextPrimary,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    cursorBrush = SolidColor(TrackerColors.PrimaryWhite),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (searchQuery.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.SurfaceElevated)
                        .pressClickable { onSearchQueryChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "×",
                        color = TrackerColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Absent-only + month jump + subject chips in one smooth horizontal strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "chip-absent") {
                FilterChipPill(
                    label = "ABSENT ONLY",
                    selected = absentOnly,
                    accentColor = TrackerColors.DangerRose,
                    onClick = onToggleAbsentOnly
                )
            }

            if (months.size > 1) {
                items(months, key = { "month-$it" }) { mm ->
                    FilterChipPill(
                        label = shortMonthLabel(mm),
                        selected = selectedMonth == mm,
                        accentColor = TrackerColors.PrimaryWhite,
                        onClick = { onSelectMonth(mm) }
                    )
                }
            }

            items(subjects, key = { "sub-$it" }) { subject ->
                FilterChipPill(
                    label = registerShortName(subject),
                    selected = selectedSubject == subject,
                    accentColor = TrackerColors.SafeEmerald,
                    onClick = { onSelectSubject(subject) }
                )
            }
        }

        if (hasActiveFilter) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$resultCount of $totalCount days",
                    color = TrackerColors.TextMuted,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "CLEAR FILTERS",
                    color = TrackerColors.TextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.pressClickable { onClearFilters() }
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val isPrimaryAccent = accentColor == TrackerColors.PrimaryWhite
    val bg = when {
        selected && isPrimaryAccent -> TrackerColors.PrimaryWhite
        selected -> accentColor.copy(alpha = 0.16f)
        else -> TrackerColors.SurfaceDark
    }
    val fg = when {
        selected && isPrimaryAccent -> TrackerColors.PureBlack
        selected -> accentColor
        else -> TrackerColors.TextMuted
    }
    val borderColor = when {
        selected && isPrimaryAccent -> TrackerColors.PrimaryWhite
        selected -> accentColor.copy(alpha = 0.55f)
        else -> TrackerColors.HairlineBorder
    }

    Box(
        modifier = Modifier
            .heightIn(min = 28.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .pressClickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RegisterFilterEmptyCard(onClearFilters: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "NO MATCHES",
            color = TrackerColors.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Try a different subject, month, or search term.",
            color = TrackerColors.TextSubtle,
            fontSize = 11.sp,
            fontFamily = FontFamily.SansSerif,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(TrackerColors.SurfaceElevated)
                .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(8.dp))
                .pressClickable { onClearFilters() }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = "CLEAR FILTERS",
                color = TrackerColors.TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegisterDayCard(
    date: String,
    weekday: String,
    entries: List<DayEntry>,
    modifier: Modifier = Modifier
) {
    // Count periods (one letter each in the status string), not subjects.
    val present = entries.sumOf { e -> e.status.count { it.uppercaseChar() == 'P' } }
    val absent = entries.sumOf { e -> e.status.count { it.uppercaseChar() == 'A' } }
    val look = LocalAppLook.current

    LookStyledPanel(
        title = if (weekday.isNotEmpty()) "$date  ·  $weekday" else date,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (present > 0) CountPill(text = "$present P", color = TrackerColors.SafeEmerald, onInverted = look == ProfileStyle.LANYARD)
                if (absent > 0) CountPill(text = "$absent A", color = TrackerColors.DangerRose, onInverted = look == ProfileStyle.LANYARD)
            }
        },
        modifier = modifier.fillMaxWidth(),
        look = look,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            entries.forEach { entry ->
                RegisterSubjectChip(subject = entry.subject, status = entry.status)
            }
        }
    }
}

@Composable
private fun CountPill(text: String, color: Color, onInverted: Boolean = false) {
    val look = LocalAppLook.current
    val shape = RoundedCornerShape(if (look == ProfileStyle.POSTER) 2.dp else 99.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (onInverted) TrackerColors.PureBlack.copy(alpha = 0.14f) else color.copy(alpha = 0.14f))
            .border(1.dp, if (onInverted) TrackerColors.PureBlack.copy(alpha = 0.35f) else color.copy(alpha = 0.40f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = if (onInverted) TrackerColors.PureBlack else color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/** Subject short code plus its raw P/A token, tinted by whether it was skipped. */
@Composable
private fun RegisterSubjectChip(subject: String, status: String) {
    val normalized = status.trim().uppercase().replace(" ", "")
    val wasAbsent = normalized.any { it == 'A' }
    val accent = if (wasAbsent) TrackerColors.DangerRose else TrackerColors.SafeEmerald

    val chipShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
    Box(
        modifier = Modifier
            .clip(chipShape)
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.42f), chipShape)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = registerShortName(subject),
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = ": $normalized",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
        }
    }
}

// ---------------------------------------------------------------- states

/** Placeholder shown while the first register request is in flight. Fills the screen. */
@Composable
private fun RegisterSkeleton() {
    val alpha = rememberShimmerAlpha()

    // Inside a full-height lazy list, so the count just needs to exceed the
    // tallest phone screen — the list clips the tail.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(count = 8) { i ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TrackerColors.SurfaceDark)
                    .border(1.dp, TrackerColors.HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(90.dp)
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.SurfaceElevated.copy(alpha = alpha))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f - (i % 4) * 0.12f)
                        .height(22.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.SurfaceElevated.copy(alpha = alpha))
                )
            }
        }
    }
}

@Composable
private fun RegisterErrorCard(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TrackerColors.SurfaceDark)
            .border(1.dp, TrackerColors.DangerRose.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TrackerColors.PrimaryWhite)
                .pressClickable { onRetry() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Try again",
                color = TrackerColors.PureBlack,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp
            )
        }
    }
}

@Composable
private fun RegisterEmptyCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TrackerColors.SurfaceDark)
            .border(1.dp, TrackerColors.HairlineBorder, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Text(
            text = "NO REGISTER ENTRIES",
            color = TrackerColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "The portal has not recorded any class days yet.",
            color = TrackerColors.TextMuted,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

// ---------------------------------------------------------------- helpers

/** "DL & CO - Something long" → "DL & CO"; the short code the portal prints first. */
internal fun registerShortName(raw: String): String =
    raw.split(" - ").first().trim().uppercase().ifBlank { "SUBJECT" }

/** "05/08" -> "08"; null when header isn't a DD/MM date. */
internal fun dateMonthKey(date: String): String? {
    val parts = date.trim().split("/")
    if (parts.size < 2) return null
    val mm = parts[1].trim().toIntOrNull() ?: return null
    if (mm !in 1..12) return null
    return mm.toString().padStart(2, '0')
}

private fun shortMonthLabel(mm: String): String = when (mm) {
    "01" -> "JAN"
    "02" -> "FEB"
    "03" -> "MAR"
    "04" -> "APR"
    "05" -> "MAY"
    "06" -> "JUN"
    "07" -> "JUL"
    "08" -> "AUG"
    "09" -> "SEP"
    "10" -> "OCT"
    "11" -> "NOV"
    "12" -> "DEC"
    else -> mm
}

/** Parses a bare "DD/MM" string into (day, month), or null when malformed/out of range. */
private fun parseDayMonth(date: String): Pair<Int, Int>? {
    val parts = date.trim().split("/")
    if (parts.size < 2) return null
    val dd = parts[0].trim().toIntOrNull() ?: return null
    val mm = parts[1].trim().toIntOrNull() ?: return null
    if (dd !in 1..31 || mm !in 1..12) return null
    return dd to mm
}

/**
 * Infers a calendar year for each bare `DD/MM` entry in [dates] (oldest → newest).
 * Walks backwards from the newest entry, anchoring it at or before the reference
 * date and decrementing the year whenever month/day wraps backwards past Jan 1.
 */
internal fun inferDateYears(
    dates: List<String>,
    todayYear: Int,
    todayMonth: Int,
    todayDay: Int
): List<Int?> {
    val result = MutableList<Int?>(dates.size) { null }
    var currentYear = todayYear
    var prevMm = todayMonth
    var prevDd = todayDay
    for (i in dates.indices.reversed()) {
        val (dd, mm) = parseDayMonth(dates[i]) ?: continue
        if (mm > prevMm || (mm == prevMm && dd > prevDd)) {
            currentYear -= 1
        }
        result[i] = currentYear
        prevMm = mm
        prevDd = dd
    }
    return result
}

/** "05/08" → "WED" using [year] (or inferred relative to [nowMs]); blank when invalid. */
internal fun weekdayLabel(
    date: String,
    year: Int? = null,
    nowMs: Long = System.currentTimeMillis()
): String {
    val (dd, mm) = parseDayMonth(date) ?: return ""
    val resolvedYear = year ?: run {
        val today = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
        val ty = today.get(java.util.Calendar.YEAR)
        val tm = today.get(java.util.Calendar.MONTH) + 1
        val td = today.get(java.util.Calendar.DAY_OF_MONTH)
        if (mm > tm || (mm == tm && dd > td)) ty - 1 else ty
    }
    val cal = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMs
        isLenient = false
        set(resolvedYear, mm - 1, dd)
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }
    val dayOfWeek = runCatching { cal.get(java.util.Calendar.DAY_OF_WEEK) }.getOrNull() ?: return ""
    return when (dayOfWeek) {
        java.util.Calendar.SUNDAY -> "SUN"
        java.util.Calendar.MONDAY -> "MON"
        java.util.Calendar.TUESDAY -> "TUE"
        java.util.Calendar.WEDNESDAY -> "WED"
        java.util.Calendar.THURSDAY -> "THU"
        java.util.Calendar.FRIDAY -> "FRI"
        else -> "SAT"
    }
}