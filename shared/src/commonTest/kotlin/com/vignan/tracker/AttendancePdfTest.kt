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
}
