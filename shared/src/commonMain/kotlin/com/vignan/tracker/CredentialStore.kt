package com.vignan.tracker

data class StoredCredentials(
    val rollNo: String,
    val password: String,
    val rememberMe: Boolean = true,
    val lastLoginTimestamp: Long = System.currentTimeMillis()
)

interface CredentialSection {
    suspend fun load(): StoredCredentials?
    suspend fun save(creds: StoredCredentials)
    suspend fun clear()
}

interface CacheSection {
    suspend fun getCachedAttendance(): String?
    /** Local wall-clock time the cached snapshot was published (0 when unknown). */
    suspend fun getCachedAttendanceFetchedAt(): Long?
    suspend fun saveCachedAttendance(json: String, fetchedAt: Long)
    suspend fun getCachedResponse(key: String): String?
    suspend fun saveCachedResponse(key: String, json: String)
}

interface SettingsSection {
    suspend fun getTargetPct(): Double?
    suspend fun saveTargetPct(percentage: Double)
    suspend fun getPeriodCountMode(): String?
    suspend fun savePeriodCountMode(id: String)
    suspend fun getCustomPeriodCount(): Int?
    suspend fun saveCustomPeriodCount(count: Int)
    suspend fun getApiBaseUrl(): String?
    suspend fun saveApiBaseUrl(url: String)
    suspend fun getUse24HourClock(): Boolean?
    suspend fun saveUse24HourClock(enabled: Boolean)
    suspend fun getThemeMode(): String?
    suspend fun saveThemeMode(id: String)
    suspend fun getAmoledDark(): Boolean?
    suspend fun saveAmoledDark(enabled: Boolean)
    suspend fun getRegisterTotalsPinned(): Boolean?
    suspend fun saveRegisterTotalsPinned(enabled: Boolean)
    suspend fun getMotionEnabled(): Boolean?
    suspend fun saveMotionEnabled(enabled: Boolean)
    suspend fun getSundayClassesEnabled(): Boolean?
    suspend fun saveSundayClassesEnabled(enabled: Boolean)
    suspend fun getProfileStyle(): String?
    suspend fun saveProfileStyle(id: String)
    /** Global widget preset (full / standard / minimal). */
    suspend fun getWidgetLayout(): String?
    suspend fun saveWidgetLayout(id: String)
    /** Synchronous read for the widget renderer, which cannot suspend. */
    fun peekWidgetLayout(): String?
    suspend fun getAttendanceAlertsEnabled(): Boolean?
    suspend fun saveAttendanceAlertsEnabled(enabled: Boolean)
    suspend fun getMorningDigestEnabled(): Boolean?
    suspend fun saveMorningDigestEnabled(enabled: Boolean)
    suspend fun getUpdateNotificationsEnabled(): Boolean?
    suspend fun saveUpdateNotificationsEnabled(enabled: Boolean)
    /** True once the app asked for notification permission, so it never nags. */
    suspend fun getNotificationPromptShown(): Boolean?
    suspend fun saveNotificationPromptShown(shown: Boolean)
    /** True once the one-time app-looks announcement sheet on Profile was shown. */
    suspend fun getLookAnnouncementShown(): Boolean?
    suspend fun saveLookAnnouncementShown(shown: Boolean)
    fun peekProfileStyle(): String?
    fun peekThemeMode(): String?
    fun peekAmoledDark(): Boolean?
    fun peekMotionEnabled(): Boolean?
    /** Failed-login timestamps (ms, comma list). Persisted so the limit survives app kill. */
    suspend fun getLoginFailures(): String?
    suspend fun saveLoginFailures(value: String?)
    /** Profile unlock prompt on/off. Plain preference, not a secret. */
    suspend fun getBiometricLockEnabled(): Boolean?
    suspend fun saveBiometricLockEnabled(enabled: Boolean)
    /** Crash reports sent on next launch. Default on; plain preference. */
    suspend fun getCrashReportsEnabled(): Boolean?
    suspend fun saveCrashReportsEnabled(enabled: Boolean)
}

interface CredentialStore : CredentialSection, CacheSection, SettingsSection {
}

expect fun getCredentialStore(): CredentialStore
