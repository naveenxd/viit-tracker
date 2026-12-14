package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileStyleTest {
    @Test
    fun unknownOrMissingIdFallsBackToClassic() {
        assertEquals(ProfileStyle.CLASSIC, ProfileStyle.fromId(null))
        assertEquals(ProfileStyle.CLASSIC, ProfileStyle.fromId("nope"))
        assertEquals(ProfileStyle.CLASSIC, ProfileStyle.fromId("aurora"))
    }

    @Test
    fun everyStyleRoundTripsThroughItsId() {
        ProfileStyle.entries.forEach { assertEquals(it, ProfileStyle.fromId(it.id)) }
    }

    @Test
    fun styleIdsAreUnique() {
        assertEquals(ProfileStyle.entries.size, ProfileStyle.entries.map { it.id }.toSet().size)
    }

    @Test
    fun nameSplitsFirstWordOntoItsOwnLine() {
        assertEquals("AARAV\nREDDY", nameLines("AARAV REDDY"))
        assertEquals("KOVIRI\nGABRIEL THOMAS", nameLines("KOVIRI GABRIEL THOMAS"))
        assertEquals("MADONNA", nameLines("MADONNA"))
    }

    @Test
    fun initialsUseFirstTwoWords() {
        assertEquals("AR", initialsOf("AARAV REDDY"))
        assertEquals("KG", initialsOf("KOVIRI GABRIEL THOMAS"))
        assertEquals("MA", initialsOf("MADONNA"))
        assertEquals("ST", initialsOf(""))
    }

    @Test
    fun dueLabelDropsEmptyPaise() {
        assertEquals("₹0", SampleProfileHeroData.dueLabel)
        assertEquals("₹68,700", SampleProfileHeroData.copy(dueText = "68,700.00").dueLabel)
        assertEquals("₹1,250.50", SampleProfileHeroData.copy(dueText = "1,250.50").dueLabel)
    }

    @Test
    fun backlogsClearOnlyForZero() {
        assertTrue(SampleProfileHeroData.backlogsClear)
        assertFalse(SampleProfileHeroData.copy(backlogs = "2").backlogsClear)
    }
}
