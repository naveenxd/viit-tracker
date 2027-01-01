package com.vignan.tracker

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// ---------------------------------------------------------------- raw view

private val RAW_SUBJECT_COL_W = 108.dp
private val RAW_ROW_H = 34.dp
private val RAW_HEADER_H = 42.dp
// Floor width: enough for the "DD/MM" column header, the widest thing a narrow
// column must show. Tokens wider than this stretch the whole column.
private val RAW_MIN_CELL_W = 36.dp
// Totals columns (ATT/HELD and %), sized for their widest values at 10.sp
// mono: "100/100" and "100.00" plus cell padding. They trail at the end of the
// scroll by default, or pin right via AppSettings.registerTotalsPinned.
private val RAW_TOTALS_COL_W = 54.dp
private val RAW_PCT_COL_W = 48.dp

/**
 * The untouched matrix: a fixed subject column on the left, dates scrolling
 * horizontally on the right. The whole right side is a LazyRow of date columns,
 * so only the visible columns are ever composed — a long semester no longer
 * builds the entire grid on switch.
 *
 * Width is per COLUMN, not global: a date whose longest token is "PPP" grows,
 * a date of bare "P"s stays at the header floor. Cells in a column must share a
 * width or the rows would misalign, so the column takes its widest token.
 *
 * The per-subject totals the portal now ships (attended/held + percentage)
 * default to the END of the scroll — two more columns after the last date.
 * AppSettings.registerTotalsPinned, flipped from Settings, pins them to the
 * right edge instead (they then stay put while the dates scroll underneath,
 * same as the frozen subject column on the left).
 *
 * Vertically the whole matrix scrolls inside the card: a student with many
 * subjects would otherwise overflow the screen.
 */
@Composable
internal fun RegisterRawView(register: AttendanceRegisterResponse) {
    val dates = register.datesTracked
    val subjects = register.subjects
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.35f)
    val rowH = RAW_ROW_H * fontScale
    val headerH = RAW_HEADER_H * fontScale
    val totalsColW = RAW_TOTALS_COL_W * fontScale
    val pctColW = RAW_PCT_COL_W * fontScale

    // Totals placement (Settings-driven); read here so flipping it recomposes.
    val totalsPinned = AppSettings.registerTotalsPinned
    // Full grid height: header row plus one row per subject.
    val gridHeight = headerH + rowH * subjects.size

    // date -> subject -> status token, for O(1) cell lookup while drawing rows.
    val cellLookup = remember(register) {
        subjects.associate { s -> s.subject to s.log.associate { it.date to it.status } }
    }

    // Per-column width from that date's widest token, floored to the header.
    // Short days stay narrow instead of every column paying the global max.
    val columnWidths = remember(register, fontScale) {
        val minW = RAW_MIN_CELL_W * fontScale
        dates.associateWith { date ->
            val widest = subjects.maxOfOrNull { s ->
                cellLookup[s.subject]?.get(date)?.trim()?.length ?: 0
            } ?: 0
            val estimated = ((widest * 7).dp + 12.dp) * fontScale
            if (estimated > minW) estimated else minW
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val subjectColW = (maxWidth * 0.28f).coerceIn(82.dp, RAW_SUBJECT_COL_W)

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Vertical scroll: many subjects push rows past the bottom of the
            // card, so the whole matrix (header row included) scrolls up.
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MATRIX",
                color = TrackerColors.TextMuted,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "${subjects.size} subjects  ·  ${dates.size} days  →",
                color = TrackerColors.TextSubtle,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .lookCard(tier = LookSurfaceTier.STANDARD)
                .padding(bottom = 10.dp)
        ) {
            // Frozen left column — subject names, one per row.
            Column(modifier = Modifier.width(subjectColW)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerH)
                        .padding(start = 14.dp, end = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "SUBJECT",
                        color = TrackerColors.TextMuted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                }
                subjects.forEach { subject ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowH)
                            .padding(start = 14.dp, end = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = registerShortName(subject.subject),
                            color = TrackerColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Hairline divider between the frozen column and the scrolling grid.
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(gridHeight)
                    .background(TrackerColors.HairlineBorder)
            )

            // Scrolling grid: one LazyRow item per date, each holding that day's
            // header plus a cell for every subject. Only visible dates compose.
            // weight(1f): flexes into whatever width remains after the fixed
            // columns (subject, plus the totals when pinned) are measured, so
            // nothing gets squeezed.
            LazyRow(
                modifier = Modifier
                    .weight(1f)
                    .height(gridHeight),
                contentPadding = PaddingValues(end = 12.dp)
            ) {
                items(dates, key = { it }) { date ->
                    val columnWidth = columnWidths[date] ?: (RAW_MIN_CELL_W * fontScale)
                    Column(modifier = Modifier.width(columnWidth)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headerH),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = date,
                                color = TrackerColors.TextMuted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        subjects.forEach { subject ->
                            RawStatusCell(
                                status = cellLookup[subject.subject]?.get(date) ?: "-",
                                width = columnWidth,
                                rowHeight = rowH
                            )
                        }
                    }
                }

                // Totals trail the scroll by default: after the last date,
                // separated by the same hairlines as the pinned layout.
                if (!totalsPinned) {
                    item(key = "atted-held") {
                        Row(modifier = Modifier.height(gridHeight)) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(gridHeight)
                                    .background(TrackerColors.HairlineBorder)
                            )
                            // ATT/HELD — the portal-printed "32/34" per subject.
                            RawTotalsColumn(
                                header = "ATT/\nHELD",
                                width = totalsColW,
                                headerHeight = headerH,
                                rowHeight = rowH,
                                subjects = subjects
                            ) { subject ->
                                subject.attendedHeld.ifBlank { "${subject.attended}/${subject.held}" }
                            }
                        }
                    }
                    item(key = "percent") {
                        Row(modifier = Modifier.height(gridHeight)) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(gridHeight)
                                    .background(TrackerColors.HairlineBorder)
                            )
                            // Trailing percentage column — fixed 2-decimal portal style.
                            RawTotalsColumn(
                                header = "%",
                                width = pctColW,
                                headerHeight = headerH,
                                rowHeight = rowH,
                                subjects = subjects
                            ) { subject ->
                                fixedTwoDecimals(subject.percentage)
                            }
                        }
                    }
                }
            }

            if (totalsPinned) {
                // Hairline divider between the scrolling grid and the pinned totals.
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(gridHeight)
                        .background(TrackerColors.HairlineBorder)
                )

                // Pinned ATT/HELD column — the portal-printed "32/34" per subject.
                RawTotalsColumn(
                    header = "ATT/\nHELD",
                    width = totalsColW,
                    headerHeight = headerH,
                    rowHeight = rowH,
                    subjects = subjects
                ) { subject ->
                    subject.attendedHeld.ifBlank { "${subject.attended}/${subject.held}" }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(gridHeight)
                        .background(TrackerColors.HairlineBorder)
                )

                // Pinned percentage column — fixed 2-decimal portal style.
                RawTotalsColumn(
                    header = "%",
                    width = pctColW,
                    headerHeight = headerH,
                    rowHeight = rowH,
                    subjects = subjects
                ) { subject ->
                    fixedTwoDecimals(subject.percentage)
                }
            }
        }

        Spacer(modifier = Modifier.height(96.dp))
    }
    }
}

/**
 * A pinned (non-scrolling) matrix column: header plus one centered value per
 * subject, sharing the grid's row metrics so the rows stay aligned.
 */
@Composable
private fun RawTotalsColumn(
    header: String,
    width: Dp,
    headerHeight: Dp,
    rowHeight: Dp,
    subjects: List<RegisterSubjectLog>,
    value: (RegisterSubjectLog) -> String
) {
    Column(modifier = Modifier.width(width)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = header,
                color = TrackerColors.TextMuted,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
        subjects.forEach { subject ->
            Box(
                modifier = Modifier
                    .width(width)
                    .height(rowHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = value(subject),
                    color = TrackerColors.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/** Portal-style fixed 2-decimal percent: 77.777 → "77.78", 100.0 → "100.00". */
private fun fixedTwoDecimals(value: Double): String {
    val hundredths = (value * 100).roundToInt()
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
}

/** One matrix cell: a P/A token tinted by outcome; "–" for no class that day. */
@Composable
private fun RawStatusCell(status: String, width: Dp, rowHeight: Dp) {
    val normalized = status.trim().uppercase().replace(" ", "")
    val hasClass = normalized.any { it == 'P' || it == 'A' }
    val wasAbsent = normalized.any { it == 'A' }
    val accent = when {
        !hasClass -> TrackerColors.TextSubtle
        wasAbsent -> TrackerColors.DangerRose
        else -> TrackerColors.SafeEmerald
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(rowHeight),
        contentAlignment = Alignment.Center
    ) {
        Text(
            // softWrap off + a width sized to the longest token: a long run stays
            // on one line and is never clipped or wrapped mid-token.
            text = if (hasClass) normalized else "–",
            color = accent,
            fontSize = 10.sp,
            fontWeight = if (hasClass) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(if (hasClass) accent.copy(alpha = 0.12f) else Color.Transparent)
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

