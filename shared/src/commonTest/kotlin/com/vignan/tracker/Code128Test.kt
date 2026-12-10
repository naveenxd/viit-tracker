package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class Code128Test {
    @Test
    fun encodesStartDataChecksumStop() {
        // "A" is value 33; checksum (104 + 33) % 103 = 34.
        val widths = code128Widths("A")!!.joinToString("")
        assertEquals("211214" + "111323" + "131123" + "2331112", widths)
    }

    @Test
    fun everySymbolIsElevenModules() {
        // Each symbol spans 11 modules, the stop 13.
        val text = (32..126).map { it.toChar() }.joinToString("")
        assertEquals(11 * (text.length + 2) + 13, code128Widths(text)!!.sum())
    }

    @Test
    fun rejectsWhatSetBCannotCarry() {
        assertNull(code128Widths(""))
        assertNull(code128Widths("—"))
    }
}
