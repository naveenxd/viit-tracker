package com.vignan.tracker

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Which surface produced a snapshot. */
enum class AttendanceSnapshotSource {
    APP,
    WIDGET,

    /** Seeded from the encrypted cache after a process restart. */
    CACHE
}

/** A cached snapshot older than this is flagged in the UI. */
const val ATTENDANCE_STALE_AFTER_MS: Long = 24L * 60 * 60 * 1000

/** A cached snapshot older than this is ignored and the app refetches. */
const val ATTENDANCE_EXPIRE_AFTER_MS: Long = 7L * 24 * 60 * 60 * 1000

/** True when [fetchedAt] is too old to present as current data. */
fun isAttendanceStale(fetchedAt: Long, now: Long = System.currentTimeMillis()): Boolean {
    if (fetchedAt <= 0L) return true
    return now - fetchedAt > ATTENDANCE_STALE_AFTER_MS
}

/** True when the persisted snapshot should not be loaded at all. */
fun isAttendanceExpired(fetchedAt: Long, now: Long = System.currentTimeMillis()): Boolean {
    if (fetchedAt <= 0L) return true
    return now - fetchedAt > ATTENDANCE_EXPIRE_AFTER_MS
}

/** Latest attendance snapshot plus where it came from. */
data class AttendanceSnapshot(
    val response: LiveAttendanceResponse,
    val source: AttendanceSnapshotSource,
    /** Local time this payload was fetched. 0 for snapshots created before timestamps existed. */
    val fetchedAt: Long = 0L
) {
    fun isStale(now: Long = System.currentTimeMillis()): Boolean =
        isAttendanceStale(fetchedAt, now)
}

/** An expired session was detected by the app or the widget. */
data class AttendanceInvalidation(
    val source: AttendanceSnapshotSource
)

/**
 * Process-wide source of truth for the latest attendance snapshot.
 *
 * Both the app and the home-screen widget fetch through the same repository,
 * which publishes here after a successful fetch. Persisting to [CredentialStore]
 * keeps the cache across process restarts; the flows let the surface that did
 * *not* fetch react immediately. Because the profile and timetable are fields
 * of this payload, the Profile and Timetable tabs get the same durable cache
 * without separate requests:
 *
 * - widget tap/schedule fetch → app dashboard updates in place
 * - app fetch → widget re-renders with the same data
 *
 * Only one snapshot is retained: attendance is a single logical record, and
 * keeping history here would only invite the two surfaces to disagree.
 */
object AttendanceCache {
    private val mutex = Mutex()

    private val _snapshot = MutableStateFlow<AttendanceSnapshot?>(null)
    val snapshot: StateFlow<AttendanceSnapshot?> = _snapshot.asStateFlow()

    private val _invalidations = MutableSharedFlow<AttendanceInvalidation>(extraBufferCapacity = 1)
    val invalidations: SharedFlow<AttendanceInvalidation> = _invalidations.asSharedFlow()

    /**
     * Read the persisted snapshot once per process and publish it for collectors.
     * The encrypted store is the authority after a kill; the in-memory value wins
     * while the process is alive so both surfaces see the same object.
     *
     * A snapshot without a timestamp (written by an older build) is treated as
     * expired: silently presenting it as fresh is worse than one refetch.
     */
    suspend fun load(store: CredentialStore = getCredentialStore()): AttendanceSnapshot? =
        mutex.withLock {
            _snapshot.value?.let { return it }

            val json = store.getCachedAttendance() ?: return null
            val fetchedAt = store.getCachedAttendanceFetchedAt() ?: return null
            if (isAttendanceExpired(fetchedAt)) return null

            val response = withContext(Dispatchers.Default) {
                runCatching { AppJson.decodeFromString<LiveAttendanceResponse>(json) }.getOrNull()
            } ?: return null

            AttendanceSnapshot(response, AttendanceSnapshotSource.CACHE, fetchedAt).also {
                _snapshot.value = it
            }
        }

    /** Persist a fresh snapshot and notify every collector. */
    suspend fun publish(
        response: LiveAttendanceResponse,
        source: AttendanceSnapshotSource,
        store: CredentialStore = getCredentialStore()
    ) {
        mutex.withLock {
            val json = withContext(Dispatchers.Default) {
                AppJson.encodeToString(LiveAttendanceResponse.serializer(), response)
            }
            val fetchedAt = System.currentTimeMillis()
            store.saveCachedAttendance(json, fetchedAt)
            _snapshot.value = AttendanceSnapshot(response, source, fetchedAt)
        }
    }

    /** Drop the in-memory snapshot after the persisted cache was cleared. */
    suspend fun invalidate(source: AttendanceSnapshotSource) {
        mutex.withLock {
            _snapshot.value = null
            _invalidations.tryEmit(AttendanceInvalidation(source))
        }
    }
}
