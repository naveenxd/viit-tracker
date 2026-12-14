package com.vignan.tracker

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun AttendanceScreen() {
    val viewModel: AttendanceViewModel = viewModel()
    val state by viewModel.uiState.collectAsState()
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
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
                        .lookCard(tier = LookSurfaceTier.STANDARD)
                        .border(
                            1.dp,
                            TrackerColors.DangerRose.copy(alpha = 0.5f),
                            RoundedCornerShape(lookSpecOf(LocalAppLook.current).cardRadius)
                        )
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
                state.isInitializing -> MainScreenState.SKELETON
                !state.isSessionActive -> MainScreenState.LOGIN
                // First snapshot after launch, with no cached copy to show.
                state.attendanceData == null && state.isLoading -> MainScreenState.SKELETON
                else -> MainScreenState.DASHBOARD
            }

            Crossfade(
                targetState = screenState,
                animationSpec = motionTween(Motion.Slow),
                label = "mainScreenTransition"
            ) { current ->
                when (current) {
                    MainScreenState.SKELETON -> DashboardSkeleton()
                    MainScreenState.LOGIN -> LoginScreen(
                        rollNumber = state.rollNumber,
                        onRollNumberChange = viewModel::onRollNumberChange,
                        password = state.password,
                        onPasswordChange = viewModel::onPasswordChange,
                        isPasswordVisible = isPasswordVisible,
                        onTogglePasswordVisibility = { isPasswordVisible = !isPasswordVisible },
                        rememberMe = state.rememberMe,
                        onRememberMeChange = viewModel::onRememberMeChange,
                        isLoading = state.isLoading,
                        errorMessage = state.errorMessage,
                        onSubmit = viewModel::fetchAttendance
                    )
                    MainScreenState.DASHBOARD -> DashboardScreen(
                        data = state.attendanceData,
                        liveResponse = state.liveResponse,
                        isRefreshing = state.isLoading,
                        lastFetchDurationMs = state.lastFetchDurationMs,
                        dataVersion = state.fetchSequence,
                        onFetchClick = { if (state.isSessionActive) viewModel.fetchAttendance() },
                        onLogout = viewModel::logout
                    )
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
