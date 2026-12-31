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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One quiet morning notification with today's timetable and current attendance.
 *
 * Opt-in from Settings. WorkManager cannot promise an exact wall-clock minute;
 * the first run is delayed to the next 08:00 and the request repeats daily.
 */
class MorningDigestWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        AppContextProvider.context = applicationContext
        AppSettings.load()
        if (!AppSettings.morningDigestEnabled) return@withContext Result.success()
        if (!canPostNotifications(applicationContext)) return@withContext Result.success()

        val repository = AttendanceRepository()
        val creds = repository.getStoredCredentials() ?: return@withContext Result.success()
        if (!repository.isSessionValid(creds, System.currentTimeMillis())) {
            return@withContext Result.success()
        }

        val store = getCredentialStore()
        val fetchedAt = store.getCachedAttendanceFetchedAt() ?: return@withContext Result.success()
        if (isAttendanceExpired(fetchedAt)) return@withContext Result.success()
        val json = store.getCachedAttendance() ?: return@withContext Result.success()
        val response = runCatching {
            AppJson.decodeFromString<LiveAttendanceResponse>(json)
        }.getOrNull() ?: return@withContext Result.success()

        val summary = todaySummary(response) ?: return@withContext Result.success()
        val pct = response.profile.aggregate.percentage
        val target = normalizeTargetPct(store.getTargetPct() ?: DEFAULT_TARGET_PCT)
        val attendance = "Attendance ${formatPercentage(pct)}%" +
            if (pct < target) " · below ${target.toInt()}% target" else ""

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val prefs = applicationContext.getSharedPreferences("viit_alerts", Context.MODE_PRIVATE)
        if (prefs.getString("digest_day", "") == today) return@withContext Result.success()

        if (notifyDigest(applicationContext, "$summary · $attendance")) {
            prefs.edit().putString("digest_day", today).apply()
        }
        Result.success()
    }

    private fun todaySummary(response: LiveAttendanceResponse): String? {
        val weekday = SimpleDateFormat("EEE", Locale.US)
            .format(Date())
            .uppercase(Locale.US)
        val day = response.attendance.timetable.firstOrNull {
            it.day.trim().take(3).uppercase(Locale.US) == weekday
        }
        val periods = day?.periods.orEmpty()
            .filter { it.subject.isNotBlank() }
            .sortedBy { it.slotNumber }
        if (periods.isEmpty()) return "No classes in today's timetable"

        val subjects = periods.map { it.subject.substringAfter('-').trim().ifBlank { it.subject } }
            .distinct()
        val firstTime = periods.first().time.takeIf { it.isNotBlank() }?.let { raw ->
            formatFirstStartTime(raw, AppSettings.use24HourClock)
        }
        val subjectText = subjects.take(3).joinToString(", ") +
            if (subjects.size > 3) " +${subjects.size - 3}" else ""
        return buildString {
            append(periods.size)
            append(if (periods.size == 1) " period" else " periods")
            append(" · ")
            append(subjectText)
            if (firstTime != null) {
                append(" · first at ")
                append(firstTime)
            }
        }
    }

    private fun formatFirstStartTime(raw: String, use24Hour: Boolean): String {
        val match = Regex("""(\d{1,2})[.:](\d{2})(?:\s*([AaPp])\.?\s*[Mm]\.?)?""").find(raw)
            ?: return raw
        val hour = match.groupValues[1].toIntOrNull() ?: return raw
        val minute = match.groupValues[2].toIntOrNull() ?: return raw
        if (minute !in 0..59) return raw
        val minutesOfDay = when (match.groupValues[3].uppercase(Locale.US)) {
            "A" -> if (hour in 1..12) (hour % 12) * 60 + minute else return raw
            "P" -> if (hour in 1..12) ((hour % 12) + 12) * 60 + minute else return raw
            else -> when (hour) {
                in 1..7 -> (hour + 12) * 60 + minute
                in 0..23 -> hour * 60 + minute
                else -> return raw
            }
        }
        return formatClockTime(minutesOfDay, use24Hour)
    }

    private fun notifyDigest(context: Context, text: String): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Morning digest",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Today's timetable and attendance, once each morning" }
            )
        }
        val intent = Intent(context, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_icon_notebook_mono)
            .setContentTitle("Today at VIIT")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        return runCatching { manager.notify(NOTIFICATION_ID, notification) }.isSuccess
    }

    companion object {
        private const val CHANNEL_ID = "digest"
        private const val NOTIFICATION_ID = 2003
        private const val WORK_NAME = "morning-digest"

        fun enqueue(context: Context) {
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 8)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
            }
            val delay = (next.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
            val request = PeriodicWorkRequestBuilder<MorningDigestWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
