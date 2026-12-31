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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
                    val pullState = rememberPullToRefreshState()
                    val pullActive = isRefreshing && tab != MainNavTab.ATTENDANCE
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

                                item {
                                    // Home's header keeps its identity content (greeting, name,
                                    // roll, branch/semester) but now shares the exact header
                                    // rhythm every other tab uses — plus the settings gear.
                                    ScreenHeader(
                                        eyebrow = timeGreeting(),
                                        title = displayName(data?.studentName.orEmpty()),
                                        titleSuffix = data?.rollNumber
                                            ?.takeIf { it.isNotBlank() }
                                            ?.let { "($it)" },
                                        subtitle = listOfNotNull(
                                            liveResponse?.profile?.branch?.takeIf { it.isNotBlank() },
                                            liveResponse?.profile?.semester?.takeIf { it.isNotBlank() }
                                        ).joinToString("  ·  ").ifBlank { "Attendance overview" },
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

                                item {
                                    HeroAttendanceCard(
                                        overallPercentage = overallPercentage,
                                        totalAttended = totalAttended,
                                        totalConducted = totalConducted,
                                        hasData = hasData,
                                        dataVersion = dataVersion
                                    )
                                }

                                if (hasData && isDisplayedDataStale(liveResponse?.scrapedAt)) {
                                    item {
                                        StaleDataBanner(
                                            age = relativeFetchAge(liveResponse?.scrapedAt),
                                            isRefreshing = isRefreshing,
                                            onRefresh = onFetchClick
                                        )
                                    }
                                }

                                item {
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

                                item {
                                    FetchAttendanceButton(
                                        isLoading = isRefreshing,
                                        lastFetchDurationMs = lastFetchDurationMs,
                                        scrapedAt = liveResponse?.scrapedAt,
                                        hasData = hasData,
                                        onClick = onFetchClick
                                    )
                                }

                                item {
                                    TodayPeriodBunkCard(
                                        liveResponse = liveResponse,
                                        hasData = hasData
                                    )
                                }

                                item {
                                    ProjectionMarkButtons(onOpen = { markSheet = it })
                                }

                                item {
                                    ProjectionCard(
                                        liveResponse = liveResponse,
                                        hasData = hasData
                                    )
                                }
                            }

                            MainNavTab.ATTENDANCE -> {
                                item {
                                    ReportScreen(
                                        onOpenSettings = { showSettings = true },
                                        refreshTrigger = reportRefreshTrigger
                                    )
                                }
                            }

                            MainNavTab.REGISTER -> {
                                // Rendered as a direct child of the Box above, never here.
                            }

                            MainNavTab.TIMETABLE -> {
                                item {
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
 * The home tab's hero: the big percentage + progress bar.
 *
 * Identity (greeting, name, roll, branch/semester, status pill) moved up into
 * the shared [ScreenHeader]; this card now only carries the number, exactly the
 * way every other tab starts with a single focused block under its header.
 */
@Composable
private fun HeroAttendanceCard(
    overallPercentage: Double,
    totalAttended: Int,
    totalConducted: Int,
    hasData: Boolean,
    dataVersion: Int = 0
) {
    val statusColor = attendanceStatusColor(hasData, overallPercentage)
    val look = LocalAppLook.current

    val body: @Composable () -> Unit = {
        // Attendance block: renders the "-/-" placeholder first, then the real
        // numbers appear (fade + lift + scale) once the snapshot lands — the same
        // read as the home-screen widget's syncing → data transition. Every manual
        // refresh bumps dataVersion, so the reveal replays on each pull too.
        AnimatedContent(
            targetState = if (hasData) "data:$dataVersion" else "placeholder",
            transitionSpec = {
                (fadeIn(animationSpec = motionTween(Motion.Medium, delayMillis = Motion.Fast)) +
                        scaleIn(
                            initialScale = 0.94f,
                            animationSpec = motionTween(Motion.Medium, delayMillis = Motion.Fast)
                        ) +
                        slideInVertically(
                            animationSpec = motionTween(Motion.Medium, delayMillis = Motion.Fast)
                        ) { it / 4 })
                    .togetherWith(fadeOut(animationSpec = motionTween(Motion.Fast)))
            },
            label = "heroAttendanceReveal"
        ) { state ->
            // "placeholder" is the "-/-" state; anything else is a real snapshot.
            val ready = state != "placeholder"

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (ready) {
                        val pctText = formatPercentage(overallPercentage)
                        val intPart = pctText.substringBefore('.')
                        val fracPart = if ('.' in pctText) "." + pctText.substringAfter('.') else null
                        val heroSpec = lookSpecOf(look)
                        Text(
                            text = intPart,
                            color = TrackerColors.TextPrimary,
                            fontSize = if (look == ProfileStyle.CLASSIC) 58.sp else 52.sp,
                            fontWeight = heroSpec.heroNumberWeight,
                            fontFamily = heroSpec.heroNumberFont,
                            lineHeight = 52.sp
                        )
                        if (fracPart != null) {
                            Text(
                                text = fracPart,
                                color = statusColor,
                                fontSize = 24.sp,
                                fontWeight = if (look == ProfileStyle.CLASSIC) FontWeight.Normal else FontWeight.Bold,
                                fontFamily = heroSpec.heroNumberFont,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "—",
                            color = TrackerColors.TextMuted,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 52.sp
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = if (ready) "$totalAttended / $totalConducted" else "— / —",
                        color = if (ready) TrackerColors.TextSecondary else TrackerColors.TextSubtle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "classes attended",
                        color = TrackerColors.TextSubtle,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Progress bar — subtle 1px track that fills in with the data
        val progress by animateFloatAsState(
            targetValue = (overallPercentage / 100.0).toFloat().coerceIn(0f, 1f),
            animationSpec = motionTween(Motion.Progress),
            label = "heroAttendanceProgress"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .clip(CircleShape)
                .background(TrackerColors.HairlineBorderLight)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(1.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
        }
    }

    if (look == ProfileStyle.CLASSIC) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
            body()
        }
    } else {
        LookFeatureCard(
            tag = "ATTENDANCE",
            headerTrailing = if (hasData) "$totalAttended / $totalConducted" else null,
            look = look
        ) {
            body()
        }
    }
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

    Box(
        modifier = modifier
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .padding(14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Status label
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (waiting) TrackerColors.TextSubtle else accent)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        waiting -> "syncing"
                        isSafe -> "can skip"
                        else -> "must attend"
                    },
                    color = if (waiting) TrackerColors.TextSubtle else accent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }

            // Big number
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
                    color = if (waiting) TrackerColors.TextMuted else TrackerColors.TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isSafe || waiting) "periods" else "classes",
                    color = TrackerColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            // Context
            Text(
                text = when {
                    waiting -> "Snapshot pending"
                    isSafe -> "≈ ${skips.days} days buffer"
                    else -> "To reach ${AppSettings.targetPct.toInt()}%"
                },
                color = TrackerColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatusPill(hasData: Boolean, overallPercentage: Double, statusColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(statusColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = if (hasData) {
                attendanceStatus(overallPercentage).label
            } else {
                "SYNCING"
            },
            color = statusColor,
            fontSize = 10.sp,
            fontFamily = FontFamily.SansSerif
        )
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

    // fillMaxHeight: when StatRow stretches this card to its neighbour's
    // height, the title stays pinned to the top and the status sits at the
    // bottom instead of everything clumping in the middle.
    Box(
        modifier = modifier
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .padding(14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Text(
                text = "Today attendance status",
                color = TrackerColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1
            )

            Spacer(modifier = Modifier.weight(1f))

            when {
                !hasData -> Text(
                    text = "Waiting for the latest snapshot…",
                    color = TrackerColors.TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif
                )
                entry == null -> Text(
                    text = "No attendance recorded for today yet.",
                    color = TrackerColors.TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif
                )
                entry.badges.isEmpty() -> Text(
                    text = "No attendance recorded for today.",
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
    // Portal tokens are P/A runs: "P", "PP", "PPP"… all present; "A", "AA"… all
    // absent. Any A in the cell means the subject was skipped at least once.
    val wasAbsent = normalized.any { it == 'A' }
    val accent = if (wasAbsent) TrackerColors.DangerRose else TrackerColors.SafeEmerald

    val chipShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
    Box(
        modifier = Modifier
            .clip(chipShape)
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), chipShape)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = shortSubjectName(subject),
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
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/** "DL & CO - Something long" → "DL & CO"; trims decoration but keeps the full short code. */
private fun shortSubjectName(raw: String): String =
    raw.split(" - ").first().trim().uppercase().ifBlank { "SUBJECT" }

// ---------------------------------------------------------------- fetch

@Composable
private fun FetchAttendanceButton(
    isLoading: Boolean,
    lastFetchDurationMs: Long?,
    scrapedAt: String?,
    hasData: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .lookCard(tier = LookSurfaceTier.INSET)
            .pressClickable(enabled = !isLoading) { onClick() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                color = TrackerColors.TextMuted,
                strokeWidth = 1.5.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Fetching…",
                color = TrackerColors.TextMuted,
                fontSize = 13.sp,
                fontFamily = FontFamily.SansSerif
            )
        } else {
            Text(
                text = "↻",
                color = TrackerColors.TextSubtle,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Refresh attendance",
                color = TrackerColors.TextSecondary,
                fontSize = 13.sp,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val durationText = lastFetchDurationMs?.let { formatResponseTime(it) }
            if (durationText != null) {
                Text(
                    text = "$durationText ⚡",
                    color = TrackerColors.SafeEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
            }
            if (hasData) {
                Text(
                    text = formatFetchedAt(scrapedAt),
                    color = TrackerColors.TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** "2.148 sec" from raw milliseconds. */
private fun formatResponseTime(ms: Long): String {
    val seconds = ms / 1000
    val millis = (ms % 1000).toInt()
    return "$seconds.${millis.toString().padStart(3, '0')} sec"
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
internal fun parseLooseDate(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim().uppercase()

    // Register dates are bare "DD/MM" (no year) — resolve against the current year.
    // Anchor to today first; never Calendar.clear() (on ART it forces a recompute
    // from zeroed fields and lands back in 1970).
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

internal fun isSameCalendarDay(aMs: Long?, bMs: Long): Boolean {
    if (aMs == null) return false
    val a = java.util.Calendar.getInstance().apply { timeInMillis = aMs }
    val b = java.util.Calendar.getInstance().apply { timeInMillis = bMs }
    return a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) &&
            a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)
}

// ---------------------------------------------------------------- nav bar

@Composable
fun ExpressiveFloatingPillNavBar(
    selectedTab: MainNavTab,
    onTabSelected: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = MainNavTab.entries
    val selectedIndex = selectedTab.ordinal
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val tabGap = 2.dp
    val innerPad = 4.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 16.dp, start = 10.dp, end = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        // Five tabs no longer fit the old fixed 80dp capsule on a 360dp phone,
        // so the per-tab width shrinks to whatever the row can spare (capped at
        // the original 80dp for wide screens). 8dp = inner Surface padding.
        val gapTotal = tabGap * (tabs.size - 1)
        val tabWidth = ((maxWidth - innerPad * 2 - gapTotal) / tabs.size).coerceAtMost(80.dp)
        val slotPx = with(density) { (tabWidth + tabGap).toPx() }
        val innerPadPx = with(density) { innerPad.toPx() }
        val maxOffsetPx = slotPx * (tabs.size - 1)

        // Tap-and-hold drag scrubbing state
        var isScrubbing by remember { mutableStateOf(false) }
        var scrubIndex by remember { mutableIntStateOf(selectedIndex) }
        val pillOffsetPx = remember { Animatable(slotPx * selectedIndex) }
        val rubberBandPx = remember { Animatable(0f) }

        // Keep pill anchored cleanly when tab changes via normal tap or external state
        LaunchedEffect(selectedIndex, slotPx, isScrubbing) {
            if (!isScrubbing) {
                val target = slotPx * selectedIndex
                if (AppSettings.motionEnabled) {
                    pillOffsetPx.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 400f)
                    )
                } else {
                    pillOffsetPx.snapTo(target)
                }
            }
        }

        val activeIndex = if (isScrubbing) scrubIndex else selectedIndex

        val dockScale by animateFloatAsState(
            targetValue = if (isScrubbing) 1.035f else 1f,
            animationSpec = motionSpring(dampingRatio = 0.72f, stiffness = 420f),
            label = "navDockScale"
        )
        val dockElevation by animateDpAsState(
            targetValue = if (isScrubbing) 16.dp else 8.dp,
            animationSpec = motionSpring(dampingRatio = 0.8f, stiffness = 380f),
            label = "navDockElevation"
        )
        val pillScaleX by animateFloatAsState(
            targetValue = if (isScrubbing) 1.1f else 1f,
            animationSpec = motionSpring(dampingRatio = 0.68f, stiffness = 460f),
            label = "navPillScaleX"
        )
        val pillScaleY by animateFloatAsState(
            targetValue = if (isScrubbing) 1.12f else 1f,
            animationSpec = motionSpring(dampingRatio = 0.68f, stiffness = 460f),
            label = "navPillScaleY"
        )

        val look = LocalAppLook.current
        val spec = lookSpecOf(look)
        val dockShape = RoundedCornerShape(spec.navDockRadius)
        val pillShape = spec.navPillShape
        val invertedPill = spec.navPillInverted
        val dockBg = TrackerColors.SurfaceDark
        val dockBorder = when {
            isScrubbing -> BorderStroke(1.2.dp, TrackerColors.PrimaryWhite.copy(alpha = 0.35f))
            look == ProfileStyle.POSTER -> BorderStroke(spec.cardBorderWidth, TrackerColors.HairlineBorderLight)
            look == ProfileStyle.HOLO -> BorderStroke(1.dp, if (TrackerColors.isLight) TitaniumBorderLight else TitaniumBorderDark)
            else -> BorderStroke(1.dp, TrackerColors.HairlineBorder)
        }
        val pillBg = if (invertedPill) TrackerColors.PrimaryWhite else TrackerColors.SurfaceElevated
        val pillBorder = when {
            isScrubbing && !invertedPill -> TrackerColors.PrimaryWhite.copy(alpha = 0.55f)
            invertedPill -> Color.Transparent
            look == ProfileStyle.HOLO -> TitaniumHighlight.copy(alpha = 0.32f)
            else -> TrackerColors.HairlineBorderLight
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Subtle floating preview pill above the dock while scrubbing
            AnimatedVisibility(
                visible = isScrubbing,
                enter = fadeIn(motionTween(Motion.Fast)) + scaleIn(
                    initialScale = 0.82f,
                    animationSpec = if (AppSettings.motionEnabled) {
                        spring(dampingRatio = 0.72f, stiffness = 500f)
                    } else {
                        motionTween(0)
                    }
                ) + slideInVertically(motionTween(Motion.Fast)) { it / 2 },
                exit = fadeOut(motionTween(Motion.Fast))
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .graphicsLayer {
                            translationX = (pillOffsetPx.value + rubberBandPx.value - maxOffsetPx / 2f) * 0.75f
                        }
                        .clip(CircleShape)
                        .background(TrackerColors.SurfaceElevated)
                        .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = tabs[activeIndex].label,
                        color = TrackerColors.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.9.sp,
                        maxLines = 1
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = dockScale
                        scaleY = dockScale
                    }
            ) {
                Surface(
                    shape = dockShape,
                    color = dockBg,
                    shadowElevation = dockElevation,
                    border = dockBorder
                ) {
                    Box(
                        modifier = Modifier
                            .padding(innerPad)
                            .pointerInput(slotPx, maxOffsetPx, tabs.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset ->
                                        isScrubbing = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val raw = (startOffset.x - innerPadPx - slotPx / 2f)
                                        val clamped = raw.coerceIn(0f, maxOffsetPx)
                                        val idx = ((clamped / slotPx) + 0.5f).toInt().coerceIn(0, tabs.lastIndex)
                                        scrubIndex = idx
                                        scope.launch {
                                            rubberBandPx.snapTo(0f)
                                            if (AppSettings.motionEnabled) {
                                                pillOffsetPx.animateTo(
                                                    clamped,
                                                    spring(dampingRatio = 0.78f, stiffness = 620f)
                                                )
                                            } else {
                                                pillOffsetPx.snapTo(clamped)
                                            }
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val raw = change.position.x - innerPadPx - slotPx / 2f
                                        val clamped = raw.coerceIn(0f, maxOffsetPx)
                                        // Gentle rubber-band overscroll past the outer tabs
                                        val overflow = raw - clamped
                                        val rubber = overflow * 0.14f
                                        val idx = ((clamped / slotPx) + 0.5f).toInt().coerceIn(0, tabs.lastIndex)
                                        if (idx != scrubIndex) {
                                            scrubIndex = idx
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        scope.launch {
                                            pillOffsetPx.snapTo(clamped)
                                            rubberBandPx.snapTo(rubber)
                                        }
                                    },
                                    onDragEnd = {
                                        val targetIdx = scrubIndex
                                        val targetTab = tabs[targetIdx]
                                        isScrubbing = false
                                        scope.launch {
                                            if (AppSettings.motionEnabled) {
                                                rubberBandPx.animateTo(
                                                    0f,
                                                    spring(dampingRatio = 0.65f, stiffness = 420f)
                                                )
                                            } else {
                                                rubberBandPx.snapTo(0f)
                                            }
                                        }
                                        scope.launch {
                                            if (AppSettings.motionEnabled) {
                                                pillOffsetPx.animateTo(
                                                    slotPx * targetIdx,
                                                    spring(dampingRatio = 0.76f, stiffness = 420f)
                                                )
                                            } else {
                                                pillOffsetPx.snapTo(slotPx * targetIdx)
                                            }
                                        }
                                        if (targetTab != selectedTab) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onTabSelected(targetTab)
                                        }
                                    },
                                    onDragCancel = {
                                        isScrubbing = false
                                        scope.launch {
                                            rubberBandPx.animateTo(0f, motionSpring())
                                        }
                                        scope.launch {
                                            pillOffsetPx.animateTo(slotPx * selectedIndex, motionSpring())
                                        }
                                    }
                                )
                            }
                    ) {
                        // Sliding highlight capsule that glides between tabs and tracks finger while scrubbing
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset((pillOffsetPx.value + rubberBandPx.value).roundToInt(), 0)
                                }
                                .graphicsLayer {
                                    scaleX = pillScaleX
                                    scaleY = pillScaleY
                                }
                                .size(width = tabWidth, height = 42.dp)
                                .clip(pillShape)
                                .background(pillBg)
                                .border(1.dp, pillBorder, pillShape)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(tabGap),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val isActive = index == activeIndex
                                val isSelected = tab == selectedTab
                                val contentColor by animateColorAsState(
                                    targetValue = when {
                                        isActive && invertedPill -> TrackerColors.PureBlack
                                        isActive -> TrackerColors.PrimaryWhite
                                        else -> TrackerColors.TextMuted
                                    },
                                    animationSpec = motionTween(Motion.Fast),
                                    label = "navTabColor-${tab.name}"
                                )
                                val iconScale by animateFloatAsState(
                                    targetValue = when {
                                        isScrubbing && isActive -> 1.18f
                                        isActive -> 1f
                                        else -> 0.94f
                                    },
                                    animationSpec = motionSpring(dampingRatio = 0.72f, stiffness = 460f),
                                    label = "navIconScale-${tab.name}"
                                )
                                val tabInteraction = remember { MutableInteractionSource() }
                                val accessibleLabel = remember(tab) {
                                    tab.label.lowercase().replaceFirstChar { it.uppercase() }
                                }

                                Box(
                                    modifier = Modifier
                                        .width(tabWidth)
                                        .height(42.dp)
                                        .clip(pillShape)
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Tab
                                            selected = isSelected
                                            contentDescription = accessibleLabel
                                        }
                                        .pressFeedback(tabInteraction)
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = null
                                        ) { onTabSelected(tab) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    // While scrubbing: show crisp magnified icons across all tabs so the pill glides cleanly.
                                    // At rest: unselected = icon, selected = full label.
                                    val showLabel = isActive && !isScrubbing
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !showLabel,
                                        enter = fadeIn(animationSpec = tween(110)) + expandHorizontally(
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                            expandFrom = Alignment.CenterHorizontally
                                        ),
                                        exit = fadeOut(animationSpec = tween(70)) + shrinkHorizontally(
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                            shrinkTowards = Alignment.CenterHorizontally
                                        )
                                    ) {
                                        NavTabIcon(tab = tab, color = contentColor, scale = iconScale)
                                    }

                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = showLabel,
                                        enter = fadeIn(
                                            animationSpec = tween(150, delayMillis = 60)
                                        ) + expandHorizontally(
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                                            expandFrom = Alignment.CenterHorizontally
                                        ),
                                        exit = fadeOut(
                                            animationSpec = tween(70)
                                        ) + shrinkHorizontally(
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                                            shrinkTowards = Alignment.CenterHorizontally
                                        )
                                    ) {
                                        Text(
                                            text = tab.label,
                                            color = contentColor,
                                            // Longer labels (ATTENDANCE, TIMETABLE) get a smaller
                                            // size so they still fit the capsule at larger
                                            // system font scales.
                                            fontSize = when {
                                                tab.label.length >= 10 -> 9.5.sp
                                                tab.label.length >= 9 -> 10.5.sp
                                                else -> 11.sp
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.SansSerif,
                                            letterSpacing = 0.5.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(tab: MainNavTab, color: Color, scale: Float = 1f) {
    Canvas(
        modifier = Modifier
            .size(20.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        // One shared stroke weight / corner radius for every glyph, so all five
        // icons read at the same optical weight at 18dp instead of each deriving
        // its own from a width fraction.
        val sw = 1.5.dp.toPx()
        val r = 2.dp.toPx()
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val inset = sw / 2f

        when (tab) {
            MainNavTab.HOME -> {
                // House: pitched roof over a boxed body
                val roof = Path().apply {
                    moveTo(w * 0.08f, h * 0.46f)
                    lineTo(w * 0.5f, h * 0.09f)
                    lineTo(w * 0.92f, h * 0.46f)
                }
                drawPath(roof, color, style = stroke)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.20f, h * 0.42f),
                    size = Size(w * 0.60f, h * 0.50f - inset),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
            }

            MainNavTab.ATTENDANCE -> {
                // Checklist: framed sheet with a title band and two ticked rows
                drawRoundRect(
                    color = color,
                    topLeft = Offset(inset, inset),
                    size = Size(w - sw, h - sw),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
                drawLine(color, Offset(w * 0.30f, h * 0.32f), Offset(w * 0.70f, h * 0.32f), sw, StrokeCap.Round)
                listOf(0.56f, 0.76f).forEach { y ->
                    drawCircle(color, radius = sw * 0.55f, center = Offset(w * 0.26f, h * y))
                    drawLine(color, Offset(w * 0.40f, h * y), Offset(w * 0.74f, h * y), sw * 0.85f, StrokeCap.Round)
                }
            }

            MainNavTab.REGISTER -> {
                // Table matrix: frame + header band + row/column rules
                drawRoundRect(
                    color = color,
                    topLeft = Offset(inset, inset),
                    size = Size(w - sw, h - sw),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
                drawLine(color, Offset(inset, h * 0.36f), Offset(w - inset, h * 0.36f), sw * 0.9f)
                drawLine(color, Offset(w * 0.5f, h * 0.36f), Offset(w * 0.5f, h - inset), sw * 0.9f)
                drawLine(color, Offset(inset, h * 0.68f), Offset(w - inset, h * 0.68f), sw * 0.9f)
            }

            MainNavTab.TIMETABLE -> {
                // Calendar: frame, header band, binder rings, day dots
                drawRoundRect(
                    color = color,
                    topLeft = Offset(inset, inset),
                    size = Size(w - sw, h - sw),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
                drawLine(color, Offset(inset, h * 0.36f), Offset(w - inset, h * 0.36f), sw * 0.9f)
                drawLine(color, Offset(w * 0.32f, 0f), Offset(w * 0.32f, h * 0.20f), sw, StrokeCap.Round)
                drawLine(color, Offset(w * 0.68f, 0f), Offset(w * 0.68f, h * 0.20f), sw, StrokeCap.Round)
                listOf(0.28f, 0.50f, 0.72f).forEach { x ->
                    drawCircle(color, radius = sw * 0.6f, center = Offset(w * x, h * 0.60f))
                }
            }

            MainNavTab.PROFILE -> {
                // Person: head circle + shoulders
                drawCircle(
                    color = color,
                    radius = w * 0.19f,
                    center = Offset(w * 0.5f, h * 0.30f),
                    style = Stroke(width = sw)
                )
                val shoulders = Path().apply {
                    moveTo(w * 0.16f, h * 0.88f)
                    quadraticTo(w * 0.17f, h * 0.60f, w * 0.5f, h * 0.60f)
                    quadraticTo(w * 0.83f, h * 0.60f, w * 0.84f, h * 0.88f)
                }
                drawPath(shoulders, color, style = stroke)
            }
        }
    }
}
