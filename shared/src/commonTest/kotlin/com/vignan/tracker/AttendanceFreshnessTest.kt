package com.vignan.tracker

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AttendanceFreshnessTest {

    private val now = 1_800_000_000_000L
    private val hour = 60 * 60 * 1000L

    @Test
    fun snapshotIsStaleOnlyAfterTheStaleWindow() {
        assertTrue(isAttendanceStale(0L, now))
        assertFalse(isAttendanceStale(now - 23 * hour, now))
        assertTrue(isAttendanceStale(now - 25 * hour, now))
    }

    @Test
    fun snapshotIsExpiredAfterTheHardTtl() {
        assertTrue(isAttendanceExpired(0L, now))
        assertFalse(isAttendanceExpired(now - 6 * 24 * hour, now))
        assertTrue(isAttendanceExpired(now - 8 * 24 * hour, now))
    }

    @Test
    fun snapshotSourceIsReportedWithThePayload() {
        val snapshot = AttendanceSnapshot(
            response = sampleResponse(),
            source = AttendanceSnapshotSource.CACHE,
            fetchedAt = now - 30 * hour
        )
        assertTrue(snapshot.isStale(now))
    }

    private fun sampleResponse(): LiveAttendanceResponse = LiveAttendanceResponse(
        profile = ProfileInfo(
            name = "Student",
            rollNo = "—",
            branch = "",
            semester = "",
            aggregate = Aggregate(held = 0, attended = 0, percentage = 0.0),
            subjects = emptyList()
        ),
        attendance = AttendanceSection(subjects = emptyList()),
        intelligence = Intelligence(
            targetPct = 75.0,
            safeSkips = SkipsInfo(
                periods = 0,
                days = 0,
                remainingPeriods = 0,
                projectedPercentage = 0.0,
                status = "Safe",
                classesNeededToRecover = 0
            )
        ),
        scrapedAt = ""
    )
}
