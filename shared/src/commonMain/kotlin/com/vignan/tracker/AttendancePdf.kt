package com.vignan.tracker

import java.util.Locale

/**
 * Minimal, dependency-free PDF 1.4 writer for report and register exports.
 *
 * Uses standard Type 1 fonts (Helvetica, Helvetica-Bold, Courier, Courier-Bold)
 * and PDF vector primitives so exports are crisp, printable, and color-coded
 * without external libraries.
 */
internal fun attendancePdf(title: String, subtitle: String, lines: List<String>): ByteArray {
    val pages = if (lines.isEmpty()) listOf(emptyList()) else lines.chunked(LEGACY_LINES_PER_PAGE)
    val rendered = pages.mapIndexed { index, chunk ->
        PdfCanvas(PORTRAIT_W, PORTRAIT_H).apply {
            drawHeader(title, subtitle)
            var y = contentTopY()
            chunk.forEach { line ->
                text(MARGIN_X, y, FONT_MONO, 9f, INK, line)
                y -= 14f
            }
            drawFooter(index + 1, pages.size)
        }
    }
    return assemblePdf(rendered)
}

/** Attendance report PDF (A4 portrait): header + student bio + subject table + total. */
internal fun reportPdf(report: AttendanceReportResponse, rangeSubtitle: String): ByteArray {
    val pages = mutableListOf<PdfCanvas>()
    val subjects = report.subjects
    val pctText = percent(report.aggregate.percentage)
    val aggColor = statusColor(report.aggregate.percentage)

    fun newPage(includeBio: Boolean): Pair<PdfCanvas, Float> {
        val c = PdfCanvas(PORTRAIT_W, PORTRAIT_H)
        c.drawHeader(
            title = "ATTENDANCE REPORT",
            subtitle = rangeSubtitle.ifBlank { "Semester to date" },
            rightBadge = pctText,
            rightBadgeColor = aggColor,
        )
        var y = c.height - 96f
        if (includeBio) {
            val studentLine = listOf(report.student.name, report.student.rollNo)
                .filter { it.isNotBlank() }
                .joinToString("  ·  ")
                .ifBlank { "—" }
            val programLine = listOf(report.student.course, report.student.branch, report.student.semester)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "—" }
            c.text(MARGIN_X, y, FONT_BOLD, 8f, MUTED, "STUDENT")
            c.text(MARGIN_X + 66f, y, FONT_BOLD, 9.5f, INK, fitText(studentLine, 58))
            y -= 16f
            c.text(MARGIN_X, y, FONT_BOLD, 8f, MUTED, "PROGRAM")
            c.text(MARGIN_X + 66f, y, FONT_REGULAR, 9f, INK, fitText(programLine, 66))
            y -= 12f
            c.line(MARGIN_X, y, c.width - MARGIN_X, y, RULE, 0.6f)
            y -= 20f
        }
        c.drawReportTableHeader(y)
        return c to (y - 22f)
    }

    var (page, y) = newPage(includeBio = true)
    pages.add(page)

    subjects.forEachIndexed { idx, subject ->
        if (y < FOOTER_RESERVE + 36f) {
            val next = newPage(includeBio = false)
            page = next.first
            y = next.second
            pages.add(page)
        }
        if (idx % 2 == 1) {
            page.rect(MARGIN_X, y - 5f, page.width - MARGIN_X * 2f, 20f, fill = ZEBRA)
        }
        page.text(MARGIN_X + 4f, y, FONT_REGULAR, 9.5f, INK, fitText(subject.subject, 44))
        page.rightMono(page.width - MARGIN_X - 130f, y, FONT_MONO, 9.5f, INK, subject.held.toString())
        page.rightMono(page.width - MARGIN_X - 74f, y, FONT_MONO, 9.5f, INK, subject.attended.toString())
        page.rightMono(
            page.width - MARGIN_X - 4f,
            y,
            FONT_MONO,
            9.5f,
            statusColor(subject.percentage),
            percent(subject.percentage),
        )
        y -= 20f
    }

    if (y < FOOTER_RESERVE + 30f) {
        val next = newPage(includeBio = false)
        page = next.first
        y = next.second
        pages.add(page)
    }
    page.line(MARGIN_X, y + 10f, page.width - MARGIN_X, y + 10f, INK, 0.9f)
    y -= 6f
    page.text(MARGIN_X + 4f, y, FONT_BOLD, 10f, INK, "TOTAL")
    page.rightMono(page.width - MARGIN_X - 130f, y, FONT_MONO_BOLD, 10f, INK, report.aggregate.held.toString())
    page.rightMono(page.width - MARGIN_X - 74f, y, FONT_MONO_BOLD, 10f, INK, report.aggregate.attended.toString())
    page.rightMono(page.width - MARGIN_X - 4f, y, FONT_MONO_BOLD, 10f, aggColor, pctText)

    pages.forEachIndexed { i, p -> p.drawFooter(i + 1, pages.size) }
    return assemblePdf(pages)
}

/** Register parsed view PDF (A4 portrait): grouped by subject with daily logs. */
internal fun registerParsedPdf(register: AttendanceRegisterResponse): ByteArray {
    val pages = mutableListOf<PdfCanvas>()
    val subtitle = register.latestDate.takeIf { it.isNotBlank() }
        ?.let { "Parsed view · Latest entry $it" }
        ?: "Parsed view · Day-by-day history"

    fun newPage(): Pair<PdfCanvas, Float> {
        val c = PdfCanvas(PORTRAIT_W, PORTRAIT_H)
        c.drawHeader("ATTENDANCE REGISTER", subtitle)
        return c to c.contentTopY()
    }

    var (page, y) = newPage()
    pages.add(page)

    if (register.subjects.isEmpty()) {
        page.text(MARGIN_X, y, FONT_REGULAR, 10f, MUTED, "No register entries available.")
    }

    register.subjects.forEach { subject ->
        if (y < FOOTER_RESERVE + 44f) {
            val next = newPage()
            page = next.first
            y = next.second
            pages.add(page)
        }
        // Subject band
        page.rect(MARGIN_X, y - 5f, page.width - MARGIN_X * 2f, 20f, fill = ZEBRA)
        page.line(MARGIN_X, y + 15f, page.width - MARGIN_X, y + 15f, RULE, 0.6f)
        page.line(MARGIN_X, y - 5f, page.width - MARGIN_X, y - 5f, RULE, 0.6f)
        page.text(MARGIN_X + 6f, y, FONT_BOLD, 9.5f, INK, fitText(subject.subject, 44))
        val ratio = subject.attendedHeld.ifBlank { "${subject.attended}/${subject.held}" }
        page.rightMono(page.width - MARGIN_X - 64f, y, FONT_MONO, 9f, MUTED, ratio)
        page.rightMono(
            page.width - MARGIN_X - 6f,
            y,
            FONT_MONO_BOLD,
            9f,
            statusColor(subject.percentage),
            percent(subject.percentage),
        )
        y -= 22f

        subject.log.forEach { day ->
            if (y < FOOTER_RESERVE + 18f) {
                val next = newPage()
                page = next.first
                y = next.second
                pages.add(page)
            }
            val status = day.status.ifBlank { "-" }
            val statusRgb = when {
                'A' in status -> RED
                'P' in status -> GREEN
                else -> MUTED
            }
            page.text(MARGIN_X + 10f, y, FONT_MONO, 8.5f, MUTED, day.date)
            page.text(MARGIN_X + 92f, y, FONT_MONO_BOLD, 8.5f, statusRgb, fitText(status, 18))
            page.rightMono(page.width - MARGIN_X - 6f, y, FONT_MONO, 8.5f, INK, "${day.attended}/${day.held}")
            page.line(MARGIN_X + 10f, y - 4f, page.width - MARGIN_X - 6f, y - 4f, FAINT_RULE, 0.4f)
            y -= 15f
        }
        y -= 8f
    }

    pages.forEachIndexed { i, p -> p.drawFooter(i + 1, pages.size) }
    return assemblePdf(pages)
}

/** Register raw matrix PDF (A4 landscape): subjects x dates grid, paginated across columns & rows. */
internal fun registerRawMatrixPdf(register: AttendanceRegisterResponse): ByteArray {
    val pages = mutableListOf<PdfCanvas>()
    val dates = register.datesTracked
    val dateSlices = if (dates.isEmpty()) listOf(emptyList()) else dates.chunked(MATRIX_DATES_PER_PAGE)
    val subjectSlices = if (register.subjects.isEmpty()) listOf(emptyList()) else register.subjects.chunked(MATRIX_ROWS_PER_PAGE)

    val rangeLabel = if (dates.isNotEmpty()) "${dates.first()} - ${dates.last()}" else "No dates"
    val latestSuffix = register.latestDate.takeIf { it.isNotBlank() }?.let { " · Latest entry $it" } ?: ""

    dateSlices.forEachIndexed { colSliceIdx, dateChunk ->
        val showTotals = colSliceIdx == dateSlices.lastIndex
        subjectSlices.forEach { subjectChunk ->
            val page = PdfCanvas(LANDSCAPE_W, LANDSCAPE_H)
            val sliceTag = if (dateSlices.size > 1) " (Dates ${colSliceIdx + 1}/${dateSlices.size})" else ""
            page.drawHeader("ACADEMIC REGISTER MATRIX", "Raw table · $rangeLabel$latestSuffix$sliceTag")

            val tableLeft = MARGIN_X
            val tableRight = page.width - MARGIN_X
            val tableW = tableRight - tableLeft
            val totalsW = if (showTotals) 104f else 0f
            val subjectW = 190f
            val dateAreaW = tableW - subjectW - totalsW
            val colW = if (dateChunk.isEmpty()) 0f else (dateAreaW / dateChunk.size).coerceAtMost(48f)

            var y = page.height - 96f
            // Table header bar
            page.rect(tableLeft, y - 6f, tableW, 22f, fill = ZEBRA, stroke = RULE, lineWidth = 0.6f)
            page.text(tableLeft + 6f, y, FONT_BOLD, 8f, MUTED, "SUBJECT")
            dateChunk.forEachIndexed { i, d ->
                val cx = tableLeft + subjectW + colW * i + colW / 2f
                page.centerMono(cx, y, FONT_MONO, 7.5f, MUTED, fitText(d, 5))
            }
            if (showTotals) {
                page.rightMono(tableRight - 54f, y, FONT_BOLD, 7.5f, MUTED, "ATT/HELD")
                page.rightMono(tableRight - 6f, y, FONT_BOLD, 7.5f, MUTED, "%")
            }
            y -= 24f

            subjectChunk.forEachIndexed { rowIdx, subj ->
                val byDate = subj.log.associateBy { it.date }
                if (rowIdx % 2 == 1) {
                    page.rect(tableLeft, y - 5f, tableW, 20f, fill = ZEBRA)
                }
                page.rect(tableLeft, y - 5f, tableW, 20f, stroke = FAINT_RULE, lineWidth = 0.4f)
                page.text(tableLeft + 6f, y, FONT_REGULAR, 8.5f, INK, fitText(subj.subject, 30))

                dateChunk.forEachIndexed { i, d ->
                    val status = byDate[d]?.status?.ifBlank { "-" } ?: "-"
                    val rgb = when {
                        'A' in status -> RED
                        'P' in status -> GREEN
                        else -> MUTED
                    }
                    val cx = tableLeft + subjectW + colW * i + colW / 2f
                    page.centerMono(cx, y, FONT_MONO_BOLD, 8f, rgb, fitText(status, 5))
                }
                if (showTotals) {
                    val ratio = subj.attendedHeld.ifBlank { "${subj.attended}/${subj.held}" }
                    page.rightMono(tableRight - 54f, y, FONT_MONO, 8f, INK, ratio)
                    page.rightMono(tableRight - 6f, y, FONT_MONO_BOLD, 8f, statusColor(subj.percentage), percent(subj.percentage))
                }
                y -= 20f
            }

            pages.add(page)
        }
    }

    pages.forEachIndexed { i, p -> p.drawFooter(i + 1, pages.size) }
    return assemblePdf(pages)
}

/** Kept for compatibility with any caller needing plain text lines. */
internal fun reportPdfLines(report: AttendanceReportResponse): List<String> = buildList {
    add("STUDENT   ${report.student.name.ifBlank { "-" }}   ${report.student.rollNo}")
    add("COURSE    ${report.student.course.ifBlank { "-" }} · ${report.student.branch.ifBlank { "-" }}")
    add("SEMESTER  ${report.student.semester.ifBlank { "-" }}")
    add("")
    add(row("SUBJECT", "HELD", "ATTENDED", "PERCENT"))
    report.subjects.forEach { subject ->
        add(row(subject.subject, subject.held.toString(), subject.attended.toString(), percent(subject.percentage)))
    }
    add("")
    add(row("TOTAL", report.aggregate.held.toString(), report.aggregate.attended.toString(), percent(report.aggregate.percentage)))
}

/** Kept for compatibility with any caller needing plain text lines. */
internal fun registerPdfLines(register: AttendanceRegisterResponse): List<String> = buildList {
    add("LATEST ENTRY  ${register.latestDate.ifBlank { "-" }}")
    add("")
    add(row("DATE", "SUBJECT", "STATUS", "ATT / HELD"))
    register.subjects.forEach { subject ->
        subject.log.forEach { day ->
            add(row(day.date, subject.subject, day.status.ifBlank { "-" }, "${day.attended}/${day.held}"))
        }
    }
}

private fun row(vararg columns: String): String {
    val widths = intArrayOf(40, 22, 14, 12)
    return columns.mapIndexed { index, value ->
        val width = widths.getOrElse(index) { 12 }
        val cell = if (value.length > width) value.take(width - 1) + "..." else value
        if (index == 0) cell.padEnd(width) else cell.padStart(width)
    }.joinToString(" ")
}

private fun percent(value: Double): String = String.format(Locale.US, "%.2f%%", value)

private fun statusColor(percentage: Double): String = if (percentage >= 75.0) GREEN else RED

private fun fitText(raw: String, maxChars: Int): String =
    if (raw.length <= maxChars) raw else raw.take((maxChars - 1).coerceAtLeast(1)) + "."

private class PdfCanvas(val width: Float, val height: Float) {
    private val ops = StringBuilder()

    fun contentTopY(): Float = height - 96f

    fun drawHeader(
        title: String,
        subtitle: String,
        rightBadge: String? = null,
        rightBadgeColor: String = INK,
    ) {
        text(MARGIN_X, height - 42f, FONT_BOLD, 15f, INK, title)
        text(MARGIN_X, height - 58f, FONT_REGULAR, 8.5f, MUTED, subtitle)
        if (!rightBadge.isNullOrBlank()) {
            rightMono(width - MARGIN_X, height - 44f, FONT_MONO_BOLD, 15f, rightBadgeColor, rightBadge)
        }
        line(MARGIN_X, height - 72f, width - MARGIN_X, height - 72f, INK, 1.5f)
    }

    fun drawReportTableHeader(y: Float) {
        text(MARGIN_X + 4f, y, FONT_BOLD, 8f, MUTED, "SUBJECT")
        rightMono(width - MARGIN_X - 130f, y, FONT_BOLD, 8f, MUTED, "HELD")
        rightMono(width - MARGIN_X - 74f, y, FONT_BOLD, 8f, MUTED, "ATT")
        rightMono(width - MARGIN_X - 4f, y, FONT_BOLD, 8f, MUTED, "%")
        line(MARGIN_X, y - 6f, width - MARGIN_X, y - 6f, INK, 0.8f)
    }

    fun drawFooter(page: Int, pageCount: Int) {
        line(MARGIN_X, 42f, width - MARGIN_X, 42f, RULE, 0.5f)
        text(MARGIN_X, 28f, FONT_REGULAR, 7.5f, MUTED, "viit-tracker · unofficial export")
        rightMono(width - MARGIN_X, 28f, FONT_MONO, 7.5f, MUTED, "page $page of $pageCount")
    }

    fun rect(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        fill: String? = null,
        stroke: String? = null,
        lineWidth: Float = 0.5f,
    ) {
        if (fill == null && stroke == null) return
        ops.append("q\n")
        if (fill != null) ops.append("$fill rg\n")
        if (stroke != null) ops.append("$stroke RG\n${fmt(lineWidth)} w\n")
        ops.append("${fmt(x)} ${fmt(y)} ${fmt(w)} ${fmt(h)} re ")
        ops.append(
            when {
                fill != null && stroke != null -> "B\n"
                fill != null -> "f\n"
                else -> "S\n"
            }
        )
        ops.append("Q\n")
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, rgb: String, width: Float) {
        ops.append("q\n$rgb RG\n${fmt(width)} w\n${fmt(x1)} ${fmt(y1)} m ${fmt(x2)} ${fmt(y2)} l S\nQ\n")
    }

    fun text(x: Float, y: Float, font: String, size: Float, rgb: String, str: String) {
        ops.append("BT\n/$font ${fmt(size)} Tf\n$rgb rg\n${fmt(x)} ${fmt(y)} Td\n(${pdfEscape(str)}) Tj\nET\n")
    }

    fun rightMono(rightX: Float, y: Float, font: String, size: Float, rgb: String, str: String) {
        val approxW = str.length * size * 0.60f
        text(rightX - approxW, y, font, size, rgb, str)
    }

    fun centerMono(centerX: Float, y: Float, font: String, size: Float, rgb: String, str: String) {
        val approxW = str.length * size * 0.60f
        text(centerX - approxW / 2f, y, font, size, rgb, str)
    }

    fun buildStream(): String = ops.toString()

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
}

private fun assemblePdf(pages: List<PdfCanvas>): ByteArray {
    // 1: Catalog, 2: Pages, 3..6: Type1 Fonts, then Page/Content pairs.
    val objects = mutableListOf(
        "<< /Type /Catalog /Pages 2 0 R >>",
        "",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Courier-Bold >>",
    )
    val fontRes = "/Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R /F4 6 0 R >>"
    val pageObjects = mutableListOf<Int>()

    pages.forEach { canvas ->
        val pageNo = objects.size + 1
        objects.add("")
        val content = canvas.buildStream()
        val contentBytes = content.toByteArray(Charsets.ISO_8859_1)
        val contentNo = objects.size + 1
        objects.add("<< /Length ${contentBytes.size} >>\nstream\n$content\nendstream")
        objects[pageNo - 1] = "<< /Type /Page /Parent 2 0 R " +
            "/MediaBox [0 0 ${canvas.width.toInt()} ${canvas.height.toInt()}] " +
            "/Resources << $fontRes >> " +
            "/Contents $contentNo 0 R >>"
        pageObjects.add(pageNo)
    }

    objects[1] = "<< /Type /Pages /Kids [${pageObjects.joinToString(" ") { "$it 0 R" }}] " +
        "/Count ${pageObjects.size} >>"

    val out = StringBuilder("%PDF-1.4\n")
    val offsets = IntArray(objects.size)
    objects.forEachIndexed { index, body ->
        offsets[index] = out.toString().toByteArray(Charsets.ISO_8859_1).size
        out.append(index + 1).append(" 0 obj\n").append(body).append("\nendobj\n")
    }
    val xrefOffset = out.toString().toByteArray(Charsets.ISO_8859_1).size
    out.append("xref\n0 ").append(objects.size + 1).append("\n")
    out.append("0000000000 65535 f \n")
    offsets.forEach { offset ->
        out.append(String.format(Locale.US, "%010d 00000 n \n", offset))
    }
    out.append("trailer\n<< /Size ").append(objects.size + 1)
        .append(" /Root 1 0 R >>\nstartxref\n").append(xrefOffset).append("\n%%EOF\n")

    return out.toString().toByteArray(Charsets.ISO_8859_1)
}

/** PDF strings are Latin-1; accent-free ASCII always renders, other glyphs degrade to '?'. */
private fun pdfEscape(raw: String): String = buildString(raw.length) {
    raw.forEach { ch ->
        when {
            ch == '\\' -> append("\\\\")
            ch == '(' -> append("\\(")
            ch == ')' -> append("\\)")
            ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
            ch.code in 32..126 -> append(ch)
            else -> append('?')
        }
    }
}

private const val PORTRAIT_W = 595f
private const val PORTRAIT_H = 842f
private const val LANDSCAPE_W = 842f
private const val LANDSCAPE_H = 595f
private const val MARGIN_X = 42f
private const val FOOTER_RESERVE = 56f
private const val LEGACY_LINES_PER_PAGE = 44
private const val MATRIX_DATES_PER_PAGE = 12
private const val MATRIX_ROWS_PER_PAGE = 20

private const val FONT_REGULAR = "F1"
private const val FONT_BOLD = "F2"
private const val FONT_MONO = "F3"
private const val FONT_MONO_BOLD = "F4"

private const val INK = "0.067 0.094 0.153"
private const val MUTED = "0.420 0.447 0.502"
private const val RULE = "0.820 0.835 0.859"
private const val FAINT_RULE = "0.920 0.930 0.945"
private const val ZEBRA = "0.976 0.980 0.984"
private const val GREEN = "0.082 0.502 0.239"
private const val RED = "0.725 0.110 0.110"
