package com.vignan.tracker

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy

/**
 * Identity of one report request. Reports are cached per range/flag combination
 * so switching back to a month paints instantly instead of re-scraping.
 */
data class ReportQuery(
    val fromDate: String? = null,
    val toDate: String? = null,
    val excludeOthers: Boolean = false
) {
    internal val cacheKey: String
        get() = buildString {
            append(fromDate.orEmpty().replace('/', '-'))
            append('_')
            append(toDate.orEmpty().replace('/', '-'))
            append('_')
            append(if (excludeOthers) '1' else '0')
        }
}

/** Cached attendance report payload alongside the epoch timestamp it was fetched at. */
data class CachedReportEntry(
    val response: AttendanceReportResponse,
    val fetchedAtMs: Long,
)

/** Cached register payload alongside the epoch timestamp it was fetched at. */
data class CachedRegisterEntry(
    val response: AttendanceRegisterResponse,
    val fetchedAtMs: Long,
)

/**
 * True while a cached report is still inside [ttlMs]. Returns false for missing
 * timestamps or extreme future clock skew so the UI safely refreshes.
 */
internal fun isReportCacheFresh(
    fetchedAtMs: Long?,
    nowMs: Long = System.currentTimeMillis(),
    ttlMs: Long = ResponseCache.REPORT_FRESH_TTL_MS,
): Boolean {
    if (fetchedAtMs == null || fetchedAtMs <= 0L) return false
    val ageMs = nowMs - fetchedAtMs
    return ageMs in 0L..ttlMs
}

/**
 * True while a cached register matrix is still inside [ttlMs]. Returns false
 * for missing timestamps or future clock skew so the UI safely refreshes.
 */
internal fun isRegisterCacheFresh(
    fetchedAtMs: Long?,
    nowMs: Long = System.currentTimeMillis(),
    ttlMs: Long = ResponseCache.REGISTER_FRESH_TTL_MS,
): Boolean = isReportCacheFresh(fetchedAtMs, nowMs, ttlMs)

/**
 * Durable cache for endpoint payloads that are not part of the live snapshot.
 *
 * The live snapshot already carries the profile and timetable, and
 * [AttendanceCache] persists that whole payload. These entries cover the two
 * separate portal requests (report and register) plus a profile-only fallback.
 * Everything lives in the same store as credentials, so logout wipes it.
 */
object ResponseCache {
    private const val REPORT_PREFIX = "report_v1_"
    private const val REGISTER_KEY = "register_v1"
    private const val PROFILE_KEY = "profile_v1"

    /** Reports within 10 minutes are served straight from cache unless the user forces a refresh. */
    const val REPORT_FRESH_TTL_MS = 10L * 60L * 1000L

    /** Register matrix within 10 minutes is served from cache unless the user pulls to refresh. */
    const val REGISTER_FRESH_TTL_MS = 10L * 60L * 1000L

    private val reportMemoryLock = Any()
    private val reportMemoryCache = mutableMapOf<String, CachedReportEntry>()

    fun clearMemory() {
        synchronized(reportMemoryLock) { reportMemoryCache.clear() }
    }

    suspend fun loadReport(
        query: ReportQuery,
        store: CredentialStore = getCredentialStore()
    ): AttendanceReportResponse? = loadReportEntry(query, store)?.response

    suspend fun loadReportEntry(
        query: ReportQuery,
        store: CredentialStore = getCredentialStore()
    ): CachedReportEntry? {
        val key = REPORT_PREFIX + query.cacheKey
        synchronized(reportMemoryLock) { reportMemoryCache[key] }?.let { entry ->
            if (System.currentTimeMillis() - entry.fetchedAtMs <= STALE_AFTER_MS) {
                return entry
            }
            synchronized(reportMemoryLock) { reportMemoryCache.remove(key) }
        }
        val entry = readEntry(key, AttendanceReportResponse.serializer(), store) ?: return null
        val cached = CachedReportEntry(entry.first, entry.second ?: 0L)
        if (cached.fetchedAtMs > 0L) {
            synchronized(reportMemoryLock) { reportMemoryCache[key] = cached }
        }
        return cached
    }

    suspend fun saveReport(
        query: ReportQuery,
        response: AttendanceReportResponse,
        store: CredentialStore = getCredentialStore(),
        fetchedAtMs: Long = System.currentTimeMillis(),
    ) {
        val key = REPORT_PREFIX + query.cacheKey
        synchronized(reportMemoryLock) {
            reportMemoryCache[key] = CachedReportEntry(response, fetchedAtMs)
        }
        write(
            key,
            AttendanceReportResponse.serializer(),
            response,
            store,
            fetchedAtMs,
        )
    }

    suspend fun loadRegister(
        store: CredentialStore = getCredentialStore()
    ): AttendanceRegisterResponse? =
        loadRegisterEntry(store)?.response

    suspend fun loadRegisterEntry(
        store: CredentialStore = getCredentialStore()
    ): CachedRegisterEntry? {
        val entry = readEntry(REGISTER_KEY, AttendanceRegisterResponse.serializer(), store) ?: return null
        return CachedRegisterEntry(entry.first, entry.second ?: 0L)
    }

    suspend fun saveRegister(
        response: AttendanceRegisterResponse,
        store: CredentialStore = getCredentialStore(),
        fetchedAtMs: Long = System.currentTimeMillis(),
    ) = write(REGISTER_KEY, AttendanceRegisterResponse.serializer(), response, store, fetchedAtMs)

    suspend fun loadProfile(
        store: CredentialStore = getCredentialStore()
    ): ProfileInfo? =
        read(PROFILE_KEY, ProfileInfo.serializer(), store)

    suspend fun saveProfile(
        profile: ProfileInfo,
        store: CredentialStore = getCredentialStore()
    ) = write(PROFILE_KEY, ProfileInfo.serializer(), profile, store)

    private const val STAMP_PREFIX = "@fetchedAt:"
    private const val STALE_AFTER_MS = 7L * 24 * 60 * 60 * 1000

    private suspend fun <T> read(
        key: String,
        serializer: DeserializationStrategy<T>,
        store: CredentialStore
    ): T? = readEntry(key, serializer, store)?.first

    private suspend fun <T> readEntry(
        key: String,
        serializer: DeserializationStrategy<T>,
        store: CredentialStore
    ): Pair<T, Long?>? {
        val raw = store.getCachedResponse(key) ?: return null
        val (stamp, json) = stampAndBody(raw)
        if (stamp != null && System.currentTimeMillis() - stamp > STALE_AFTER_MS) return null
        val decoded = withContext(Dispatchers.Default) {
            runCatching { AppJson.decodeFromString(serializer, json) }.getOrNull()
        } ?: return null
        return decoded to stamp
    }

    internal fun stampAndBody(raw: String): Pair<Long?, String> {
        if (!raw.startsWith(STAMP_PREFIX)) return null to raw
        val nl = raw.indexOf('\n')
        if (nl < 0) return null to raw
        val stamp = raw.substring(STAMP_PREFIX.length, nl).trim().toLongOrNull()
        return stamp to raw.substring(nl + 1)
    }

    internal fun withStamp(json: String, atMs: Long = System.currentTimeMillis()): String =
        "$STAMP_PREFIX$atMs\n$json" 

    private suspend fun <T> write(
        key: String,
        serializer: SerializationStrategy<T>,
        value: T,
        store: CredentialStore,
        atMs: Long = System.currentTimeMillis(),
    ) {
        try {
            val json = withContext(Dispatchers.Default) { AppJson.encodeToString(serializer, value) }
            store.saveCachedResponse(key, withStamp(json, atMs))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            appLogError("ResponseCache", "Cache write failed for $key")
            // A cache write failure must not discard the successful response.
        }
    }
}

/** Keep the twelve most recently saved report ranges, including an existing range refreshed now. */
internal fun recentReportKeys(keys: List<String>, incoming: String? = null): List<String> =
    (keys.filter { it != incoming } + listOfNotNull(incoming)).distinct().takeLast(12)
