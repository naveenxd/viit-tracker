package com.vignan.tracker

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThemeAndLookTest {

    private fun relativeLuminance(c: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun allStylesAndModesClearWcagContrast() {
        val modes = listOf(
            false to false, // light
            true to false,  // dark
            true to true,   // amoled
        )
        for (style in ProfileStyle.entries) {
            for ((isDark, amoled) in modes) {
                val p = resolvePalette(style, isDark = isDark, amoledDark = amoled)
                assertEquals(!isDark, p.isLight, "isLight flag mismatch for $style")

                val pageContrast = contrastRatio(p.textPrimary, p.pureBlack)
                val cardContrast = contrastRatio(p.textPrimary, p.surfaceDark)
                val secondaryContrast = contrastRatio(p.textSecondary, p.surfaceDark)
                assertTrue(pageContrast >= 7.0, "$style ($isDark/$amoled) page contrast $pageContrast < 7.0")
                assertTrue(cardContrast >= 7.0, "$style ($isDark/$amoled) card contrast $cardContrast < 7.0")
                assertTrue(secondaryContrast >= 4.5, "$style ($isDark/$amoled) secondary contrast $secondaryContrast < 4.5")
            }
        }
    }

    @Test
    fun amoledAlwaysUsesPureBlackPage() {
        for (style in ProfileStyle.entries) {
            val p = resolvePalette(style, isDark = true, amoledDark = true)
            assertEquals(Color(0xFF000000), p.pureBlack, "AMOLED page must be pure black for $style")
        }
    }

    @Test
    fun everyStyleKeepsFloatingPillNav() {
        for (style in ProfileStyle.entries) {
            val spec = lookSpecOf(style)
            assertTrue(
                spec.navDockRadius >= 18.dp,
                "Bottom nav must stay a floating pill for $style, got ${spec.navDockRadius}"
            )
        }
    }

    @Test
    fun stylesAreDistinctNotIdenticalSkins() {
        val darkPages = ProfileStyle.entries.map {
            resolvePalette(it, isDark = true, amoledDark = false).pureBlack
        }.toSet()
        assertTrue(darkPages.size >= 5, "Expected distinct dark page tones across styles, got ${darkPages.size}")

        val lightPages = ProfileStyle.entries.map {
            resolvePalette(it, isDark = false, amoledDark = false).pureBlack
        }.toSet()
        assertTrue(lightPages.size >= 6, "Expected distinct light page tones across styles, got ${lightPages.size}")

        assertEquals(FontFamily.Serif, lookSpecOf(ProfileStyle.CLASSIC).displayFont)
        assertEquals(FontFamily.Serif, lookSpecOf(ProfileStyle.CLASSIC).heroNumberFont)
        assertTrue(lookSpecOf(ProfileStyle.POSTER).isSharpEditorial)
        assertTrue(lookSpecOf(ProfileStyle.POSTER).cardRadius <= 6.dp)
        assertTrue(lookSpecOf(ProfileStyle.COVER).cardRadius >= 20.dp)
    }

    @Test
    fun classesNeededForTargetRecoversCorrectly() {
        assertEquals(0, classesNeededForTarget(attended = 0, held = 0, targetPct = 75.0))
        assertEquals(0, classesNeededForTarget(attended = 75, held = 100, targetPct = 75.0))
        assertEquals(0, classesNeededForTarget(attended = 80, held = 100, targetPct = 75.0))

        val need = classesNeededForTarget(attended = 12, held = 17, targetPct = 75.0)
        assertTrue(need > 0)
        val afterPct = (12 + need) * 100.0 / (17 + need)
        assertTrue(afterPct >= 75.0, "Attending $need classes should hit 75%, got $afterPct")
        val oneLessPct = (12 + need - 1) * 100.0 / (17 + need - 1)
        assertTrue(oneLessPct < 75.0, "$need should be minimal classes needed")
    }

    @Test
    fun skippableAndNeededAreConsistentAtTargetBoundary() {
        val attended = 30
        val held = 40 // exactly 75%
        assertEquals(0, skippablePeriods(attended, held, 75.0))
        assertEquals(0, classesNeededForTarget(attended, held, 75.0))
        assertEquals(10, classesNeededForTarget(attended, held, 80.0))
    }

    @Test
    fun registerDateMonthKeyParsesSafely() {
        assertEquals("11", dateMonthKey("25/11"))
        assertEquals("08", dateMonthKey("5/8"))
        assertEquals("01", dateMonthKey(" 03 / 01 "))
        assertNull(dateMonthKey("bad"))
        assertNull(dateMonthKey("12/13"))
        assertNull(dateMonthKey("12/00"))
    }
}
