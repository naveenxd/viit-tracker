package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileSectionsTest {
    @Test
    fun gridPairsShortFieldsAndIsolatesLongOnes() {
        val short = ProfileField("a", "x")
        val long = ProfileField("b", "x".repeat(30))
        val rows = gridRows(listOf(short, short, short, long, short))
        assertEquals(listOf(2, 1, 1, 1), rows.map { it.size })
    }

    @Test
    fun aadhaarStaysMaskedUntilRevealed() {
        assertEquals("•••• •••• 9012", maskedAadhaar("123456789012", revealed = false))
        assertEquals("1234 5678 9012", maskedAadhaar("123456789012", revealed = true))
    }

    @Test
    fun semestersJoinGradesWithAttendance() {
        val marks = MarksInfo(
            semesters = listOf(SemesterMarks("I Semester", subjects = listOf(SubjectMark("EP LAB", "A", "1.0")))),
            attendance = listOf(
                SemesterAttendance("V Semester", subjects = listOf(PastSubjectAttendance("ML"))),
                SemesterAttendance(
                    "I Semester",
                    subjects = listOf(PastSubjectAttendance("EPLAB", held = 4), PastSubjectAttendance("WT"))
                )
            )
        )
        val (first, fifth) = semesterViews(marks)
        assertEquals("A" to 4, first.subjects.single().let { it.grade to it.attendance?.held })
        assertEquals(listOf("WT"), first.others.map { it.name })
        assertEquals("V" to null, fifth.numeral to fifth.subjects.single().grade)
    }
}
