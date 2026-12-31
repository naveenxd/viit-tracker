package com.vignan.tracker

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Central widget logic for the attendance widget.
 *
 * - Renders REAL attendance data (cached first, refreshed from the network), including
 *   today's per-subject status chips.
 * - Tap-to-refresh: tapping the widget fires [ACTION_REFRESH] which triggers a network
 *   refetch (no app launch), re-renders the widget and toasts the outcome.
 */
object WidgetUpdater {

    /** Broadcast action sent when the user taps the widget. */
    const val ACTION_REFRESH = "com.vignan.tracker.action.WIDGET_REFRESH"

    /** How long the post-refresh footer confirmation stays on screen. */
    private const val FLASH_HOLD_MS = 3_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Monotonic id of the last render — lets a delayed re-render detect staleness. */
    private val renderSeq = AtomicInteger(0)

    /** Guards the shared-cache observer so one process installs at most one. */
    private val observing = AtomicBoolean(false)

    // ---------------------------------------------------------------- entry points

    /**
     * Push the latest known data into all widget instances and start listening
     * for snapshots fetched by the app. Cache-only: no network.
     *
     * Called from [onUpdate] and from the activity so an app fetch can update
     * widgets that are already on the home screen.
     */
    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            if (!hasAnyWidget(appContext)) return@launch

            val data = loadCached(appContext) ?: WidgetData.syncing()
            startObserving(appContext)
            renderAll(appContext, data)
        }
    }

    /**
     * Re-render whenever the app (or another writer) publishes a snapshot.
     * Snapshots sourced from this widget are skipped: the tap/schedule paths
     * already render them with their own transient footer feedback.
     */
    private fun startObserving(context: Context) {
        if (!observing.compareAndSet(false, true)) return

        scope.launch {
            AttendanceCache.snapshot.collect { entry ->
                if (entry == null || entry.source == AttendanceSnapshotSource.WIDGET) {
                    return@collect
                }
                renderAll(context, WidgetData.from(entry.response, entry.fetchedAt))
            }
        }

        // Logout/expired session from the app should clear the widget too.
        scope.launch {
            AttendanceCache.invalidations.collect { event ->
                if (event.source != AttendanceSnapshotSource.WIDGET) {
                    renderAll(context, WidgetData.syncing())
                }
            }
        }
    }

    /** Runs in a JobService, so slow college Wi-Fi cannot time out a broadcast. */
    suspend fun refresh(context: Context, fromTap: Boolean) {
        val before = loadCached(context) ?: WidgetData.syncing()
        renderAll(context, before.asSyncing())
        val result = AttendanceRepository().fetchLiveAttendance(
            source = AttendanceSnapshotSource.WIDGET
        )
        val outcome = result.fold(
            onSuccess = { resp ->
                WidgetRefreshOutcome(
                    data = WidgetData.from(resp, System.currentTimeMillis()),
                    toast = "Attendance updated",
                    flash = WidgetFlash("updated ✓", ok = true)
                )
            },
            onFailure = { err ->
                when {
                    err is ApiError.InvalidCredentials -> WidgetRefreshOutcome(
                        WidgetData.syncing(), "Session expired — log in to refresh",
                        WidgetFlash("session expired", ok = false)
                    )
                    before.isSyncing -> WidgetRefreshOutcome(
                        before, "Update failed — no cached data",
                        WidgetFlash("couldn't update", ok = false)
                    )
                    else -> WidgetRefreshOutcome(
                        before, "Update failed — showing cached data",
                        WidgetFlash("couldn't update", ok = false)
                    )
                }
            }
        )
        val seq = renderAll(context, outcome.data, if (fromTap) outcome.flash else null, refreshing = false)
        if (fromTap) {
            toast(context, outcome.toast)
            scope.launch {
                delay(FLASH_HOLD_MS)
                if (renderSeq.get() == seq) renderAll(context, outcome.data)
            }
        }
    }

    /** PendingIntent that broadcasts [ACTION_REFRESH] instead of opening the app. */
    private fun refreshPendingIntent(context: Context, provider: Class<*>): PendingIntent {
        val intent = Intent(context, provider).apply {
            action = ACTION_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun hasAnyWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(
            ComponentName(context, AttendanceAppWidget::class.java)
        )
        return ids.isNotEmpty()
    }

    // ---------------------------------------------------------------- data loading

    private suspend fun loadCached(context: Context): WidgetData? {
        val repository = AttendanceRepository()
        val creds = repository.getStoredCredentials() ?: return null
        if (!repository.isSessionValid(creds, System.currentTimeMillis())) return null
        val snapshot = AttendanceCache.load() ?: return null
        return WidgetData.from(snapshot.response, snapshot.fetchedAt)
    }

    // ---------------------------------------------------------------- rendering

    /**
     * Write a snapshot into every widget instance.
     *
     * @param flash transient footer confirmation ("updated ✓") after a tap refresh.
     * @return the render generation, so callers can tell whether a later render has
     *         superseded this one before scheduling a revert.
     */
    private fun renderAll(
        context: Context,
        data: WidgetData,
        flash: WidgetFlash? = null,
        refreshing: Boolean = WidgetRefreshJob.isRefreshing
    ): Int {
        val seq = renderSeq.incrementAndGet()
        val manager = AppWidgetManager.getInstance(context)
        val layout = WidgetLayout.fromId(getCredentialStore().peekWidgetLayout())
        val look = ProfileStyle.fromId(getCredentialStore().peekProfileStyle())
        val theme = WidgetLookRenderer.resolveThemeVariant(context)
        val density = context.resources.displayMetrics.density

        run {
            val ids = manager.getAppWidgetIds(
                ComponentName(context, AttendanceAppWidget::class.java)
            )
            ids.forEach { id ->
                val options = manager.getAppWidgetOptions(id)
                val shown = if (refreshing) data.asSyncing() else data
                val description = if (refreshing) {
                    "Updating attendance. Please wait."
                } else if (shown.conducted > 0) {
                    "Attendance ${formatPercentage(shown.overallPercentage)}, " +
                        "${shown.attended} of ${shown.conducted} classes attended. Tap to refresh."
                } else {
                    "Attendance is syncing. Tap to refresh."
                }

                fun sizedViews(width: Int, height: Int, maxDimPx: Float): RemoteViews {
                    val views = RemoteViews(context.packageName, R.layout.widget_attendance)
                    val bitmap = WidgetLookRenderer.renderWidget(
                        context = context,
                        look = look,
                        theme = theme,
                        layout = layout,
                        data = shown,
                        flash = flash,
                        widthDp = width,
                        heightDp = height,
                        density = density,
                        maxDimensionPx = maxDimPx,
                    )
                    views.setViewVisibility(R.id.widget_container, View.GONE)
                    views.setViewVisibility(R.id.widget_bg_image, View.GONE)
                    views.setViewVisibility(R.id.widget_full_canvas, View.VISIBLE)
                    views.setImageViewBitmap(R.id.widget_full_canvas, bitmap)
                    views.setOnClickPendingIntent(
                        R.id.widget_root,
                        if (refreshing) null else refreshPendingIntent(context, AttendanceAppWidget::class.java)
                    )
                    views.setContentDescription(R.id.widget_root, description)
                    return views
                }

                val sizes = if (Build.VERSION.SDK_INT >= 31) {
                    @Suppress("DEPRECATION")
                    options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                        ?.filter { it.width > 0 && it.height > 0 }
                        ?.distinctBy { ((it.width / 10f).roundToInt() * 10) to ((it.height / 10f).roundToInt() * 10) }
                        ?.take(4)
                } else null
                val views = if (Build.VERSION.SDK_INT >= 31 && !sizes.isNullOrEmpty()) {
                    val maxDim = if (sizes.size <= 2) 760f else 600f
                    RemoteViews(sizes.associateWith { sizedViews(it.width.toInt(), it.height.toInt(), maxDim) })
                } else {
                    val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
                    val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150)
                    val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
                    RemoteViews(sizedViews(maxWidth, minHeight, 760f), sizedViews(minWidth, maxHeight, 760f))
                }
                manager.updateAppWidget(id, views)
            }
        }

        return seq
    }

    private suspend fun toast(context: Context, message: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}

