package com.vignan.tracker

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

enum class MainNavTab(val label: String) {
    HOME("HOME"),
    ATTENDANCE("ATTENDANCE"),
    REGISTER("REGISTER"),
    TIMETABLE("TIMETABLE"),
    PROFILE("PROFILE")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    data: AttendanceResponse?,
    liveResponse: LiveAttendanceResponse? = null,
    isRefreshing: Boolean = false,
    lastFetchDurationMs: Long? = null,
    dataVersion: Int = 0,
    onFetchClick: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    var selectedNavTabName by rememberSaveable { mutableStateOf(MainNavTab.HOME.name) }
    val selectedNavTab = remember(selectedNavTabName) {
        MainNavTab.entries.firstOrNull { it.name == selectedNavTabName } ?: MainNavTab.HOME
    }
    var reportRefreshTrigger by remember { mutableIntStateOf(0) }
    var isReportLoading by remember { mutableStateOf(false) }
    var profileUnlocked by remember { mutableStateOf(false) }
    var askedNotificationPermission by remember { mutableStateOf(false) }
    LaunchedEffect(selectedNavTab) {
        if (selectedNavTab == MainNavTab.PROFILE && AppSettings.biometricLockEnabled &&
            !profileUnlocked && biometricAvailable()
        ) {
            promptBiometric("Unlock Profile") { ok -> profileUnlocked = ok }
        } else if (selectedNavTab != MainNavTab.PROFILE) {
            profileUnlocked = false
        }
    }
    // Settings is an in-place full-screen surface, not a nav destination: the
    // app has no navigation stack, and every tab's header gear just flips this.
    var showSettings by remember { mutableStateOf(false) }
    // Opened by long-pressing the profile hero; hosted here so it covers the nav bar.
    var showStylePicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Which calendar sheet the projection's mark buttons opened, if any.
    var markSheet by remember { mutableStateOf<MarkKind?>(null) }

    // The real UI is always composed; data fills in when the response arrives.
    val subjects = data?.subjects ?: emptyList()
    val totalAttended = subjects.sumOf { it.attended }
    val totalConducted = subjects.sumOf { it.conducted }
    val overallPercentage = liveResponse?.profile?.aggregate?.percentage
        ?: data?.overallPercentage
        ?: 0.0
    val hasData = data != null

    // Ask once the dashboard has something useful on screen, not at cold start.
    LaunchedEffect(liveResponse) {
        if (!askedNotificationPermission && !AppSettings.notificationPromptShown &&
            liveResponse != null &&
            (AppSettings.attendanceAlertsEnabled || AppSettings.morningDigestEnabled)
        ) {
            askedNotificationPermission = true
            AppSettings.markNotificationPromptShown()
            requestNotificationPermission()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // System back returns to the tab the gear was tapped from.
        AppBackHandler(enabled = showSettings) { showSettings = false }

        // Each tab keeps its own scroll position. Without this the tabs would
        // share one LazyListState (the call site is the same), so leaving HOME
        // scrolled halfway and opening PROFILE would drop you into the middle of
        // the profile. The holder also restores it across process death.
        val tabStateHolder = rememberSaveableStateHolder()

        AnimatedContent(
            targetState = selectedNavTab,
            transitionSpec = {
                // Direction follows the tab strip, so moving right feels like
                // moving right. Same distance for every pair — this is a hint,
                // not a page-slide.
                horizontalSwap(forward = targetState.ordinal > initialState.ordinal)
            },
            label = "tabContent"
        ) { tab ->
            tabStateHolder.SaveableStateProvider(tab.name) {
                if (tab == MainNavTab.REGISTER) {
                    // REGISTER owns its own lazy scroll: it fills the screen and
                    // would otherwise be nested in this LazyColumn under an
                    // unbounded height. It reserves its own bottom inset for the
                    // nav bar, so it takes the full height here like every other
                    // tab.
                    RegisterScreen(
                        onOpenSettings = { showSettings = true },
                        modifier = Modifier.fillMaxSize().statusBarsPadding()
                    )
                } else if (tab == MainNavTab.PROFILE && AppSettings.biometricLockEnabled && !profileUnlocked) {
                    ProfileLockedScreen(
                        biometricReady = biometricAvailable(),
                        onUnlock = { promptBiometric("Unlock Profile") { ok -> profileUnlocked = ok } },
                        onOpenSettings = { showSettings = true },
                        modifier = Modifier.fillMaxSize().statusBarsPadding()
                    )
                } else if (tab == MainNavTab.PROFILE) {
                    // Profile owns its own scroll so its section selector can
                    // stay pinned while the long record list moves underneath.
                    ProfileScreen(
                        liveResponse = liveResponse,
                        isRefreshing = isRefreshing,
                        onRefresh = onFetchClick,
                        onOpenSettings = { showSettings = true },
                        onPickStyle = { showStylePicker = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val look = LocalAppLook.current
                    val pullState = rememberPullToRefreshState()
                    val tabListState = rememberLazyListState()
                    val heroTiltEnabled by remember(tab, tabListState) {
                        derivedStateOf {
                            tab == MainNavTab.HOME &&
                                !tabListState.isScrollInProgress &&
                                tabListState.firstVisibleItemIndex <= 1
                        }
                    }
                    val pullActive = if (tab == MainNavTab.ATTENDANCE) isReportLoading else isRefreshing
                    PullToRefreshBox(
                        isRefreshing = pullActive,
                        onRefresh = {
                            if (tab == MainNavTab.ATTENDANCE) {
                                reportRefreshTrigger++
                            } else {
                                onFetchClick()
                            }
                        },
                        state = pullState,
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pullState,
                                isRefreshing = pullActive,
                                containerColor = TrackerColors.SurfaceElevated,
                                color = TrackerColors.PrimaryWhite,
                                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                    LazyColumn(
                        state = tabListState,
                        modifier = Modifier.fillMaxSize().appBackdrop().statusBarsPadding(),
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 14.dp,
                            bottom = 86.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (tab) {
                            MainNavTab.HOME -> {
                                val statusColor = attendanceStatusColor(hasData, overallPercentage)
                                val branchSem = listOfNotNull(
                                    liveResponse?.profile?.branch?.takeIf { it.isNotBlank() },
                                    liveResponse?.profile?.semester?.takeIf { it.isNotBlank() }
                                ).joinToString("  ·  ")

                                if (look != ProfileStyle.COVER && look != ProfileStyle.LANYARD) {
                                    item(key = "home-header", contentType = "header") {
                                        ScreenHeader(
                                            eyebrow = timeGreeting(),
                                            title = displayName(data?.studentName.orEmpty()),
                                            titleSuffix = data?.rollNumber
                                                ?.takeIf { it.isNotBlank() }
                                                ?.let { "($it)" },
                                            subtitle = branchSem.ifBlank { "Attendance overview" },
                                            onSettingsClick = { showSettings = true },
                                            trailing = {
                                                StatusPill(
                                                    hasData = hasData,
                                                    overallPercentage = overallPercentage,
                                                    statusColor = statusColor
                                                )
                                            }
                                        )
                                    }
                                }

                                item(key = "home-hero", contentType = "hero") {
                                    val homeSkips = if (hasData) {
                                        skippablePeriods(totalAttended, totalConducted, AppSettings.targetPct)
                                    } else 0
                                    StyledHeroAttendanceCard(
                                        overallPercentage = overallPercentage,
                                        totalAttended = totalAttended,
                                        totalConducted = totalConducted,
                                        skippable = homeSkips,
                                        studentName = displayName(data?.studentName.orEmpty()),
                                        branchSemester = branchSem,
                                        rollNumber = data?.rollNumber.orEmpty(),
                                        hasData = hasData,
                                        dataVersion = dataVersion,
                                        greeting = timeGreeting(),
                                        tiltEnabled = heroTiltEnabled,
                                        onSettingsClick = { showSettings = true }
                                    )
                                }

                                if (hasData && isDisplayedDataStale(liveResponse?.scrapedAt)) {
                                    item(key = "home-stale", contentType = "banner") {
                                        StaleDataBanner(
                                            age = relativeFetchAge(liveResponse?.scrapedAt),
                                            isRefreshing = isRefreshing,
                                            onRefresh = onFetchClick
                                        )
                                    }
                                }

                                item(key = "home-stats", contentType = "stats") {
                                    // Badge panel defines the height (measured unbounded, so
                                    // no chip row can ever clip); skips tile matches it.
                                    StatRow(
                                        todayContent = {
                                            TodayPanel(
                                                liveResponse = liveResponse,
                                                hasData = hasData,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        },
                                        skipsContent = {
                                            SkipsPanel(
                                                liveResponse = liveResponse,
                                                hasData = hasData,
                                                modifier = Modifier.fillMaxHeight()
                                            )
                                        }
                                    )
                                }

                                item(key = "home-sync", contentType = "sync") {
                                    SyncStatusRow(
                                        isLoading = isRefreshing,
                                        lastFetchDurationMs = lastFetchDurationMs,
                                        scrapedAt = liveResponse?.scrapedAt,
                                        hasData = hasData,
                                        onFetchClick = onFetchClick
                                    )
                                }

                                item(key = "home-bunk", contentType = "bunk") {
                                    TodayPeriodBunkCard(
                                        liveResponse = liveResponse,
                                        hasData = hasData
                                    )
                                }

                                item(key = "home-marks", contentType = "marks") {
                                    ProjectionMarkButtons(onOpen = { markSheet = it })
                                }

                                item(key = "home-projection", contentType = "projection") {
                                    ProjectionCard(
                                        liveResponse = liveResponse,
                                        hasData = hasData
                                    )
                                }
                            }

                            MainNavTab.ATTENDANCE -> {
                                item(key = "attendance-report", contentType = "report") {
                                    ReportScreen(
                                        onOpenSettings = { showSettings = true },
                                        refreshTrigger = reportRefreshTrigger,
                                        onLoadingChange = { isReportLoading = it }
                                    )
                                }
                            }

                            MainNavTab.REGISTER -> {
                                // Rendered as a direct child of the Box above, never here.
                            }

                            MainNavTab.TIMETABLE -> {
                                item(key = "timetable-main", contentType = "timetable") {
                                    TimetableScreen(
                                        liveResponse = liveResponse,
                                        onOpenSettings = { showSettings = true }
                                    )
                                }
                            }

                            MainNavTab.PROFILE -> {
                                // Rendered as a direct child of the Box above, never here.
                            }
                        }
                    }
                    }
                }
            }
        }

        // Rendered at the screen root, not inside the lazy list: the sheet is modal
        // and must not scroll away with the card its buttons belong to.
        markSheet?.let { kind ->
            ProjectionMarkSheet(kind = kind, onDismiss = { markSheet = null })
        }

        // Floating pill navigation bar
        ExpressiveFloatingPillNavBar(
            selectedTab = selectedNavTab,
            onTabSelected = { selectedNavTabName = it.name },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        ProfileStyleSheet(
            visible = showStylePicker,
            data = remember(liveResponse) { profileHeroData(liveResponse) } ?: SampleProfileHeroData,
            selected = AppSettings.profileStyle,
            onSelect = { style -> scope.launch { AppSettings.setProfileStyle(style) } },
            onDismiss = { showStylePicker = false }
        )

        // Settings is a full-screen surface pushed over the current tab, not a
        // route: it arrives from the edge the gear sits on and the tab stays
        // composed underneath, so closing it returns you exactly where you were.
        // Drawn last so it covers the nav bar while open.
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(motionTween<IntOffset>(Motion.Slow)) { it } +
                fadeIn(motionTween<Float>(Motion.Base)),
            exit = slideOutHorizontally(motionTween<IntOffset>(Motion.Medium)) { it } +
                fadeOut(motionTween<Float>(Motion.Fast))
        ) {
            // The page is opaque, but opacity does not stop hit-testing: without
            // this, a tap on an empty part of Settings would fall through to the
            // tab card underneath. detectTapGestures swallows those taps in the
            // main pass, after the page's own controls have had their chance,
            // and adds no semantics node the way an empty clickable would.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            ) {
                SettingsScreen(
                    onBack = { showSettings = false },
                    onLogout = {
                        showSettings = false
                        onLogout()
                    },
                    onTargetChanged = onFetchClick,
                    profileData = remember(liveResponse) { profileHeroData(liveResponse) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

// ---------------------------------------------------------------- hero

/**
 * Attendance verdict colour shared by the header's status pill and the hero
 * percentage block, so one value can never drift from the other.
 */
internal fun attendanceStatusColor(
    hasData: Boolean,
    overallPercentage: Double,
    targetPct: Double = AppSettings.targetPct
): Color = if (!hasData) {
    TrackerColors.TextMuted
} else {
    attendanceStatus(overallPercentage, targetPct).color
}

/**
 * Two side-by-side panels (60:40 + gap) that always render at EQUAL height,
 * whatever their content:
 *
 * 1. Both panels are first subcomposed and measured ONCE with unbounded
 *    height to learn their natural heights.
 * 2. The row height becomes the taller of the two, capped by the incoming
 *    max height.
 * 3. Both panels are subcomposed AGAIN under fresh slot ids and measured
 *    exactly once with min = max = row height, so the shorter card stretches
 *    to match the taller one and neither ever clips.
 *
 * A Measurable may only be measure()d once per layout pass, and FlowRow
 * intrinsic heights under-report — hence probe + final subcompositions
 * instead of a two-pass measure() or IntrinsicSize.Min.
 */
@Composable
private fun StatRow(
    modifier: Modifier = Modifier,
    todayContent: @Composable () -> Unit,
    skipsContent: @Composable () -> Unit
) {
    SubcomposeLayout(modifier) { constraints ->
        val gapPx = 10.dp.roundToPx()
        val usable = constraints.maxWidth - gapPx
        val leftW = (usable * 0.6f).roundToInt()
        val rightW = usable - leftW

        // Pass 1 — probe compositions: natural heights from a real measure.
        val leftNatural = subcompose("probe-left") { todayContent() }.first().measure(
            Constraints(minWidth = leftW, maxWidth = leftW)
        ).height
        val rightNatural = subcompose("probe-right") { skipsContent() }.first().measure(
            Constraints(minWidth = rightW, maxWidth = rightW)
        ).height

        val rowHeight = maxOf(leftNatural, rightNatural)
            .let { if (constraints.hasBoundedHeight) it.coerceAtMost(constraints.maxHeight) else it }

        // Pass 2 — final compositions: fixed height (min = max = rowHeight),
        // never any infinite constraint, and each fresh Measurable is measured
        // exactly once.
        val leftPlaceable = subcompose("final-left") { todayContent() }.first().measure(
            Constraints(
                minWidth = leftW,
                maxWidth = leftW,
                minHeight = rowHeight,
                maxHeight = rowHeight
            )
        )
        val rightPlaceable = subcompose("final-right") { skipsContent() }.first().measure(
            Constraints(
                minWidth = rightW,
                maxWidth = rightW,
                minHeight = rowHeight,
                maxHeight = rowHeight
            )
        )

        layout(constraints.maxWidth, rowHeight) {
            leftPlaceable.placeRelative(0, 0)
            rightPlaceable.placeRelative(leftW + gapPx, 0)
        }
    }
}

/** Compact stat tile: skippable periods (or classes to recover). */
@Composable
private fun SkipsPanel(liveResponse: LiveAttendanceResponse?, hasData: Boolean, modifier: Modifier = Modifier) {
    val skips = liveResponse?.intelligence?.safeSkips
    val isSafe = skips?.status?.equals("Safe", ignoreCase = true) ?: true
    val accent = if (isSafe) TrackerColors.SafeEmerald else TrackerColors.DangerRose
    val waiting = !hasData || skips == null
    val look = LocalAppLook.current
    val fonts = rememberLookFonts(look)
    val labelText = when {
        waiting -> "syncing"
        isSafe -> "can skip"
        else -> "must attend"
    }

    LookStyledPanel(
        title = if (look == ProfileStyle.CLASSIC) labelText else "Buffer",
        index = if (look == ProfileStyle.POSTER) "03" else null,
        trailing = if (look == ProfileStyle.CLASSIC) null else {
            {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                waiting -> TrackerColors.TextSubtle
                                look == ProfileStyle.LANYARD -> TrackerColors.PureBlack
                                else -> accent
                            }
                        )
                )
            }
        },
        modifier = modifier,
        look = look,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (look == ProfileStyle.CLASSIC) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (waiting) TrackerColors.TextSubtle else accent)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = labelText,
                        color = if (waiting) TrackerColors.TextSubtle else accent,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            } else {
                Text(
                    text = if (look == ProfileStyle.POSTER || look == ProfileStyle.WALLET) labelText.uppercase() else labelText,
                    color = if (waiting) TrackerColors.TextSubtle else accent,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp
                )
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = when {
                        waiting -> "—"
                        isSafe -> "${skips.periods}"
                        else -> "${skips.classesNeededToRecover}"
                    },
                    color = when {
                        waiting -> TrackerColors.TextMuted
                        look == ProfileStyle.COVER && isSafe -> TrackerColors.SafeEmerald
                        else -> TrackerColors.TextPrimary
                    },
                    fontSize = when (look) {
                        ProfileStyle.POSTER -> 38.sp
                        ProfileStyle.CLASSIC -> 30.sp
                        else -> 32.sp
                    },
                    fontWeight = if (look == ProfileStyle.CLASSIC) FontWeight.Black else fonts.numberWeight,
                    fontFamily = if (look == ProfileStyle.CLASSIC) FontFamily.Monospace else fonts.number,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isSafe || waiting) "periods" else "classes",
                    color = TrackerColors.TextSecondary,
                    fontSize = 10.5.sp,
                    fontFamily = fonts.body,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }

            Text(
                text = when {
                    waiting -> "Snapshot pending"
                    isSafe -> "≈ ${skips.days} days buffer"
                    else -> "To reach ${AppSettings.targetPct.toInt()}%"
                },
                color = TrackerColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = if (look == ProfileStyle.WALLET || look == ProfileStyle.POSTER) FontFamily.Monospace else FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatusPill(hasData: Boolean, overallPercentage: Double, statusColor: Color) {
    val look = LocalAppLook.current
    val base = if (hasData) attendanceStatus(overallPercentage).label else "SYNCING"
    val label = lookStatusLabel(base, look)
    val shape = when (look) {
        ProfileStyle.POSTER -> RoundedCornerShape(2.dp)
        ProfileStyle.LANYARD, ProfileStyle.WALLET, ProfileStyle.FLIP -> RoundedCornerShape(6.dp)
        else -> CircleShape
    }
    if (look == ProfileStyle.CLASSIC) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = statusColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.SansSerif
            )
        }
    } else {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(if (look == ProfileStyle.POSTER) TrackerColors.PrimaryWhite else statusColor.copy(alpha = 0.14f))
                .border(1.dp, if (look == ProfileStyle.POSTER) TrackerColors.PrimaryWhite else statusColor.copy(alpha = 0.45f), shape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (look == ProfileStyle.POSTER) TrackerColors.PureBlack else statusColor)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = if (look == ProfileStyle.POSTER) TrackerColors.PureBlack else statusColor,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp
            )
        }
    }
}

// ---------------------------------------------------------------- today

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayPanel(
    liveResponse: LiveAttendanceResponse?,
    hasData: Boolean,
    modifier: Modifier = Modifier
) {
    val entries = liveResponse?.attendance?.today.orEmpty()
    val nowMs = System.currentTimeMillis()
    val parsed = entries.map { it to parseLooseDate(it.date) }
    val entry = parsed.firstOrNull { isSameCalendarDay(it.second, nowMs) }?.first
        ?: parsed.lastOrNull { it.second == null }?.first
    val look = LocalAppLook.current

    LookStyledPanel(
        title = if (look == ProfileStyle.CLASSIC) "Today attendance status" else "Today status",
        index = if (look == ProfileStyle.POSTER) "02" else null,
        modifier = modifier,
        look = look,
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Spacer(modifier = Modifier.weight(1f))

            when {
                !hasData -> Text(
                    text = "Waiting for the latest snapshot…",
                    color = TrackerColors.TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif
                )
                entry == null || entry.badges.isEmpty() -> Text(
                    text = "No attendance recorded for today yet.",
                    color = TrackerColors.TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif
                )
                else -> FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    entry.badges.forEach { badge ->
                        TodayBadgeChip(
                            subject = badge.subject,
                            status = badge.status
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayBadgeChip(subject: String, status: String) {
    val normalized = status.trim().uppercase().replace(" ", "")
    val wasAbsent = normalized.any { it == 'A' }
    val accent = if (wasAbsent) TrackerColors.DangerRose else TrackerColors.SafeEmerald
    val look = LocalAppLook.current
    val chipShape = RoundedCornerShape(lookSpecOf(look).chipRadius)
    val isPosterAbsent = look == ProfileStyle.POSTER && wasAbsent
    Box(
        modifier = Modifier
            .clip(chipShape)
            .background(
                when {
                    isPosterAbsent -> TrackerColors.PrimaryWhite
                    look == ProfileStyle.HOLO -> TrackerColors.SurfaceElevated
                    else -> accent.copy(alpha = 0.14f)
                }
            )
            .border(
                width = if (look == ProfileStyle.POSTER) 1.2.dp else 1.dp,
                color = when {
                    isPosterAbsent -> TrackerColors.PrimaryWhite
                    look == ProfileStyle.POSTER -> TrackerColors.HairlineBorderLight
                    else -> accent.copy(alpha = 0.45f)
                },
                shape = chipShape
            )
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        val textColor = when {
            isPosterAbsent -> TrackerColors.PureBlack
            look == ProfileStyle.POSTER -> TrackerColors.TextPrimary
            else -> accent
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = shortSubjectName(subject),
                color = textColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = ": $normalized",
                color = if (look == ProfileStyle.POSTER && !isPosterAbsent) accent else textColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/** "DL & CO - Something long" → "DL & CO"; trims decoration but keeps the full short code. */
private fun shortSubjectName(raw: String): String =
    raw.split(" - ").first().trim().uppercase().ifBlank { "SUBJECT" }

// ---------------------------------------------------------------- fetch

/**
 * Calm sync metadata row replacing the redundant full-width Refresh button
 * (pull-to-refresh already handles refreshing across all tabs). Only offers a
 * tap-to-fetch action before the first snapshot exists.
 */
@Composable
private fun SyncStatusRow(
    isLoading: Boolean,
    lastFetchDurationMs: Long?,
    scrapedAt: String?,
    hasData: Boolean,
    onFetchClick: () -> Unit
) {
    val look = LocalAppLook.current
    val isPoster = look == ProfileStyle.POSTER
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 38.dp)
        .lookCard(tier = LookSurfaceTier.INSET, look = look)
        .then(
            if (!hasData && !isLoading) {
                Modifier.pressClickable { onFetchClick() }
            } else {
                Modifier
            }
        )
        .padding(horizontal = 14.dp, vertical = 9.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                color = TrackerColors.TextMuted,
                strokeWidth = 1.5.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isPoster) "SYNCING…" else "Syncing…",
                color = TrackerColors.TextMuted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false
            )
        } else if (!hasData) {
            Text(
                text = if (isPoster) "TAP OR PULL TO FETCH" else "Tap or pull down to fetch attendance",
                color = TrackerColors.TextPrimary,
                fontSize = 10.5.sp,
                fontWeight = if (isPoster) FontWeight.Black else FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            val durationText = lastFetchDurationMs?.let { formatResponseTime(it) }
            if (durationText != null) {
                Text(
                    text = "$durationText ⚡",
                    color = TrackerColors.SafeEmerald,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "  ·  ",
                    color = TrackerColors.TextSubtle,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = formatFetchedAt(scrapedAt),
                color = TrackerColors.TextSubtle,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "↓ PULL",
                color = TrackerColors.TextMuted,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/** "2.15s" from raw milliseconds, compact so timestamps never truncate. */
private fun formatResponseTime(ms: Long): String {
    val seconds = ms / 1000
    val hundredths = ((ms % 1000) / 10).toInt()
    return "$seconds.${hundredths.toString().padStart(2, '0')}s"
}

/**
 * The dashboard keeps showing the last snapshot when a refresh fails, so it
 * must say when that snapshot is old instead of presenting it as current.
 * Tapping retries; while a refresh is running the banner just reports it.
 */
@Composable
private fun StaleDataBanner(age: String, isRefreshing: Boolean, onRefresh: () -> Unit) {
    val bannerShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(bannerShape)
            .background(TrackerColors.WarningAmberSubtle)
            .border(1.dp, TrackerColors.WarningAmber.copy(alpha = 0.35f), bannerShape)
            .pressClickable(enabled = !isRefreshing) { onRefresh() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "!",
            color = TrackerColors.WarningAmber,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Showing cached attendance",
                color = TrackerColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                text = if (isRefreshing) "Updating…" else "Updated $age · tap to refresh",
                color = TrackerColors.TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/** Time-of-day greeting for the home header. */
private fun timeGreeting(): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "GOOD MORNING"
        in 12..16 -> "GOOD AFTERNOON"
        in 17..20 -> "GOOD EVENING"
        else -> "GOOD NIGHT"
    }
}

/** "INDELA NAVEEN" → "Indela Naveen" — greeting-case for the header name. */
private fun displayName(raw: String): String =
    raw.trim().split(Regex("\\s+"))
        .joinToString(" ") { it.lowercase().replaceFirstChar { c -> c.uppercase() } }
        .ifBlank { "Student" }

/**
 * ISO scrapedAt → epoch millis. Epoch-0 dates (1970) from upstream clock
 * glitches return null instead of lying about freshness.
 */
internal fun parseScrapedAtMillis(scrapedAt: String?): Long? {
    if (scrapedAt.isNullOrBlank()) return null
    val parsed = runCatching {
        val format = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
        // scrapedAt is UTC (trailing 'Z') — parse as UTC, then render local below,
        // otherwise the UTC wall-clock leaks through as if it were local time.
        format.timeZone = java.util.TimeZone.getTimeZone("UTC")
        format.isLenient = false
        format.parse(scrapedAt.trim().substringBefore('.')) ?: return null
    }.getOrNull() ?: return null
    return parsed.time.takeIf { it >= 10_000L }
}

/** True when the displayed payload is older than [ATTENDANCE_STALE_AFTER_MS]. */
internal fun isDisplayedDataStale(scrapedAt: String?, now: Long = System.currentTimeMillis()): Boolean {
    val fetchedAt = parseScrapedAtMillis(scrapedAt) ?: return false
    return now - fetchedAt > ATTENDANCE_STALE_AFTER_MS
}

/** "just now", "12m ago", "3h ago", "2d ago" for the stale-data banner. */
internal fun relativeFetchAge(scrapedAt: String?, now: Long = System.currentTimeMillis()): String {
    val fetchedAt = parseScrapedAtMillis(scrapedAt) ?: return "unknown"
    val age = (now - fetchedAt).coerceAtLeast(0L)
    val minutes = age / 60_000L
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}

/**
 * ISO scrapedAt → local, compact, human ("21 Sep, 10:12 pm"). Epoch-0 dates
 * (1970) from upstream clock glitches render as "—" instead of lying.
 */
internal fun formatFetchedAt(scrapedAt: String?): String {
    val parsedAt = parseScrapedAtMillis(scrapedAt) ?: return "—"
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = parsedAt }

    val month = java.text.SimpleDateFormat("MMM", java.util.Locale.US)
        .format(cal.time).uppercase(java.util.Locale.US)
    val minute = cal.get(java.util.Calendar.MINUTE).toString().padStart(2, '0')
    return if (AppSettings.use24HourClock) {
        val hour24 = cal.get(java.util.Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
        "${cal.get(java.util.Calendar.DAY_OF_MONTH)} $month, $hour24:$minute"
    } else {
        val hour12 = cal.get(java.util.Calendar.HOUR)
        val hour = if (hour12 == 0) 12 else hour12
        val amPm = if (cal.get(java.util.Calendar.AM_PM) == java.util.Calendar.AM) "am" else "pm"
        "${cal.get(java.util.Calendar.DAY_OF_MONTH)} $month, $hour:$minute $amPm"
    }
}

// ---------------------------------------------------------------- date helpers

/** Best-effort parse of the various date formats the server may send. Returns epoch ms or null. */
internal fun parseLooseDate(
    raw: String?,
    nowMs: Long = System.currentTimeMillis()
): Long? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim().uppercase()

    // Register dates are bare "DD/MM" (no year) — infer the latest occurrence
    // at or before today so December entries are not shifted forward in January.
    // Anchor to today first; never Calendar.clear() (on ART it forces a recompute
    // from zeroed fields and lands back in 1970).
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

internal fun isSameCalendarDay(aMs: Long?, bMs: Long): Boolean {
    if (aMs == null) return false
    val a = java.util.Calendar.getInstance().apply { timeInMillis = aMs }
    val b = java.util.Calendar.getInstance().apply { timeInMillis = bMs }
    return a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) &&
            a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)
}

