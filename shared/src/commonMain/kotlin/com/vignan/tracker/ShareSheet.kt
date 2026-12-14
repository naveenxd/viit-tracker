package com.vignan.tracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.encodeToString

@Composable
internal fun ShareGlyph(modifier: Modifier = Modifier, color: Color = TrackerColors.TextSecondary) {
    Canvas(modifier = modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.5.dp.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // three nodes + links, same weight as settings glyph
        val top = Offset(w * 0.72f, h * 0.22f)
        val left = Offset(w * 0.28f, h * 0.50f)
        val bottom = Offset(w * 0.72f, h * 0.78f)
        drawLine(color, Offset(left.x + sw, left.y - sw * 0.7f), Offset(top.x - sw, top.y + sw * 0.6f), sw, StrokeCap.Round)
        drawLine(color, Offset(left.x + sw, left.y + sw * 0.7f), Offset(bottom.x - sw, bottom.y - sw * 0.6f), sw, StrokeCap.Round)
        drawCircle(color, radius = w * 0.13f, center = top, style = stroke)
        drawCircle(color, radius = w * 0.13f, center = left, style = stroke)
        drawCircle(color, radius = w * 0.13f, center = bottom, style = stroke)
    }
}

@Composable
internal fun ShareSheet(
    title: String,
    subtitle: String,
    fileBase: String,
    csvText: String,
    jsonText: String,
    buildPdf: (() -> ByteArray)? = null,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var generatingPdf by remember { mutableStateOf(false) }
    var expandedFormat by remember { mutableStateOf<ShareFormat?>(null) }
    TrackerSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            Text(title, color = TrackerColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif)
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, color = TrackerColors.TextSubtle, fontSize = 12.sp, fontFamily = FontFamily.SansSerif)
            Spacer(modifier = Modifier.height(16.dp))

            if (buildPdf != null) {
                ShareOptionRow(
                    label = "PDF",
                    hint = if (generatingPdf) "Generating $fileBase.pdf..." else "$fileBase.pdf · printable report",
                    trailing = if (generatingPdf) "..." else "›",
                    onClick = {
                        if (generatingPdf) return@ShareOptionRow
                        generatingPdf = true
                        scope.launch {
                            try {
                                val pdfBytes = withContext(Dispatchers.Default) { buildPdf() }
                                shareBinaryFile(title, "$fileBase.pdf", "application/pdf", pdfBytes)
                                onDismiss()
                            } finally {
                                generatingPdf = false
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            ExpandableShareFormatCard(
                label = "CSV",
                hint = "Plain text or $fileBase.csv",
                expanded = expandedFormat == ShareFormat.CSV,
                onToggle = {
                    expandedFormat = if (expandedFormat == ShareFormat.CSV) null else ShareFormat.CSV
                },
                onShareText = { onDismiss(); shareText(title, csvText) },
                onShareFile = { onDismiss(); shareFile(title, "$fileBase.csv", "text/csv", csvText) },
            )
            Spacer(modifier = Modifier.height(10.dp))
            ExpandableShareFormatCard(
                label = "JSON",
                hint = "Raw text or $fileBase.json",
                expanded = expandedFormat == ShareFormat.JSON,
                onToggle = {
                    expandedFormat = if (expandedFormat == ShareFormat.JSON) null else ShareFormat.JSON
                },
                onShareText = { onDismiss(); shareText(title, jsonText) },
                onShareFile = { onDismiss(); shareFile(title, "$fileBase.json", "application/json", jsonText) },
            )
        }
    }
}

private enum class ShareFormat { CSV, JSON }

@Composable
private fun ExpandableShareFormatCard(
    label: String,
    hint: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onShareText: () -> Unit,
    onShareFile: () -> Unit,
) {
    val iconShape = lookSpecOf(LocalAppLook.current).headerButtonShape
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lookCard(tier = LookSurfaceTier.STANDARD)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable { onToggle() }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(iconShape)
                    .background(TrackerColors.SurfaceElevated)
                    .border(1.dp, TrackerColors.HairlineBorder, iconShape),
                contentAlignment = Alignment.Center
            ) {
                ShareGlyph()
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = TrackerColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif)
                Spacer(modifier = Modifier.height(2.dp))
                Text(hint, color = TrackerColors.TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Text(if (expanded) "−" else "+", color = TrackerColors.TextSubtle, fontSize = 18.sp, fontFamily = FontFamily.SansSerif)
        }
        AnimatedVisibility(visible = expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareModePill("As text", Modifier.weight(1f), onShareText)
                ShareModePill("As file", Modifier.weight(1f), onShareFile)
            }
        }
    }
}

@Composable
private fun ShareModePill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(TrackerColors.SurfaceElevated)
            .border(1.dp, TrackerColors.HairlineBorder, shape)
            .pressClickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = TrackerColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.SansSerif)
    }
}

@Composable
private fun ShareOptionRow(
    label: String,
    hint: String,
    trailing: String = "›",
    onClick: () -> Unit,
) {
    val iconShape = lookSpecOf(LocalAppLook.current).headerButtonShape
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lookCard(tier = LookSurfaceTier.STANDARD)
            .pressClickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(iconShape)
                .background(TrackerColors.SurfaceElevated)
                .border(1.dp, TrackerColors.HairlineBorder, iconShape),
            contentAlignment = Alignment.Center
        ) {
            ShareGlyph()
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = TrackerColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif)
            Spacer(modifier = Modifier.height(2.dp))
            Text(hint, color = TrackerColors.TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Text(trailing, color = TrackerColors.TextSubtle, fontSize = 18.sp, fontFamily = FontFamily.SansSerif)
    }
}

internal fun reportCsv(report: AttendanceReportResponse): String = buildString {
    append("subject,held,attended,percentage\n")
    report.subjects.forEach { s -> append("\"${s.subject.replace("\"", "\"\"")}\",${s.held},${s.attended},${s.percentage}\n") }
    append("total,${report.aggregate.held},${report.aggregate.attended},${report.aggregate.percentage}\n")
}

internal fun reportJson(report: AttendanceReportResponse): String = AppJson.encodeToString(report)

internal fun registerCsv(register: AttendanceRegisterResponse): String = buildString {
    append("date,subject,status,held,attended,absent\n")
    register.subjects.forEach { sub ->
        sub.log.forEach { d -> append("${d.date},\"${sub.subject.replace("\"", "\"\"")}\",${d.status},${d.held},${d.attended},${d.absent}\n") }
    }
}

internal fun registerJson(register: AttendanceRegisterResponse): String = AppJson.encodeToString(register)
