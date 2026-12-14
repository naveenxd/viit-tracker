package com.vignan.tracker.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** A downloaded APK plus the SHA-256 the release published for it (if any). */
data class DownloadedApk(
    val file: File,
    /** Hex digest computed while streaming, used to verify the download. */
    val sha256: String,
)

/** The download's bytes didn't match the release's published checksum. */
class ChecksumMismatchException :
    IOException("Downloaded APK failed SHA-256 verification")

/** The download is signed by a key the installed app does not trust. */
class SignerMismatchException :
    IOException("Downloaded APK is signed by a different key")

object UpdateInstaller {

    private val client = HttpClient(OkHttp) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 120_000
            socketTimeoutMillis = 60_000
        }
    }

    /**
     * Streams the release APK into the app's cache, reporting progress in
     * `[0f, 1f]` and computing its SHA-256 on the fly (no second pass over the
     * file). Runs on [Dispatchers.IO].
     */
    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (Float) -> Unit,
    ): DownloadedApk = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() } // drop any partial download

        val target = File(dir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        client.prepareGet(url) {
            header(HttpHeaders.Accept, "application/octet-stream")
            header(HttpHeaders.UserAgent, "viit-tracker-updater")
        }.execute { response ->
            if (!response.status.isSuccess()) {
                // GitHub asset downloads redirect; a body here explains the failure.
                val detail = runCatching { response.bodyAsText() }.getOrNull().orEmpty()
                throw IOException("Download failed (HTTP ${response.status.value}) $detail")
            }
            val total = response.contentLength()?.takeIf { it > 0 } ?: -1L
            val channel = response.bodyAsChannel()
            var received = 0L
            channel.toInputStream().use { input ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        received += read
                        if (total > 0) {
                            onProgress((received.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
        if (!target.isFile || target.length() == 0L) {
            throw IOException("Downloaded APK is empty")
        }
        onProgress(1f)
        DownloadedApk(target, digest.digest().toHex())
    }

    /**
     * Verifies [apk] against [expectedSha256] (from the update manifest),
     * deleting it on mismatch so a corrupted download can never reach the
     * installer.
     */
    fun verifyChecksum(apk: DownloadedApk, expectedSha256: String?) {
        // Fail closed: no published hash means no install. A missing hash is a
        // release-manifest bug, not permission to install unverified bytes.
        if (expectedSha256.isNullOrBlank()) {
            apk.file.delete()
            throw ChecksumMismatchException()
        }
        if (!apk.sha256.equals(expectedSha256.trim(), ignoreCase = true)) {
            apk.file.delete()
            throw ChecksumMismatchException()
        }
    }

    /**
     * Refuses an APK whose signing certificate differs from the installed
     * app's. SHA-256 proves the bytes match the manifest; this proves the key
     * that signed them is ours, so a compromised manifest or mirror cannot
     * hand the user a repackaged build. Deletes on mismatch.
     */
    fun verifySigner(context: Context, apkFile: File) {
        val pm = context.packageManager
        val installed = runCatching {
            signerDigests(pm.getPackageInfo(context.packageName, signingFlags()))
        }.getOrNull()
        val candidate = runCatching {
            pm.getPackageArchiveInfo(apkFile.absolutePath, signingFlags())
                ?.let { signerDigests(it) }
        }.getOrNull()
        if (installed.isNullOrEmpty() || candidate.isNullOrEmpty() ||
            installed.intersect(candidate).isEmpty()
        ) {
            apkFile.delete()
            throw SignerMismatchException()
        }
    }

    private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            info.signatures.orEmpty()
        }
        return signatures.mapTo(mutableSetOf()) { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(byte) }
        }
    }

    /**
     * Hands [apkFile] to the system package installer through the FileProvider.
     * Falls back to the release page in the browser if the intent can't be
     * resolved (e.g. install-unknown-apps disabled beyond recovery).
     */
    fun install(context: Context, apkFile: File, fallbackUrl: String) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openUrl(context, fallbackUrl)
        } catch (_: IllegalArgumentException) {
            // Unknown authority / path — shouldn't happen, but never dead-end the user.
            openUrl(context, fallbackUrl)
        }
    }

    /** Opens [url] externally (browser fallback). */
    fun openUrl(context: Context, url: String) {
        if (url.isBlank()) return
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: ActivityNotFoundException) {
            // No browser available — nothing sensible left to do.
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }
}
