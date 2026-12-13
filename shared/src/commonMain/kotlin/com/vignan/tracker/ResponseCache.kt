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

    suspend fun loadReport(
        query: ReportQuery,
        store: CredentialStore = getCredentialStore()
    ): AttendanceReportResponse? =
        read(REPORT_PREFIX + query.cacheKey, AttendanceReportResponse.serializer(), store)

    suspend fun saveReport(
        query: ReportQuery,
        response: AttendanceReportResponse,
        store: CredentialStore = getCredentialStore()
    ) = write(
        REPORT_PREFIX + query.cacheKey,
        AttendanceReportResponse.serializer(),
        response,
        store
    )

    suspend fun loadRegister(
        store: CredentialStore = getCredentialStore()
    ): AttendanceRegisterResponse? =
        read(REGISTER_KEY, AttendanceRegisterResponse.serializer(), store)

    suspend fun saveRegister(
        response: AttendanceRegisterResponse,
        store: CredentialStore = getCredentialStore()
    ) = write(REGISTER_KEY, AttendanceRegisterResponse.serializer(), response, store)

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
    ): T? {
        val raw = store.getCachedResponse(key) ?: return null
        val (stamp, json) = stampAndBody(raw)
        if (stamp != null && System.currentTimeMillis() - stamp > STALE_AFTER_MS) return null
        return withContext(Dispatchers.Default) {
            runCatching { AppJson.decodeFromString(serializer, json) }.getOrNull()
        }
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
        store: CredentialStore
    ) {
        try {
            val json = withContext(Dispatchers.Default) { AppJson.encodeToString(serializer, value) }
            store.saveCachedResponse(key, withStamp(json))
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
