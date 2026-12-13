package com.vignan.tracker

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.biometric.BiometricManager
import java.io.File
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

actual fun shareText(title: String, text: String) {
    val ctx = AppContextProvider.context ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

actual fun shareFile(title: String, fileName: String, mimeType: String, content: String) {
    val ctx = AppContextProvider.context ?: return
    val uri = runCatching {
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content)
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
    }.getOrNull() ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

actual fun biometricAvailable(): Boolean {
    val ctx = AppContextProvider.context ?: return false
    return BiometricManager.from(ctx).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    ) == BiometricManager.BIOMETRIC_SUCCESS
}

actual fun promptBiometric(title: String, onResult: (Boolean) -> Unit) {
    val activity = AppContextProvider.activity as? FragmentActivity
    if (activity == null) { onResult(true); return }
    if (!biometricAvailable()) { onResult(true); return }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onResult(true) }
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onResult(false) }
        override fun onAuthenticationFailed() { Unit }
    })
    val info = BiometricPrompt.PromptInfo.Builder().setTitle(title)
        .setNegativeButtonText("Cancel").build()
    prompt.authenticate(info)
}

actual fun setHostActivity(activity: Any?) { AppContextProvider.activity = activity }
