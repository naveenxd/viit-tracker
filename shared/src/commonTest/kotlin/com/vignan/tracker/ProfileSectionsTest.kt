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
    fun marksListNewestSemesterFirst() {
        val marks = MarksInfo(semesters = listOf(SemesterMarks("I Semester"), SemesterMarks("II Semester")))
        assertEquals(listOf("OVERALL", "II SEMESTER", "I SEMESTER"), marksBlocks(marks).map { it.title })
    }
}
