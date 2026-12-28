package com.vignan.tracker

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import androidx.biometric.BiometricManager
import java.io.File
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

private fun launchChooser(send: Intent, title: String) {
    val activity = AppContextProvider.activity as? Activity
    val starter = activity ?: AppContextProvider.context ?: return
    val chooser = Intent.createChooser(send, title)
    if (activity == null) {
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { starter.startActivity(chooser) }
        .onFailure { Log.w("PlatformExtras", "Failed to open share chooser", it) }
}

actual fun shareText(title: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    launchChooser(send, title)
}

actual fun shareFile(title: String, fileName: String, mimeType: String, content: String) {
    shareBytes(title, fileName, mimeType, content.toByteArray(Charsets.UTF_8))
}

actual fun shareBinaryFile(title: String, fileName: String, mimeType: String, bytes: ByteArray) {
    shareBytes(title, fileName, mimeType, bytes)
}

private fun shareBytes(title: String, fileName: String, mimeType: String, bytes: ByteArray) {
    val ctx = AppContextProvider.context ?: return
    val uri = runCatching {
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
    }.onFailure {
        Log.w("PlatformExtras", "Failed to prepare shared file $fileName", it)
    }.getOrNull() ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    launchChooser(send, title)
}

actual fun biometricAvailable(): Boolean {
    val ctx = AppContextProvider.context ?: return false
    return BiometricManager.from(ctx).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    ) == BiometricManager.BIOMETRIC_SUCCESS
}

actual fun promptBiometric(title: String, onResult: (Boolean) -> Unit) {
    val activity = AppContextProvider.activity as? FragmentActivity
    // Fail closed. A lock the user turned on must never open just because the
    // activity is gone or the fingerprint was removed after the toggle was set.
    if (activity == null) { onResult(false); return }
    if (!biometricAvailable()) { onResult(false); return }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onResult(true) }
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onResult(false) }
        override fun onAuthenticationFailed() {}
    })
    val info = BiometricPrompt.PromptInfo.Builder().setTitle(title)
        .setNegativeButtonText("Cancel").build()
    prompt.authenticate(info)
}

actual fun requestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val activity = AppContextProvider.activity as? FragmentActivity ?: return
    if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    ) return
    activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4102)
}

actual fun refreshWidgets() {
    val ctx = AppContextProvider.context ?: return
    // The widget receiver lives in the app module, so address it by name rather
    // than creating a compile-time dependency from shared → androidApp.
    val intent = Intent(WIDGET_SETTINGS_CHANGED_ACTION).apply {
        setClassName(ctx.packageName, "com.vignan.tracker.AttendanceAppWidget")
        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
    }
    runCatching { ctx.sendBroadcast(intent) }
}

actual fun setHostActivity(activity: Any?) { AppContextProvider.activity = activity }

private const val ALIAS_PACKAGE = "com.vignan.tracker"

actual fun currentAppIconId(): String {
    val ctx = AppContextProvider.context ?: return AppIcon.NOTEBOOK.id
    val pm = ctx.packageManager
    for (icon in AppIcon.entries) {
        val cn = ComponentName(ctx.packageName, "$ALIAS_PACKAGE.${icon.aliasName}")
        val state = runCatching { pm.getComponentEnabledSetting(cn) }.getOrDefault(
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        )
        if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return icon.id
        if (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon.isDefault) return icon.id
    }
    return AppIcon.NOTEBOOK.id
}

actual fun applyAppIcon(id: String): Boolean {
    val ctx = AppContextProvider.context ?: return false
    val target = AppIcon.fromId(id)
    val pm = ctx.packageManager
    return runCatching {
        // Enable the new alias first so the launcher never sees zero entry points.
        pm.setComponentEnabledSetting(
            ComponentName(ctx.packageName, "$ALIAS_PACKAGE.${target.aliasName}"),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        for (icon in AppIcon.entries) {
            if (icon == target) continue
            pm.setComponentEnabledSetting(
                ComponentName(ctx.packageName, "$ALIAS_PACKAGE.${icon.aliasName}"),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        true
    }.onFailure {
        Log.w("PlatformExtras", "Failed to switch app icon to $id", it)
    }.getOrDefault(false)
}
