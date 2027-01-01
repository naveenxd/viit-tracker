package com.vignan.tracker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Renders the Home tab hero using genuinely distinct structural layouts and
 * real display typography per [ProfileStyle].
 *
 * `CLASSIC` intentionally stays on the exact editorial serif design.
 */
@Composable
internal fun StyledHeroAttendanceCard(
    overallPercentage: Double,
    totalAttended: Int,
    totalConducted: Int,
    skippable: Int,
    studentName: String,
    branchSemester: String,
    rollNumber: String,
    hasData: Boolean,
    dataVersion: Int,
    greeting: String = "",
    tiltEnabled: Boolean = true,
    onSettingsClick: () -> Unit = {},
) {
    val look = LocalAppLook.current
    val fonts = rememberLookFonts(look)
    val statusColor = attendanceStatusColor(hasData, overallPercentage)
    val pctRaw = if (hasData) formatPercentage(overallPercentage).removeSuffix("%") else "—"
    val intPart = if (hasData) pctRaw.substringBefore('.') else "—"
    val fracDigits = if (hasData && '.' in pctRaw) "." + pctRaw.substringAfter('.') else null
    val progress by animateFloatAsState(
        targetValue = (overallPercentage / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = motionTween(Motion.Progress),
        label = "styledHeroProgress",
    )

    when (look) {
        ProfileStyle.CLASSIC -> ClassicHeroCard(
            intPart = intPart,
            fracPart = if (hasData) (fracDigits ?: "") + "%" else null,
            totalAttended = totalAttended,
            totalConducted = totalConducted,
            progress = progress,
            statusColor = statusColor,
            hasData = hasData,
            dataVersion = dataVersion,
        )

        ProfileStyle.COVER -> CoverHeroCard(
            fonts = fonts,
            greeting = greeting,
            studentName = studentName,
            overallPercentage = overallPercentage,
            intPart = intPart,
            fracPart = fracDigits,
            totalAttended = totalAttended,
            totalConducted = totalConducted,
            skippable = skippable,
            progress = progress,
            statusColor = statusColor,
            hasData = hasData,
            onSettingsClick = onSettingsClick,
        )

        ProfileStyle.LANYARD -> LanyardHeroCard(
            fonts = fonts,
            intPart = intPart,
            fracPart = fracDigits,
            totalAttended = totalAttended,
            totalConducted = totalConducted,
            skippable = skippable,
            studentName = studentName,
            branchSemester = branchSemester,
            rollNumber = rollNumber,
            progress = progress,
            statusColor = statusColor,
            hasData = hasData,
            onSettingsClick = onSettingsClick,
        )

        ProfileStyle.FLIP -> FlipHeroCard(
            fonts = fonts,
            intPart = intPart,
            fracPart = fracDigits,
            totalAttended = totalAttended,
            totalConducted = totalConducted,
            skippable = skippable,
            progress = progress,
            statusColor = statusColor,
            hasData = hasData,
        )

        ProfileStyle.WALLET -> WalletHeroCard(
            fonts = fonts,
            intPart = intPart,
            fracPart = fracDigits,
            totalAttended = totalAttended,
            totalConducted = totalConducted,
            skippable = skippable,
            rollNumber = rollNumber,
            progress = progress,
            statusColor = statusColor,
            hasData = hasData,
        )

        ProfileStyle.HOLO -> HoloHeroAttendanceCard(
            fonts = fonts,
            overallPercentage = overallPercentage,
            intPart = intPart,
            fracPart = fracDigits,
            totalAttended = totalAttended,
            totalConducted = totalConducted,
            skippable = skippable,
            progress = progress,
            statusColor = statusColor,
            hasData = hasData,
            tiltEnabled = tiltEnabled,
        )

        ProfileStyle.POSTER -> PosterHeroCard(
            fonts = fonts,
            overallPercentage = overallPercentage,
            intPart = intPart,
            fracPart = fracDigits,
            totalAttended = totalAttended,
            totalConducted = totalConducted,
            skippable = skippable,
            statusColor = statusColor,
            hasData = hasData,
        )
    }
}

@Composable
private fun ClassicHeroCard(
    intPart: String,
    fracPart: String?,
    totalAttended: Int,
    totalConducted: Int,
    progress: Float,
    statusColor: Color,
    hasData: Boolean,
    dataVersion: Int,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
        AnimatedContent(
            targetState = if (hasData) "data:$dataVersion" else "placeholder",
            transitionSpec = {
                (fadeIn(animationSpec = motionTween(Motion.Medium, delayMillis = Motion.Fast)) +
                    scaleIn(
                        initialScale = 0.94f,
                        animationSpec = motionTween(Motion.Medium, delayMillis = Motion.Fast),
                    ) +
                    slideInVertically(
                        animationSpec = motionTween(Motion.Medium, delayMillis = Motion.Fast),
                    ) { it / 4 })
                    .togetherWith(fadeOut(animationSpec = motionTween(Motion.Fast)))
            },
            label = "classicHeroReveal",
        ) { _ ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = intPart,
                        color = TrackerColors.TextPrimary,
                        fontSize = 58.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = FontFamily.Serif,
                        lineHeight = 56.sp,
                    )
                    if (fracPart != null) {
                        Text(
                            text = fracPart,
                            color = statusColor,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Normal,
                            fontFamily = FontFamily.Serif,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Text(
                        text = if (hasData) "$totalAttended / $totalConducted" else "— / —",
                        color = if (hasData) TrackerColors.TextSecondary else TrackerColors.TextSubtle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "classes attended",
                        color = TrackerColors.TextSubtle,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.SansSerif,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        HeroProgressTrack(progress = progress, color = statusColor, heightDp = 1f)
    }
}

/**
 * COVER: Full-width tonal charcoal banner with greeting + name merged inside,
 * plus an overlapping floating stat card with its negative height properly
 * collapsed (no dead gap below).
 */
@Composable
private fun CoverHeroCard(
    fonts: LookFonts,
    greeting: String,
    studentName: String,
    overallPercentage: Double,
    intPart: String,
    fracPart: String?,
    totalAttended: Int,
    totalConducted: Int,
    skippable: Int,
    progress: Float,
    statusColor: Color,
    hasData: Boolean,
    onSettingsClick: () -> Unit,
) {
    val bannerBg = Brush.verticalGradient(listOf(Color(0xFF20242C), Color(0xFF111317)))
    val statusLabel = if (hasData) attendanceStatus(overallPercentage).label else "SYNCING"
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(bannerBg)
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(26.dp))
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 34.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greeting.ifBlank { "OVERALL ATTENDANCE" },
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.6.sp,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = studentName.ifBlank { "Student" },
                        color = Color(0xFFF4F4F5),
                        fontSize = 22.sp,
                        fontWeight = fonts.displayWeight,
                        fontFamily = fonts.display,
                        letterSpacing = (-0.7).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.16f))
                            .border(1.dp, statusColor.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "● $statusLabel",
                            color = statusColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.7.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .pressClickable { onSettingsClick() },
                        contentAlignment = Alignment.Center,
                    ) {
                        SettingsGlyph(color = Color(0xFFF4F4F5))
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = intPart,
                        color = Color(0xFFF4F4F5),
                        fontSize = 60.sp,
                        fontWeight = fonts.numberWeight,
                        fontFamily = fonts.number,
                        lineHeight = 56.sp,
                        letterSpacing = (-2).sp,
                    )
                    Text(
                        text = if (hasData) "${fracPart.orEmpty()}%" else "",
                        color = statusColor,
                        fontSize = 24.sp,
                        fontWeight = fonts.numberWeight,
                        fontFamily = fonts.number,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 9.dp)) {
                    Text(
                        text = if (hasData) "$totalAttended / $totalConducted" else "— / —",
                        color = Color(0xFFE4E4E7),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "classes attended",
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.SansSerif,
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(statusColor),
                )
            }
        }

        // Collapse layout height by overlap amount so there is zero dead gap below.
        val overlap = 20.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .layout { measurable, constraints ->
                    val p = measurable.measure(constraints)
                    val lift = overlap.roundToPx()
                    layout(p.width, (p.height - lift).coerceAtLeast(0)) {
                        p.placeRelative(0, -lift)
                    }
                }
                .clip(RoundedCornerShape(18.dp))
                .background(TrackerColors.SurfaceCard)
                .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "SAFE BUFFER",
                    color = TrackerColors.TextMuted,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (hasData) "$skippable periods" else "—",
                    color = if (hasData && skippable > 0) TrackerColors.SafeEmerald else TrackerColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = fonts.displayWeight,
                    fontFamily = fonts.display,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "MISSED",
                    color = TrackerColors.TextMuted,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (hasData) "${(totalConducted - totalAttended).coerceAtLeast(0)} classes" else "—",
                    color = TrackerColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

/** LANYARD: Physical strap + clasp + inverted monochrome campus ID header band merged with student identity. */
@Composable
private fun LanyardHeroCard(
    fonts: LookFonts,
    intPart: String,
    fracPart: String?,
    totalAttended: Int,
    totalConducted: Int,
    skippable: Int,
    studentName: String,
    branchSemester: String,
    rollNumber: String,
    progress: Float,
    statusColor: Color,
    hasData: Boolean,
    onSettingsClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Strap + metal clasp
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                .background(TrackerColors.SurfaceElevated)
                .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
        )
        Box(
            modifier = Modifier
                .offset(y = (-2).dp)
                .width(24.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(TrackerColors.PureBlack)
                .border(1.5.dp, TrackerColors.TextSecondary, RoundedCornerShape(3.dp)),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val p = measurable.measure(constraints)
                    val lift = 5.dp.roundToPx()
                    layout(p.width, (p.height - lift).coerceAtLeast(0)) {
                        p.placeRelative(0, -lift)
                    }
                }
                .clip(RoundedCornerShape(16.dp))
                .background(TrackerColors.SurfaceCard)
                .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(16.dp)),
        ) {
            // High-contrast inverted monochrome campus ID header band
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TrackerColors.PrimaryWhite)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.PureBlack.copy(alpha = 0.28f)),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = listOfNotNull(branchSemester.ifBlank { null }, rollNumber.ifBlank { null })
                                .joinToString(" · ").ifBlank { "CAMPUS ID · ATTENDANCE" }.uppercase(),
                            color = TrackerColors.PureBlack.copy(alpha = 0.68f),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = studentName.ifBlank { "Student" },
                            color = TrackerColors.PureBlack,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = fonts.display,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .border(1.dp, TrackerColors.PureBlack.copy(alpha = 0.28f), RoundedCornerShape(9.dp))
                            .pressClickable { onSettingsClick() },
                        contentAlignment = Alignment.Center,
                    ) {
                        SettingsGlyph(color = TrackerColors.PureBlack)
                    }
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = intPart,
                            color = TrackerColors.TextPrimary,
                            fontSize = 54.sp,
                            fontWeight = fonts.numberWeight,
                            fontFamily = fonts.number,
                            lineHeight = 52.sp,
                        )
                        Text(
                            text = if (hasData) "${fracPart.orEmpty()}%" else "",
                            color = statusColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fonts.number,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 6.dp)) {
                        Text(
                            text = if (hasData) "$totalAttended / $totalConducted" else "— / —",
                            color = TrackerColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            text = if (hasData) "+$skippable skips" else "syncing",
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LookProgressBar(progress = progress, color = TrackerColors.PrimaryWhite, height = 6.dp, look = ProfileStyle.LANYARD)
            }
        }
    }
}

/** FLIP: Real interactive 3D tap-to-flip double-sided attendance card. */
@Composable
private fun FlipHeroCard(
    fonts: LookFonts,
    intPart: String,
    fracPart: String?,
    totalAttended: Int,
    totalConducted: Int,
    skippable: Int,
    progress: Float,
    statusColor: Color,
    hasData: Boolean,
) {
    var flipped by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = if (AppSettings.motionEnabled) {
            spring(dampingRatio = 0.72f, stiffness = 260f)
        } else {
            motionTween(0)
        },
        label = "homeFlipCard",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            }
            .pressClickable(pressedScale = 0.985f) { flipped = !flipped },
    ) {
        if (rotation <= 90f) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.HERO, look = ProfileStyle.FLIP)
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "01/ FRONT · OVERALL",
                        color = TrackerColors.TextMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.4.sp,
                    )
                    Text(
                        text = "TAP TO FLIP ↻",
                        color = TrackerColors.TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = intPart,
                            color = TrackerColors.TextPrimary,
                            fontSize = 54.sp,
                            fontWeight = fonts.numberWeight,
                            fontFamily = fonts.number,
                            lineHeight = 52.sp,
                        )
                        Text(
                            text = if (hasData) "${fracPart.orEmpty()}%" else "",
                            color = statusColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fonts.number,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 6.dp)) {
                        Text(
                            text = if (hasData) "$skippable skips" else "—",
                            color = TrackerColors.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            text = "buffer left",
                            color = TrackerColors.TextMuted,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LookProgressBar(progress = progress, color = statusColor, height = 5.dp, look = ProfileStyle.FLIP)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { rotationY = 180f }
                    .clip(RoundedCornerShape(16.dp))
                    .background(TrackerColors.SurfaceElevated)
                    .border(1.dp, TrackerColors.BorderFocused, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "BACK · STATS BREAKDOWN",
                        color = TrackerColors.TextMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.4.sp,
                    )
                    Text(
                        text = "↻ FRONT",
                        color = TrackerColors.TextSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    FlipStat("ATTENDED", if (hasData) "$totalAttended" else "—")
                    FlipStat("MISSED", if (hasData) "${(totalConducted - totalAttended).coerceAtLeast(0)}" else "—")
                    FlipStat("TARGET", "${AppSettings.targetPct.toInt()}%")
                    FlipStat("SKIPS", if (hasData) "$skippable" else "—")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun FlipStat(label: String, value: String) {
    Column {
        Text(
            text = label,
            color = TrackerColors.TextMuted,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = TrackerColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** WALLET: True C-cutout ticket with dashed tear line, KPI stub row, and Code128 barcode. */
@Composable
private fun WalletHeroCard(
    fonts: LookFonts,
    intPart: String,
    fracPart: String?,
    totalAttended: Int,
    totalConducted: Int,
    skippable: Int,
    rollNumber: String,
    progress: Float,
    statusColor: Color,
    hasData: Boolean,
) {
    var tearCenterY by remember { mutableStateOf(-1f) }
    val ticketShape = remember {
        TicketCardShape(cornerRadius = 18.dp, notchRadius = 10.dp, notchY = { tearCenterY })
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ticketShape)
            .background(TrackerColors.SurfaceCard)
            .border(1.dp, TrackerColors.HairlineBorderLight, ticketShape),
    ) {
        Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        text = "ATTENDANCE",
                        color = TrackerColors.TextMuted,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.4.sp,
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = intPart,
                            color = TrackerColors.TextPrimary,
                            fontSize = 50.sp,
                            fontWeight = fonts.numberWeight,
                            fontFamily = fonts.number,
                            lineHeight = 48.sp,
                        )
                        Text(
                            text = if (hasData) "${fracPart.orEmpty()}%" else "",
                            color = statusColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fonts.number,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "SAFE SKIPS",
                        color = TrackerColors.TextMuted,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.4.sp,
                    )
                    Text(
                        text = if (hasData) "$skippable" else "—",
                        color = if (hasData && skippable > 0) TrackerColors.SafeEmerald else TrackerColors.TextPrimary,
                        fontSize = 38.sp,
                        fontWeight = fonts.numberWeight,
                        fontFamily = fonts.number,
                        lineHeight = 38.sp,
                    )
                    Text(
                        text = "PERIODS",
                        color = TrackerColors.TextSubtle,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LookProgressBar(progress = progress, color = statusColor, height = 5.dp, look = ProfileStyle.WALLET)
        }

        TicketTearLine(onCenterY = { tearCenterY = it })

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TrackerColors.SurfaceElevated.copy(alpha = 0.65f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("PRESENT", color = TrackerColors.TextMuted, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                    Text(
                        if (hasData) "$totalAttended / $totalConducted" else "— / —",
                        color = TrackerColors.TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TARGET", color = TrackerColors.TextMuted, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                    Text(
                        "${AppSettings.targetPct.toInt()}%",
                        color = TrackerColors.TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("PASS ID", color = TrackerColors.TextMuted, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                    Text(
                        rollNumber.ifBlank { "VIIT-PASS" }.takeLast(6),
                        color = TrackerColors.TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
            CompactBarcodeStrip(code = rollNumber.ifBlank { "VIIT-TRACKER" })
        }
    }
}

@Composable
internal fun CompactBarcodeStrip(code: String, modifier: Modifier = Modifier) {
    val widths = remember(code) { code128Widths(code.uppercase()) }
    val barColor = TrackerColors.TextPrimary.copy(alpha = 0.82f)
    if (widths == null) return
    Canvas(modifier = modifier.fillMaxWidth().height(26.dp)) {
        val totalModules = widths.sum().toFloat()
        val moduleW = size.width / totalModules
        var x = 0f
        widths.forEachIndexed { i, w ->
            val bw = w * moduleW
            if (i % 2 == 0) {
                drawRect(color = barColor, topLeft = Offset(x, 0f), size = Size(bw, size.height))
            }
            x += bw
        }
    }
}

/** HOLO: Device-tilt brushed-titanium foil card with cached specular glare & clear status label. */
@Composable
private fun HoloHeroAttendanceCard(
    fonts: LookFonts,
    overallPercentage: Double,
    intPart: String,
    fracPart: String?,
    totalAttended: Int,
    totalConducted: Int,
    skippable: Int,
    progress: Float,
    statusColor: Color,
    hasData: Boolean,
    tiltEnabled: Boolean = true,
) {
    val tilt = rememberDeviceTilt(enabled = tiltEnabled)
    val isLight = TrackerColors.isLight
    val shape = RoundedCornerShape(20.dp)
    val borderBrush = remember(isLight) {
        Brush.linearGradient(
            listOf(
                if (isLight) Color(0xFF94A3B8) else TitaniumHighlight.copy(alpha = 0.58f),
                Color.Transparent,
                if (isLight) Color(0xFF64748B).copy(alpha = 0.45f) else TitaniumSilver.copy(alpha = 0.42f),
            ),
        )
    }
    val statusText = if (hasData) lookStatusLabel(attendanceStatus(overallPercentage).label, ProfileStyle.HOLO) else "SYNCING"

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compact = maxWidth < 330.dp
        val heroSp = if (compact) 46.sp else 56.sp
        val fracSp = if (compact) 19.sp else 23.sp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val t = tilt.value
                    rotationY = t.x * 5.5f
                    rotationX = -t.y * 4.5f
                    cameraDistance = 14f * density
                }
                .clip(shape)
                .background(TrackerColors.SurfaceCard)
                .drawWithCache {
                    val radius = size.width * 0.65f
                    val glare = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isLight) 0.22f else 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset.Zero,
                        radius = radius,
                    )
                    onDrawWithContent {
                        drawContent()
                        val t = tilt.value
                        val gx = size.width * (0.35f + t.x * 0.45f)
                        val gy = size.height * (0.28f - t.y * 0.4f)
                        translate(left = gx, top = gy) {
                            drawCircle(brush = glare, radius = radius, center = Offset.Zero)
                        }
                    }
                }
                .border(1.2.dp, borderBrush, shape)
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "TITANIUM · $statusText",
                    color = TrackerColors.TextSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasData) "SKIP $skippable" else "—",
                    color = TitaniumHighlight.copy(alpha = if (isLight) 0.85f else 0.9f)
                        .let { if (isLight) TrackerColors.TextSecondary else it },
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = intPart,
                        color = TrackerColors.TextPrimary,
                        fontSize = heroSp,
                        fontWeight = fonts.numberWeight,
                        fontFamily = fonts.number,
                        lineHeight = heroSp * 0.94f,
                        letterSpacing = (-1.5).sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = if (hasData) "${fracPart.orEmpty()}%" else "",
                        color = statusColor,
                        fontSize = fracSp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = fonts.number,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(
                        text = if (hasData) "$totalAttended / $totalConducted" else "— / —",
                        color = TrackerColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "classes attended",
                        color = TrackerColors.TextSubtle,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.SansSerif,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LookProgressBar(progress = progress, color = statusColor, height = 5.dp, look = ProfileStyle.HOLO)
        }
    }
}

/** POSTER: True Anton condensed Swiss print hero with inverted `01 / LIVE` & `SKIP XX` stamps. */
@Composable
private fun PosterHeroCard(
    fonts: LookFonts,
    overallPercentage: Double,
    intPart: String,
    fracPart: String?,
    totalAttended: Int,
    totalConducted: Int,
    skippable: Int,
    statusColor: Color,
    hasData: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(3.dp))
            .background(TrackerColors.SurfaceCard)
            .border(1.5.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(3.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(2.dp))
                    .background(TrackerColors.PrimaryWhite)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "01 / LIVE",
                    color = TrackerColors.PureBlack,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                )
            }
            Text(
                text = if (hasData) attendanceStatus(overallPercentage).label else "SYNC",
                color = statusColor,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val heroSize = if (maxWidth < 320.dp) 68.sp else 84.sp
            val fracSize = if (maxWidth < 320.dp) 28.sp else 36.sp
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = intPart,
                    color = TrackerColors.TextPrimary,
                    fontSize = heroSize,
                    fontWeight = fonts.numberWeight,
                    fontFamily = fonts.number,
                    lineHeight = heroSize * 0.9f,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = if (hasData) "${fracPart.orEmpty()}%" else "",
                    color = TrackerColors.TextPrimary,
                    fontSize = fracSize,
                    fontWeight = fonts.numberWeight,
                    fontFamily = fonts.number,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(TrackerColors.HairlineBorderLight),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (hasData) "$totalAttended / $totalConducted HELD" else "— / — HELD",
                color = TrackerColors.TextSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.5.sp,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(2.dp))
                    .background(TrackerColors.PrimaryWhite)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (hasData) "SKIP $skippable" else "SKIP —",
                    color = TrackerColors.PureBlack,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp,
                )
            }
        }
    }
}

@Composable
private fun HeroProgressTrack(
    progress: Float,
    color: Color,
    heightDp: Float,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(CircleShape)
            .background(TrackerColors.HairlineBorderLight),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .height(heightDp.dp)
                .clip(CircleShape)
                .background(color),
        )
    }
}
