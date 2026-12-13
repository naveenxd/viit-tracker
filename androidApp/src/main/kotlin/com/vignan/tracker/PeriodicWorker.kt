package com.vignan.tracker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.concurrent.TimeUnit

@Serializable
private data class VersionJson(
    @SerialName("latest_version") val latestVersion: String? = null,
    @SerialName("latest_build") val latestBuild: Long? = null,
)

class PeriodicWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        AppContextProvider.context = applicationContext
        runCatching { GlanceWidgetUpdater.refresh(applicationContext, false) }
        dangerAlert(applicationContext)
        if (BuildConfig.DISTRIBUTION == "github") updateNotice(applicationContext)
        Result.success()
    }

    private suspend fun dangerAlert(context: Context) {
        val store = getCredentialStore()
        val target = store.getTargetPct() ?: DEFAULT_TARGET_PCT
        val json = store.getCachedAttendance() ?: return
        val pct = Regex(""""percentage"\s*:\s*([0-9.]+)""").find(json)?.groupValues?.get(1)?.toDoubleOrNull()
            ?: return
        if (pct >= target) return
        val today = LocalDate.now().toString()
        val prefs = context.getSharedPreferences("viit_alerts", Context.MODE_PRIVATE)
        if (prefs.getString("danger_day", "") == today) return
        prefs.edit().putString("danger_day", today).apply()
        notify(context, 2001, "Attendance below target",
            "You are at ${pct}% and your target is ${target}%. Open the app to see safe skips.")
    }

    private suspend fun updateNotice(context: Context) {
        val client = HttpClient(OkHttp)
        try {
            val response = client.get(
                "https://raw.githubusercontent.com/naveenxd/viit-tracker/main/version.json"
            )
            if (!response.status.isSuccess()) return
            val data = Json { ignoreUnknownKeys = true }
                .decodeFromString<VersionJson>(response.bodyAsText())
            val latest = data.latestBuild ?: return
            if (latest <= AppVersion.code(context)) return
            val prefs = context.getSharedPreferences("viit_alerts", Context.MODE_PRIVATE)
            if (prefs.getLong("notified_build", 0L) >= latest) return
            prefs.edit().putLong("notified_build", latest).apply()
            notify(context, 2002, "Update available",
                "Version ${data.latestVersion ?: latest} is ready. Open the app to update.")
        } catch (_: Exception) {
            // Best effort only.
        } finally {
            client.close()
        }
    }

    private fun notify(context: Context, id: Int, title: String, text: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel("alerts", "Attendance alerts", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val intent = Intent(context, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, "alerts")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(id, notification) }
    }

    companion object {
        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<PeriodicWorker>(6, TimeUnit.HOURS)
                                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "periodic-alerts", ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
