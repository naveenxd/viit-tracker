package com.vignan.tracker

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AppContextProvider {
    var context: Context? = null
    /** Foreground activity for biometric prompts; set by MainActivity. */
    var activity: Any? = null
}

class AndroidCredentialStore(private val contextProvider: () -> Context?) : CredentialStore {
    private var inMemoryCreds: StoredCredentials? = null
    private var inMemoryCache: String? = null
    private var inMemoryCacheFetchedAt: Long? = null
    private var inMemoryTargetPct: Double? = null
    private val inMemoryResponses = mutableMapOf<String, String>()

    // EncryptedSharedPreferences creation runs master-key crypto — expensive.
    // Build once and reuse; rebuilding per call was a measurable cold-start cost.
    private var cachedPrefs: SharedPreferences? = null

    // If the keystore/encrypted store is unusable, stay memory-only. Never
    // fall back to plaintext SharedPreferences: that silently put the portal
    // password on disk unencrypted when creation failed once.
    private var prefsUnavailable = false
    private var legacyFallbackCleaned = false

    @Synchronized
    private fun getPrefs(): SharedPreferences? {
        cachedPrefs?.let { return it }
        if (prefsUnavailable) return null
        val ctx = contextProvider() ?: return null
        return try {
            EncryptedSharedPreferences.create(
                ctx,
                "viit_secure_prefs",
                MasterKey.Builder(ctx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            ).also {
                cachedPrefs = it
                trimReportCache(it)
                deleteLegacyPlaintextFallback(ctx)
            }
        } catch (e: Exception) {
            appLogError("CredentialStore", "Encrypted store unavailable; credentials stay in memory only")
            // Credentials stay in memory for this process; a restart asks for
            // the password again rather than persisting it in the clear.
            prefsUnavailable = true
            deleteLegacyPlaintextFallback(ctx)
            null
        }
    }

    private fun trimReportCache(prefs: SharedPreferences, incoming: String? = null) {
        val stored = prefs.all.keys.filter { it.startsWith("cached_response_report_v1_") }
            .map { it.removePrefix("cached_response_") }
        val order = prefs.getString("report_cache_order", null)?.split('|').orEmpty()
        val keep = recentReportKeys(order.filter { it in stored } + stored.filterNot { it in order }, incoming)
        prefs.edit().apply {
            stored.filterNot { it in keep }.forEach { remove("cached_response_$it") }
            putString("report_cache_order", keep.joinToString("|"))
        }.apply()
    }

    /** Remove the plaintext file written by builds before the fallback was removed. */
    private fun deleteLegacyPlaintextFallback(ctx: Context) {
        if (legacyFallbackCleaned) return
        legacyFallbackCleaned = true
        runCatching { ctx.deleteSharedPreferences(LEGACY_PLAINTEXT_PREFS) }
    }

    override suspend fun load(): StoredCredentials? = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            val prefs = getPrefs() ?: return@synchronized inMemoryCreds
            val roll = prefs.getString("roll", null) ?: return@synchronized inMemoryCreds
            val pass = prefs.getString("pwd", null) ?: return@synchronized inMemoryCreds
            val rememberMe = prefs.getBoolean("remember_me", true)
            val timestamp = prefs.getLong("last_login_ts", System.currentTimeMillis())
            return@synchronized StoredCredentials(roll, pass, rememberMe, timestamp)
        }
    }

    override suspend fun save(creds: StoredCredentials): Unit = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            inMemoryCreds = creds
            val prefs = getPrefs() ?: return@synchronized
            prefs.edit()
                .putString("roll", creds.rollNo)
                .putString("pwd", creds.password)
                .putBoolean("remember_me", creds.rememberMe)
                .putLong("last_login_ts", creds.lastLoginTimestamp)
                .apply()
        }
    }

    override suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            inMemoryCreds = null
            inMemoryCache = null
            inMemoryCacheFetchedAt = null
            inMemoryTargetPct = null
            inMemoryResponses.clear()
            contextProvider()?.let { deleteLegacyPlaintextFallback(it) }
            val prefs = getPrefs() ?: return@synchronized
            prefs.edit().clear().apply()
        }
    }

    override suspend fun getCachedAttendance(): String? = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            val prefs = getPrefs() ?: return@synchronized inMemoryCache
            return@synchronized prefs.getString("cached_attendance_json", null) ?: inMemoryCache
        }
    }

    override suspend fun getCachedAttendanceFetchedAt(): Long? = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            val prefs = getPrefs() ?: return@synchronized inMemoryCacheFetchedAt
            return@synchronized prefs.getLong("cached_attendance_at", 0L)
                .takeIf { it > 0L } ?: inMemoryCacheFetchedAt
        }
    }

    override suspend fun saveCachedAttendance(json: String, fetchedAt: Long): Unit =
        withContext(Dispatchers.IO) {
            synchronized(this@AndroidCredentialStore) {
                inMemoryCache = json
                inMemoryCacheFetchedAt = fetchedAt
                val prefs = getPrefs() ?: return@synchronized
                prefs.edit()
                    .putString("cached_attendance_json", json)
                    .putLong("cached_attendance_at", fetchedAt)
                    .apply()
            }
        }

    override suspend fun getCachedResponse(key: String): String? = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            val prefs = getPrefs() ?: return@synchronized inMemoryResponses[key]
            return@synchronized prefs.getString("cached_response_$key", null) ?: inMemoryResponses[key]
        }
    }

    override suspend fun saveCachedResponse(key: String, json: String): Unit = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            inMemoryResponses.remove(key)
            inMemoryResponses[key] = json
            val prefs = getPrefs()
            if (key.startsWith("report_v1_")) {
                val keep = recentReportKeys(inMemoryResponses.keys.filter { it.startsWith("report_v1_") }, key)
                inMemoryResponses.keys.removeAll { it.startsWith("report_v1_") && it !in keep }
                if (prefs != null) trimReportCache(prefs, key)
            }
            prefs?.edit()?.putString("cached_response_$key", json)?.apply()
        }
    }

    override suspend fun getTargetPct(): Double? = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            // A display preference, not a credential: keep it in UI prefs so
            // logging out does not reset it (clear() only wipes the secure file).
            val prefs = contextProvider()
                ?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
                ?: return@synchronized inMemoryTargetPct
            return@synchronized prefs.getString("target_pct", null)?.toDoubleOrNull() ?: inMemoryTargetPct
        }
    }

    override suspend fun saveTargetPct(percentage: Double): Unit = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            inMemoryTargetPct = percentage
            contextProvider()
                ?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
                ?.edit()?.putString("target_pct", percentage.toString())?.apply()
        }
    }

    override suspend fun getPeriodCountMode(): String? = withContext(Dispatchers.IO) {
        uiPrefs()?.getString("period_count_mode", null)
    }

    override suspend fun savePeriodCountMode(id: String): Unit = withContext(Dispatchers.IO) {
        uiPrefs()?.edit()?.putString("period_count_mode", id)?.apply()
    }

    override suspend fun getCustomPeriodCount(): Int? = withContext(Dispatchers.IO) {
        uiPrefs()?.let { prefs ->
            if (prefs.contains("custom_period_count")) {
                prefs.getInt("custom_period_count", DEFAULT_CUSTOM_PERIOD_COUNT)
            } else null
        }
    }

    override suspend fun saveCustomPeriodCount(count: Int): Unit = withContext(Dispatchers.IO) {
        uiPrefs()?.edit()?.putInt("custom_period_count", normalizeCustomPeriodCount(count))?.apply()
    }

    override suspend fun getApiBaseUrl(): String? = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            val prefs = getPrefs() ?: return@synchronized null
            return@synchronized prefs.getString("api_base_url", null)
        }
    }

    override suspend fun saveApiBaseUrl(url: String): Unit = withContext(Dispatchers.IO) {
        synchronized(this@AndroidCredentialStore) {
            val prefs = getPrefs() ?: return@synchronized
            prefs.edit().putString("api_base_url", url).apply()
        }
    }

override suspend fun getUse24HourClock(): Boolean? = withContext(Dispatchers.IO) {
        val ui = contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        if (ui != null && ui.contains("use_24h_clock")) return@withContext ui.getBoolean("use_24h_clock", false)
        // One-time migration: old builds kept this in the encrypted store.
        val enc = getPrefs()
        if (enc != null && enc.contains("use_24h_clock")) {
            val v = enc.getBoolean("use_24h_clock", false)
            ui?.edit()?.putBoolean("use_24h_clock", v)?.apply()
            return@withContext v
        }
        null
    }

    override suspend fun saveUse24HourClock(enabled: Boolean): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("use_24h_clock", enabled)?.apply()
    }

override suspend fun getThemeMode(): String? = withContext(Dispatchers.IO) {
        peekThemeMode() ?: getPrefs()?.getString("theme_mode", null)?.also {
            contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)?.edit()?.putString("theme_mode", it)?.apply()
        }
    }

    override suspend fun saveThemeMode(id: String): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)?.edit()?.putString("theme_mode", id)?.apply()
    }

    override fun peekThemeMode(): String? =
        contextProvider()
            ?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.getString("theme_mode", null)

override suspend fun getAmoledDark(): Boolean? = withContext(Dispatchers.IO) { peekAmoledDark() }

    override suspend fun saveAmoledDark(enabled: Boolean): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("amoled_dark", enabled)?.apply()
    }

    override fun peekAmoledDark(): Boolean? {
        val prefs = contextProvider()
            ?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?: return null
        return if (prefs.contains("amoled_dark")) prefs.getBoolean("amoled_dark", false) else null
    }

override suspend fun getRegisterTotalsPinned(): Boolean? = withContext(Dispatchers.IO) {
        val ui = contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        if (ui != null && ui.contains("register_totals_pinned")) return@withContext ui.getBoolean("register_totals_pinned", false)
        // One-time migration: old builds kept this in the encrypted store.
        val enc = getPrefs()
        if (enc != null && enc.contains("register_totals_pinned")) {
            val v = enc.getBoolean("register_totals_pinned", false)
            ui?.edit()?.putBoolean("register_totals_pinned", v)?.apply()
            return@withContext v
        }
        null
    }

    override suspend fun saveRegisterTotalsPinned(enabled: Boolean): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("register_totals_pinned", enabled)?.apply()
    }

override suspend fun getMotionEnabled(): Boolean? = withContext(Dispatchers.IO) { peekMotionEnabled() }

    override suspend fun saveMotionEnabled(enabled: Boolean): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("motion_enabled", enabled)?.apply()
    }

    override fun peekMotionEnabled(): Boolean? {
        val prefs = contextProvider()
            ?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?: return null
        return if (prefs.contains("motion_enabled")) prefs.getBoolean("motion_enabled", true) else null
    }

    // Not a secret, so it lives only in the unencrypted UI prefs: readable
    // before the first frame, and it never waits on the keystore.
    override suspend fun getProfileStyle(): String? = withContext(Dispatchers.IO) { peekProfileStyle() }

    override suspend fun saveProfileStyle(id: String): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putString("profile_style", id)?.apply()
    }

    override fun peekProfileStyle(): String? =
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.getString("profile_style", null)

    override suspend fun getWidgetLayout(): String? = withContext(Dispatchers.IO) {
        peekWidgetLayout()
    }

    override fun peekWidgetLayout(): String? =
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.getString("widget_layout", null)

    override suspend fun saveWidgetLayout(id: String): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putString("widget_layout", id)?.apply()
    }

    override suspend fun getAttendanceAlertsEnabled(): Boolean? = withContext(Dispatchers.IO) {
        uiPrefs()?.let { prefs ->
            if (prefs.contains("attendance_alerts")) prefs.getBoolean("attendance_alerts", true) else null
        }
    }

    override suspend fun saveAttendanceAlertsEnabled(enabled: Boolean): Unit =
        withContext(Dispatchers.IO) {
            uiPrefs()?.edit()?.putBoolean("attendance_alerts", enabled)?.apply()
        }

    override suspend fun getMorningDigestEnabled(): Boolean? = withContext(Dispatchers.IO) {
        uiPrefs()?.let { prefs ->
            if (prefs.contains("morning_digest")) prefs.getBoolean("morning_digest", false) else null
        }
    }

    override suspend fun saveMorningDigestEnabled(enabled: Boolean): Unit =
        withContext(Dispatchers.IO) {
            uiPrefs()?.edit()?.putBoolean("morning_digest", enabled)?.apply()
        }

    override suspend fun getUpdateNotificationsEnabled(): Boolean? = withContext(Dispatchers.IO) {
        uiPrefs()?.let { prefs ->
            if (prefs.contains("update_notifications")) {
                prefs.getBoolean("update_notifications", true)
            } else null
        }
    }

    override suspend fun saveUpdateNotificationsEnabled(enabled: Boolean): Unit =
        withContext(Dispatchers.IO) {
            uiPrefs()?.edit()?.putBoolean("update_notifications", enabled)?.apply()
        }

    override suspend fun getNotificationPromptShown(): Boolean? = withContext(Dispatchers.IO) {
        uiPrefs()?.let { prefs ->
            if (prefs.contains("notification_prompt_shown")) {
                prefs.getBoolean("notification_prompt_shown", false)
            } else null
        }
    }

    override suspend fun saveNotificationPromptShown(shown: Boolean): Unit =
        withContext(Dispatchers.IO) {
            uiPrefs()?.edit()?.putBoolean("notification_prompt_shown", shown)?.apply()
        }

    override suspend fun getLookAnnouncementShown(): Boolean? = withContext(Dispatchers.IO) {
        uiPrefs()?.let { prefs ->
            if (prefs.contains("look_announcement_shown")) {
                prefs.getBoolean("look_announcement_shown", false)
            } else null
        }
    }

    override suspend fun saveLookAnnouncementShown(shown: Boolean): Unit =
        withContext(Dispatchers.IO) {
            uiPrefs()?.edit()?.putBoolean("look_announcement_shown", shown)?.apply()
        }

    private fun uiPrefs() = contextProvider()
        ?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)

override suspend fun getSundayClassesEnabled(): Boolean? = withContext(Dispatchers.IO) {
        val ui = contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        if (ui != null && ui.contains("sunday_classes_enabled")) return@withContext ui.getBoolean("sunday_classes_enabled", false)
        // One-time migration: old builds kept this in the encrypted store.
        val enc = getPrefs()
        if (enc != null && enc.contains("sunday_classes_enabled")) {
            val v = enc.getBoolean("sunday_classes_enabled", false)
            ui?.edit()?.putBoolean("sunday_classes_enabled", v)?.apply()
            return@withContext v
        }
        null
    }

    override suspend fun saveSundayClassesEnabled(enabled: Boolean): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("sunday_classes_enabled", enabled)?.apply()
    }

override suspend fun getLoginFailures(): String? = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)?.getString("login_failures", null)
    }

    override suspend fun saveLoginFailures(value: String?): Unit = withContext(Dispatchers.IO) {
        val e = contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)?.edit()
        if (value == null) e?.remove("login_failures") else e?.putString("login_failures", value)
        e?.apply()
    }

    override suspend fun getBiometricLockEnabled(): Boolean? = withContext(Dispatchers.IO) {
        val ui = contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        if (ui != null && ui.contains("biometric_lock")) return@withContext ui.getBoolean("biometric_lock", false)
        // One-time migration: old builds kept this in the encrypted store.
        val enc = getPrefs()
        if (enc != null && enc.contains("biometric_lock")) {
            val v = enc.getBoolean("biometric_lock", false)
            ui?.edit()?.putBoolean("biometric_lock", v)?.apply()
            return@withContext v
        }
        null
    }

    override suspend fun saveBiometricLockEnabled(enabled: Boolean): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("biometric_lock", enabled)?.apply()
    }

    override suspend fun getCrashReportsEnabled(): Boolean? = withContext(Dispatchers.IO) {
        val ui = contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        if (ui != null && ui.contains("crash_reports")) return@withContext ui.getBoolean("crash_reports", false)
        // One-time migration: old builds kept this in the encrypted store.
        val enc = getPrefs()
        if (enc != null && enc.contains("crash_reports")) {
            val v = enc.getBoolean("crash_reports", false)
            ui?.edit()?.putBoolean("crash_reports", v)?.apply()
            return@withContext v
        }
        null
    }

    override suspend fun saveCrashReportsEnabled(enabled: Boolean): Unit = withContext(Dispatchers.IO) {
        contextProvider()?.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("crash_reports", enabled)?.apply()
    }

    private companion object {
        /** Unencrypted prefs holding only non-secret UI state, readable pre-composition. */
        const val UI_PREFS = "viit_ui_prefs"

        /** Old insecure fallback file; deleted on first successful (or failed) open. */
        const val LEGACY_PLAINTEXT_PREFS = "viit_secure_prefs_fallback"
    }
}

private val androidStore = AndroidCredentialStore { AppContextProvider.context }

actual fun getCredentialStore(): CredentialStore = androidStore
