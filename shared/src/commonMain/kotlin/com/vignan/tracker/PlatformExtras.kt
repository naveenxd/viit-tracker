package com.vignan.tracker

/** Share plain text with other apps. No-op if no app can take it. */
expect fun shareText(title: String, text: String)

/** Share a real file (CSV or JSON). The other app gets a .csv / .json file, not raw text. */
expect fun shareFile(title: String, fileName: String, mimeType: String, content: String)

/** True when the device can show a fingerprint / face prompt. */
expect fun biometricAvailable(): Boolean

/** Show the system unlock prompt. Calls [onResult] with true only on success. */
expect fun promptBiometric(title: String, onResult: (Boolean) -> Unit)

/** Current foreground activity, set by the host app. Android only. */
expect fun setHostActivity(activity: Any?)
