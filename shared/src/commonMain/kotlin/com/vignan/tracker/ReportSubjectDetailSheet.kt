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
    val baseColor = reportStatusColor(subject.percentage)

    // Hydrate register history from in-memory cache or durable cache
    var register by remember { mutableStateOf(RegisterCache.cached) }
    LaunchedEffect(subject.subject) {
        if (register == null) {
            repository.getCachedRegisterEntry()?.let { entry ->
                register = entry.response
                RegisterCache.update(entry.response, entry.fetchedAtMs)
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
    val historyPresent = remember(history) {
        history.sumOf { d -> d.status.count { it.uppercaseChar() == 'P' } }
    }
    val historyAbsent = remember(history) {
        history.sumOf { d -> d.status.count { it.uppercaseChar() == 'A' } }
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

            // Current numbers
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
                        text = if (history.isNotEmpty()) "${historyPresent}P · ${historyAbsent}A · ${history.size}d" else "FROM REGISTER",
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

