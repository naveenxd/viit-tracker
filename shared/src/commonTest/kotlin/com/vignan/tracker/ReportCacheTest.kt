package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReportCacheTest {

    @Test
    fun reportCacheTtlBoundaryBehavesCorrectly() {
        val ttl = ResponseCache.REPORT_FRESH_TTL_MS
        val now = 1_000_000L

        assertTrue(isReportCacheFresh(fetchedAtMs = now, nowMs = now, ttlMs = ttl))
        assertTrue(isReportCacheFresh(fetchedAtMs = now - ttl + 1L, nowMs = now, ttlMs = ttl))
        assertTrue(isReportCacheFresh(fetchedAtMs = now - ttl, nowMs = now, ttlMs = ttl))
        assertFalse(isReportCacheFresh(fetchedAtMs = now - ttl - 1L, nowMs = now, ttlMs = ttl))
        assertFalse(isReportCacheFresh(fetchedAtMs = null, nowMs = now, ttlMs = ttl))
        assertFalse(isReportCacheFresh(fetchedAtMs = 0L, nowMs = now, ttlMs = ttl))
        // Future clock skew should safely refresh instead of staying pinned forever.
        assertFalse(isReportCacheFresh(fetchedAtMs = now + 5_000L, nowMs = now, ttlMs = ttl))
    }

    @Test
    fun stampAndBodyRoundTripsTimestamp() {
        val at = 1_767_225_600_000L
        val raw = ResponseCache.withStamp("{\"ok\":true}", atMs = at)
        val (stamp, body) = ResponseCache.stampAndBody(raw)
        assertTrue(stamp == at)
        assertTrue(body == "{\"ok\":true}")
    }
}
