package com.vignan.tracker

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@Composable
fun AttendanceScreen() {
    val viewModel: AttendanceViewModel = viewModel()
    val repository = viewModel.repository
    val scope = rememberCoroutineScope()

    var rollNumber by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var rememberMe by rememberSaveable { mutableStateOf(true) }

    var isInitializing by remember { mutableStateOf(true) }
    var isSessionActive by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    var liveAttendanceResponse by remember { mutableStateOf<LiveAttendanceResponse?>(null) }
    var attendanceData by remember { mutableStateOf<AttendanceResponse?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showValidationDialog by remember { mutableStateOf(false) }
    var lastFetchDurationMs by remember { mutableStateOf<Long?>(null) }
    // Bumped on every user-triggered fetch so the home screen can replay its
    // "data appears" transition on each manual refresh (not on the silent
    // auto-fetch at launch, which would re-animate unprompted).
    var fetchSequence by remember { mutableStateOf(0) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Display preferences (24-hour clock) are independent of the session, so
    // they load up front — the login screen doesn't need them, but the first
    // dashboard frame must already be formatted correctly.
    LaunchedEffect(Unit) { AppSettings.load() }

    // Instant launch: Load stored session & cache immediately without showing login screen
    LaunchedEffect(Unit) {
        val stored = repository.getStoredCredentials()
        val cached = repository.getCachedAttendanceResponse()
        val now = System.currentTimeMillis()

        if (stored != null && repository.isSessionValid(stored, now)) {
            rollNumber = stored.rollNo
            password = stored.password
            rememberMe = stored.rememberMe
            isSessionActive = true

            if (cached != null) {
                liveAttendanceResponse = cached
                attendanceData = cached.toAttendanceResponse()
            }

            isInitializing = false
            isLoading = true

            scope.launch {
                val fetchStartedAt = System.currentTimeMillis()
                val result = repository.fetchLiveAttendance(
                    rollNo = stored.rollNo,
                    password = stored.password,
                    rememberMe = stored.rememberMe,
                    currentTimeMs = now
                )
                lastFetchDurationMs = System.currentTimeMillis() - fetchStartedAt
                result.fold(
                    onSuccess = {
                        // AttendanceCache published the snapshot; the collector
                        // above applies it to the dashboard.
                    },
                    onFailure = { error ->
                        val friendlyMsg = error.toUserMessage()
                        if (attendanceData == null) {
                            // Fallen back to the login screen: the inline banner
                            // carries the message, so don't also fire a snackbar.
                            errorMessage = friendlyMsg
                            isSessionActive = false
                        } else {
                            snackbarHostState.showSnackbar(
                                message = friendlyMsg,
                                duration = SnackbarDuration.Short
                            )
                        }
                    }
                )
                isLoading = false
            }
        } else {
            if (stored != null) {
                rollNumber = stored.rollNo
                rememberMe = stored.rememberMe
            }
            isSessionActive = false
            isInitializing = false
        }
    }

    // The widget fetches through the same repository, so its snapshots arrive
    // here without a second network call. Keeping this screen on the shared
    // stream also means a widget refresh updates an already-open dashboard.
    LaunchedEffect(Unit) {
        AttendanceCache.snapshot.collect { entry ->
            val response = entry?.response ?: return@collect
            liveAttendanceResponse = response
            attendanceData = response.toAttendanceResponse()
        }
    }

    // A widget tap can discover an expired session while the app is open. Drop
    // the dashboard and let the login screen explain what happened.
    LaunchedEffect(Unit) {
        AttendanceCache.invalidations.collect {
            if (isInitializing || !isSessionActive) return@collect
            isSessionActive = false
            liveAttendanceResponse = null
            attendanceData = null
            if (errorMessage == null) {
                errorMessage = "Session expired. Please log in again."
            }
        }
    }

    fun fetchAttendance() {
        if (rollNumber.isBlank() || password.isBlank()) {
            errorMessage = "Please enter both Registration Number and Password."
            return
        }

        // Stay on the login screen until the request resolves; only enter the
        // dashboard once we actually have data (otherwise bad credentials flash
        // the home screen before bouncing back to login).
        isLoading = true
        errorMessage = null

        scope.launch {
            val fetchStartedAt = System.currentTimeMillis()
            val result = repository.fetchLiveAttendance(
                rollNo = rollNumber,
                password = password,
                rememberMe = rememberMe
            )
            lastFetchDurationMs = System.currentTimeMillis() - fetchStartedAt
            result.fold(
                onSuccess = {
                    // The cache collector paints the response; this only moves
                    // the login flow into the dashboard.
                    isSessionActive = true
                },
                onFailure = { error ->
                    val friendlyMsg = error.toUserMessage()
                    if (attendanceData == null) {
                        // Login screen shows the inline banner; avoid the double
                        // indicator by not also showing a snackbar here.
                        errorMessage = friendlyMsg
                        isSessionActive = false
                    } else {
                        snackbarHostState.showSnackbar(
                            message = friendlyMsg,
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            )
            fetchSequence++
            isLoading = false
        }
    }

    if (showValidationDialog) {
        AlertDialog(
            onDismissRequest = { showValidationDialog = false },
            containerColor = TrackerColors.SurfaceDark,
            titleContentColor = TrackerColors.TextPrimary,
            textContentColor = TrackerColors.TextSecondary,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.border(1.dp, TrackerColors.HairlineBorder, RoundedCornerShape(14.dp)),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(TrackerColors.DangerRose)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "MISSING CREDENTIALS",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                }
            },
            text = {
                Text(
                    text = "Please enter both your Registration Number and Password to login.",
                    fontSize = 12.sp,
                    color = TrackerColors.TextSecondary
                )
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(TrackerColors.PrimaryWhite)
                        .pressClickable { showValidationDialog = false }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "OK",
                        color = TrackerColors.PureBlack,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        )
    }

    Scaffold(
        containerColor = TrackerColors.PureBlack,
        // Screens draw behind the transparent system bars and inset themselves.
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal),
        modifier = Modifier.fillMaxSize(),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Box(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TrackerColors.SurfaceDark)
                        .border(1.dp, TrackerColors.DangerRose.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(TrackerColors.DangerRose)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = data.visuals.message,
                            color = TrackerColors.TextPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(TrackerColors.PureBlack)
                .appBackdrop()
        ) {
            val screenState = when {
                isInitializing -> MainScreenState.SKELETON
                !isSessionActive -> MainScreenState.LOGIN
                // First snapshot after launch, with no cached copy to show.
                attendanceData == null && isLoading -> MainScreenState.SKELETON
                else -> MainScreenState.DASHBOARD
            }

            Crossfade(
                targetState = screenState,
                // The three states are a chain (checking → login → dashboard),
                // not siblings, so this is a plain dissolve rather than a
                // directional slide: there is no "back" to imply.
                animationSpec = motionTween(Motion.Slow),
                label = "mainScreenTransition"
            ) { state ->
                when (state) {
                    MainScreenState.SKELETON -> {
                        // Hold the home layout while the stored session and the
                        // first snapshot resolve; cached snapshots skip this.
                        DashboardSkeleton()
                    }
                    MainScreenState.LOGIN -> {
                        LoginScreen(
                            rollNumber = rollNumber,
                            onRollNumberChange = {
                                rollNumber = it
                                errorMessage = null
                            },
                            password = password,
                            onPasswordChange = {
                                password = it
                                errorMessage = null
                            },
                            isPasswordVisible = isPasswordVisible,
                            onTogglePasswordVisibility = { isPasswordVisible = !isPasswordVisible },
                            rememberMe = rememberMe,
                            onRememberMeChange = { rememberMe = it },
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            onSubmit = { fetchAttendance() }
                        )
                    }
                    MainScreenState.DASHBOARD -> {
                        // Real UI renders immediately; data fills in when the response lands.
                        DashboardScreen(
                            data = attendanceData,
                            liveResponse = liveAttendanceResponse,
                            isRefreshing = isLoading,
                            lastFetchDurationMs = lastFetchDurationMs,
                            dataVersion = fetchSequence,
                            onFetchClick = { if (isSessionActive) fetchAttendance() },
                            onLogout = {
                                scope.launch { repository.logout() }
                                isSessionActive = false
                                liveAttendanceResponse = null
                                attendanceData = null
                                rollNumber = ""
                                password = ""
                                errorMessage = null
                            }
                        )
                    }
                }
            }
        }
    }
}

private enum class MainScreenState {
    SKELETON,
    LOGIN,
    DASHBOARD
}
