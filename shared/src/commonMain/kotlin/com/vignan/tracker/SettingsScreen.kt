package com.vignan.tracker

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import viit_tracker.shared.generated.resources.Res
import viit_tracker.shared.generated.resources.developer_avatar

/** Shared minimum height for rows with one title and one supporting line. */
private val SETTINGS_ROW_MIN_HEIGHT = 68.dp

private const val VIIT_TRACKER_REPOSITORY_URL =
    "https://github.com/naveenxd/viit-tracker"
private const val DEVELOPER_PORTFOLIO_URL = "https://nxd.devh.in"
private const val DEVELOPER_GITHUB_URL = "https://github.com/naveenxd"

/**
 * Full-screen settings page, reachable from the gear in every tab's header.
 *
 * Rendered in place by [DashboardScreen] rather than pushed onto a navigation
 * stack — the app has none — so closing is an explicit "×"/system-back rather
 * than a route pop. The bottom nav is hidden while it is open.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onTargetChanged: () -> Unit = {},
    profileData: ProfileHeroData? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var showStyleSheet by remember { mutableStateOf(false) }
    var showIconSheet by remember { mutableStateOf(false) }
    var currentIcon by remember { mutableStateOf(AppIcon.fromId(currentAppIconId())) }
    var showDeveloperSheet by remember { mutableStateOf(false) }
    val heroData = profileData ?: SampleProfileHeroData
    var showSignOutConfirm by remember { mutableStateOf(false) }
    val use24Hour = AppSettings.use24HourClock
    val sundayClasses = AppSettings.sundayClassesEnabled
    val targetPct = AppSettings.targetPct
    val periodCountMode = AppSettings.periodCountMode
    val customPeriodCount = AppSettings.customPeriodCount
    val registerPinned = AppSettings.registerTotalsPinned
    val version = remember { getPlatform().appVersion }
    val uriHandler = LocalUriHandler.current

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrackerColors.PureBlack)
            .appBackdrop()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val look = LocalAppLook.current
            val fonts = rememberLookFonts(look)
            val isPoster = look == ProfileStyle.POSTER
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPoster) "SETTINGS" else "Settings",
                    color = TrackerColors.TextPrimary,
                    fontSize = if (isPoster) 38.sp else 30.sp,
                    lineHeight = if (isPoster) 38.sp else 32.sp,
                    fontWeight = if (look == ProfileStyle.CLASSIC) FontWeight.Black else fonts.displayWeight,
                    fontFamily = if (look == ProfileStyle.CLASSIC) FontFamily.SansSerif else fonts.display,
                    letterSpacing = if (isPoster) 0.6.sp else (-0.8).sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isPoster) "TUNE THE APP TO YOUR ROUTINE" else "Tune the app to your routine",
                    color = TrackerColors.TextMuted,
                    fontSize = if (isPoster) 10.sp else 12.sp,
                    fontFamily = if (isPoster || look == ProfileStyle.WALLET) FontFamily.Monospace else fonts.body
                )
            }

            Spacer(modifier = Modifier.width(16.dp))
            HeaderIconButton(
                onClick = onBack,
                contentDescription = "Close settings"
            ) { CloseGlyph() }
        }

        Spacer(modifier = Modifier.height(28.dp))

        SettingsSection(title = "Appearance") {
            ThemeField(
                value = AppSettings.themeMode,
                onSelect = { mode -> scope.launch { AppSettings.setThemeMode(mode) } }
            )

            AnimatedVisibility(
                visible = AppSettings.isDarkNow,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            ) {
                Column {
                    SettingsDivider()
                    SettingsToggleRow(
                        label = "AMOLED dark",
                        detail = "Use a pure black background in dark mode",
                        checked = AppSettings.amoledDark,
                        onCheckedChange = { enabled ->
                            scope.launch { AppSettings.setAmoledDark(enabled) }
                        }
                    )
                }
            }

            SettingsDivider()
            SettingsNavigationRow(
                label = "App style",
                detail = AppSettings.profileStyle.tagline,
                value = AppSettings.profileStyle.label,
                onClick = { showStyleSheet = true }
            )

            SettingsDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SETTINGS_ROW_MIN_HEIGHT)
                    .pressClickable { showIconSheet = true }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App icon",
                        color = TrackerColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.SansSerif
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = currentIcon.label,
                        color = TrackerColors.TextMuted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(12.dp))
                Image(
                    painter = painterResource(currentIcon.previewRes),
                    contentDescription = currentIcon.label,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(9.dp)),
                    contentScale = ContentScale.Crop
                )
            }

            SettingsDivider()
            SettingsToggleRow(
                label = "24-hour time",
                detail = if (use24Hour) "08:45–09:35" else "8.45–9.35",
                checked = use24Hour,
                onCheckedChange = { enabled ->
                    scope.launch { AppSettings.setUse24HourClock(enabled) }
                }
            )

            SettingsDivider()
            SettingsToggleRow(
                label = "Interface motion",
                detail = if (AppSettings.motionEnabled) "Transitions and press feedback"
                else "Instant changes without animation",
                checked = AppSettings.motionEnabled,
                onCheckedChange = { enabled ->
                    scope.launch { AppSettings.setMotionEnabled(enabled) }
                }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsSection(title = "Attendance") {
            SettingsToggleRow(
                label = "Working Sundays",
                detail = if (sundayClasses) "Period picker works on Sundays · projection stays off"
                else "Sunday period picker stays locked",
                checked = sundayClasses,
                onCheckedChange = { enabled ->
                    scope.launch { AppSettings.setSundayClassesEnabled(enabled) }
                }
            )

            SettingsDivider()

            PeriodCountRow(
                mode = periodCountMode,
                customCount = customPeriodCount,
                onModeSelect = { mode ->
                    scope.launch { AppSettings.setPeriodCountMode(mode) }
                },
                onCustomCountChange = { count ->
                    scope.launch { AppSettings.setCustomPeriodCount(count) }
                }
            )

            SettingsDivider()

            TargetAttendanceRow(
                targetPct = targetPct,
                onSelect = { percentage ->
                    if (percentage == targetPct) return@TargetAttendanceRow
                    scope.launch {
                        AppSettings.setTargetPct(percentage)
                        // The portal computes safe-skip counts server-side, so
                        // refresh once with the new target instead of leaving
                        // the dashboard on the old numbers.
                        onTargetChanged()
                    }
                }
            )

            SettingsDivider()
            SettingsToggleRow(
                label = "Pin register totals",
                detail = if (registerPinned) "ATT/HELD and % stay visible"
                else "ATT/HELD and % follow the date columns",
                checked = registerPinned,
                onCheckedChange = { enabled ->
                    scope.launch { AppSettings.setRegisterTotalsPinned(enabled) }
                }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsSection(title = "Alerts & widgets") {
            SettingsToggleRow(
                label = "Attendance alerts",
                detail = "Tell me when my attendance drops below target",
                checked = AppSettings.attendanceAlertsEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) requestNotificationPermission()
                    scope.launch { AppSettings.setAttendanceAlertsEnabled(enabled) }
                }
            )
            SettingsDivider()
            SettingsToggleRow(
                label = "Morning digest",
                detail = "Today's timetable and attendance at 8:00 am",
                checked = AppSettings.morningDigestEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) requestNotificationPermission()
                    scope.launch { AppSettings.setMorningDigestEnabled(enabled) }
                }
            )
            if (AppDistribution.label == "APK") {
                SettingsDivider()
                SettingsToggleRow(
                    label = "Update notices",
                    detail = "Get notified when a new GitHub APK is ready",
                    checked = AppSettings.updateNotificationsEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) requestNotificationPermission()
                        scope.launch { AppSettings.setUpdateNotificationsEnabled(enabled) }
                    }
                )
            }

            SettingsDivider()
            WidgetLayoutRow(
                selected = AppSettings.widgetLayout,
                onSelect = { layout ->
                    scope.launch {
                        AppSettings.setWidgetLayout(layout)
                        refreshWidgets()
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsSection(title = "Privacy & security") {
            SettingsToggleRow(
                label = "Profile fingerprint lock",
                detail = when {
                    biometricAvailable() -> "Ask before opening Profile"
                    AppSettings.biometricLockEnabled -> "Fingerprint removed — lock stays closed until re-enabled"
                    else -> "No fingerprint set up on this device"
                },
                checked = AppSettings.biometricLockEnabled,
                onCheckedChange = { enabled ->
                    scope.launch { AppSettings.setBiometricLockEnabled(enabled) }
                },
                enabled = biometricAvailable() || AppSettings.biometricLockEnabled
            )
            SettingsDivider()
            SettingsToggleRow(
                label = "Send crash reports",
                detail = "No roll number or password is sent",
                checked = AppSettings.crashReportsEnabled,
                onCheckedChange = { enabled ->
                    scope.launch { AppSettings.setCrashReportsEnabled(enabled) }
                }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsSection(title = "About") {
            SettingsNavigationRow(
                label = "About the developer",
                detail = "Naveen.xD · Full-stack developer",
                onClick = { showDeveloperSheet = true }
            )
            SettingsDivider()
            SettingsLinkRow(
                label = "Source code",
                detail = "Explore the project or leave a GitHub star",
                onClick = { uriHandler.openUri(VIIT_TRACKER_REPOSITORY_URL) }
            )
            SettingsDivider()
            SettingsInfoRow(
                label = "App version",
                value = "$version · ${AppDistribution.label}"
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsSignOutButton(onClick = { showSignOutConfirm = true })

        Spacer(modifier = Modifier.height(32.dp))
    }

    ProfileStyleSheet(
        visible = showStyleSheet,
        data = heroData,
        selected = AppSettings.profileStyle,
        onSelect = { style -> scope.launch { AppSettings.setProfileStyle(style) } },
        onDismiss = { showStyleSheet = false }
    )

    AppIconPickerSheet(
        visible = showIconSheet,
        selected = currentIcon,
        onSelect = { icon ->
            if (applyAppIcon(icon.id)) {
                currentIcon = icon
            }
        },
        onDismiss = { showIconSheet = false }
    )

    if (showDeveloperSheet) {
        DeveloperAboutSheet(onDismiss = { showDeveloperSheet = false })
    }
    }

    if (showSignOutConfirm) {
        SignOutConfirmDialog(
            onDismiss = { showSignOutConfirm = false },
            onConfirm = {
                showSignOutConfirm = false
                onLogout()
            }
        )
    }
}

// ---------------------------------------------------------------- building blocks

/**
 * "Theme" row: the current look named on the right, tapping opens the same
 * picker window the attendance month field uses. The row deliberately carries
 * no box of its own — the section card already draws the outline, and a second
 * one inside it read as a nested frame — so only the expanded state tints it.
 */
@Composable
private fun ThemeField(
    value: ThemeMode,
    onSelect: (ThemeMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val caretRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "themeCaretRotation"
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val menuWidth = maxWidth

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SETTINGS_ROW_MIN_HEIGHT)
                .background(
                    if (expanded) TrackerColors.SurfaceElevated else Color.Transparent
                )
                .pressClickable(pressedScale = 0.99f) { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsRowText(
                label = "Theme",
                detail = when (value) {
                    ThemeMode.LIGHT -> "Light colors across the app"
                    ThemeMode.DARK -> "Dark colors across the app"
                    ThemeMode.SYSTEM -> "Match your device appearance"
                },
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = value.label,
                color = TrackerColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        if (expanded) TrackerColors.SurfaceInput else Color.Transparent
                    )
                    .graphicsLayer { rotationZ = caretRotation },
                contentAlignment = Alignment.Center
            ) {
                CaretDown(
                    tint = if (expanded) TrackerColors.TextSecondary
                    else TrackerColors.TextMuted
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = TrackerColors.SurfaceElevated,
            shape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius),
            border = BorderStroke(1.dp, TrackerColors.HairlineBorderLight),
            offset = DpOffset(0.dp, 0.dp),
            modifier = Modifier.width(menuWidth)
        ) {
            Column(modifier = Modifier.heightIn(max = 300.dp)) {
                ThemeMenuEntry(
                    label = ThemeMode.LIGHT.label,
                    isSelected = value == ThemeMode.LIGHT,
                    onClick = { onSelect(ThemeMode.LIGHT); expanded = false }
                )
                ThemeMenuEntry(
                    label = ThemeMode.DARK.label,
                    isSelected = value == ThemeMode.DARK,
                    onClick = { onSelect(ThemeMode.DARK); expanded = false }
                )

                ThemeMenuEntry(
                    label = ThemeMode.SYSTEM.label,
                    detail = "Follows the device · currently " +
                        (if (AppSettings.systemDark) "Dark" else "Light"),
                    isSelected = value == ThemeMode.SYSTEM,
                    onClick = { onSelect(ThemeMode.SYSTEM); expanded = false }
                )
            }
        }
    }
}

/** One line in the theme picker window, styled like the month picker's. */
@Composable
private fun ThemeMenuEntry(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    detail: String? = null,
    modifier: Modifier = Modifier
) {
    DropdownMenuItem(
        modifier = modifier,
        text = {
            Column {
                Text(
                    text = label,
                    color = if (isSelected) TrackerColors.PrimaryWhite
                    else TrackerColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (detail != null) {
                    Text(
                        text = detail,
                        color = TrackerColors.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.SansSerif,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        onClick = onClick
    )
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
            style = Stroke(width = w * 0.18f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    val look = LocalAppLook.current
    Column(modifier = Modifier.fillMaxWidth()) {
        LookCardTitle(
            text = title,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            look = look
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .lookCard(tier = LookSurfaceTier.STANDARD, look = look)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(TrackerColors.HairlineBorder)
    )
}

@Composable
private fun SettingsRowText(
    label: String,
    detail: String,
    modifier: Modifier = Modifier,
    labelColor: Color = TrackerColors.TextPrimary
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif,
            lineHeight = 20.sp
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = detail,
            color = TrackerColors.TextMuted,
            fontSize = 12.sp,
            fontFamily = FontFamily.SansSerif,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SETTINGS_ROW_MIN_HEIGHT)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsRowText(
            label = label,
            detail = detail,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(16.dp))

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = trackerSwitchColors()
        )
    }
}

/** The app's switch styling: ink track when on, hairline outline when off. */
@Composable
private fun trackerSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = TrackerColors.PureBlack,
    checkedTrackColor = TrackerColors.PrimaryWhite,
    checkedBorderColor = TrackerColors.PrimaryWhite,
    uncheckedThumbColor = TrackerColors.TextMuted,
    uncheckedTrackColor = TrackerColors.SurfaceElevated,
    uncheckedBorderColor = TrackerColors.HairlineBorderLight
)

/** One quiet, shared selector treatment for every multi-choice setting. */
@Composable
private fun SettingsSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val radius = lookSpecOf(LocalAppLook.current).insetRadius
    val shape = RoundedCornerShape(radius)
    val selectedShape = RoundedCornerShape((radius - 4.dp).coerceAtLeast(2.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(TrackerColors.SurfaceInput)
            .border(1.dp, TrackerColors.HairlineBorderLight, shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(selectedShape)
                    .background(
                        if (selected) TrackerColors.PrimaryWhite else Color.Transparent
                    )
                    .pressClickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option,
                    color = if (selected) TrackerColors.PureBlack
                    else TrackerColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Period source plus a compact stepper for the manual daily-count override. */
@Composable
private fun PeriodCountRow(
    mode: PeriodCountMode,
    customCount: Int,
    onModeSelect: (PeriodCountMode) -> Unit,
    onCustomCountChange: (Int) -> Unit
) {
    val normalizedCustom = normalizeCustomPeriodCount(customCount)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SettingsRowText(
            label = "Periods count",
            detail = if (mode == PeriodCountMode.TIMETABLE) {
                "Actual slots each day · missing days stay off"
            } else {
                "$normalizedCustom periods on every working day"
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        SettingsSegmentedControl(
            options = PeriodCountMode.entries.map { it.label },
            selectedIndex = PeriodCountMode.entries.indexOf(mode),
            onSelect = { index -> onModeSelect(PeriodCountMode.entries[index]) }
        )

        AnimatedVisibility(
            visible = mode == PeriodCountMode.CUSTOM,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Custom periods per day",
                    color = TrackerColors.TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PeriodCountStepButton(
                        glyph = "−",
                        enabled = normalizedCustom > MIN_CUSTOM_PERIOD_COUNT,
                        onClick = { onCustomCountChange(normalizedCustom - 1) }
                    )
                    Text(
                        text = normalizedCustom.toString(),
                        color = TrackerColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    PeriodCountStepButton(
                        glyph = "+",
                        enabled = normalizedCustom < MAX_CUSTOM_PERIOD_COUNT,
                        onClick = { onCustomCountChange(normalizedCustom + 1) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodCountStepButton(
    glyph: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius)
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(32.dp)
            .clip(shape)
            .background(TrackerColors.SurfaceElevated)
            .border(1.dp, TrackerColors.HairlineBorderLight, shape)
            .alpha(if (enabled) 1f else 0.35f)
            .then(if (enabled) Modifier.pressClickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = glyph,
            color = TrackerColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Target picker. Changing it changes every verdict (SAFE starts five points
 * above the target), so keep the range visible instead of hiding it behind a
 * dropdown.
 */
@Composable
private fun TargetAttendanceRow(
    targetPct: Double,
    onSelect: (Double) -> Unit
) {
    val target = normalizeTargetPct(targetPct)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SettingsRowText(
            label = "Target attendance",
            detail = "SAFE from ${(target + 5).toInt()}% · BORDER at ${target.toInt()}%"
        )

        Spacer(modifier = Modifier.height(12.dp))

        SettingsSegmentedControl(
            options = TARGET_PCT_OPTIONS.map { "${it.toInt()}%" },
            selectedIndex = TARGET_PCT_OPTIONS.indexOf(target),
            onSelect = { index -> onSelect(TARGET_PCT_OPTIONS[index]) }
        )
    }
}

/** Widget detail preset: a row plus three compact choices. */
@Composable
private fun WidgetLayoutRow(selected: WidgetLayout, onSelect: (WidgetLayout) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SettingsRowText(
            label = "Widget layout",
            detail = selected.detail
        )

        Spacer(modifier = Modifier.height(12.dp))

        SettingsSegmentedControl(
            options = WidgetLayout.entries.map { it.label },
            selectedIndex = WidgetLayout.entries.indexOf(selected),
            onSelect = { index -> onSelect(WidgetLayout.entries[index]) }
        )
    }
}

@Composable
private fun SettingsLinkRow(
    label: String,
    detail: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SETTINGS_ROW_MIN_HEIGHT)
            .pressClickable(pressedScale = 0.99f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsRowText(
            label = label,
            detail = detail,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = "↗",
            color = TrackerColors.TextSecondary,
            fontSize = 17.sp,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SETTINGS_ROW_MIN_HEIGHT)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = TrackerColors.TextSecondary,
            fontSize = 14.sp,
            fontFamily = FontFamily.SansSerif
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            color = TrackerColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    label: String,
    detail: String,
    value: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SETTINGS_ROW_MIN_HEIGHT)
            .pressClickable(pressedScale = 0.99f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsRowText(
            label = label,
            detail = detail,
            modifier = Modifier.weight(1f)
        )

        Spacer(modifier = Modifier.width(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            value?.let {
                Text(
                    text = it,
                    color = TrackerColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "›",
                color = TrackerColors.TextSubtle,
                fontSize = 20.sp,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

@Composable
private fun SettingsSignOutButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(TrackerColors.DangerRoseSubtle)
            .border(1.dp, TrackerColors.DangerRose.copy(alpha = 0.35f), CircleShape)
            .pressClickable(pressedScale = 0.99f, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SignOutGlyph()
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Sign out",
            color = TrackerColors.DangerRose,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
private fun DeveloperAboutSheet(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val buttonShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius)

    TrackerSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
        ) {
            Text(
                text = "THE DEVELOPER",
                color = TrackerColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(Res.drawable.developer_avatar),
                    // The adjacent name already identifies the developer.
                    contentDescription = null,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape),
                    contentScale = ContentScale.Crop
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Naveen.xD",
                        color = TrackerColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = (-0.6).sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Full-stack developer",
                        color = TrackerColors.TextMuted,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Designed and built VIIT Tracker as an open-source attendance companion for VIIT students.",
                color = TrackerColors.TextSecondary,
                fontSize = 13.sp,
                fontFamily = FontFamily.SansSerif,
                lineHeight = 21.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.STANDARD)
            ) {
                SettingsLinkRow(
                    label = "Portfolio",
                    detail = "nxd.devh.in",
                    onClick = {
                        uriHandler.openUri(DEVELOPER_PORTFOLIO_URL)
                        onDismiss()
                    }
                )
                SettingsDivider()
                SettingsLinkRow(
                    label = "GitHub",
                    detail = "@naveenxd",
                    onClick = {
                        uriHandler.openUri(DEVELOPER_GITHUB_URL)
                        onDismiss()
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(buttonShape)
                    .background(TrackerColors.PrimaryWhite)
                    .pressClickable(pressedScale = 0.99f) {
                        uriHandler.openUri(VIIT_TRACKER_REPOSITORY_URL)
                        onDismiss()
                    }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Star VIIT Tracker on GitHub",
                    color = TrackerColors.PureBlack,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "↗",
                    color = TrackerColors.PureBlack,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "KOTLIN · COMPOSE MULTIPLATFORM",
                color = TrackerColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.7.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
