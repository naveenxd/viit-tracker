package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue

class AttendancePdfTest {

    @Test
    fun pdfHasAValidHeaderAndTrailer() {
        val bytes = attendancePdf("Attendance report", "Semester to date", listOf("SUBJECT", "OOPS"))
        val text = bytes.toString(Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
        assertContains(text, "xref")
        assertContains(text, "trailer")
    }

    @Test
    fun longReportsArePaginated() {
        val lines = (1..90).map { "row $it" }
        val text = attendancePdf("Attendance report", "Range", lines)
            .toString(Charsets.ISO_8859_1)
        assertContains(text, "/Count 3")
        assertContains(text, "page 1 of 3")
        assertContains(text, "page 3 of 3")
    }

    @Test
    fun parenthesesInContentAreEscaped() {
        val text = attendancePdf("Report (draft)", "Range", listOf("subject (theory)"))
            .toString(Charsets.ISO_8859_1)
        assertContains(text, "\\(draft\\)")
        assertContains(text, "subject \\(theory\\)")
    }

    @Test
    fun reportPdfIncludesStudentMetadataAndTotal() {
        val report = AttendanceReportResponse(
            student = ReportStudent(name = "AARAV SHARMA", rollNo = "DEMO0001", course = "B.Tech", branch = "CSE", semester = "VI"),
            subjects = listOf(ReportSubject("DEEP LEARNING", held = 32, attended = 28, percentage = 87.5)),
            aggregate = ReportAggregate(held = 32, attended = 28, percentage = 87.5),
        )
        val text = reportPdf(report, "01/01/2026 to 14/12/2026").toString(Charsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertContains(text, "/MediaBox [0 0 595 842]")
        assertContains(text, "AARAV SHARMA")
        assertContains(text, "DEEP LEARNING")
        assertContains(text, "TOTAL")
    }

    @Test
    fun registerParsedAndMatrixPdfsRenderExpectedOrientations() {
        val dates = (1..14).map { String.format("%02d/12", it) }
        val register = AttendanceRegisterResponse(
            datesTracked = dates,
            latestDate = "14/12",
            subjects = listOf(
                RegisterSubjectLog(
                    subject = "DEEP LEARNING",
                    held = 14,
                    attended = 12,
                    attendedHeld = "12/14",
                    percentage = 85.71,
                    log = dates.map { RegisterDayLog(date = it, status = "P", held = 1, attended = 1) },
                )
            ),
        )
        val parsed = registerParsedPdf(register).toString(Charsets.ISO_8859_1)
        assertContains(parsed, "/MediaBox [0 0 595 842]")
        assertContains(parsed, "ATTENDANCE REGISTER")

        val matrix = registerRawMatrixPdf(register).toString(Charsets.ISO_8859_1)
        assertContains(matrix, "/MediaBox [0 0 842 595]")
        assertContains(matrix, "/Count 2")
        assertContains(matrix, "ACADEMIC REGISTER MATRIX")
    }
}
