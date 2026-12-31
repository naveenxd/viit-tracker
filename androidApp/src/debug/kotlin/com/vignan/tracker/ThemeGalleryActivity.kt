package com.vignan.tracker

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
                            "profile" -> ProfileScreen(
                                liveResponse = sampleLive,
                                isRefreshing = false,
                                onRefresh = {},
                                onOpenSettings = {},
                                onPickStyle = {},
                                modifier = Modifier.fillMaxSize()
                            )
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
