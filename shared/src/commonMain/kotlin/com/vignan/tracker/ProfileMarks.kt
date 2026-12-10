package com.vignan.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The Marks tab: overall score, a semester chart that doubles as the picker,
// then one semester at a time with grades and attendance on the same line.

/** A subject of one semester. [grade] is null until results are out. */
internal data class SubjectView(
    val name: String,
    val grade: String?,
    val credits: String?,
    val attendance: PastSubjectAttendance?
)

internal data class SemesterView(
    val label: String,
    val results: SemesterMarks?,
    val attendance: SemesterAttendance?,
    val subjects: List<SubjectView>,
    /** Attendance rows with no grade of their own: tests, library, counselling. */
    val others: List<PastSubjectAttendance>
) {
    val numeral: String get() = label.substringBefore(' ')
}

private val NUMERALS = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII")

/** Marks and attendance joined per semester, oldest first. */
internal fun semesterViews(marks: MarksInfo): List<SemesterView> {
    fun key(name: String) = name.filterNot { it.isWhitespace() }.uppercase()
    return (marks.semesters.map { it.semester } + marks.attendance.map { it.semester })
        .distinct()
        .sortedBy { NUMERALS.indexOf(it.substringBefore(' ')) }
        .map { label ->
            val results = marks.semesters.firstOrNull { it.semester == label }
            val attendance = marks.attendance.firstOrNull { it.semester == label }
            val rows = attendance?.subjects.orEmpty()
            val subjects = results?.subjects?.map { mark ->
                SubjectView(mark.name, mark.grade, mark.credits, rows.firstOrNull { key(it.name) == key(mark.name) })
            } ?: rows.map { SubjectView(it.name, null, null, it) }
            val used = subjects.map { key(it.name) }.toSet()
            SemesterView(label, results, attendance, subjects, rows.filterNot { key(it.name) in used })
        }
}

private val Mono = FontFamily.Monospace
private val Sans = FontFamily.SansSerif
private val Teal = Color(0xFF5EEAD4)
private val Silver = Color(0xFFCBD2DC)

private fun gradeColor(grade: String?): Color = when (grade?.uppercase()) {
    "S", "A" -> TrackerColors.SafeEmerald
    "B" -> TrackerColors.PrimaryAccent
    "C", "D" -> TrackerColors.TextPrimary
    "E" -> TrackerColors.WarningAmber
    "F", "AB" -> TrackerColors.DangerRose
    else -> TrackerColors.TextMuted
}

private fun attendanceColor(percentage: Double): Color = when {
    percentage >= 75 -> TrackerColors.TextSecondary
    percentage >= 65 -> TrackerColors.WarningAmber
    else -> TrackerColors.DangerRose
}

/** "3.0 cr · 85% · 69/81", whichever parts exist. */
private fun SubjectView.detail(): String = listOfNotNull(
    credits?.takeIf { it.isNotBlank() }?.let { "$it cr" },
    attendance?.let { "${formatPercentage(it.percentage)} · ${it.attended}/${it.held}" }
).joinToString("  ·  ")

private fun SubjectView.detailColor(): Color =
    attendance?.let { attendanceColor(it.percentage) } ?: TrackerColors.TextMuted

@Composable
private fun Words(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    color: Color = TrackerColors.TextPrimary,
    weight: FontWeight = FontWeight.Medium,
    font: FontFamily = Sans,
    spacing: Float = 0f,
    align: TextAlign = TextAlign.Start
) = Text(
    text, modifier = modifier, color = color, fontSize = size.sp, fontWeight = weight, fontFamily = font,
    letterSpacing = spacing.sp, textAlign = align, lineHeight = (size * 1.3f).sp
)

@Composable
internal fun ProfileMarks(marks: MarksInfo) {
    val style = LocalProfileStyle.current
    val views = semesterViews(marks)
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    // Open on the newest semester that has results.
    val current = views.firstOrNull { it.label == picked }
        ?: views.lastOrNull { it.results != null }
        ?: views.lastOrNull()
        ?: return

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Overview(style, marks)
        Trend(style, views, current) { picked = it.label }
        SemesterBlock(style, current)
        if (current.others.isNotEmpty()) OtherClasses(current.others)
    }
}

// ---------------------------------------------------------------- overall score

@Composable
private fun Overview(style: ProfileStyle, marks: MarksInfo) {
    val cgpa = marks.cgpa.ifBlank { "—" }
    val stats = listOfNotNull(
        marks.percentage.takeIf { it.isNotBlank() }?.let { "PERCENTAGE" to "$it%" },
        marks.credits.takeIf { it.isNotBlank() }?.let { "CREDITS" to it }
    )

    @Composable
    fun stat(label: String, value: String, modifier: Modifier = Modifier, font: FontFamily = Sans, align: TextAlign = TextAlign.Start) =
        Column(modifier) {
            Words(label, 9f, Modifier.fillMaxWidth(), TrackerColors.TextMuted, FontWeight.SemiBold, font, 1f, align)
            Words(value, 17f, Modifier.fillMaxWidth(), weight = FontWeight.Bold, font = font, align = align)
        }

    @Composable
    fun statRow(font: FontFamily = Sans) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        stats.forEach { (label, value) -> stat(label, value, Modifier.weight(1f), font) }
    }

    when (style) {
        ProfileStyle.CLASSIC -> ProfileCard(title = "OVERALL") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column {
                    Words(cgpa, 40f, color = TrackerColors.SafeEmerald, weight = FontWeight.Bold)
                    Words("CGPA", 9f, color = TrackerColors.TextMuted, spacing = 2f)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    stats.forEach { (label, value) -> stat(label, value) }
                }
            }
        }

        ProfileStyle.COVER -> Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Box(Modifier.size(width = 36.dp, height = 5.dp).background(TrackerColors.PrimaryWhite))
            Words(cgpa, 82f, weight = FontWeight.Black, spacing = -4f)
            Words("Cumulative grade point average", 13f, color = TrackerColors.TextMuted, weight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            statRow()
        }

        // Boxed form fields, as on the printed ID.
        ProfileStyle.LANYARD -> ProfileCard(title = "TRANSCRIPT") {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("CGPA" to cgpa) + stats).forEach { (label, value) ->
                    val shape = RoundedCornerShape(10.dp)
                    stat(
                        label, value,
                        Modifier.weight(1f).fillMaxHeight()
                            .border(1.dp, TrackerColors.HairlineBorderLight, shape)
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        Mono, TextAlign.Center
                    )
                }
            }
        }

        // Score circled in red pen.
        ProfileStyle.FLIP -> ProfileCard(title = "TRANSCRIPT") {
            val pen = TrackerColors.DangerRose
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .drawBehind {
                        drawOval(pen, style = Stroke(2.dp.toPx()))
                        drawArc(pen, -20f, 120f, false, Offset(-5f, 4f), size, style = Stroke(1.dp.toPx()))
                    }
                    .padding(horizontal = 34.dp, vertical = 12.dp)
            ) {
                Words(cgpa, 38f, weight = FontWeight.Bold, font = Mono)
            }
            Words("CGPA", 10f, Modifier.fillMaxWidth(), TrackerColors.TextMuted, font = Mono, spacing = 3f, align = TextAlign.Center)
            statRow(Mono)
        }

        ProfileStyle.WALLET -> ProfileCard(title = "GRADE PASS") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Words(cgpa, 52f, weight = FontWeight.Black, font = Mono, spacing = -2f)
                Words("CGPA", 12f, Modifier.padding(bottom = 12.dp), TrackerColors.TextMuted, font = Mono, spacing = 3f)
            }
            Tear()
            statRow(Mono)
        }

        ProfileStyle.HOLO, ProfileStyle.AURORA -> ProfileCard(title = null) {
            val track = TrackerColors.HairlineBorderLight
            val fill = if (style == ProfileStyle.HOLO) Brush.sweepGradient(listOf(Teal, Silver, Teal))
            else Brush.sweepGradient(listOf(TrackerColors.SafeEmerald, TrackerColors.SafeEmerald))
            val share = ((cgpa.toFloatOrNull() ?: 0f) / 10f).coerceIn(0f, 1f)
            Column(
                Modifier.align(Alignment.CenterHorizontally).size(170.dp).drawBehind {
                    val stroke = 10.dp.toPx()
                    val arc = Size(size.width - stroke, size.height - stroke)
                    val at = Offset(stroke / 2, stroke / 2)
                    drawArc(track, 135f, 270f, false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(fill, 135f, 270f * share, false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Words(cgpa, 40f, weight = FontWeight.Black)
                Words("CGPA", 10f, color = TrackerColors.TextMuted, font = Mono, spacing = 3f)
            }
            statRow()
        }

        ProfileStyle.POSTER -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth().background(TrackerColors.PrimaryWhite).padding(16.dp)) {
                Words("CGPA", 16f, color = TrackerColors.PureBlack, weight = FontWeight.Black, spacing = 4f)
                Words(cgpa, 86f, color = TrackerColors.PureBlack, weight = FontWeight.Black, spacing = -5f)
            }
            statRow()
        }
    }
}

@Composable
private fun Tear() {
    val dash = TrackerColors.HairlineBorderLight
    Box(
        Modifier.fillMaxWidth().height(2.dp).drawBehind {
            drawLine(
                dash, Offset.Zero, Offset(size.width, 0f), strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
            )
        }
    )
}

// ---------------------------------------------------------------- semester chart / picker

@Composable
private fun Trend(style: ProfileStyle, views: List<SemesterView>, current: SemesterView, onPick: (SemesterView) -> Unit) =
    ProfileCard(title = "SEMESTERS") {
        val shape = when (style) {
            ProfileStyle.COVER, ProfileStyle.POSTER, ProfileStyle.FLIP -> RoundedCornerShape(0.dp)
            ProfileStyle.LANYARD, ProfileStyle.AURORA -> RoundedCornerShape(14.dp)
            else -> RoundedCornerShape(6.dp)
        }
        val font = if (style == ProfileStyle.WALLET || style == ProfileStyle.FLIP || style == ProfileStyle.LANYARD) Mono else Sans
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            views.forEach { view ->
                val on = view.label == current.label
                val sgpa = view.results?.sgpa?.toFloatOrNull()
                val fill = when {
                    !on -> Brush.verticalGradient(listOf(TrackerColors.SurfaceElevated, TrackerColors.SurfaceElevated))
                    style == ProfileStyle.HOLO -> Brush.verticalGradient(listOf(Teal, Silver))
                    style == ProfileStyle.AURORA -> Brush.verticalGradient(
                        listOf(TrackerColors.SafeEmerald, TrackerColors.SafeEmerald.copy(alpha = 0.25f))
                    )
                    else -> Brush.verticalGradient(listOf(TrackerColors.PrimaryWhite, TrackerColors.PrimaryWhite))
                }
                Column(
                    Modifier
                        .weight(1f)
                        .pressClickable { onPick(view) }
                        .semantics {
                            selected = on
                            contentDescription = "${view.label}, " +
                                (view.results?.let { "SGPA ${it.sgpa}" } ?: "results awaited")
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Words(
                        view.results?.sgpa?.takeIf { it.isNotBlank() } ?: "—", 11f,
                        color = if (on) TrackerColors.TextPrimary else TrackerColors.TextMuted,
                        weight = FontWeight.Bold, font = font
                    )
                    // Height on the full 0–10 scale, so the bars compare honestly.
                    Box(
                        Modifier
                            .fillMaxWidth(0.78f)
                            .height((((sgpa ?: 0f) / 10f).coerceIn(0f, 1f) * 78f).coerceAtLeast(10f).dp)
                            .clip(shape)
                            .background(fill)
                    )
                    Words(
                        view.numeral, 11f,
                        color = if (on) TrackerColors.TextPrimary else TrackerColors.TextMuted,
                        weight = if (on) FontWeight.Black else FontWeight.Medium, font = font
                    )
                }
            }
        }
    }

// ---------------------------------------------------------------- one semester

/** "SGPA 8.93 · 20.5/20.5 credits · 78% attendance". */
private fun SemesterView.summary(): String = listOfNotNull(
    results?.let { "SGPA ${it.sgpa.ifBlank { "—" }}" } ?: "Results awaited",
    results?.credits?.takeIf { it.isNotBlank() }?.let { "$it credits" },
    attendance?.let { "${formatPercentage(it.percentage)} attendance" }
).joinToString("  ·  ")

@Composable
private fun SemesterBlock(style: ProfileStyle, view: SemesterView) {
    val title = view.label.uppercase()

    @Composable
    fun summary(font: FontFamily = Sans) =
        Words(view.summary(), 11f, color = TrackerColors.TextMuted, font = font)

    @Composable
    fun card(font: FontFamily = Sans, body: @Composable ColumnScope.() -> Unit) = ProfileCard(title = title) {
        summary(font)
        body()
    }

    // Styles without a box put their own heading on the page.
    @Composable
    fun open(heading: Float, body: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Words(view.label, heading, weight = FontWeight.Black, spacing = -1f)
        summary()
        Spacer(Modifier.height(8.dp))
        body()
    }

    when (style) {
        ProfileStyle.CLASSIC -> card { view.subjects.forEach { ClassicSubject(it) } }
        ProfileStyle.COVER -> open(28f) { view.subjects.forEach { CoverSubject(it) } }
        ProfileStyle.LANYARD -> card(Mono) { Grid(view.subjects, 2) { s, m -> LanyardSubject(s, m) } }
        ProfileStyle.FLIP -> card(Mono) { view.subjects.forEach { FlipSubject(it) } }
        ProfileStyle.WALLET -> card(Mono) { WalletTable(view.subjects) }
        ProfileStyle.HOLO -> card { Grid(view.subjects, 3) { s, m -> HoloSubject(s, m) } }
        ProfileStyle.POSTER -> open(34f) { view.subjects.forEach { PosterSubject(it) } }
        ProfileStyle.AURORA -> card { view.subjects.forEach { AuroraSubject(it) } }
    }
}

@Composable
private fun ClassicSubject(s: SubjectView) = Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    val color = gradeColor(s.grade)
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Words(s.grade ?: "—", 15f, color = color, weight = FontWeight.Bold)
    }
    Column(Modifier.weight(1f)) {
        Words(s.name, 13f, weight = FontWeight.SemiBold)
        Words(s.detail(), 11f, color = s.detailColor())
    }
}

@Composable
private fun CoverSubject(s: SubjectView) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(TrackerColors.HairlineBorderLight))
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(s.grade ?: "—", 30f, Modifier.width(48.dp), gradeColor(s.grade), FontWeight.Black, spacing = -1f)
        Column(Modifier.weight(1f)) {
            Words(s.name, 16f, weight = FontWeight.ExtraBold)
            Words(s.detail(), 11f, color = s.detailColor())
        }
    }
}

/** Two or three tiles a row; a short last row keeps the same tile width. */
@Composable
private fun Grid(subjects: List<SubjectView>, columns: Int, tile: @Composable (SubjectView, Modifier) -> Unit) {
    subjects.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun LanyardSubject(s: SubjectView, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val color = gradeColor(s.grade)
    Column(
        modifier.border(1.dp, TrackerColors.HairlineBorderLight, shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Words(s.name, 12f, Modifier.weight(1f), weight = FontWeight.Bold, font = Mono)
            // Rubber-stamp grade.
            Box(Modifier.size(34.dp).border(2.dp, color, CircleShape), contentAlignment = Alignment.Center) {
                Words(s.grade ?: "—", 13f, color = color, weight = FontWeight.Black, font = Mono)
            }
        }
        Words(s.detail(), 10f, color = s.detailColor(), font = Mono)
    }
}

@Composable
private fun FlipSubject(s: SubjectView) {
    val rule = TrackerColors.HairlineBorderLight
    val color = gradeColor(s.grade)
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    rule, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 8f))
                )
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Words(s.name, 13f, weight = FontWeight.Bold, font = Mono)
            Words(s.detail(), 10f, color = s.detailColor(), font = Mono)
        }
        Box(
            Modifier.size(width = 46.dp, height = 34.dp).drawBehind { drawOval(color, style = Stroke(1.5.dp.toPx())) },
            contentAlignment = Alignment.Center
        ) {
            Words(s.grade ?: "—", 15f, color = color, weight = FontWeight.Bold, font = Mono)
        }
    }
}

/** A boarding-pass manifest: one header, one aligned line per subject. */
@Composable
private fun WalletTable(subjects: List<SubjectView>) {
    @Composable
    fun line(name: String, credits: String, attendance: String, grade: String, header: Boolean, s: SubjectView?) =
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val muted = TrackerColors.TextMuted
            val size = if (header) 9f else 13f
            Words(name, size, Modifier.weight(1f), if (header) muted else TrackerColors.TextPrimary, FontWeight.Bold, Mono)
            Words(credits, if (header) 9f else 12f, Modifier.width(40.dp), muted, font = Mono, align = TextAlign.End)
            Words(attendance, if (header) 9f else 12f, Modifier.width(64.dp), s?.detailColor() ?: muted, font = Mono, align = TextAlign.End)
            Words(
                grade, if (header) 9f else 17f, Modifier.width(38.dp),
                if (header) muted else gradeColor(s?.grade), FontWeight.Black, Mono, align = TextAlign.End
            )
        }

    line("SUBJECT", "CR", "ATT", "GR", header = true, s = null)
    Tear()
    subjects.forEach { s ->
        line(
            s.name, s.credits.orEmpty(), s.attendance?.let { formatPercentage(it.percentage) } ?: "—",
            s.grade ?: "—", header = false, s = s
        )
    }
}

@Composable
private fun HoloSubject(s: SubjectView, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(TrackerColors.SurfaceElevated)
            .border(1.dp, Brush.linearGradient(listOf(Silver.copy(alpha = 0.5f), Color.Transparent, Teal.copy(alpha = 0.5f))), shape)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Words(s.grade ?: "—", 26f, color = gradeColor(s.grade), weight = FontWeight.Black)
        Words(s.name, 11f, weight = FontWeight.Bold, align = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        s.attendance?.let { Words(formatPercentage(it.percentage), 10f, color = s.detailColor(), font = Mono) }
        s.credits?.takeIf { it.isNotBlank() }?.let { Words("$it cr", 9f, color = TrackerColors.TextMuted, font = Mono) }
    }
}

@Composable
private fun PosterSubject(s: SubjectView) {
    Box(Modifier.fillMaxWidth().height(2.dp).background(TrackerColors.HairlineBorderLight))
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(s.name.uppercase(), 21f, weight = FontWeight.Black, spacing = -0.5f)
            Words(s.detail(), 11f, color = s.detailColor(), weight = FontWeight.Bold)
        }
        Words(s.grade ?: "—", 46f, color = gradeColor(s.grade), weight = FontWeight.Black, spacing = -2f)
    }
}

/** A subject with its attendance drawn as a thin glowing track. */
@Composable
private fun AuroraSubject(s: SubjectView) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    val color = gradeColor(s.grade)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(s.name, 14f, weight = FontWeight.SemiBold)
            Words(s.detail(), 10f, color = s.detailColor())
        }
        Box(
            Modifier.size(40.dp).drawBehind {
                drawCircle(color.copy(alpha = 0.18f))
                drawCircle(color.copy(alpha = 0.5f), style = Stroke(1.dp.toPx()))
            },
            contentAlignment = Alignment.Center
        ) {
            Words(s.grade ?: "—", 15f, color = color, weight = FontWeight.Black)
        }
    }
    s.attendance?.let { a ->
        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(TrackerColors.HairlineBorderLight)) {
            Box(
                Modifier
                    .fillMaxWidth((a.percentage / 100.0).toFloat().coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(s.detailColor())
            )
        }
    }
}

// ---------------------------------------------------------------- classes without a grade

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OtherClasses(others: List<PastSubjectAttendance>) = ProfileCard(title = "OTHER CLASSES") {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        others.forEach {
            Row(
                Modifier.border(1.dp, TrackerColors.HairlineBorderLight, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Words(it.name, 11f, color = TrackerColors.TextMuted)
                Words(formatPercentage(it.percentage), 11f, color = attendanceColor(it.percentage), weight = FontWeight.Bold)
            }
        }
    }
}
