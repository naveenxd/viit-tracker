package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FixesTest {
    @Test fun limiterRoundTrips() {
        val a = LoginAttemptLimiter(10, 60_000)
        a.recordFailure(100L); a.recordFailure(200L)
        val b = LoginAttemptLimiter(10, 60_000)
        b.importFailures(a.exportFailures())
        assertEquals(a.exportFailures(), b.exportFailures())
    }

    @Test fun cacheStampRoundTripsAndOldEntriesWork() {
        val stamped = ResponseCache.withStamp("{\"a\":1}", 500L)
        val (stamp, body) = ResponseCache.stampAndBody(stamped)
        assertEquals(500L, stamp)
        assertEquals("{\"a\":1}", body)
        val (oldStamp, oldBody) = ResponseCache.stampAndBody("{\"a\":1}")
        assertNull(oldStamp)
        assertEquals("{\"a\":1}", oldBody)
    }
}
