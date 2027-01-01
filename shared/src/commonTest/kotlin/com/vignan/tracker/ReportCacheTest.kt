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
    fun registerCacheTtlBoundaryBehavesCorrectly() {
        val ttl = ResponseCache.REGISTER_FRESH_TTL_MS
        val now = 2_000_000L

        assertTrue(isRegisterCacheFresh(fetchedAtMs = now, nowMs = now, ttlMs = ttl))
        assertTrue(isRegisterCacheFresh(fetchedAtMs = now - ttl, nowMs = now, ttlMs = ttl))
        assertFalse(isRegisterCacheFresh(fetchedAtMs = now - ttl - 1L, nowMs = now, ttlMs = ttl))
        assertFalse(isRegisterCacheFresh(fetchedAtMs = null, nowMs = now, ttlMs = ttl))
        assertFalse(isRegisterCacheFresh(fetchedAtMs = 0L, nowMs = now, ttlMs = ttl))
        assertFalse(isRegisterCacheFresh(fetchedAtMs = now + 5_000L, nowMs = now, ttlMs = ttl))
    }

    @Test
    fun stampAndBodyRoundTripsTimestamp() {
        val at = 1_767_225_600_000L
        val raw = ResponseCache.withStamp("{\"ok\":true}", atMs = at)
        val (stamp, body) = ResponseCache.stampAndBody(raw)
        assertTrue(stamp == at)
        assertTrue(body == "{\"ok\":true}")
    }

    @Test
    fun reportQueriesIsolateCachePerSectionAndFilter() {
        val month = ReportQuery(fromDate = "01/12/2026", toDate = null, excludeOthers = false)
        val tillNow = ReportQuery(fromDate = null, toDate = null, excludeOthers = false)
        val fromTo = ReportQuery(fromDate = "01/11/2026", toDate = "30/11/2026", excludeOthers = false)
        val tillNowExcl = ReportQuery(fromDate = null, toDate = null, excludeOthers = true)
        val keys = setOf(month.cacheKey, tillNow.cacheKey, fromTo.cacheKey, tillNowExcl.cacheKey)
        assertTrue(keys.size == 4, "Expected 4 unique cache keys, got $keys")
    }
}
