package com.vignan.tracker

/** Share plain text with other apps. No-op if no app can take it. */
expect fun shareText(title: String, text: String)

/** Share a real file (CSV or JSON). The other app gets a .csv / .json file, not raw text. */
expect fun shareFile(title: String, fileName: String, mimeType: String, content: String)

/** Share a binary file (PDF export); writes [bytes] into the app cache. */
expect fun shareBinaryFile(title: String, fileName: String, mimeType: String, bytes: ByteArray)

/** True when the device can show a fingerprint / face prompt. */
expect fun biometricAvailable(): Boolean

/** Show the system unlock prompt. Calls [onResult] with true only on success. */
expect fun promptBiometric(title: String, onResult: (Boolean) -> Unit)

/** Ask for POST_NOTIFICATIONS when the user opts into alerts. No-op below Android 13. */
expect fun requestNotificationPermission()

/** Ask the widget to re-read its layout preferences. */
expect fun refreshWidgets()

/** Broadcast the widget receiver listens for after a layout change. */
const val WIDGET_SETTINGS_CHANGED_ACTION = "com.vignan.tracker.action.WIDGET_SETTINGS_CHANGED"

/** Current foreground activity, set by the host app. Android only. */
expect fun setHostActivity(activity: Any?)

/** Returns the active launcher icon id (matching [AppIcon.id]). */
expect fun currentAppIconId(): String

/** Switches the Android launcher activity-alias to the icon with [id]. Returns true on success. */
expect fun applyAppIcon(id: String): Boolean
