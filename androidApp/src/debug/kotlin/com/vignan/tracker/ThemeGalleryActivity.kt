package com.vignan.tracker

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Debug-only visual inspection harness for rendering every [ProfileStyle] and
 * screen live on an emulator/device with realistic sample data.
 * Never included in release builds (`src/debug` only).
 */
class ThemeGalleryActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        AppContextProvider.context = applicationContext
        AppContextProvider.activity = this
        setHostActivity(this)
        AppSettings.primeSystemDark(true)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val style = ProfileStyle.fromId(intent?.getStringExtra("style"))
        val theme = intent?.getStringExtra("theme") ?: "dark"
        val screen = intent?.getStringExtra("screen") ?: "home"
        val sampleAttendance = buildSampleAttendance()
        val sampleLive = buildSampleLiveResponse()

        setContent {
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(style, theme) {
                when (theme) {
                    "light" -> {
                        AppSettings.setThemeMode(ThemeMode.LIGHT)
                        AppSettings.setAmoledDark(false)
                    }
                    "amoled" -> {
                        AppSettings.setThemeMode(ThemeMode.DARK)
                        AppSettings.setAmoledDark(true)
                    }
                    else -> {
                        AppSettings.setThemeMode(ThemeMode.DARK)
                        AppSettings.setAmoledDark(false)
                    }
                }
                AppSettings.setProfileStyle(style)
                ready = true
            }
            if (ready) {
                TrackerTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(TrackerColors.PureBlack)
                    ) {
                        when (screen) {
                            "login" -> LoginScreen(
                                rollNumber = "23L31A05B2",
                                onRollNumberChange = {},
                                password = "••••••••••",
                                onPasswordChange = {},
                                isPasswordVisible = false,
                                onTogglePasswordVisibility = {},
                                rememberMe = true,
                                onRememberMeChange = {},
                                isLoading = false,
                                errorMessage = null,
                                onSubmit = {}
                            )
                            "settings" -> SettingsScreen(
                                onBack = {},
                                onLogout = {},
                                onTargetChanged = {},
                                profileData = profileHeroData(sampleLive),
                                modifier = Modifier.fillMaxSize()
                            )
                            "report" -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().background(TrackerColors.PureBlack).statusBarsPadding(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp, end = 16.dp, top = 14.dp,
                                        bottom = 86.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item {
                                        ReportScreen(
                                            onOpenSettings = {},
                                            previewReport = buildSampleReport()
                                        )
                                    }
                                }
                                ExpressiveFloatingPillNavBar(
                                    selectedTab = MainNavTab.ATTENDANCE,
                                    onTabSelected = {},
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                            "register" -> {
                                RegisterScreen(
                                    onOpenSettings = {},
                                    previewRegister = buildSampleRegister(),
                                    modifier = Modifier.fillMaxSize().statusBarsPadding()
                                )
                                ExpressiveFloatingPillNavBar(
                                    selectedTab = MainNavTab.REGISTER,
                                    onTabSelected = {},
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                            "timetable" -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().background(TrackerColors.PureBlack).statusBarsPadding(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp, end = 16.dp, top = 14.dp,
                                        bottom = 86.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item {
                                        TimetableScreen(
                                            liveResponse = sampleLive,
                                            onOpenSettings = {}
                                        )
                                    }
                                }
                                ExpressiveFloatingPillNavBar(
                                    selectedTab = MainNavTab.TIMETABLE,
                                    onTabSelected = {},
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                            "widgets" -> {
                                val density = resources.displayMetrics.density
                                val variant = when (theme) {
                                    "light" -> WidgetThemeVariant.LIGHT
                                    "amoled" -> WidgetThemeVariant.AMOLED
                                    else -> WidgetThemeVariant.DARK
                                }
                                val layoutMode = WidgetLayout.fromId(intent?.getStringExtra("layout"))
                                val statusMode = intent?.getStringExtra("status") ?: "safe"
                                val compactFlag = intent?.getBooleanExtra("compact", false) ?: false
                                val wDp = intent?.getIntExtra("w_dp", if (compactFlag) 240 else 336) ?: (if (compactFlag) 240 else 336)
                                val hDp = intent?.getIntExtra("h_dp", 152) ?: 152
                                val sampleWidgetData = buildSampleWidgetData(statusMode)
                                val bgColor = if (variant == WidgetThemeVariant.LIGHT) Color(0xFFDDE1E8) else Color(0xFF141210)
                                val labelColor = if (variant == WidgetThemeVariant.LIGHT) Color(0xFF1E222A) else Color(0xFFB4B0A8)
                                val singleLook = intent?.getStringExtra("only_style")
                                val looks = if (singleLook != null) listOf(ProfileStyle.fromId(singleLook)) else ProfileStyle.entries

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().background(bgColor).statusBarsPadding(),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    items(looks.size) { idx ->
                                        val look = looks[idx]
                                        val bmp = remember(look, variant, layoutMode, statusMode, wDp, hDp) {
                                            WidgetLookRenderer.renderWidget(
                                                context = this@ThemeGalleryActivity,
                                                look = look,
                                                theme = variant,
                                                layout = layoutMode,
                                                data = sampleWidgetData,
                                                widthDp = wDp,
                                                heightDp = hDp,
                                                density = density,
                                                maxDimensionPx = 960f,
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Text(
                                                text = "${look.id.uppercase()} · ${variant.name} · ${layoutMode.name} · ${wDp}x${hDp}",
                                                color = labelColor,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(bottom = 4.dp),
                                            )
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = look.id,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.width(wDp.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            "profile" -> {
                                ProfileScreen(
                                    liveResponse = sampleLive,
                                    isRefreshing = false,
                                    onRefresh = {},
                                    onOpenSettings = {},
                                    onPickStyle = {},
                                    modifier = Modifier.fillMaxSize()
                                )
                                ExpressiveFloatingPillNavBar(
                                    selectedTab = MainNavTab.PROFILE,
                                    onTabSelected = {},
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                            else -> DashboardScreen(
                                data = sampleAttendance,
                                liveResponse = sampleLive,
                                isRefreshing = false,
                                lastFetchDurationMs = 1480L,
                                dataVersion = 1,
                                onFetchClick = {},
                                onLogout = {}
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildSampleAttendance(): AttendanceResponse = AttendanceResponse(
    studentName = "NAVEEN KUMAR",
    rollNumber = "23L31A05B2",
    overallPercentage = 82.5,
    subjects = listOf(
        UiSubjectAttendance("DSA", "Data Structures", 68, 76, 89.47),
        UiSubjectAttendance("DBMS", "Database Systems", 56, 66, 84.85),
        UiSubjectAttendance("OS", "Operating Systems", 48, 68, 70.59),
        UiSubjectAttendance("CN", "Computer Networks", 58, 60, 96.67),
        UiSubjectAttendance("DM", "Discrete Math", 54, 72, 75.00),
        UiSubjectAttendance("ML", "Machine Learning Lab", 46, 58, 79.31),
    )
)

private fun buildSampleLiveResponse(): LiveAttendanceResponse {
    val isoNow = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date())
    val todayShort = SimpleDateFormat("dd/MM", Locale.US).format(Date())
    val subjects = listOf(
        SubjectAttendance("DSA - Data Structures", 76, 68, 89.47),
        SubjectAttendance("DBMS - Database Systems", 66, 56, 84.85),
        SubjectAttendance("OS - Operating Systems", 68, 48, 70.59),
        SubjectAttendance("CN - Computer Networks", 60, 58, 96.67),
        SubjectAttendance("DM - Discrete Math", 72, 54, 75.00),
        SubjectAttendance("ML LAB - Machine Learning", 58, 46, 79.31),
    )
    val dayPeriods = listOf(
        TimetablePeriod(1, "1", "DM - Discrete Math", "08:45-09:35"),
        TimetablePeriod(2, "2", "OS - Operating Systems", "09:35-10:25"),
        TimetablePeriod(3, "3", "DSA - Data Structures", "10:40-11:30"),
        TimetablePeriod(4, "4", "DBMS - Database Systems", "11:30-12:20"),
        TimetablePeriod(5, "5", "CN - Computer Networks", "13:10-14:00"),
        TimetablePeriod(6, "6", "ML LAB - Machine Learning", "14:00-15:40"),
    )
    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday").map {
        TimetableDay(it, dayPeriods)
    }
    return LiveAttendanceResponse(
        profile = ProfileInfo(
            name = "NAVEEN KUMAR",
            rollNo = "23L31A05B2",
            branch = "CSE",
            semester = "VI SEM",
            aggregate = Aggregate(held = 400, attended = 330, percentage = 82.5),
            subjects = subjects,
            personal = PersonalDetails(
                admissionNo = "23L3105B2",
                rollNo = "23L31A05B2",
                name = "NAVEEN KUMAR",
                course = "B.Tech",
                branch = "CSE",
                semester = "VI SEM",
                entranceType = "EAPCET",
                rank = "8412",
                seatType = "Convener",
                scholarship = "JVD Eligible",
            ),
            fees = FeeDetails(totalPayable = "85,000", totalPaid = "85,000", totalDue = "0"),
            performance = AcademicPerformance(cgpa = "8.74", credits = "112", backlogs = "No Backlogs"),
            status = ProfileStatus(backlogs = "0"),
        ),
        attendance = AttendanceSection(
            subjects = subjects,
            today = listOf(
                TodayAttendance(
                    date = todayShort,
                    badges = listOf(
                        Badge("DSA - Data Structures", "PP", 2, 0),
                        Badge("OS - Operating Systems", "A", 0, 1),
                        Badge("DBMS - Database Systems", "P", 1, 0),
                    )
                )
            ),
            timetable = days,
            faculty = listOf(
                FacultyAllocation("DSA", "Data Structures", "Dr. Ramesh"),
                FacultyAllocation("DBMS", "Database Systems", "Prof. Lakshmi"),
                FacultyAllocation("OS", "Operating Systems", "Prof. Kavitha"),
                FacultyAllocation("CN", "Computer Networks", "Dr. Anand"),
                FacultyAllocation("DM", "Discrete Math", "Dr. Srinivas"),
                FacultyAllocation("ML", "Machine Learning Lab", "Dr. Prakash"),
            )
        ),
        intelligence = Intelligence(
            targetPct = 75.0,
            safeSkips = SkipsInfo(
                periods = 40,
                days = 6,
                remainingPeriods = 3,
                projectedPercentage = 82.8,
                status = "Safe",
                classesNeededToRecover = 0,
            ),
            forecast7Days = listOf(
                ForecastDay("26 Nov", 336, 406, 82.76),
                ForecastDay("27 Nov", 342, 412, 83.01),
            )
        ),
        scrapedAt = isoNow
    )
}

private fun buildSampleReport(): AttendanceReportResponse = AttendanceReportResponse(
    student = ReportStudent("23L31A05B2", "NAVEEN KUMAR", "B.Tech", "CSE", "VI SEM"),
    subjects = listOf(
        ReportSubject("DSA - Data Structures", 76, 68, 89.47),
        ReportSubject("DBMS - Database Systems", 66, 56, 84.85),
        ReportSubject("OS - Operating Systems", 68, 48, 70.59),
        ReportSubject("CN - Computer Networks", 60, 58, 96.67),
        ReportSubject("DM - Discrete Math", 72, 54, 75.00),
        ReportSubject("ML LAB - Machine Learning", 58, 46, 79.31),
    ),
    aggregate = ReportAggregate(held = 400, attended = 330, percentage = 82.5),
    scrapedAt = "2026-12-31T16:30:00Z"
)

private fun buildSampleRegister(): AttendanceRegisterResponse = AttendanceRegisterResponse(
    datesTracked = listOf("31/12", "30/12", "29/12", "24/11", "21/10"),
    subjects = listOf(
        RegisterSubjectLog(
            subject = "DSA - Data Structures", held = 76, attended = 68, absent = 8, periods = 76,
            attendedHeld = "68/76", percentage = 89.47,
            log = listOf(
                RegisterDayLog("31/12", "PP", 2, 2, 0),
                RegisterDayLog("30/12", "P", 1, 1, 0),
                RegisterDayLog("29/12", "PA", 2, 1, 1),
                RegisterDayLog("24/11", "P", 1, 1, 0),
            )
        ),
        RegisterSubjectLog(
            subject = "OS - Operating Systems", held = 68, attended = 48, absent = 20, periods = 68,
            attendedHeld = "48/68", percentage = 70.59,
            log = listOf(
                RegisterDayLog("31/12", "A", 1, 0, 1),
                RegisterDayLog("30/12", "P", 1, 1, 0),
                RegisterDayLog("29/12", "AA", 2, 0, 2),
                RegisterDayLog("24/11", "P", 1, 1, 0),
            )
        ),
        RegisterSubjectLog(
            subject = "DBMS - Database Systems", held = 66, attended = 56, absent = 10, periods = 66,
            attendedHeld = "56/66", percentage = 84.85,
            log = listOf(
                RegisterDayLog("31/12", "P", 1, 1, 0),
                RegisterDayLog("30/12", "PP", 2, 2, 0),
                RegisterDayLog("29/12", "P", 1, 1, 0),
                RegisterDayLog("21/10", "P", 1, 1, 0),
            )
        ),
    ),
    latestDate = "31/12"
)

private fun buildSampleWidgetData(status: String): WidgetData {
    val now = System.currentTimeMillis()
    val (pct, att, held, skips, recover) = when (status) {
        "warn" -> listOf(75.4, 302, 400, 2, 0)
        "danger" -> listOf(70.6, 282, 400, 0, 71)
        else -> listOf(82.5, 330, 400, 40, 0)
    }
    return WidgetData(
        studentName = "NAVEEN KUMAR",
        rollNumber = "23L31A05B2",
        overallPercentage = pct as Double,
        attended = att as Int,
        conducted = held as Int,
        targetPct = 75.0,
        safeSkipPeriods = skips as Int,
        classesNeededToRecover = recover as Int,
        todayChips = listOf(
            WidgetTodayChip("DSA", present = 2, absent = 0),
            WidgetTodayChip("OS", present = 0, absent = 1),
            WidgetTodayChip("DBMS", present = 1, absent = 0),
        ),
        fetchedAt = now,
    )
}
