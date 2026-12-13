package com.vignan.tracker

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/** Crash reporting. Saves locally first, then sends to POST /crash on the analytics Worker (viit-tracker-analytics repo). Reports are read in that Worker's protected dashboard, Crash reports section. */
object CrashReporter {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val text = buildString {
                    append(throwable.toString()).append("\n")
                    append(throwable.stackTraceToString())
                }
                File(context.filesDir, FILE).writeText(text.take(12000))
            }
            previous?.uncaughtException(thread, throwable)
        }
        sendPending(context)
    }

    private fun sendPending(context: Context) {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return
        CoroutineScope(Dispatchers.IO).launch {
            val enabled = runCatching { getCredentialStore().getCrashReportsEnabled() }.getOrNull() ?: true
            if (!enabled) { file.delete(); return@launch }
            val body = JSONObject().apply {
                put("version", AppVersion.name(context))
                put("build", AppVersion.code(context))
                put("flavor", BuildConfig.DISTRIBUTION)
                put("api", android.os.Build.VERSION.SDK_INT)
                put("stack", runCatching { file.readText() }.getOrDefault(""))
            }.toString()
            val sent = runCatching {
                val client = HttpClient(OkHttp) {
                    install(HttpTimeout) {
                        requestTimeoutMillis = 10_000
                        connectTimeoutMillis = 5_000
                    }
                }
                try {
                    val url = BuildConfig.ANALYTICS_URL.trimEnd('/') + "/crash"
                    client.post(url) {
                        header("X-App-Key", BuildConfig.ANALYTICS_KEY)
                        header("Content-Type", "application/json")
                        setBody(body)
                    }.status.value in 200..299
                } finally { client.close() }
            }.getOrDefault(false)
            if (sent) file.delete()
        }
    }
}
