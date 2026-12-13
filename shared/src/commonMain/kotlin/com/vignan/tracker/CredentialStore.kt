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
    suspend fun saveCachedAttendance(json: String)
    suspend fun getCachedResponse(key: String): String?
    suspend fun saveCachedResponse(key: String, json: String)
}

interface SettingsSection {
    suspend fun getTargetPct(): Double?
    suspend fun saveTargetPct(percentage: Double)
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
