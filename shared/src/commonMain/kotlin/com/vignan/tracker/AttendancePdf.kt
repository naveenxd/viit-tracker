package com.vignan.tracker

import java.util.Locale

/**
 * Minimal, dependency-free PDF writer for report exports.
 *
 * Builds a text-only PDF (Helvetica, A4, paginated). The app already ships
 * CSV and JSON exports, but those are data files; the PDF is the version a
 * student can send to a parent or print for a scholarship form without
 * needing a spreadsheet app.
 */
internal fun attendancePdf(title: String, subtitle: String, lines: List<String>): ByteArray {
    val pages = if (lines.isEmpty()) listOf(emptyList()) else lines.chunked(LINES_PER_PAGE)

    // 1: catalog, 2: pages (filled below), 3: font, then page/content pairs.
    val objects = mutableListOf(
        "<< /Type /Catalog /Pages 2 0 R >>",
        "",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    )
    val pageObjects = mutableListOf<Int>()

    pages.forEachIndexed { index, chunk ->
        val pageNo = objects.size + 1
        objects.add("")
        val content = pageContent(title, subtitle, chunk, index + 1, pages.size)
        val contentNo = objects.size + 1
        objects.add("<< /Length ${content.toByteArray(Charsets.ISO_8859_1).size} >>\nstream\n$content\nendstream")
        objects[pageNo - 1] = "<< /Type /Page /Parent 2 0 R " +
            "/MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] " +
            "/Resources << /Font << /F1 3 0 R >> >> " +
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

/** One row per subject plus the aggregate, ready to feed into [attendancePdf]. */
internal fun reportPdfLines(report: AttendanceReportResponse): List<String> = buildList {
    add("STUDENT   ${report.student.name.ifBlank { "—" }}   ${report.student.rollNo}")
    add("COURSE    ${report.student.course.ifBlank { "—" }} · ${report.student.branch.ifBlank { "—" }}")
    add("SEMESTER  ${report.student.semester.ifBlank { "—" }}")
    add("")
    add(row("SUBJECT", "HELD", "ATTENDED", "PERCENT"))
    report.subjects.forEach { subject ->
        add(row(subject.subject, subject.held.toString(), subject.attended.toString(), percent(subject.percentage)))
    }
    add("")
    add(row("TOTAL", report.aggregate.held.toString(), report.aggregate.attended.toString(), percent(report.aggregate.percentage)))
    if (report.scrapedAt.isNotBlank()) add("Generated from portal data scraped at ${report.scrapedAt}")
}

/** Day-by-day register rows, ready to feed into [attendancePdf]. */
internal fun registerPdfLines(register: AttendanceRegisterResponse): List<String> = buildList {
    add("LATEST ENTRY  ${register.latestDate.ifBlank { "—" }}")
    add("")
    add(row("DATE", "SUBJECT", "STATUS", "ATT / HELD"))
    register.subjects.forEach { subject ->
        subject.log.forEach { day ->
            add(
                row(
                    day.date,
                    subject.subject,
                    day.status.ifBlank { "—" },
                    "${day.attended}/${day.held}"
                )
            )
        }
    }
}

private fun row(vararg columns: String): String {
    val widths = intArrayOf(40, 22, 14, 12)
    return columns.mapIndexed { index, value ->
        val width = widths.getOrElse(index) { 12 }
        val cell = if (value.length > width) value.take(width - 1) + "…" else value
        if (index == 0) cell.padEnd(width) else cell.padStart(width)
    }.joinToString(" ")
}

private fun percent(value: Double): String = String.format(Locale.US, "%.2f%%", value)

private fun pageContent(
    title: String,
    subtitle: String,
    lines: List<String>,
    page: Int,
    pageCount: Int
): String = buildString {
    append("BT\n")
    append("/F1 16 Tf\n50 790 Td\n(").append(pdfEscape(title)).append(") Tj\n")
    append("/F1 9 Tf\n0 -18 Td\n(").append(pdfEscape(subtitle)).append(") Tj\n")
    append("/F1 9 Tf\n0 -26 Td\n")
    lines.forEach { line ->
        append("(").append(pdfEscape(line)).append(") Tj\n0 -14 Td\n")
    }
    append("/F1 8 Tf\n0 -18 Td\n(")
        .append(pdfEscape("viit-tracker · page $page of $pageCount"))
        .append(") Tj\n")
    append("ET\n")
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

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val LINES_PER_PAGE = 44
