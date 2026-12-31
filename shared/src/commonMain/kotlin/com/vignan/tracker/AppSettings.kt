package com.vignan.tracker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * App-wide display preferences, persisted through [CredentialStore] so they
 * survive a restart.
 *
 * [use24HourClock] and [themeMode] are plain Compose state: anything that reads
 * them (the timetable clock, the "fetched at" stamp, the settings switch, every
 * colour token in [TrackerColors]) recomposes the moment the user changes them,
 * with no extra plumbing.
 */
object AppSettings {
    var use24HourClock by mutableStateOf(false)
        private set

    /** Which of the three looks is selected. Defaults to [ThemeMode.SYSTEM]. */
    var themeMode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    /**
     * True-black variant, kept separate from [themeMode] so it can be layered
     * on any dark appearance and survive a detour through the light look.
     */
    var amoledDark by mutableStateOf(false)
        private set

    /** Which hero the profile page opens with. Defaults to the original card. */
    var profileStyle by mutableStateOf(ProfileStyle.CLASSIC)
        private set

    /**
     * Attendance target the user is trying to stay above. Read by the status
     * helper, projection math and the widget; persisted so a cold start keeps
     * the same threshold.
     */
    var targetPct by mutableStateOf(DEFAULT_TARGET_PCT)
        private set

    /** Which source supplies the period universe used by bunk projections. */
    var periodCountMode by mutableStateOf(PeriodCountMode.TIMETABLE)
        private set

    /** Fixed periods per working day when [periodCountMode] is CUSTOM. */
    var customPeriodCount by mutableStateOf(DEFAULT_CUSTOM_PERIOD_COUNT)
        private set

    /**
     * Whether Sunday counts as a normal class day. Off by default: the college
     * usually shuts on Sundays, and the projection/picker grey the day out. On,
     * Sunday follows its timetable row and can be planned like any weekday.
     */
    var sundayClassesEnabled by mutableStateOf(false)
        private set

    /**
     * The register's RAW matrix: false (default) trails the per-subject totals
     * after the last date, true pins them to the right edge while the dates
     * scroll underneath. Flipped from Settings, not from the matrix itself.
     */
    var registerTotalsPinned by mutableStateOf(false)
        private set

    /** Detail preset for the home-screen widget. */
    var widgetLayout by mutableStateOf(WidgetLayout.FULL)
        private set

    /** Low-attendance background alerts. On to preserve the existing behaviour. */
    var attendanceAlertsEnabled by mutableStateOf(true)
        private set

    /** True once the one-time app-looks sheet on Profile has been dismissed. */
    var lookAnnouncementShown by mutableStateOf(true)
        private set

    /** One quiet notification each morning with today's timetable. Opt-in. */
    var morningDigestEnabled by mutableStateOf(false)
        private set

    /** GitHub APK update notices. Play builds update through Play instead. */
    var updateNotificationsEnabled by mutableStateOf(true)
        private set

    /** True once the app has shown the system notification prompt. */
    var notificationPromptShown by mutableStateOf(false)
        private set

    /**
     * Whether interface motion runs.
     *
     * True by default, and independent of Android's own animator-duration scale:
     * that setting is applied by the platform to every Compose animation clock,
     * so "Remove animations" already freezes the app. This switch is the app's
     * own kill switch on top — it also covers what the system scale cannot,
     * namely the choreography (stagger delays) and the press-scale feedback,
     * both of which would otherwise still run at their full duration.
     */
    var motionEnabled by mutableStateOf(true)
        private set

    /**
     * The dark/light appearance actually showing, once [ThemeMode.SYSTEM] has
     * resolved against [systemDark]. The picker shows the Amoled switch only
     * while this is true — there is nothing to make black otherwise.
     */
    val isDarkNow: Boolean
        get() = when (themeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            // Dark, and any stale id that resolved to a dark look.
            else -> true
        }

    /**
     * The device's own dark-mode flag — the input [ThemeMode.SYSTEM] resolves
     * from. [TrackerTheme] refreshes it during composition; [primeSystemDark]
     * sets it before the first frame so a system-dark device never flashes
     * light while the app boots.
     */
    var systemDark by mutableStateOf(false)
        internal set

    suspend fun load(store: CredentialStore = getCredentialStore()) {
        use24HourClock = store.getUse24HourClock() ?: false
        registerTotalsPinned = store.getRegisterTotalsPinned() ?: false
        store.getMotionEnabled()?.let { motionEnabled = it }
        store.getSundayClassesEnabled()?.let { sundayClassesEnabled = it }
        store.getProfileStyle()?.let { profileStyle = ProfileStyle.fromId(it) }
        store.getWidgetLayout()?.let { widgetLayout = WidgetLayout.fromId(it) }
        store.getTargetPct()?.let { targetPct = normalizeTargetPct(it) }
        store.getPeriodCountMode()?.let { periodCountMode = PeriodCountMode.fromId(it) }
        store.getCustomPeriodCount()?.let { customPeriodCount = normalizeCustomPeriodCount(it) }
        attendanceAlertsEnabled = store.getAttendanceAlertsEnabled() ?: true
        morningDigestEnabled = store.getMorningDigestEnabled() ?: false
        updateNotificationsEnabled = store.getUpdateNotificationsEnabled() ?: true
        notificationPromptShown = store.getNotificationPromptShown() ?: false
        lookAnnouncementShown = store.getLookAnnouncementShown() ?: false
        // Only overwrite when something was actually saved: primeThemeMode may
        // already have restored the values, and the async read must not undo
        // them on the way up.
        applyStoredTheme(store.getThemeMode(), store.getAmoledDark())
        biometricLockEnabled = store.getBiometricLockEnabled() ?: false
        crashReportsEnabled = store.getCrashReportsEnabled() ?: true
    }

    suspend fun setUse24HourClock(enabled: Boolean, store: CredentialStore = getCredentialStore()) {
        use24HourClock = enabled
        store.saveUse24HourClock(enabled)
    }

    suspend fun setThemeMode(mode: ThemeMode, store: CredentialStore = getCredentialStore()) {
        themeMode = mode
        store.saveThemeMode(mode.id)
        refreshWidgets()
    }

    suspend fun setAmoledDark(enabled: Boolean, store: CredentialStore = getCredentialStore()) {
        amoledDark = enabled
        store.saveAmoledDark(enabled)
        refreshWidgets()
    }

    suspend fun setRegisterTotalsPinned(
        enabled: Boolean,
        store: CredentialStore = getCredentialStore()
    ) {
        registerTotalsPinned = enabled
        store.saveRegisterTotalsPinned(enabled)
    }

    suspend fun setProfileStyle(style: ProfileStyle, store: CredentialStore = getCredentialStore()) {
        profileStyle = style
        store.saveProfileStyle(style.id)
        refreshWidgets()
    }

    suspend fun setWidgetLayout(layout: WidgetLayout, store: CredentialStore = getCredentialStore()) {
        widgetLayout = layout
        store.saveWidgetLayout(layout.id)
    }

    suspend fun setAttendanceAlertsEnabled(
        enabled: Boolean,
        store: CredentialStore = getCredentialStore()
    ) {
        attendanceAlertsEnabled = enabled
        store.saveAttendanceAlertsEnabled(enabled)
    }

    suspend fun setMorningDigestEnabled(
        enabled: Boolean,
        store: CredentialStore = getCredentialStore()
    ) {
        morningDigestEnabled = enabled
        store.saveMorningDigestEnabled(enabled)
    }

    suspend fun setUpdateNotificationsEnabled(
        enabled: Boolean,
        store: CredentialStore = getCredentialStore()
    ) {
        updateNotificationsEnabled = enabled
        store.saveUpdateNotificationsEnabled(enabled)
    }

    suspend fun markNotificationPromptShown(store: CredentialStore = getCredentialStore()) {
        notificationPromptShown = true
        store.saveNotificationPromptShown(true)
    }

    suspend fun markLookAnnouncementShown(store: CredentialStore = getCredentialStore()) {
        lookAnnouncementShown = true
        store.saveLookAnnouncementShown(true)
    }

    suspend fun setMotionEnabled(enabled: Boolean, store: CredentialStore = getCredentialStore()) {
        motionEnabled = enabled
        store.saveMotionEnabled(enabled)
    }

    suspend fun setSundayClassesEnabled(
        enabled: Boolean,
        store: CredentialStore = getCredentialStore()
    ) {
        sundayClassesEnabled = enabled
        store.saveSundayClassesEnabled(enabled)
    }

    suspend fun setTargetPct(
        percentage: Double,
        store: CredentialStore = getCredentialStore()
    ) {
        val normalized = normalizeTargetPct(percentage)
        targetPct = normalized
        store.saveTargetPct(normalized)
    }

    suspend fun setPeriodCountMode(
        mode: PeriodCountMode,
        store: CredentialStore = getCredentialStore()
    ) {
        periodCountMode = mode
        store.savePeriodCountMode(mode.id)
    }

    suspend fun setCustomPeriodCount(
        count: Int,
        store: CredentialStore = getCredentialStore()
    ) {
        val normalized = normalizeCustomPeriodCount(count)
        customPeriodCount = normalized
        store.saveCustomPeriodCount(normalized)
    }

    /**
     * Restore the saved selection from the unencrypted mirror, synchronously.
     *
     * Called before the first composition: building the encrypted store's master
     * key takes long enough that an async load would paint a frame of the wrong
     * theme first — a black flash for anyone on light mode.
     */
    fun primeThemeMode(store: CredentialStore = getCredentialStore()) {
        applyStoredTheme(store.peekThemeMode(), store.peekAmoledDark())
        // Same reason as the theme: the first composition already decides
        // whether the app's entrance animations run, so read the mirror now.
        store.peekMotionEnabled()?.let { motionEnabled = it }
        store.peekProfileStyle()?.let { profileStyle = ProfileStyle.fromId(it) }
    }

    /**
     * Seed the state from the persisted pair. Nulls leave the current value
     * alone, so a half-written store never resets the look mid-session.
     */
    private fun applyStoredTheme(storedId: String?, storedAmoled: Boolean?) {
        if (storedId != null) {
            themeMode = ThemeMode.fromId(storedId)
            // "amoled" used to be a mode of its own; it is a modifier of dark now.
            amoledDark = if (storedId == LEGACY_AMOLED_ID) true else storedAmoled ?: amoledDark
        } else {
            storedAmoled?.let { amoledDark = it }
        }
    }

    var biometricLockEnabled by mutableStateOf(false)
        private set

    var crashReportsEnabled by mutableStateOf(true)
        private set

    suspend fun setBiometricLockEnabled(enabled: Boolean, store: CredentialStore = getCredentialStore()) {
        biometricLockEnabled = enabled
        store.saveBiometricLockEnabled(enabled)
    }

    suspend fun setCrashReportsEnabled(enabled: Boolean, store: CredentialStore = getCredentialStore()) {
        crashReportsEnabled = enabled
        store.saveCrashReportsEnabled(enabled)
    }

    /** Seeded by the platform before the first composition. See [systemDark]. */
    fun primeSystemDark(isDark: Boolean) {
        systemDark = isDark
    }

    /** Id written by the builds that shipped Amoled as a fourth mode. */
    private const val LEGACY_AMOLED_ID = "amoled"
}

/**
 * Minutes-of-day → clock label.
 *
 * 12-hour keeps the college's published convention ("8.45–9.35"); 24-hour is
 * the standard colon form ("08:45–09:35"). Never adds a meridiem, because the
 * portal data never had one.
 */
fun formatClockTime(minutesOfDay: Int, use24Hour: Boolean = AppSettings.use24HourClock): String {
    val h24 = (minutesOfDay / 60) % 24
    val m = minutesOfDay % 60
    return if (use24Hour) {
        "${h24.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    } else {
        val h = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        "$h.${m.toString().padStart(2, '0')}"
    }
}
