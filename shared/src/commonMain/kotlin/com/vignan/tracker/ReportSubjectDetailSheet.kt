package com.vignan.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil

// ---------------------------------------------------------------- subject drill-down sheet

internal fun classesNeededForTarget(
    attended: Int,
    held: Int,
    targetPct: Double = AppSettings.targetPct
): Int {
    val target = normalizeTargetPct(targetPct)
    if (held <= 0 || attended * 100.0 / held >= target) return 0
    if (target >= 100.0) return 0
    val needed = ceil((target * held - 100.0 * attended) / (100.0 - target)).toInt()
    return needed.coerceAtLeast(0)
}

private fun matchRegisterSubject(
    subjectName: String,
    register: AttendanceRegisterResponse
): RegisterSubjectLog? {
    val norm = subjectName.trim().uppercase()
    val short = norm.split(" - ").first().trim()
    return register.subjects.firstOrNull { log ->
        val logNorm = log.subject.trim().uppercase()
        val logShort = logNorm.split(" - ").first().trim()
        logNorm == norm ||
            (short.length >= 2 && logShort == short) ||
            (norm.length >= 4 && (logNorm.contains(norm) || norm.contains(logNorm)))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportSubjectDetailSheet(
    subject: ReportSubject,
    repository: AttendanceRepository,
    onDismiss: () -> Unit
) {
    val target = normalizeTargetPct(AppSettings.targetPct)
    val baseColor = reportStatusColor(subject.percentage)
    val skippable = skippablePeriods(subject.attended, subject.held, target)
    val needed = classesNeededForTarget(subject.attended, subject.held, target)

    // Mini interactive simulator: miss or attend next N classes
    var simulateAttend by remember(subject.subject) { mutableStateOf(needed > 0) }
    var simCount by remember(subject.subject) { mutableIntStateOf(if (needed > 0) 1 else 1) }

    val simAttended = if (simulateAttend) subject.attended + simCount else subject.attended
    val simHeld = subject.held + simCount
    val simPct = if (simHeld > 0) simAttended * 100.0 / simHeld else 0.0
    val simColor = reportStatusColor(simPct)
    val simDelta = simPct - subject.percentage

    // Hydrate register history from in-memory cache or durable cache
    var register by remember { mutableStateOf(RegisterCache.cached) }
    LaunchedEffect(subject.subject) {
        if (register == null) {
            repository.getCachedRegister()?.let {
                register = it
                RegisterCache.cached = it
            }
        }
    }
    val history = remember(register, subject.subject) {
        register?.let { reg ->
            matchRegisterSubject(subject.subject, reg)
                ?.log
                ?.filter { it.held > 0 }
                ?.reversed()
                ?.take(18)
        }.orEmpty()
    }

    TrackerSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SUBJECT BREAKDOWN",
                        color = TrackerColors.TextMuted,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                    ReportStatusPill(percentage = subject.percentage)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subject.subject,
                    color = TrackerColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Current numbers + target buffer/recovery
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.INSET)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "${formatPercentage(subject.percentage)}%",
                        color = baseColor,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${subject.attended} / ${subject.held}",
                            color = TrackerColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "missed ${(subject.held - subject.attended).coerceAtLeast(0)}",
                            color = TrackerColors.TextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                ReportProgressBar(fraction = subject.percentage / 100.0, color = baseColor, height = 5)
                Text(
                    text = when {
                        subject.held <= 0 -> "No classes recorded yet."
                        needed > 0 -> "Attend the next $needed consecutive class${if (needed == 1) "" else "es"} to reach ${target.toInt()}%."
                        skippable > 0 -> "You can safely skip $skippable class${if (skippable == 1) "" else "es"} and stay at ≥ ${target.toInt()}%."
                        else -> "Right on the ${target.toInt()}% line — missing the next class drops you below target."
                    },
                    color = if (needed > 0) TrackerColors.DangerRose else TrackerColors.TextSecondary,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }

            // Mini simulator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.INSET)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "WHAT IF I...",
                    color = TrackerColors.TextMuted,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SimToggleChip(
                        label = "MISS NEXT",
                        selected = !simulateAttend,
                        accent = TrackerColors.DangerRose,
                        onClick = { simulateAttend = false },
                        modifier = Modifier.weight(1f)
                    )
                    SimToggleChip(
                        label = "ATTEND NEXT",
                        selected = simulateAttend,
                        accent = TrackerColors.SafeEmerald,
                        onClick = { simulateAttend = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1, 2, 3, 5).forEach { count ->
                        val active = simCount == count
                        val simChipShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(simChipShape)
                                .background(if (active) TrackerColors.PrimaryWhite else TrackerColors.SurfaceDark)
                                .border(
                                    1.dp,
                                    if (active) TrackerColors.PrimaryWhite else TrackerColors.HairlineBorder,
                                    simChipShape
                                )
                                .pressClickable { simCount = count },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+$count",
                                color = if (active) TrackerColors.PureBlack else TrackerColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$simAttended / $simHeld classes",
                        color = TrackerColors.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val sign = if (simDelta >= 0) "+" else ""
                        Text(
                            text = "$sign${formatPercentage(simDelta)}%",
                            color = if (simDelta >= 0) TrackerColors.SafeEmerald else TrackerColors.DangerRose,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${formatPercentage(simPct)}%",
                            color = simColor,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Recent Register history
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lookCard(tier = LookSurfaceTier.INSET)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RECENT HISTORY",
                        color = TrackerColors.TextMuted,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = if (history.isNotEmpty()) "${history.size} days" else "FROM REGISTER",
                        color = TrackerColors.TextSubtle,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (history.isEmpty()) {
                    Text(
                        text = "Open the Register tab once to cache day-by-day history for this subject.",
                        color = TrackerColors.TextSubtle,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        history.forEach { day ->
                            val token = day.status.trim().uppercase().replace(" ", "")
                            val hasAbsent = token.contains('A')
                            val accent = if (hasAbsent) TrackerColors.DangerRose else TrackerColors.SafeEmerald
                            val histShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
                            Box(
                                modifier = Modifier
                                    .clip(histShape)
                                    .background(accent.copy(alpha = 0.13f))
                                    .border(1.dp, accent.copy(alpha = 0.42f), histShape)
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${day.date} · $token",
                                    color = accent,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimToggleChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else TrackerColors.SurfaceDark)
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.6f) else TrackerColors.HairlineBorder,
                shape
            )
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else TrackerColors.TextMuted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.6.sp
        )
    }
}

