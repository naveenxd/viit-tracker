package com.vignan.tracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The content below the tabs. Each style lays the same fields out in its own way.

/**
 * One labelled value. [wide] values (addresses, notes) take a full row with the
 * label on top; [secret] masks an Aadhaar number; [good] tints a verdict.
 */
internal data class ProfileField(
    val label: String,
    val value: String,
    val wide: Boolean = false,
    val secret: Boolean = false,
    val good: Boolean? = null
) {
    /** Whether the value is long enough to need a row to itself in a grid. */
    val fullRow: Boolean get() = wide || secret || value.length > 18
}

internal data class ProfileBlock(val title: String, val fields: List<ProfileField>)

internal fun field(label: String, value: String?, wide: Boolean = false, good: Boolean? = null) =
    value?.takeIf { it.isNotBlank() }?.let { ProfileField(label, it, wide = wide, good = good) }

/** CGPA summary, then each semester's grades and attendance, newest first. */
internal fun marksBlocks(marks: MarksInfo?): List<ProfileBlock> {
    if (marks == null) return emptyList()
    val summary = ProfileBlock(
        "OVERALL",
        listOfNotNull(
            field("CGPA", marks.cgpa, good = true),
            field("Percentage", marks.percentage.takeIf { it.isNotBlank() }?.let { "$it%" }),
            field("Credits", marks.credits)
        )
    )
    val grades = marks.semesters.asReversed().map { sem ->
        ProfileBlock(
            sem.semester.uppercase(),
            listOfNotNull(field("SGPA", sem.sgpa, good = true), field("Credits", sem.credits)) +
                sem.subjects.mapNotNull { field("${it.name} · ${it.credits} cr", it.grade) }
        )
    }
    val attendance = marks.attendance.asReversed().map { sem ->
        ProfileBlock(
            "${sem.semester.uppercase()} ATTENDANCE",
            listOf(ProfileField("Total", attendanceLine(sem.percentage, sem.attended, sem.held))) +
                sem.subjects.map { ProfileField(it.name, attendanceLine(it.percentage, it.attended, it.held)) }
        )
    }
    return listOf(summary) + grades + attendance
}

private fun attendanceLine(percentage: Double, attended: Int, held: Int) =
    "${formatPercentage(percentage)} · $attended/$held"

/** One section per mentor, entries in the portal's order. */
internal fun counselingBlocks(log: List<CounselingEntry>): List<ProfileBlock> =
    log.groupBy { it.staff }.map { (staff, entries) ->
        ProfileBlock(
            "COUNSELING · ${staff.uppercase()}",
            entries.map { ProfileField(it.date, "${it.query.trim()}\n— ${it.response.trim()}", wide = true) }
        )
    }

/** Pairs neighbouring short fields; long ones stand alone. */
internal fun gridRows(fields: List<ProfileField>): List<List<ProfileField>> {
    val rows = mutableListOf<MutableList<ProfileField>>()
    fields.forEach { f ->
        val last = rows.lastOrNull()
        if (!f.fullRow && last != null && last.size == 1 && !last[0].fullRow) last.add(f)
        else rows.add(mutableListOf(f))
    }
    return rows
}

private val Mono = FontFamily.Monospace
private val Sans = FontFamily.SansSerif

private fun edge() = listOf(Color(0xFFCBD2DC).copy(alpha = 0.5f), Color.Transparent, Color(0xFF5EEAD4).copy(alpha = 0.5f))

/** All sections of one tab. */
@Composable
internal fun ProfileBlocks(blocks: List<ProfileBlock>) {
    val style = LocalProfileStyle.current
    blocks.filter { it.fields.isNotEmpty() }.forEachIndexed { index, block ->
        when (style) {
            ProfileStyle.CLASSIC -> ClassicBlock(block)
            ProfileStyle.COVER -> CoverBlock(block)
            ProfileStyle.LANYARD -> LanyardBlock(block)
            ProfileStyle.FLIP -> FlipBlock(block)
            ProfileStyle.WALLET -> WalletBlock(block)
            ProfileStyle.HOLO -> HoloBlock(block)
            ProfileStyle.POSTER -> PosterBlock(index + 1, block)
            ProfileStyle.AURORA -> AuroraBlock(block)
        }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier, font: FontFamily = Sans, spacing: Float = 1f) =
    Text(
        text.uppercase(), modifier = modifier, color = TrackerColors.TextMuted, fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold, fontFamily = font, letterSpacing = spacing.sp, lineHeight = 13.sp
    )

/** The value of a field in the style's type; handles masking and verdict colour. */
@Composable
private fun Value(
    f: ProfileField,
    modifier: Modifier = Modifier,
    size: Float = 13f,
    weight: FontWeight = FontWeight.Medium,
    font: FontFamily = Sans,
    align: TextAlign = TextAlign.Start
) {
    val color = when (f.good) {
        true -> TrackerColors.SafeEmerald
        false -> TrackerColors.WarningAmber
        null -> TrackerColors.TextPrimary
    }
    var revealed by remember { mutableStateOf(false) }
    val text = if (f.secret) maskedAadhaar(f.value, revealed) else f.value

    @Composable
    fun body(m: Modifier) = Text(
        text, modifier = m, color = color, fontSize = size.sp, fontWeight = weight,
        fontFamily = font, textAlign = align, lineHeight = (size * 1.35f).sp
    )

    if (!f.secret) {
        body(modifier)
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            body(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { revealed = !revealed }
                    .semantics {
                        contentDescription = if (revealed) "Hide Aadhaar number" else "Show Aadhaar number"
                    },
                contentAlignment = Alignment.Center
            ) {
                EyeIcon(
                    revealed = revealed,
                    tint = if (revealed) TrackerColors.PrimaryAccent else TrackerColors.TextSecondary
                )
            }
        }
    }
}

internal fun maskedAadhaar(value: String, revealed: Boolean): String {
    val digits = value.filter { it.isDigit() }
    return when {
        revealed && digits.length == 12 ->
            "${digits.take(4)} ${digits.substring(4, 8)} ${digits.takeLast(4)}"
        revealed -> value
        digits.length >= 4 -> "•••• •••• ${digits.takeLast(4)}"
        else -> "•••• •••• ••••"
    }
}

// ---------------------------------------------------------------- classic

@Composable
private fun ClassicBlock(block: ProfileBlock) = ProfileCard(title = block.title) {
    block.fields.forEach { f ->
        if (f.wide) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label(f.label)
                Value(f)
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    f.label, color = TrackerColors.TextSecondary, fontSize = 12.sp, fontFamily = Sans,
                    lineHeight = 18.sp, modifier = Modifier.weight(0.42f)
                )
                Value(f, Modifier.weight(0.58f))
            }
        }
    }
}

// ---------------------------------------------------------------- cover: magazine spread

@Composable
private fun CoverBlock(block: ProfileBlock) = Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
    Box(Modifier.size(width = 36.dp, height = 5.dp).background(TrackerColors.PrimaryWhite))
    Text(
        block.title.lowercase().replaceFirstChar { it.uppercase() },
        color = TrackerColors.TextPrimary, fontSize = 27.sp, lineHeight = 30.sp,
        fontWeight = FontWeight.Black, fontFamily = Sans, letterSpacing = (-0.8).sp,
        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
    )
    gridRows(block.fields).forEach { row ->
        Box(Modifier.fillMaxWidth().height(1.dp).background(TrackerColors.HairlineBorderLight))
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            row.forEach { f ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Label(f.label)
                    Value(f, size = if (f.value.length > 40) 14f else 18f, weight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- lanyard: printed ID form

@Composable
private fun LanyardBlock(block: ProfileBlock) = ProfileCard(title = block.title) {
    gridRows(block.fields).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { f ->
                // A boxed form field, label printed inside the box.
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Label(f.label, font = Mono)
                    Value(f, size = 13f, weight = FontWeight.SemiBold, font = Mono)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- flip: ruled index card with a folder tab

@Composable
private fun FlipBlock(block: ProfileBlock) = Column(Modifier.fillMaxWidth()) {
    Box(
        Modifier
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .background(TrackerColors.SurfaceElevated)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            block.title, color = TrackerColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            fontFamily = Mono, letterSpacing = 1.5.sp
        )
    }
    val shape = RoundedCornerShape(topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
    val rule = TrackerColors.HairlineBorderLight
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(TrackerColors.SurfaceCard)
            .border(1.dp, TrackerColors.SurfaceElevated, shape)
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        block.fields.forEach { f ->
            val ruled = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        rule, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 8f))
                    )
                }
                .padding(vertical = 10.dp)
            if (f.wide) {
                Column(ruled, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Label(f.label, font = Mono)
                    Value(f)
                }
            } else {
                Row(ruled, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Label(f.label, Modifier.weight(0.4f), font = Mono)
                    Value(f, Modifier.weight(0.6f), weight = FontWeight.Bold, align = TextAlign.End)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- wallet: boarding pass

@Composable
private fun WalletBlock(block: ProfileBlock) = ProfileCard(title = block.title) {
    gridRows(block.fields).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            row.forEachIndexed { index, f ->
                // Second column hugs the right edge, as on a boarding pass.
                val end = index == 1
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = if (end) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Label(f.label, font = Mono)
                    Value(
                        f, size = if (f.fullRow) 14f else 17f, weight = FontWeight.Bold, font = Mono,
                        align = if (end) TextAlign.End else TextAlign.Start
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- holo: collectible stat tiles

@Composable
private fun HoloBlock(block: ProfileBlock) = Column(
    Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val line = Modifier.weight(1f).height(1.dp)
        Box(line.background(Brush.horizontalGradient(listOf(Color.Transparent, TrackerColors.BorderFocused))))
        Text(
            block.title, color = TrackerColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            fontFamily = Mono, letterSpacing = 2.sp, textAlign = TextAlign.Center
        )
        Box(line.background(Brush.horizontalGradient(listOf(TrackerColors.BorderFocused, Color.Transparent))))
    }
    val shape = RoundedCornerShape(16.dp)
    gridRows(block.fields).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { f ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .background(TrackerColors.SurfaceDark)
                        .border(1.dp, Brush.linearGradient(edge()), shape)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
                ) {
                    Label(f.label)
                    Value(f, size = if (f.fullRow) 14f else 17f, weight = FontWeight.ExtraBold, align = TextAlign.Center)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- poster: numbered, oversized

@Composable
private fun PosterBlock(number: Int, block: ProfileBlock) = Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
    Box(Modifier.fillMaxWidth().height(3.dp).background(TrackerColors.PrimaryWhite))
    Text(
        number.toString().padStart(2, '0'),
        color = TrackerColors.TextSubtle, fontSize = 64.sp, lineHeight = 68.sp,
        fontWeight = FontWeight.Black, fontFamily = Sans, letterSpacing = (-3).sp
    )
    Text(
        block.title, color = TrackerColors.TextPrimary, fontSize = 28.sp, lineHeight = 30.sp,
        fontWeight = FontWeight.Black, fontFamily = Sans, letterSpacing = (-1).sp
    )
    block.fields.forEach { f ->
        Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(f.label, spacing = 2f)
            val short = f.value.length <= 18 && !f.wide && !f.secret
            Value(
                if (short) f.copy(value = f.value.uppercase()) else f,
                size = if (short) 30f else 18f,
                weight = if (short) FontWeight.Black else FontWeight.Bold
            )
        }
    }
}

// ---------------------------------------------------------------- aurora: glowing timeline

@Composable
private fun AuroraBlock(block: ProfileBlock) = ProfileCard(title = block.title) {
    val rail = TrackerColors.PrimaryWhite.copy(alpha = 0.18f)
    val dot = TrackerColors.SafeEmerald
    Column {
        block.fields.forEachIndexed { index, f ->
            val last = index == block.fields.lastIndex
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val x = 5.dp.toPx()
                        val y = 7.dp.toPx()
                        if (!last) drawLine(rail, Offset(x, y), Offset(x, size.height + y), 2f)
                        drawCircle(dot.copy(alpha = 0.25f), 6.dp.toPx(), Offset(x, y))
                        drawCircle(dot, 2.5.dp.toPx(), Offset(x, y))
                    }
                    .padding(start = 24.dp, bottom = if (last) 0.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Label(f.label)
                Value(f, size = 15f, weight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------------------------------------------------------- fee balance

/** Outstanding balance, with what was payable and paid, in the style's language. */
@Composable
internal fun ProfileFeeSummary(due: String, payable: String, paid: String, isDue: Boolean) {
    val style = LocalProfileStyle.current
    val tone = if (isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald
    val verdict = if (isDue) "DUES PENDING" else "CLEARED"
    fun amount(s: String) = s.replace(",", "").toDoubleOrNull()
    val total = amount(payable) ?: 0.0
    val share = if (total > 0) ((amount(paid) ?: 0.0) / total).toFloat().coerceIn(0f, 1f) else 0f

    @Composable
    fun big(size: Float, color: Color = TrackerColors.TextPrimary, font: FontFamily = Sans) = Text(
        "₹$due", color = color, fontSize = size.sp, lineHeight = (size * 1.1f).sp,
        fontWeight = FontWeight.Black, fontFamily = font, letterSpacing = (-1).sp, maxLines = 1, softWrap = false
    )

    @Composable
    fun status(modifier: Modifier = Modifier) = Text(
        verdict, modifier = modifier, color = tone, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        fontFamily = Mono, letterSpacing = 1.5.sp
    )

    @Composable
    fun split() = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Label("Total payable")
            Value(ProfileField("", "₹$payable"), size = 15f, weight = FontWeight.Bold)
        }
        Column(horizontalAlignment = Alignment.End) {
            Label("Total paid")
            Value(ProfileField("", "₹$paid", good = true), size = 15f, weight = FontWeight.Bold)
        }
    }

    /** Paid share of the total, as a bar. */
    @Composable
    fun bar() = Box(
        Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(TrackerColors.HairlineBorderLight)
    ) {
        Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(TrackerColors.SafeEmerald))
    }

    when (style) {
        ProfileStyle.COVER -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            status()
            big(46f)
            bar()
            split()
        }

        ProfileStyle.POSTER -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // A solid block of the verdict colour, amount knocked out of it.
            Column(Modifier.fillMaxWidth().background(tone).padding(16.dp)) {
                Text(
                    "YOU OWE", color = TrackerColors.PureBlack, fontSize = 14.sp,
                    fontWeight = FontWeight.Black, fontFamily = Sans, letterSpacing = 2.sp
                )
                big(48f, TrackerColors.PureBlack)
            }
            split()
        }

        ProfileStyle.HOLO, ProfileStyle.AURORA -> ProfileCard(title = null) {
            val track = TrackerColors.HairlineBorderLight
            val ring = TrackerColors.SafeEmerald
            Box(Modifier.size(210.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                    val stroke = 10.dp.toPx()
                    val arc = Size(size.width - stroke, size.height - stroke)
                    val at = Offset(stroke / 2, stroke / 2)
                    drawArc(track, 135f, 270f, false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(ring, 135f, 270f * share, false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Label("Outstanding")
                    big(26f)
                    status()
                }
            }
            split()
        }

        // Receipt: centred amount between two tear lines.
        ProfileStyle.WALLET -> ProfileCard(title = "OUTSTANDING BALANCE") {
            val dash = TrackerColors.HairlineBorderLight

            @Composable
            fun tear() = Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                drawLine(
                    dash, Offset.Zero, Offset(size.width, 0f), strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                )
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                big(34f, font = Mono)
                status(Modifier.padding(top = 4.dp))
            }
            tear()
            split()
        }

        ProfileStyle.LANYARD, ProfileStyle.FLIP, ProfileStyle.CLASSIC -> ProfileCard(title = "OUTSTANDING BALANCE") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                big(28f, font = if (style == ProfileStyle.CLASSIC) Sans else Mono)
                status(
                    Modifier
                        .border(1.5.dp, tone, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .width(104.dp),
                )
            }
            bar()
            split()
        }
    }
}
