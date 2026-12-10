@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.vignan.tracker

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateDraw
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// Style catalogue
// ============================================================================

/**
 * The look of the profile page's top block. [CLASSIC] is the original card;
 * the rest restyle the whole page: hero, backdrop, tabs and section cards.
 */
enum class ProfileStyle(val id: String, val label: String, val tagline: String) {
    CLASSIC("classic", "Classic", "The original card, tidied"),
    COVER("cover", "Cover", "Big banner with your name across it"),
    LANYARD("lanyard", "Lanyard ID", "A student ID hanging from its strap"),
    FLIP("flip", "Flip ID", "Tap the card to see your enrollment on the back"),
    WALLET("wallet", "Wallet pass", "A boarding-pass style ticket with a barcode"),
    HOLO("holo", "Holo card", "A collectible that catches the light as you tilt"),
    POSTER("poster", "Poster", "Oversized type, loud and clean"),
    AURORA("aurora", "Aurora", "Frosted glass over a slow-moving glow");

    companion object {
        /** Unknown or missing ids fall back to the original card. */
        fun fromId(id: String?): ProfileStyle = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/** Everything the hero styles draw, resolved once so each style stays dumb. */
data class ProfileHeroData(
    val name: String,
    val initials: String,
    val rollNo: String,
    val admissionNo: String?,
    val course: String,
    val branch: String,
    val semester: String,
    val entrance: String?,
    val seatType: String?,
    val attended: Int,
    val held: Int,
    val pct: Double,
    val backlogs: String,
    val dueText: String,
    val isDue: Boolean,
    val enrollment: List<Pair<String, String>>
) {
    val hasAttendance: Boolean get() = held > 0
    val backlogsClear: Boolean get() = backlogs == "0"

    /** "68,700.00" reads as "₹68,700"; a real fraction keeps its paise. */
    val dueLabel: String
        get() = "₹" + dueText.removeSuffix(".00").removeSuffix(".0")

    val courseLine: String get() = "$course  •  $branch"
}

/** Name split into at most two lines, first word on top. */
internal fun nameLines(name: String): String {
    val words = name.trim().split(" ").filter { it.isNotBlank() }
    return when {
        words.size <= 1 -> name.trim()
        else -> words.first() + "\n" + words.drop(1).joinToString(" ")
    }
}

internal fun initialsOf(name: String): String {
    val parts = name.split(" ").filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercase()}${parts[1].first().uppercase()}"
        parts.isNotEmpty() && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        parts.isNotEmpty() -> parts[0].take(1).uppercase()
        else -> "ST"
    }
}

/** Resolve the hero data from a live snapshot; null before the first sync. */
fun profileHeroData(liveResponse: LiveAttendanceResponse?): ProfileHeroData? {
    val profile = liveResponse?.profile ?: return null
    val personal = profile.personal
    val fees = profile.fees
    val performance = profile.performance
    val status = profile.status

    val name = personal?.name?.takeIf { it.isNotBlank() } ?: profile.name.ifBlank { "STUDENT" }
    val rank = personal?.rank?.takeIf { it.isNotBlank() }
    val entranceType = personal?.entranceType?.takeIf { it.isNotBlank() } ?: "ENTRANCE"

    val backlogText = performance?.backlogs?.takeIf { it.isNotBlank() } ?: status?.backlogs
    val backlogs = when {
        backlogText.isNullOrBlank() -> "0"
        backlogText.contains("no backlogs", ignoreCase = true) -> "0"
        else -> backlogText
    }
    val dueText = fees?.totalDue?.takeIf { it.isNotBlank() } ?: "0"

    val enrollment = buildList {
        personal?.seatType?.takeIf { it.isNotBlank() }?.let { add("Seat category" to it) }
        distinctCsv(personal?.categoryCaste)?.let { add("Caste / reservation" to it) }
        if (rank != null) add("Entrance & rank" to "$entranceType · #$rank")
        personal?.joiningDate?.takeIf { it.isNotBlank() }?.let { add("Date of admission" to it) }
        personal?.scholarship?.takeIf { it.isNotBlank() }?.let { add("Scholarship" to it) }
        personal?.lastStudied?.takeIf { it.isNotBlank() }?.let { add("Last studied" to it) }
    }

    return ProfileHeroData(
        name = name,
        initials = initialsOf(name),
        rollNo = personal?.rollNo?.takeIf { it.isNotBlank() } ?: profile.rollNo.ifBlank { "—" },
        admissionNo = personal?.admissionNo?.takeIf { it.isNotBlank() },
        course = personal?.course?.takeIf { it.isNotBlank() } ?: "B.Tech",
        branch = personal?.branch?.takeIf { it.isNotBlank() } ?: profile.branch.ifBlank { "—" },
        semester = personal?.semester?.takeIf { it.isNotBlank() } ?: profile.semester.ifBlank { "—" },
        entrance = rank?.let { "$entranceType #$it" },
        seatType = personal?.seatType?.takeIf { it.isNotBlank() },
        attended = profile.aggregate.attended,
        held = profile.aggregate.held,
        pct = profile.aggregate.percentage,
        backlogs = backlogs,
        dueText = dueText,
        isDue = isAmountDue(dueText),
        enrollment = enrollment
    )
}

/** Stand-in shown in Settings and the picker before the first sync. */
val SampleProfileHeroData = ProfileHeroData(
    name = "AARAV REDDY",
    initials = "AR",
    rollNo = "26L35A0123",
    admissionNo = "26CSD012",
    course = "B.Tech",
    branch = "Computer Science and Engineering (Data Science)",
    semester = "III Semester",
    entrance = "ECET #2183",
    seatType = "Convenor (RTF)",
    attended = 437,
    held = 544,
    pct = 80.33,
    backlogs = "0",
    dueText = "68,700.00",
    isDue = true,
    enrollment = listOf(
        "Seat category" to "Convenor (RTF)",
        "Caste / reservation" to "BC-B",
        "Entrance & rank" to "ECET · #2183",
        "Date of admission" to "03/08/2026",
        "Scholarship" to "Yes",
        "Last studied" to "Diploma"
    )
)

// ============================================================================
// Entry point
// ============================================================================

/**
 * One hero, any style. [interactive] is false inside previews so a tap on the
 * preview never copies a roll number or flips a card by accident; [active]
 * lets off-screen pager pages stay still (and keep their sensors off).
 */
@Composable
fun ProfileHero(
    style: ProfileStyle,
    data: ProfileHeroData,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    active: Boolean = true
) {
    when (style) {
        // The classic card lives in ProfileScreen; a preview draws a plain
        // approximation so the picker still has something honest to show.
        ProfileStyle.CLASSIC -> ClassicPreviewHero(data, modifier)
        ProfileStyle.COVER -> CoverHero(data, modifier, interactive)
        ProfileStyle.LANYARD -> LanyardHero(data, modifier, interactive)
        ProfileStyle.FLIP -> FlipHero(data, modifier, interactive)
        ProfileStyle.WALLET -> WalletHero(data, modifier, interactive)
        ProfileStyle.HOLO -> HoloHero(data, modifier, active)
        ProfileStyle.POSTER -> PosterHero(data, modifier, interactive)
        ProfileStyle.AURORA -> AuroraHero(data, modifier, active)
    }
}

// ============================================================================
// Shared pieces
// ============================================================================

private val Mono = FontFamily.Monospace
private val Sans = FontFamily.SansSerif

@Composable
private fun HeroTag(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HeroTags(
    data: ProfileHeroData,
    modifier: Modifier = Modifier,
    arrangement: Arrangement.Horizontal = Arrangement.spacedBy(6.dp),
    neutral: Color = TrackerColors.TextMuted,
    includeSemester: Boolean = true
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = arrangement,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (includeSemester && data.semester.isNotBlank() && data.semester != "—") {
            HeroTag(data.semester, TrackerColors.PrimaryAccent)
        }
        data.entrance?.let { HeroTag(it, TrackerColors.SafeEmerald) }
        data.seatType?.let { HeroTag(it, neutral) }
    }
}

@Composable
private fun attendanceAccent(data: ProfileHeroData): Color =
    attendanceStatusColor(hasData = data.hasAttendance, overallPercentage = data.pct)

@Composable
private fun Monogram(
    initials: String,
    size: Dp,
    ring: Color,
    modifier: Modifier = Modifier,
    ringWidth: Dp = 2.dp,
    textColor: Color = TrackerColors.PrimaryWhite,
    background: Color = TrackerColors.SurfaceElevated
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .border(ringWidth, ring, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = textColor,
            fontSize = (size.value * 0.36f).sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = Sans
        )
    }
}

/** Roll number with its copy button, in whatever colours the style needs. */
@Composable
private fun RollLine(
    data: ProfileHeroData,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    primary: Color = TrackerColors.TextSecondary,
    secondary: Color = TrackerColors.TextMuted,
    fontSize: Float = 13f
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = data.rollNo,
            color = primary,
            fontSize = fontSize.sp,
            fontFamily = Mono,
            fontWeight = FontWeight.SemiBold
        )
        if (interactive && data.rollNo.isNotBlank() && data.rollNo != "—") {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        clipboard.setText(AnnotatedString(data.rollNo))
                        copied = true
                    },
                contentAlignment = Alignment.Center
            ) {
                CopyIcon(copied = copied, tint = if (copied) TrackerColors.SafeEmerald else secondary)
            }
        }
        data.admissionNo?.let {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "ADM $it",
                color = secondary,
                fontSize = (fontSize - 2f).sp,
                fontFamily = Mono
            )
        }
    }
}

@Composable
private fun CaptionLabel(text: String, color: Color = TrackerColors.TextMuted) {
    Text(
        text = text,
        color = color,
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = Sans,
        letterSpacing = 1.2.sp,
        maxLines = 1
    )
}

/**
 * Attendance, backlogs and fee dues as one inset panel.
 *
 * Each column has a label, a value that never wraps, and a one-line caption;
 * attendance also carries a progress bar, and the fee caption is a status pill,
 * so the three read as instruments instead of three loose numbers. Money is
 * set smaller than the percentage so a six-figure amount always fits its column.
 */
@Composable
private fun HeroStatusStrip(data: ProfileHeroData, modifier: Modifier = Modifier) {
    val accent = attendanceAccent(data)
    val dueColor = if (data.isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald
    val backlogColor = if (data.backlogsClear) TrackerColors.SafeEmerald else TrackerColors.DangerRose
    val progress = if (data.hasAttendance) (data.pct / 100.0).toFloat().coerceIn(0f, 1f) else 0f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TrackerColors.SurfaceElevated)
            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(14.dp))
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1.15f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CaptionLabel("ATTENDANCE")
            Text(
                text = if (data.hasAttendance) formatPercentage(data.pct) else "—",
                color = accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = Sans,
                maxLines = 1,
                softWrap = false
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(TrackerColors.HairlineBorderLight)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Text(
                text = if (data.hasAttendance) "${data.attended}/${data.held} classes" else "Register active",
                color = TrackerColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = Sans,
                maxLines = 1
            )
        }

        StripDivider()

        Column(
            modifier = Modifier.weight(0.8f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CaptionLabel("BACKLOGS")
            Text(
                text = data.backlogs,
                color = backlogColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = Sans,
                maxLines = 1
            )
            Text(
                text = if (data.backlogsClear) "Clear" else "Pending",
                color = TrackerColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = Sans,
                maxLines = 1
            )
        }

        StripDivider()

        Column(
            modifier = Modifier.weight(1.1f).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CaptionLabel("FEE DUES")
            Text(
                text = if (data.isDue) data.dueLabel else "₹0",
                color = dueColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = Sans,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(vertical = 1.5.dp)
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(dueColor.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (data.isDue) "Pending" else "Settled",
                    color = dueColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = Sans,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StripDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(54.dp)
            .background(TrackerColors.HairlineBorderLight)
    )
}

/** Diagonal hairlines, the same texture on every banner and card. */
internal fun Modifier.diagonalHatch(color: Color, spacing: Dp = 16.dp): Modifier = drawBehind {
    val step = spacing.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 1f)
        x += step
    }
}

private fun motionAnimates(): Boolean = AppSettings.motionEnabled

// ============================================================================
// Classic (preview-only stand-in; the live screen draws the original card)
// ============================================================================

@Composable
private fun ClassicPreviewHero(data: ProfileHeroData, modifier: Modifier) {
    val accent = attendanceAccent(data)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TrackerColors.SurfaceCard)
            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Monogram(data.initials, 56.dp, accent, ringWidth = 1.5.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    data.name, color = TrackerColors.TextPrimary, fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, fontFamily = Sans, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                RollLine(data, interactive = false)
            }
        }
        Text(data.courseLine, color = TrackerColors.TextSecondary, fontSize = 12.sp, fontFamily = Sans)
        HeroTags(data)
        HeroStatusStrip(data)
    }
}

// ============================================================================
// Cover
// ============================================================================

@Composable
private fun CoverHero(data: ProfileHeroData, modifier: Modifier, interactive: Boolean) {
    val accent = attendanceAccent(data)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(TrackerColors.SurfaceCard)
            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(22.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp)
                .background(
                    Brush.linearGradient(
                        listOf(TrackerColors.SurfaceElevated, TrackerColors.SurfaceCard)
                    )
                )
                .diagonalHatch(TrackerColors.HairlineBorder.copy(alpha = 0.8f))
        ) {
            // Oversized monogram, a watermark rather than a feature: it sits
            // behind everything and is cropped by the card edge.
            Text(
                text = data.initials,
                color = TrackerColors.HairlineBorderLight,
                fontSize = 190.sp,
                fontWeight = FontWeight.Black,
                fontFamily = Sans,
                letterSpacing = (-10).sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 24.dp, y = (-6).dp)
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroTags(data)
                Text(
                    text = nameLines(data.name),
                    color = TrackerColors.TextPrimary,
                    fontSize = 31.sp,
                    lineHeight = 33.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = Sans,
                    letterSpacing = (-0.5).sp
                )
                RollLine(data, interactive)
            }
        }
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                data.courseLine, color = TrackerColors.TextSecondary, fontSize = 12.sp,
                fontWeight = FontWeight.Medium, fontFamily = Sans, maxLines = 2
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoverChip(
                    "ATTENDANCE",
                    if (data.hasAttendance) formatPercentage(data.pct) else "—",
                    "${data.attended}/${data.held}", accent, Modifier.weight(1.15f)
                )
                CoverChip(
                    "BACKLOGS", data.backlogs, if (data.backlogsClear) "Clear" else "Pending",
                    if (data.backlogsClear) TrackerColors.SafeEmerald else TrackerColors.DangerRose,
                    Modifier.weight(0.8f)
                )
                CoverChip(
                    "FEE DUES", if (data.isDue) data.dueLabel else "₹0",
                    if (data.isDue) "Pending" else "Settled",
                    if (data.isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald,
                    Modifier.weight(1.1f), valueSize = 16f
                )
            }
        }
    }
}

@Composable
private fun CoverChip(
    label: String,
    value: String,
    caption: String,
    color: Color,
    modifier: Modifier,
    valueSize: Float = 19f
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TrackerColors.SurfaceElevated)
            .border(1.dp, TrackerColors.HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        CaptionLabel(label)
        Text(
            value, color = color, fontSize = valueSize.sp, fontWeight = FontWeight.ExtraBold,
            fontFamily = Sans, maxLines = 1, softWrap = false
        )
        Text(caption, color = TrackerColors.TextMuted, fontSize = 10.sp, fontFamily = Sans, maxLines = 1)
    }
}

// ============================================================================
// ID card pieces
// ============================================================================

/** The card face: a quiet sheen and fine concentric lines in one corner. */
internal fun Modifier.idCardFace(shape: RoundedCornerShape): Modifier = this
    .clip(shape)
    .background(
        Brush.linearGradient(
            listOf(TrackerColors.SurfaceCard, TrackerColors.SurfaceDark),
            start = Offset.Zero,
            end = Offset(900f, 1400f)
        )
    )
    .border(1.dp, TrackerColors.HairlineBorderLight, shape)
    .drawBehind {
        val center = Offset(size.width * 0.92f, size.height * 0.12f)
        val line = TrackerColors.HairlineBorderLight.copy(alpha = 0.55f)
        var r = 18f
        while (r < size.width * 1.1f) {
            drawCircle(line, radius = r, center = center, style = Stroke(1f))
            r += 14f
        }
    }

@Composable
private fun ChipGlyph() {
    val line = TrackerColors.HairlineBorderLight
    val fill = TrackerColors.SurfaceElevated
    Canvas(modifier = Modifier.size(width = 38.dp, height = 28.dp)) {
        drawRoundRect(fill, cornerRadius = CornerRadius(6.dp.toPx()))
        drawRoundRect(line, cornerRadius = CornerRadius(6.dp.toPx()), style = Stroke(1f))
        drawLine(line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f)
        drawLine(line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1f)
    }
}

@Composable
private fun IdField(label: String, value: String, modifier: Modifier = Modifier, end: Boolean = false) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (end) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        CaptionLabel(label)
        Text(
            value, color = TrackerColors.TextPrimary, fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold, fontFamily = Mono, maxLines = 1, softWrap = false
        )
    }
}

@Composable
private fun PhotoPlate(initials: String, accent: Color) {
    Box(
        modifier = Modifier
            .size(width = 82.dp, height = 98.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(TrackerColors.SurfaceElevated, TrackerColors.SurfaceCard))
            )
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initials, color = TrackerColors.PrimaryWhite, fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = Sans
        )
    }
}

// ============================================================================
// Lanyard ID
// ============================================================================

@Composable
private fun LanyardHero(data: ProfileHeroData, modifier: Modifier, interactive: Boolean) {
    val accent = attendanceAccent(data)
    val strap = TrackerColors.SurfaceElevated
    val strapEdge = TrackerColors.HairlineBorderLight

    val sway = if (motionAnimates()) {
        val transition = rememberInfiniteTransition(label = "lanyardSway")
        val angle by transition.animateFloat(
            initialValue = -1.4f,
            targetValue = 1.4f,
            animationSpec = infiniteRepeatable(
                tween(3600, easing = FastOutSlowInEasing),
                RepeatMode.Reverse
            ),
            label = "lanyardAngle"
        )
        angle
    } else 0f

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // One flat strap hanging from above the screen into a metal clip. It sits
        // dead centre, clear of the header text it passes behind.
        Canvas(modifier = Modifier.fillMaxWidth().height(70.dp)) {
            val cx = size.width / 2
            val h = size.height
            val half = 11.dp.toPx()
            val top = -400.dp.toPx()
            val end = h - 24.dp.toPx()
            drawRect(strap, Offset(cx - half, top), Size(half * 2, end - top))
            listOf(-half, -half * 0.55f, half * 0.55f, half).forEach { dx ->
                drawLine(strapEdge, Offset(cx + dx, top), Offset(cx + dx, end), 1.5f)
            }
            drawRoundRect(
                strapEdge, Offset(cx - half - 2.dp.toPx(), end), Size(half * 2 + 4.dp.toPx(), 9.dp.toPx()),
                CornerRadius(3.dp.toPx())
            )
            drawCircle(strapEdge, 7.dp.toPx(), Offset(cx, end + 14.dp.toPx()), style = Stroke(2.5.dp.toPx()))
            drawRoundRect(
                strapEdge, Offset(cx - 5.dp.toPx(), h - 6.dp.toPx()), Size(10.dp.toPx(), 12.dp.toPx()),
                CornerRadius(3.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .graphicsLayer {
                    rotationZ = sway
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                .idCardFace(RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 58.dp, height = 9.dp)
                    .clip(CircleShape)
                    .background(TrackerColors.PureBlack)
                    .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "VIGNAN · STUDENT", color = TrackerColors.TextMuted, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold, fontFamily = Mono, letterSpacing = 2.sp
                )
                ChipGlyph()
            }
            Row(verticalAlignment = Alignment.Bottom) {
                PhotoPlate(data.initials, accent)
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        nameLines(data.name), color = TrackerColors.TextPrimary, fontSize = 21.sp,
                        lineHeight = 23.sp, fontWeight = FontWeight.Black, fontFamily = Sans
                    )
                    if (data.semester.isNotBlank() && data.semester != "—") {
                        HeroTag(data.semester, TrackerColors.PrimaryAccent)
                    }
                }
            }
            Text(
                data.courseLine, color = TrackerColors.TextSecondary, fontSize = 12.sp,
                fontWeight = FontWeight.Medium, fontFamily = Sans, maxLines = 2
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IdField("HALL TICKET", data.rollNo)
                data.admissionNo?.let { IdField("ADMISSION", it, end = true) }
            }
            HeroTags(data, includeSemester = false)
            HeroStatusStrip(data)
        }
    }
}

// ============================================================================
// Flip ID
// ============================================================================

@Composable
private fun FlipHero(data: ProfileHeroData, modifier: Modifier, interactive: Boolean) {
    val accent = attendanceAccent(data)
    var flipped by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = motionTween<Float>(durationMillis = 520),
        label = "idFlip"
    )
    val showBack = rotation > 90f

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(318.dp)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 14f * density
                }
                .idCardFace(RoundedCornerShape(26.dp))
                .then(
                    if (interactive) Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { flipped = !flipped } else Modifier
                )
        ) {
            if (!showBack) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "VIGNAN · B.TECH", color = TrackerColors.TextMuted, fontSize = 10.sp,
                            fontWeight = FontWeight.Bold, fontFamily = Mono, letterSpacing = 2.sp
                        )
                        ChipGlyph()
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        PhotoPlate(data.initials, accent)
                        Spacer(Modifier.width(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                nameLines(data.name), color = TrackerColors.TextPrimary,
                                fontSize = 21.sp, lineHeight = 23.sp,
                                fontWeight = FontWeight.Black, fontFamily = Sans
                            )
                            Text(
                                data.course + " · " + data.branch, color = TrackerColors.TextSecondary,
                                fontSize = 11.sp, fontFamily = Sans, maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        IdField("HALL TICKET", data.rollNo)
                        data.admissionNo?.let { IdField("ADMISSION", it, end = true) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeroTags(data, modifier = Modifier.weight(1f))
                        if (interactive) {
                            Text(
                                "TAP TO FLIP", color = TrackerColors.TextMuted, fontSize = 9.sp,
                                fontFamily = Mono, letterSpacing = 1.sp
                            )
                        }
                    }
                }
            } else {
                // Counter-rotate so the back reads the right way round.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationY = 180f }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp)
                            .height(34.dp)
                            .background(TrackerColors.PureBlack)
                    )
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "ENROLLMENT", color = TrackerColors.TextMuted, fontSize = 10.sp,
                                fontWeight = FontWeight.Bold, fontFamily = Mono, letterSpacing = 2.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            if (data.enrollment.isEmpty()) {
                                Text(
                                    "No enrollment details on the portal yet.",
                                    color = TrackerColors.TextSecondary, fontSize = 12.sp, fontFamily = Sans,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            data.enrollment.take(6).forEachIndexed { index, (label, value) ->
                                if (index > 0) {
                                    Box(
                                        Modifier.fillMaxWidth().height(1.dp)
                                            .background(TrackerColors.HairlineBorder)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        label, color = TrackerColors.TextMuted, fontSize = 12.sp,
                                        fontFamily = Sans, maxLines = 1
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        value, color = TrackerColors.TextPrimary, fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold, fontFamily = Sans,
                                        textAlign = TextAlign.End, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                            }
                        }
                        if (interactive) {
                            Text(
                                "TAP TO FLIP BACK", color = TrackerColors.TextMuted, fontSize = 9.sp,
                                fontFamily = Mono, letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        }
        HeroStatusStrip(data)
    }
}

// ============================================================================
// Wallet pass
// ============================================================================

@Composable
private fun WalletHero(data: ProfileHeroData, modifier: Modifier, interactive: Boolean) {
    val accent = attendanceAccent(data)
    val page = TrackerColors.PureBlack
    val dash = TrackerColors.HairlineBorderLight
    val progress = if (data.hasAttendance) (data.pct / 100.0).toFloat().coerceIn(0f, 1f) else 0f
    val track = TrackerColors.HairlineBorderLight

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.fillMaxWidth().idCardFace(RoundedCornerShape(24.dp))) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "VIGNAN · B.TECH", color = TrackerColors.TextMuted, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, fontFamily = Mono, letterSpacing = 2.sp
                    )
                    Text(
                        nameLines(data.name), color = TrackerColors.TextPrimary, fontSize = 23.sp,
                        lineHeight = 25.sp, fontWeight = FontWeight.Black, fontFamily = Sans
                    )
                    Text(
                        data.branch, color = TrackerColors.TextSecondary, fontSize = 12.sp,
                        fontFamily = Sans, maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.size(78.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 7.dp.toPx()
                        val inset = stroke / 2
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            track, -90f, 360f, false, Offset(inset, inset), arcSize,
                            style = Stroke(stroke)
                        )
                        drawArc(
                            accent, -90f, 360f * progress, false, Offset(inset, inset), arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = if (data.hasAttendance) formatPercentage(data.pct) else "—",
                        color = TrackerColors.TextPrimary, fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold, fontFamily = Sans, maxLines = 1
                    )
                }
            }

            HeroTags(data, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp))

            // Tear line with notches cut into the card edges.
            Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
                val y = size.height / 2
                drawLine(
                    dash, Offset(14.dp.toPx(), y), Offset(size.width - 14.dp.toPx(), y),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                )
                drawCircle(page, 11.dp.toPx(), Offset(0f, y))
                drawCircle(page, 11.dp.toPx(), Offset(size.width, y))
                drawArc(
                    dash, 270f, 180f, false, Offset(-11.dp.toPx(), y - 11.dp.toPx()),
                    Size(22.dp.toPx(), 22.dp.toPx()), style = Stroke(1.5f)
                )
                drawArc(
                    dash, 90f, 180f, false, Offset(size.width - 11.dp.toPx(), y - 11.dp.toPx()),
                    Size(22.dp.toPx(), 22.dp.toPx()), style = Stroke(1.5f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IdField("HALL TICKET", data.rollNo)
                data.admissionNo?.let { IdField("ADMISSION", it, end = true) }
            }

            // Code 128 of the hall ticket. Black on white in every theme, with a
            // quiet zone each side, or scanners will not read it.
            code128Widths(data.rollNo)?.let { widths ->
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .padding(vertical = 8.dp)
                        .height(40.dp)
                        .semantics { contentDescription = "Barcode of hall ticket ${data.rollNo}" }
                ) {
                    val module = size.width / (widths.sum() + 20)
                    var x = module * 10
                    widths.forEachIndexed { index, width ->
                        if (index % 2 == 0) drawRect(Color.Black, Offset(x, 0f), Size(width * module, size.height))
                        x += width * module
                    }
                }
            }
        }
        HeroStatusStrip(data)
    }
}

// ============================================================================
// Holo card
// ============================================================================

private val HoloInk = Color(0xFF0C0D0F)
private val HoloInkTop = Color(0xFF17191D)
private val HoloText = Color(0xFFF3F4F6)
private val HoloMuted = Color(0xFF9AA0A9)
private val HoloSilver = Color(0xFFCBD2DC)
private val HoloTeal = Color(0xFF5EEAD4)

/**
 * A collectible that responds to the phone's own movement.
 *
 * The card turns a few degrees toward the tilt, a soft glare slides across it,
 * a thin metallic edge rotates around the border and the guilloche lines drift
 * the opposite way for parallax. All of it is read in draw/graphics lambdas, so
 * the sensor never forces a recomposition. With motion off, or no sensor, the
 * card simply rests with a fixed highlight.
 */
@Composable
private fun HoloHero(data: ProfileHeroData, modifier: Modifier, active: Boolean) {
    val tilt = rememberDeviceTilt(enabled = active)
    val accent = attendanceAccent(data)
    val cardShape = RoundedCornerShape(24.dp)

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .aspectRatio(0.66f)
                .graphicsLayer {
                    val t = tilt.value
                    rotationY = t.x * 13f
                    rotationX = -t.y * 13f
                    cameraDistance = 16f * density
                    shadowElevation = 24.dp.toPx()
                    shape = cardShape
                    clip = false
                }
                .clip(cardShape)
                .background(Brush.verticalGradient(listOf(HoloInkTop, HoloInk)))
                .drawBehind {
                    val t = tilt.value
                    // Guilloche: concentric rings that slide against the tilt.
                    val center = Offset(size.width * (0.5f - t.x * 0.05f), size.height * (0.34f - t.y * 0.05f))
                    var r = 24f
                    while (r < size.width * 1.2f) {
                        drawCircle(HoloSilver.copy(alpha = 0.07f), r, center, style = Stroke(1f))
                        r += 13f
                    }
                }
                .drawWithTiltFoil(tilt)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "VIGNAN", color = HoloMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    fontFamily = Mono, letterSpacing = 3.sp
                )
                Text(
                    data.admissionNo?.let { "No. $it" } ?: "STUDENT", color = HoloMuted, fontSize = 10.sp,
                    fontFamily = Mono, letterSpacing = 1.sp
                )
            }

            Box(
                modifier = Modifier.graphicsLayer {
                    val t = tilt.value
                    translationX = t.x * 7.dp.toPx()
                    translationY = t.y * 7.dp.toPx()
                },
                contentAlignment = Alignment.Center
            ) {
                Monogram(
                    initials = data.initials, size = 92.dp, ring = accent, ringWidth = 2.dp,
                    textColor = HoloText, background = Color(0xFF14161A)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    data.name, color = HoloText, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = Sans, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 25.sp
                )
                Text(data.rollNo, color = HoloMuted, fontSize = 12.sp, fontFamily = Mono)
                Text(
                    data.courseLine, color = HoloMuted, fontSize = 11.sp, fontFamily = Sans,
                    textAlign = TextAlign.Center, maxLines = 2
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoloStat("ATT.", if (data.hasAttendance) formatPercentage(data.pct) else "—", accent, Modifier.weight(1f))
                HoloStat(
                    "BACKLOGS", data.backlogs,
                    if (data.backlogsClear) TrackerColors.SafeEmerald else TrackerColors.DangerRose,
                    Modifier.weight(1f)
                )
                HoloStat(
                    "DUES", if (data.isDue) data.dueLabel else "₹0",
                    if (data.isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald,
                    Modifier.weight(1.2f)
                )
            }
        }
    }
}

/** Metallic edge and a sliding glare, both steered by [tilt]. */
private fun Modifier.drawWithTiltFoil(
    tilt: androidx.compose.runtime.State<Offset>
): Modifier = this.drawWithContent {
    drawContent()
    val t = tilt.value
    val w = size.width
    val h = size.height
    // Soft diagonal glare.
    drawRect(
        Brush.linearGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.09f), HoloTeal.copy(alpha = 0.06f), Color.Transparent),
            start = Offset(w * (0.05f - t.x * 0.9f), h * (0f - t.y * 0.4f)),
            end = Offset(w * (0.65f - t.x * 0.9f), h * (1f - t.y * 0.4f))
        )
    )
    // Light pooled where the card faces the viewer.
    drawRect(
        Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(w * (0.5f + t.x * 0.5f), h * (0.3f + t.y * 0.5f)),
            radius = w * 0.75f
        )
    )
    // Metallic edge: a sweep gradient turned by the horizontal tilt.
    val radius = 24.dp.toPx()
    rotateDraw(degrees = t.x * 70f + t.y * 30f, pivot = Offset(w / 2, h / 2)) {
        drawRoundRect(
            brush = Brush.sweepGradient(
                listOf(
                    HoloSilver.copy(alpha = 0.55f), Color.Transparent, HoloTeal.copy(alpha = 0.35f),
                    Color.Transparent, HoloSilver.copy(alpha = 0.55f)
                ),
                center = Offset(w / 2, h / 2)
            ),
            cornerRadius = CornerRadius(radius),
            style = Stroke(1.5.dp.toPx())
        )
    }
}

@Composable
private fun HoloStat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = HoloMuted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, letterSpacing = 1.2.sp, maxLines = 1)
        Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Sans, maxLines = 1, softWrap = false)
    }
}

// ============================================================================
// Poster
// ============================================================================

@Composable
private fun PosterHero(data: ProfileHeroData, modifier: Modifier, interactive: Boolean) {
    val accent = attendanceAccent(data)
    val words = data.name.trim().split(" ").filter { it.isNotBlank() }
    val top = words.firstOrNull() ?: data.name
    val bottom = words.drop(1).joinToString(" ")
    val bandText = remember(data) {
        listOfNotNull(data.rollNo, data.admissionNo?.let { "ADM $it" }, data.semester.takeIf { it != "—" }, data.entrance, data.seatType)
            .joinToString("  ✦  ").uppercase() + "  ✦  "
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(TrackerColors.SurfaceCard)
            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(22.dp))
    ) {
        // Size the type from the width and the longest word, so a long name
        // shrinks instead of clipping.
        val longest = maxOf(top.length, bottom.split(" ").maxOfOrNull { it.length } ?: 0).coerceAtLeast(5)
        val nameSize = ((maxWidth.value - 40f) / (longest * 0.64f)).coerceIn(40f, 92f)

        Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp)) {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Text(
                    top.uppercase(),
                    style = TextStyle(
                        color = TrackerColors.TextPrimary,
                        drawStyle = Stroke(width = 3f),
                        fontSize = nameSize.sp,
                        lineHeight = (nameSize * 0.9f).sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = Sans,
                        letterSpacing = (-nameSize * 0.04f).sp
                    ),
                    maxLines = 1, softWrap = false
                )
                if (bottom.isNotBlank()) {
                    Text(
                        bottom.uppercase(),
                        color = TrackerColors.TextPrimary,
                        fontSize = nameSize.sp,
                        lineHeight = (nameSize * 0.9f).sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = Sans,
                        letterSpacing = (-nameSize * 0.04f).sp,
                        maxLines = 1, softWrap = false
                    )
                }
            }

            // Tilted band; the text drifts when motion is on and is simply
            // clipped when it is off.
            Box(
                modifier = Modifier
                    .padding(vertical = 22.dp)
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = -3f; scaleX = 1.08f }
                    .background(accent)
                    .padding(vertical = 9.dp)
            ) {
                Text(
                    text = bandText + bandText + bandText,
                    color = TrackerColors.PureBlack,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = Mono,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = if (motionAnimates()) {
                        Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 36.dp, spacing = androidx.compose.foundation.MarqueeSpacing(0.dp))
                    } else Modifier
                )
            }

            Column(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column {
                    Text(
                        text = if (data.hasAttendance) formatPercentage(data.pct) else "—",
                        color = accent, fontSize = 62.sp, lineHeight = 64.sp,
                        fontWeight = FontWeight.Black, fontFamily = Sans,
                        letterSpacing = (-2).sp, maxLines = 1, softWrap = false
                    )
                    Text(
                        text = if (data.hasAttendance) "${data.attended} OF ${data.held} CLASSES ATTENDED" else "REGISTER ACTIVE",
                        color = TrackerColors.TextSecondary, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, fontFamily = Mono, letterSpacing = 1.2.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PosterFigure("BACKLOGS", data.backlogs, if (data.backlogsClear) "Clear record" else "Pending",
                        if (data.backlogsClear) TrackerColors.SafeEmerald else TrackerColors.DangerRose, Modifier.weight(0.8f))
                    PosterFigure("FEE DUES", if (data.isDue) data.dueLabel else "₹0", if (data.isDue) "Pending" else "Settled",
                        if (data.isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald, Modifier.weight(1.2f))
                }
                Text(
                    data.courseLine, color = TrackerColors.TextSecondary, fontSize = 12.sp,
                    fontWeight = FontWeight.Medium, fontFamily = Sans, maxLines = 2
                )
                RollLine(data, interactive)
            }
        }
    }
}

@Composable
private fun PosterFigure(label: String, value: String, caption: String, color: Color, modifier: Modifier) {
    Column(modifier = modifier) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(color))
        Spacer(Modifier.height(8.dp))
        CaptionLabel(label)
        Text(
            value, color = TrackerColors.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Black,
            fontFamily = Sans, maxLines = 1, softWrap = false
        )
        Text(caption, color = TrackerColors.TextMuted, fontSize = 11.sp, fontFamily = Sans)
    }
}

// ============================================================================
// Aurora
// ============================================================================

/**
 * Frosted card over a slow glow. Restrained on purpose: one avatar ring, one
 * hairline border, no floating extras. The glow only drifts while [active] and
 * motion is on.
 */
@Composable
private fun AuroraHero(data: ProfileHeroData, modifier: Modifier, active: Boolean) {
    val accent = attendanceAccent(data)
    val drift = if (active && motionAnimates()) {
        val transition = rememberInfiniteTransition(label = "aurora")
        val v by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
            label = "auroraDrift"
        )
        v
    } else 0.5f

    val glowA = TrackerColors.SafeEmerald
    val glowB = TrackerColors.PrimaryAccent

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(TrackerColors.SurfaceDark)
            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(28.dp))
            .drawBehind {
                val w = size.width
                val h = size.height
                drawCircle(
                    Brush.radialGradient(
                        listOf(glowA.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(w * (0.2f + 0.25f * drift), h * 0.1f), radius = w * 0.75f
                    ),
                    radius = w * 0.75f, center = Offset(w * (0.2f + 0.25f * drift), h * 0.1f)
                )
                drawCircle(
                    Brush.radialGradient(
                        listOf(glowB.copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(w * (0.95f - 0.25f * drift), h * 0.35f), radius = w * 0.6f
                    ),
                    radius = w * 0.6f, center = Offset(w * (0.95f - 0.25f * drift), h * 0.35f)
                )
            }
            .padding(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 34.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(TrackerColors.PrimaryWhite.copy(alpha = 0.06f))
                .border(1.dp, TrackerColors.PrimaryWhite.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                .padding(start = 18.dp, end = 18.dp, top = 52.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                data.name, color = TrackerColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = Sans, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 25.sp
            )
            Text(
                buildString {
                    append(data.rollNo)
                    data.admissionNo?.let { append("  ·  ADM $it") }
                },
                color = TrackerColors.TextSecondary, fontSize = 12.sp, fontFamily = Mono, textAlign = TextAlign.Center
            )
            Text(
                data.courseLine, color = TrackerColors.TextMuted, fontSize = 12.sp, fontFamily = Sans,
                textAlign = TextAlign.Center, maxLines = 2
            )
            HeroTags(
                data, arrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            HeroStatusStrip(data)
        }
        Monogram(
            initials = data.initials, size = 84.dp, ring = accent, ringWidth = 2.dp,
            background = TrackerColors.SurfaceCard,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
