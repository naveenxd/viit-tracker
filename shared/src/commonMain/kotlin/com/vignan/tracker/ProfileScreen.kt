package com.vignan.tracker

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ProfileSection(val label: String) {
    ACADEMIC_BIO("ABOUT"),
    MARKS("MARKS"),
    FEES_RECORD("RECORDS")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(
    liveResponse: LiveAttendanceResponse?,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onLogout: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onPickStyle: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var isCopied by remember { mutableStateOf(false) }
    var activeSection by remember { mutableStateOf(ProfileSection.ACADEMIC_BIO) }
    val scope = rememberCoroutineScope()

    if (!AppSettings.lookAnnouncementShown) {
        NewLooksSheet(
            onExplore = {
                scope.launch { AppSettings.markLookAnnouncementShown() }
                onPickStyle()
            },
            onDismiss = {
                scope.launch { AppSettings.markLookAnnouncementShown() }
            }
        )
    }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(1800)
            isCopied = false
        }
    }

    val profile = liveResponse?.profile
    val personal = profile?.personal
    val parents = profile?.parents
    val education = profile?.education?.filter {
        // Only display qualifications that have genuine recorded data
        it.qualification.isNotBlank() && (it.htNo.isNotBlank() || it.institute.isNotBlank() || it.obtainedMarks.isNotBlank())
    } ?: emptyList()
    val fees = profile?.fees
    val status = profile?.status
    val performance = profile?.performance

    // Trigger an auto-refresh if the user navigates here with only stale/partial cached data
    LaunchedEffect(personal) {
        if (personal == null && !isRefreshing) {
            onRefresh()
        }
    }

    val name = personal?.name?.takeIf { it.isNotBlank() } ?: profile?.name ?: "STUDENT"
    val rollNo = personal?.rollNo?.takeIf { it.isNotBlank() } ?: profile?.rollNo ?: "—"
    val admissionNo = personal?.admissionNo?.takeIf { it.isNotBlank() }
    val branch = personal?.branch?.takeIf { it.isNotBlank() } ?: profile?.branch ?: "—"
    val semester = personal?.semester?.takeIf { it.isNotBlank() } ?: profile?.semester ?: "—"
    val course = personal?.course?.takeIf { it.isNotBlank() } ?: "B.Tech"

    val agg = profile?.aggregate
    val held = agg?.held ?: 0
    val attended = agg?.attended ?: 0
    val pct = agg?.percentage ?: 0.0

    val initials = remember(name) {
        val parts = name.split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercase()}${parts[1].first().uppercase()}"
            parts.isNotEmpty() && parts[0].length >= 2 -> parts[0].take(2).uppercase()
            parts.isNotEmpty() -> parts[0].take(1).uppercase()
            else -> "ST"
        }
    }

    val pageStyle = AppSettings.profileStyle
    val listState = rememberLazyListState()
    // The tabs need an opaque band only while pinned; otherwise the backdrop shows through.
    val tabsStuck by remember {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "tabs" }?.let { it.offset <= 0 } == true
        }
    }

    CompositionLocalProvider(LocalProfileStyle provides pageStyle) {
    LazyColumn(
        state = listState,
        // Backdrop first, so it reaches under the status bar.
        modifier = modifier.fillMaxSize().appBackdrop(pageStyle).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp,
            bottom = 86.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ScreenHeader(
                eyebrow = "PROFILE",
                title = "Student profile",
                // The card below owns the identity (name, roll, branch); the header
                // carries the one thing it can't — how fresh this snapshot is.
                subtitle = liveResponse?.scrapedAt
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "Last synced ${formatFetchedAt(it)}" }
                    ?: "Awaiting first sync",
                onSettingsClick = onOpenSettings
            )
        }

        item {
            // ================= HERO: Sleek Student Identity Card =================
            // Lifted one step off the page surface (SurfaceCard + lighter hairline)
            // with the key metrics set into their own inset strip, so the card reads
            // as the page's anchor instead of another flat panel.
            val attendanceAccent = attendanceStatusColor(hasData = held > 0, overallPercentage = pct)
            val heroStyle = pageStyle
            val heroData = remember(liveResponse) { profileHeroData(liveResponse) }

            Box(Modifier.onHeroLongPress(onPickStyle)) {
            if (heroData != null) {
                ProfileHero(style = heroStyle, data = heroData)
            } else Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(TrackerColors.SurfaceCard)
                    .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            // Top Identity Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Monogram, ringed in the attendance verdict colour
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.SurfaceElevated)
                        .border(1.5.dp, attendanceAccent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        color = TrackerColors.PrimaryWhite,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.5.sp
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        color = TrackerColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = rollNo,
                            color = TrackerColors.TextSecondary,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        // Copy roll no — icon-only button
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (rollNo.isNotBlank() && rollNo != "—") {
                                        clipboardManager.setText(AnnotatedString(rollNo))
                                        isCopied = true
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            CopyIcon(
                                copied = isCopied,
                                tint = if (isCopied) TrackerColors.SafeEmerald else TrackerColors.TextMuted
                            )
                        }

                        if (!admissionNo.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ADM $admissionNo",
                                color = TrackerColors.TextSubtle,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // Course & Branch Tagline
            Text(
                text = "$course  •  $branch",
                color = TrackerColors.TextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Badges Row — wraps whole tags onto a new line instead of squeezing
            // a long one (e.g. "Convenor (RTF)") into a broken multi-line box.
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (semester.isNotBlank() && semester != "—") {
                    StatusTag(text = semester, color = TrackerColors.PrimaryAccent)
                }

                val rank = personal?.rank?.takeIf { it.isNotBlank() }
                val entrance = personal?.entranceType?.takeIf { it.isNotBlank() } ?: "ENTRANCE"
                if (rank != null) {
                    StatusTag(text = "$entrance #$rank", color = TrackerColors.SafeEmerald)
                }

                val seatType = personal?.seatType?.takeIf { it.isNotBlank() }
                if (seatType != null) {
                    StatusTag(text = seatType, color = TrackerColors.TextMuted)
                }
            }

            // Quick Metric Strip — inset panel, so the three stats read as a
            // single grouped block instead of three loose columns.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TrackerColors.SurfaceElevated)
                    .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(12.dp))
                    .padding(vertical = 13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeroMetricTile(
                        label = "ATTENDANCE",
                        value = if (held > 0) "${formatPercentage(pct)}" else "—",
                        subtext = if (held > 0) "$attended/$held classes" else "Register active",
                        accentColor = attendanceAccent,
                        modifier = Modifier.weight(1f)
                    )

                    MetricDivider()

                    val backlogText = performance?.backlogs?.takeIf { it.isNotBlank() }
                        ?: status?.backlogs
                    val backlogCount = when {
                        backlogText.isNullOrBlank() -> "0"
                        backlogText.contains("no backlogs", ignoreCase = true) -> "0"
                        else -> backlogText
                    }

                    HeroMetricTile(
                        label = "BACKLOGS",
                        value = backlogCount,
                        subtext = if (backlogCount == "0") "Clear record" else "Pending",
                        accentColor = if (backlogCount == "0") TrackerColors.SafeEmerald else TrackerColors.DangerRose,
                        modifier = Modifier.weight(1f)
                    )

                    MetricDivider()

                    val cgpa = meaningfulValue(performance?.cgpa)
                    val credits = meaningfulValue(performance?.credits)

                    if (cgpa != null) {
                        HeroMetricTile(
                            label = "CGPA",
                            value = cgpa,
                            subtext = credits?.let { "$it credits" } ?: "Credits not reported",
                            accentColor = TrackerColors.PrimaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        // When the ERP has no CGPA yet, keep the third slot useful
                        // instead of printing a dead "NA".
                        val dueText = fees?.totalDue?.takeIf { it.isNotBlank() } ?: "00.00"
                        val isDue = isAmountDue(dueText)

                        HeroMetricTile(
                            label = "FEE DUES",
                            value = if (isDue) "₹$dueText" else "₹0",
                            subtext = if (isDue) "Pending" else "Settled",
                            accentColor = if (isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
            }
        }

        stickyHeader(key = "tabs") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (tabsStuck) TrackerColors.PureBlack else Color.Transparent)
                    .padding(vertical = 2.dp)
            ) {
                ProfileTabs(active = activeSection, onSelect = { activeSection = it })
            }
        }

        item {
            // ================= TAB CONTENT =================
            AnimatedContent(
                targetState = activeSection,
                transitionSpec = {
                    horizontalSwap(
                        forward = targetState.ordinal > initialState.ordinal,
                        fraction = 0.05f
                    )
                },
                label = "profileSection"
            ) { section ->
                when (section) {
                    ProfileSection.ACADEMIC_BIO -> {
                        AcademicAndBioSection(
                            personal = personal,
                            parents = parents,
                            performance = performance,
                            education = education,
                            isLoading = isRefreshing && personal == null
                        )
                    }

                    ProfileSection.MARKS -> {
                        val marks = profile?.marks
                        if (marks == null || (marks.semesters.isEmpty() && marks.attendance.isEmpty())) {
                            ProfileCard(title = "MARKS") {
                                Text(
                                    if (isRefreshing) "Syncing…" else "No marks found. Sync from ERP in Records.",
                                    color = TrackerColors.TextMuted, fontSize = 12.sp
                                )
                            }
                        } else ProfileMarks(marks)
                    }

                    ProfileSection.FEES_RECORD -> {
                        FeesAndConductSection(
                            fees = fees,
                            status = status,
                            counselingLog = profile?.counselingLog.orEmpty(),
                            scrapedAt = liveResponse?.scrapedAt,
                            isRefreshing = isRefreshing,
                            onRefresh = onRefresh,
                            onLogout = onLogout
                        )
                    }
                }
            }
        }
    }
    }
}

// ============================================================================
// 1. ACADEMIC & BIO TAB CONTENT
// ============================================================================

@Composable
private fun AcademicAndBioSection(
    personal: PersonalDetails?,
    parents: ParentDetails?,
    performance: AcademicPerformance?,
    education: List<EducationRecord>,
    isLoading: Boolean
) {
    if (isLoading) {
        LoadingPlaceholderCard(message = "Synchronizing student ERP records...")
        return
    }

    val cgpa = meaningfulValue(performance?.cgpa)
    val credits = meaningfulValue(performance?.credits)
    val achievements = meaningfulNote(performance?.achievements)
    val paperPresentations = meaningfulNote(performance?.paperPresentations)
    val hasPerformance = listOf(cgpa, credits, achievements, paperPresentations)
        .any { it != null }

    val hasEnrollment = listOf(
        personal?.seatType,
        personal?.categoryCaste,
        personal?.entranceType,
        personal?.rank,
        personal?.joiningDate,
        personal?.scholarship,
        personal?.lastStudied
    ).any { !it.isNullOrBlank() }

    val correspondence = parents?.correspondenceAddress
        ?.trim()
        ?.takeIf { it.isNotBlank() }
    val permanent = parents?.permanentAddress
        ?.trim()
        ?.takeIf { it.isNotBlank() }

    val blocks = listOfNotNull(
        // The ERP exposes CGPA, credits and achievements separately from the
        // attendance aggregate.
        if (hasPerformance) {
            ProfileBlock(
                "ACADEMIC PERFORMANCE",
                listOfNotNull(
                    field("CGPA", cgpa),
                    field("Credits Earned", credits),
                    field("Backlogs", cleanStatus(performance?.backlogs, "")),
                    field("Achievements", achievements, wide = true),
                    field("Paper Presentations", paperPresentations, wide = true)
                )
            )
        } else null,
        // Admission number, roll number, programme and semester already live in
        // the identity card, so they are not repeated here.
        ProfileBlock(
            "ENROLLMENT DETAILS",
            listOfNotNull(
                field("Seat Category", personal?.seatType),
                field("Caste / Reservation", distinctCsv(personal?.categoryCaste)),
                field(
                    "Entrance Exam & Rank",
                    listOfNotNull(personal?.entranceType, personal?.rank?.let { "#$it" }).joinToString("  ·  ")
                ),
                field("Date of Admission", personal?.joiningDate),
                field("Scholarship Availed", personal?.scholarship),
                field("Last Studied", personal?.lastStudied)
            )
        ),
        ProfileBlock(
            "PERSONAL DETAILS",
            listOfNotNull(
                field("Full Name", personal?.name),
                field("Gender", personal?.gender),
                field("Date of Birth", personal?.dob),
                field("Nationality", personal?.nationality),
                field("Religion", personal?.religion),
                field("Primary Mobile", phoneWithCountryCode(personal?.mobileNo)),
                field("Secondary Phone", phoneWithCountryCode(personal?.phoneNo)),
                field("Email Address", personal?.email),
                field("Aadhaar Number", personal?.aadharNo)?.copy(secret = true)
            )
        ),
        ProfileBlock(
            "FAMILY & PARENT DETAILS",
            listOfNotNull(
                field("Father's Name", parents?.fatherName),
                field("Father's Occupation", parents?.fatherOccupation),
                field("Father's Mobile", phoneWithCountryCode(parents?.fatherMobile)),
                field("Mother's Name", parents?.motherName),
                field("Mother's Occupation", parents?.motherOccupation),
                field("Mother's Mobile", phoneWithCountryCode(parents?.motherMobile)),
                field("Annual Family Income", formatRupees(parents?.annualIncome))
            )
        ),
        ProfileBlock(
            "ADDRESS",
            listOfNotNull(
                field(
                    if (permanent == correspondence) "Correspondence & permanent" else "Correspondence",
                    correspondence, wide = true
                ),
                field("Permanent", permanent.takeIf { it != correspondence }, wide = true)
            )
        )
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ProfileBlocks(blocks)

        if (education.isNotEmpty()) {
            if (LocalProfileStyle.current == ProfileStyle.CLASSIC) {
                ProfileCard(title = "PRIOR EDUCATION") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        education.forEach { edu ->
                            EducationCard(edu)
                        }
                    }
                }
            } else {
                // One section per qualification, in the style's own layout.
                ProfileBlocks(education.map(::educationBlock))
            }
        }
    }
}

private fun educationBlock(edu: EducationRecord): ProfileBlock {
    val obtained = edu.obtainedMarks.toDoubleOrNull()
    val max = edu.maxMarks.toDoubleOrNull()
    val score = if (obtained != null && max != null && max > 0) " (${formatPercentage(obtained / max * 100)})" else ""
    return ProfileBlock(
        edu.qualification.uppercase(),
        listOfNotNull(
            field("Passed", edu.yearOfPass),
            field("Hall ticket", edu.htNo),
            field("Institute", edu.institute, wide = true),
            field("Board", edu.board, wide = true),
            field("Marks", "${edu.obtainedMarks} / ${edu.maxMarks}$score".takeIf {
                edu.obtainedMarks.isNotBlank() && edu.maxMarks.isNotBlank()
            }, good = true),
            field("Grade", edu.gradeLetter),
            field("Grade points", edu.gradePoints)
        )
    )
}

@Composable
private fun EducationCard(edu: EducationRecord) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TrackerColors.SurfaceElevated)
            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = edu.qualification,
                    color = TrackerColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.weight(1f)
                )

                if (edu.yearOfPass.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Class of ${edu.yearOfPass}",
                        color = TrackerColors.PrimaryAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (edu.institute.isNotBlank()) {
                Text(
                    text = edu.institute,
                    color = TrackerColors.TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                    lineHeight = 17.sp
                )
            }

            if (edu.board.isNotBlank()) {
                Text(
                    text = edu.board,
                    color = TrackerColors.TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.SansSerif,
                    lineHeight = 15.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (edu.htNo.isNotBlank()) {
                    Text(
                        text = "HT: ${edu.htNo}",
                        color = TrackerColors.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                if (edu.obtainedMarks.isNotBlank() && edu.maxMarks.isNotBlank()) {
                    val marksObtained = edu.obtainedMarks.toDoubleOrNull()
                    val maxMarks = edu.maxMarks.toDoubleOrNull()
                    val scorePct = if (marksObtained != null && maxMarks != null && maxMarks > 0) {
                        " (${formatPercentage((marksObtained / maxMarks) * 100)})"
                    } else {
                        ""
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${edu.obtainedMarks} / ${edu.maxMarks}$scorePct",
                        color = TrackerColors.SafeEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.End
                    )
                }
            }

            val grade = listOfNotNull(
                edu.gradeLetter.takeIf { it.isNotBlank() }?.let { "Grade $it" },
                edu.gradePoints.takeIf { it.isNotBlank() }?.let { "$it grade points" }
            ).joinToString("  ·  ")

            if (grade.isNotBlank()) {
                Text(
                    text = grade,
                    color = TrackerColors.TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }
        }
    }
}

/** Eye / eye-with-slash glyph for the masked Aadhaar row. */
@Composable
internal fun EyeIcon(revealed: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(18.dp)) {
        val stroke = size.width * 0.09f
        val eye = Path().apply {
            moveTo(size.width * 0.08f, size.height * 0.50f)
            cubicTo(
                size.width * 0.28f,
                size.height * 0.18f,
                size.width * 0.72f,
                size.height * 0.18f,
                size.width * 0.92f,
                size.height * 0.50f
            )
            cubicTo(
                size.width * 0.72f,
                size.height * 0.82f,
                size.width * 0.28f,
                size.height * 0.82f,
                size.width * 0.08f,
                size.height * 0.50f
            )
            close()
        }

        drawPath(
            path = eye,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        if (revealed) {
            drawCircle(
                color = tint,
                radius = size.width * 0.13f,
                center = Offset(size.width * 0.5f, size.height * 0.5f)
            )
        } else {
            drawLine(
                color = tint,
                start = Offset(size.width * 0.16f, size.height * 0.84f),
                end = Offset(size.width * 0.84f, size.height * 0.16f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

// ============================================================================
// 2. FEES & RECORD TAB CONTENT
// ============================================================================

@Composable
private fun FeesAndConductSection(
    fees: FeeDetails?,
    status: ProfileStatus?,
    counselingLog: List<CounselingEntry>,
    scrapedAt: String?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLogout: () -> Unit
) {
    var showSignOutConfirm by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // --- 1. Fee Balance Summary Banner ---
        val totalDue = fees?.totalDue?.takeIf { it.isNotBlank() } ?: "00.00"
        val totalPayable = fees?.totalPayable?.takeIf { it.isNotBlank() } ?: "00.00"
        val totalPaid = fees?.totalPaid?.takeIf { it.isNotBlank() } ?: "00.00"
        val isDue = isAmountDue(totalDue)

        ProfileFeeSummary(totalDue, totalPayable, totalPaid, isDue)

        val ledger = fees?.items.orEmpty().map {
            ProfileField(it.feeName.ifBlank { "Fee ${it.sNo}" }, "₹${it.feeAmount.ifBlank { "—" }}")
        }
        val backlogs = cleanStatus(status?.backlogs, "No backlogs")
        val disciplinary = cleanStatus(status?.disciplinary, "No complaints")
        val counseling = cleanStatus(status?.counseling, "No counseling")

        ProfileBlocks(
            listOfNotNull(
                ProfileBlock(
                    "COLLEGE FEE BREAKDOWN",
                    ledger.ifEmpty { listOf(ProfileField("Breakdown", "No fee items found on portal", wide = true)) }
                ),
                ProfileBlock(
                    "INSTITUTIONAL RECORD & CONDUCT",
                    listOfNotNull(
                        ProfileField(
                            "Academic Standing", backlogs,
                            good = backlogs.contains("no backlogs", ignoreCase = true)
                        ),
                        ProfileField(
                            "Disciplinary Record", disciplinary,
                            good = disciplinary.contains("no complaints", ignoreCase = true)
                        ),
                        ProfileField("Campus Outing Approvals", cleanStatus(status?.outings, "No outings")),
                        // The log below replaces this one-line summary when there is one.
                        ProfileField("Faculty Counseling", counseling, wide = counseling.length > 24)
                            .takeIf { counselingLog.isEmpty() }
                    ).filterNotNull()
                )
            ) + counselingBlocks(counselingLog)
        )

        // --- 4. Account Actions ---
        ProfileCard(title = null, padding = 0.dp) {
            Column {
            // Sync row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(enabled = !isRefreshing, pressedScale = 0.99f) { onRefresh() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            color = TrackerColors.TextMuted,
                            strokeWidth = 1.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = if (isRefreshing) "Syncing…" else "Sync from ERP",
                        color = TrackerColors.TextSecondary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
                Text(
                    text = scrapedAt?.take(16)?.replace("T", "  ") ?: "—",
                    color = TrackerColors.TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TrackerColors.HairlineBorder)
            )

            // Sign out row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(pressedScale = 0.99f) { showSignOutConfirm = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sign out",
                    color = TrackerColors.DangerRose,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }
            }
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

// ============================================================================
// SIGN OUT CONFIRMATION
// ============================================================================

/**
 * Sign-out confirmation, built like an iOS alert: lifted card, a glyph badge,
 * a centred title + message, then a horizontal button row split by hairlines —
 * the destructive action in red, cancel in the accent colour. No filled pills.
 */
@Composable
internal fun SignOutConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .dialogEnter()
                .clip(RoundedCornerShape(22.dp))
                .background(TrackerColors.SurfaceElevated)
                .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.DangerRoseSubtle)
                        .border(1.dp, TrackerColors.DangerRose.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SignOutGlyph(color = TrackerColors.DangerRose)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Sign out?",
                    color = TrackerColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.SansSerif
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "You'll need your registration number and password to sign back in.",
                    color = TrackerColors.TextSecondary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TrackerColors.HairlineBorderLight)
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                AlertAction(
                    label = "Cancel",
                    color = TrackerColors.TextPrimary,
                    weight = FontWeight.Medium,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(50.dp)
                        .background(TrackerColors.HairlineBorderLight)
                )

                AlertAction(
                    label = "Sign out",
                    color = TrackerColors.DangerRose,
                    weight = FontWeight.SemiBold,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** One full-bleed button of the alert's action row. */
@Composable
private fun AlertAction(
    label: String,
    color: Color,
    weight: FontWeight,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(50.dp)
            .pressClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 16.sp,
            fontWeight = weight,
            fontFamily = FontFamily.SansSerif
        )
    }
}

/** Door + outgoing arrow, in the same canvas hairline style as the other glyphs. */
@Composable
private fun SignOutGlyph(
    modifier: Modifier = Modifier,
    color: Color = TrackerColors.DangerRose
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Door: three sides of a rounded box, open on the right.
        val door = Path().apply {
            moveTo(w * 0.60f, h * 0.13f)
            lineTo(w * 0.20f, h * 0.13f)
            lineTo(w * 0.20f, h * 0.87f)
            lineTo(w * 0.60f, h * 0.87f)
        }
        drawPath(door, color, style = stroke)

        // Arrow leaving the door.
        drawLine(color, Offset(w * 0.46f, h * 0.5f), Offset(w * 0.86f, h * 0.5f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.70f, h * 0.34f), Offset(w * 0.86f, h * 0.5f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.70f, h * 0.66f), Offset(w * 0.86f, h * 0.5f), sw, StrokeCap.Round)
    }
}

// ============================================================================
// UI BUILDING BLOCKS & COMPONENTS
// ============================================================================

private fun phoneWithCountryCode(value: String?): String? {
    val raw = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return if (raw.startsWith("+")) raw else "+91 $raw"
}

internal fun formatRupees(value: String?): String? {
    val raw = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
    if (raw.startsWith("₹")) return raw

    val number = raw.replace(",", "").toDoubleOrNull() ?: return "₹$raw"
    val grouped = number.toLong().toString()
        .reversed()
        .chunked(3)
        .joinToString(",")
        .reversed()
    return "₹$grouped"
}

internal fun meaningfulValue(value: String?): String? {
    val text = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return when (text.lowercase()) {
        "na", "n/a", "-", "--", "0/0" -> null
        else -> text
    }
}

internal fun distinctCsv(value: String?): String? {
    val text = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return text.split(",")
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(", ")
        .ifBlank { null }
}

private fun meaningfulNote(value: String?): String? {
    val text = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val lower = text.lowercase()
    return when {
        lower.startsWith("no achievements") -> null
        lower.startsWith("no paper") -> null
        else -> text
    }
}

internal fun isAmountDue(value: String?): Boolean =
    value?.replace(",", "")?.toDoubleOrNull()?.let { it > 0.0 } ?: false

private fun cleanStatus(value: String?, fallback: String): String {
    val text = value?.trim()?.takeIf { it.isNotBlank() } ?: return fallback
    return text
        .replace("Student have no backlogs", "No backlogs", ignoreCase = true)
        .replace("No counseling data !", "No counseling", ignoreCase = true)
        .replace("No complaints !", "No complaints", ignoreCase = true)
}

@Composable
private fun StatusTag(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    subtext: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = TrackerColors.TextSubtle,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.8.sp,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = value,
            color = accentColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.SansSerif,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = subtext,
            color = TrackerColors.TextMuted,
            fontSize = 9.sp,
            fontFamily = FontFamily.SansSerif,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Hairline rule between the hero card's inset metrics. */
@Composable
private fun MetricDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(38.dp)
            .background(TrackerColors.HairlineBorderLight)
    )
}

/** Minimal copy glyph (two offset rounded sheets); swaps to a check while copied. */
@Composable
internal fun CopyIcon(copied: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(15.dp)) {
        if (copied) {
            val path = Path().apply {
                moveTo(size.width * 0.18f, size.height * 0.54f)
                lineTo(size.width * 0.40f, size.height * 0.76f)
                lineTo(size.width * 0.84f, size.height * 0.26f)
            }
            drawPath(
                path = path,
                color = tint,
                style = Stroke(width = size.width * 0.13f, cap = StrokeCap.Round)
            )
        } else {
            val stroke = size.width * 0.11f
            val radius = CornerRadius(size.width * 0.18f, size.width * 0.18f)

            // Back sheet
            drawRoundRect(
                color = tint,
                topLeft = Offset(size.width * 0.34f, size.height * 0.06f),
                size = Size(size.width * 0.56f, size.height * 0.60f),
                cornerRadius = radius,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // Front sheet (filled so it occludes the back sheet's lower-left part)
            drawRoundRect(
                color = TrackerColors.SurfaceDark,
                topLeft = Offset(size.width * 0.10f, size.height * 0.30f),
                size = Size(size.width * 0.62f, size.height * 0.64f),
                cornerRadius = radius
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(size.width * 0.10f, size.height * 0.30f),
                size = Size(size.width * 0.62f, size.height * 0.64f),
                cornerRadius = radius,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun LoadingPlaceholderCard(message: String) {
    ProfileCard(title = null, padding = 32.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = TrackerColors.TextSecondary,
                strokeWidth = 2.dp
            )
            Text(
                text = message,
                color = TrackerColors.TextMuted,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

/** One-time bottom sheet introducing the app-wide look engine on Profile open. */
@Composable
private fun NewLooksSheet(
    onExplore: () -> Unit,
    onDismiss: () -> Unit
) {
    val spec = lookSpecOf(LocalAppLook.current)
    TrackerSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(TrackerColors.PrimaryWhite)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "NEW",
                        color = TrackerColors.PureBlack,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                }
                Text(
                    text = "APP LOOKS",
                    color = TrackerColors.TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.5.sp
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Fresh looks across the whole app",
                    color = TrackerColors.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif
                )
                Text(
                    text = "Styles no longer stop at Profile — every screen, login, and home widget now adapts.",
                    color = TrackerColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(
                    "7 distinct looks: Classic, Cover, Lanyard ID, Flip ID, Wallet pass, Holo card, and Poster",
                    "Redesigned Classic profile card, true C-cutout Wallet tickets, and tilting Holo card",
                    "Long-press the profile card anytime — or open Settings → App look — to switch"
                ).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(TrackerColors.PrimaryWhite)
                        )
                        Text(
                            text = line,
                            color = TrackerColors.TextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontFamily = FontFamily.SansSerif,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(spec.insetRadius))
                        .background(TrackerColors.SurfaceElevated)
                        .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(spec.insetRadius))
                        .pressClickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Got it",
                        color = TrackerColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.SansSerif
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.4f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(spec.insetRadius))
                        .background(TrackerColors.PrimaryWhite)
                        .pressClickable { onExplore() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Explore looks",
                        color = TrackerColors.PureBlack,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }
        }
    }
}
