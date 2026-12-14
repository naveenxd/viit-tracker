package com.vignan.tracker

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.util.TypedValue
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

        run {
            val ids = manager.getAppWidgetIds(
                ComponentName(context, AttendanceAppWidget::class.java)
            )
            ids.forEach { id ->
                val options = manager.getAppWidgetOptions(id)
                fun sizedViews(width: Int, height: Int): RemoteViews {
                    val isWallet = look == ProfileStyle.WALLET
                    val layoutRes = if (isWallet) R.layout.widget_attendance_wallet else R.layout.widget_attendance
                    val views = RemoteViews(context.packageName, layoutRes)
                    if (isWallet) {
                        views.setImageViewBitmap(
                            R.id.widget_wallet_tear,
                            WidgetLookRenderer.renderWalletTearLine(
                                widthDp = width,
                                density = context.resources.displayMetrics.density,
                            ),
                        )
                    } else if (look == ProfileStyle.CLASSIC) {
                        views.setViewVisibility(R.id.widget_bg_image, View.GONE)
                        views.setViewVisibility(R.id.widget_wallet_tear, View.GONE)
                        views.setInt(R.id.widget_container, "setBackgroundResource", R.drawable.widget_card_bg)
                    } else {
                        views.setInt(R.id.widget_container, "setBackgroundResource", 0)
                        views.setViewVisibility(R.id.widget_bg_image, View.VISIBLE)
                        views.setImageViewBitmap(
                            R.id.widget_bg_image,
                            WidgetLookRenderer.renderBackdrop(
                                look = look,
                                widthDp = width,
                                heightDp = height,
                                density = context.resources.displayMetrics.density,
                            ),
                        )
                        views.setViewVisibility(R.id.widget_wallet_tear, View.GONE)
                    }
                    views.setOnClickPendingIntent(
                        R.id.widget_container,
                        if (refreshing) null else refreshPendingIntent(context, AttendanceAppWidget::class.java)
                    )
                    val shown = if (refreshing) data.asSyncing() else data
                    bindData(context, views, shown, flash)
                    bindSize(context, views, width, height, layout, shown.isStale(), applyContainerPadding = !isWallet)
                    if (refreshing) views.setContentDescription(R.id.widget_container, "Updating attendance. Please wait.")
                    return views
                }
                val sizes = if (Build.VERSION.SDK_INT >= 31) {
                    @Suppress("DEPRECATION")
                    options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                        ?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(16)
                } else null
                val views = if (Build.VERSION.SDK_INT >= 31 && !sizes.isNullOrEmpty()) {
                    RemoteViews(sizes.associateWith { sizedViews(it.width.toInt(), it.height.toInt()) })
                } else {
                    val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
                    val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150)
                    val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
                    RemoteViews(sizedViews(maxWidth, minHeight), sizedViews(minWidth, maxHeight))
                }
                manager.updateAppWidget(id, views)
            }
        }

        return seq
    }

    /** Use each host's actual space, including Shelf and orientation-specific sizes. */
    private fun bindSize(
        context: Context,
        views: RemoteViews,
        width: Int,
        height: Int,
        layout: WidgetLayout,
        isStale: Boolean,
        applyContainerPadding: Boolean = true
    ) {
        val size = WidgetLayoutSize(width.coerceAtLeast(1), height.coerceAtLeast(1), context.resources.configuration.fontScale)
        val showCaptions = size.showCaptions && layout != WidgetLayout.MINIMAL
        val showToday = size.showToday && layout != WidgetLayout.MINIMAL
        val showDetails = size.showDetails && (layout == WidgetLayout.FULL || isStale)
        val density = context.resources.displayMetrics.density
        val padding = (if (showToday) 12 else 8) * density
        if (applyContainerPadding) {
            views.setViewPadding(R.id.widget_container, (12 * density).toInt(), padding.toInt(), (12 * density).toInt(), padding.toInt())
        }
        views.setViewVisibility(R.id.widget_classes_group, if (size.showClasses && layout != WidgetLayout.MINIMAL) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_attendance_caption, if (showCaptions) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_classes_caption, if (showCaptions) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_progress_row, if (showCaptions) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_today_row, if (showToday) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_roll_number, if (showDetails) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_status_detail, if (showDetails) View.VISIBLE else View.GONE)
        views.setTextViewTextSize(R.id.widget_percentage, TypedValue.COMPLEX_UNIT_SP, size.percentageSize)
        views.setTextViewTextSize(R.id.widget_percentage_fraction, TypedValue.COMPLEX_UNIT_SP, size.percentageSize / 2)
    }

    /** Write a [WidgetData] snapshot into the widget layout. */
    private fun bindData(context: Context, views: RemoteViews, data: WidgetData, flash: WidgetFlash? = null) {
        // A snapshot exists once the portal has held at least one class. While a
        // refresh is in flight we keep those numbers on screen and only change
        // the verdict: blanking them made every tap look like a cold start.
        val hasSnapshot = data.conducted > 0

        bindStatusHeader(
            context = context,
            views = views,
            data = data,
            flash = flash,
            nameId = R.id.widget_student_name,
            rollId = R.id.widget_roll_number,
            pillId = R.id.widget_status_pill,
            detailId = R.id.widget_status_detail
        )

        // Hero percentage — the integer stays white, the fraction takes the
        // verdict colour, matching the dashboard's hero block.
        bindPercentage(
            context = context,
            views = views,
            data = data,
            numberId = R.id.widget_percentage,
            fractionId = R.id.widget_percentage_fraction,
            suffixId = R.id.widget_percentage_suffix
        )
        views.setTextViewText(
            R.id.widget_classes,
            if (hasSnapshot) "${data.attended} / ${data.conducted}" else "— / —"
        )
        views.setTextColor(
            R.id.widget_classes,
            context.getColor(if (hasSnapshot) R.color.text_secondary else R.color.text_muted)
        )

        // Progress rail. The four bars share one value and swap visibility so the
        // fill can change colour without a custom RemoteViews action.
        bindProgress(
            context = context,
            views = views,
            data = data,
            barIds = intArrayOf(
                R.id.widget_progress_safe,
                R.id.widget_progress_warning,
                R.id.widget_progress_danger,
                R.id.widget_progress_neutral
            )
        )

        // The refresh affordance stays constant; the detail line carries feedback.
        views.setTextViewText(R.id.widget_refresh_hint, "↻")
        views.setTextColor(R.id.widget_refresh_hint, context.getColor(R.color.text_muted))

        views.setContentDescription(
            R.id.widget_container,
            if (hasSnapshot) {
                "Attendance ${formatPercentage(data.overallPercentage)}, " +
                    "${data.attended} of ${data.conducted} classes attended. Tap to refresh."
            } else {
                "Attendance is syncing. Tap to refresh."
            }
        )

        // Today chips
        bindTodayChips(context, views, data)
    }

    /** Identity + SAFE/BORDER/DANGER verdict, shared by both widget layouts. */
    private fun bindStatusHeader(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        flash: WidgetFlash?,
        nameId: Int,
        rollId: Int,
        pillId: Int,
        detailId: Int
    ) {
        val hasSnapshot = data.conducted > 0
        val badge = statusBadge(context, data)

        views.setTextViewText(
            nameId,
            titleCaseName(data.studentName).ifBlank { "Student" }
        )
        views.setTextViewText(rollId, data.rollNumber.ifBlank { "—" })

        views.setTextViewText(pillId, badge.text)
        views.setTextColor(pillId, badge.color)
        views.setInt(pillId, "setBackgroundResource", badge.background)

        // The line under the badge carries the number behind the verdict — how
        // many periods are still safe to skip, or classes needed to recover.
        // After a tap it doubles as the refresh confirmation.
        views.setTextViewText(detailId, flash?.text ?: statusDetail(data, hasSnapshot))
        views.setTextColor(
            detailId,
            context.getColor(
                when {
                    flash == null -> R.color.text_muted
                    flash.ok -> R.color.safe_emerald
                    else -> R.color.danger_rose
                }
            )
        )
    }

    /** Per-subject today chips (up to 3 + "…+N" overflow) or a fallback message. */
    private fun bindTodayChips(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        chipIds: IntArray = intArrayOf(
            R.id.widget_chip_1,
            R.id.widget_chip_2,
            R.id.widget_chip_3
        ),
        moreId: Int = R.id.widget_chip_more,
        messageId: Int = R.id.widget_today_message
    ) {
        if (data.todayChips.isEmpty()) {
            chipIds.forEach { views.setViewVisibility(it, View.GONE) }
            views.setViewVisibility(moreId, View.GONE)
            views.setTextViewText(
                messageId,
                when {
                    data.isSyncing -> "fetching today…"
                    data.todayNoClasses -> "no classes logged yet"
                    data.todayNoRecords -> "no subject marks yet"
                    else -> "no classes today"
                }
            )
            views.setTextColor(messageId, context.getColor(R.color.text_muted))
            // Previous renders may have hidden the message row (chips were shown) —
            // always restore visibility explicitly; RemoteViews state persists.
            views.setViewVisibility(messageId, View.VISIBLE)
            return
        }

        views.setViewVisibility(messageId, View.GONE)

        data.todayChips.take(chipIds.size).forEachIndexed { index, chip ->
            views.setViewVisibility(chipIds[index], View.VISIBLE)
            views.setTextViewText(chipIds[index], chip.label)
            views.setTextColor(chipIds[index], context.getColor(chipColorRes(chip.tone)))
            views.setInt(chipIds[index], "setBackgroundResource", chipBackgroundRes(chip.tone))
            views.setContentDescription(chipIds[index], chip.contentDescription)
        }
        // Hide any unused chip slots.
        for (i in data.todayChips.size until chipIds.size) {
            views.setViewVisibility(chipIds[i], View.GONE)
        }

        // Overflow: "+N" chip when more subjects than slots.
        val overflow = data.todayChips.size - chipIds.size
        if (overflow > 0) {
            views.setViewVisibility(moreId, View.VISIBLE)
            views.setTextViewText(moreId, "+$overflow")
            views.setTextColor(moreId, context.getColor(R.color.text_muted))
            views.setContentDescription(moreId, "$overflow more subjects")
        } else {
            views.setViewVisibility(moreId, View.GONE)
        }
    }

    /** "NAVEEN KUMAR" / "naveen kumar" → "Naveen Kumar". */
    private fun titleCaseName(raw: String): String =
        raw.trim().split(Regex("\\s+")).joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { it.titlecase() }
        }

    private data class WidgetBadge(
        val text: String,
        val color: Int,
        val background: Int
    )

    private fun AttendanceStatus.colorRes(): Int = when (this) {
        AttendanceStatus.SAFE -> R.color.safe_emerald
        AttendanceStatus.BORDER -> R.color.warning_amber
        AttendanceStatus.DANGER -> R.color.danger_rose
    }

    private fun AttendanceStatus.backgroundRes(): Int = when (this) {
        AttendanceStatus.SAFE -> R.drawable.status_background_safe
        AttendanceStatus.BORDER -> R.drawable.status_background_warning
        AttendanceStatus.DANGER -> R.drawable.status_background_danger
    }

    /** Same SAFE / BORDER / DANGER verdict the app uses. */
    private fun statusBadge(context: Context, data: WidgetData): WidgetBadge {
        if (data.isSyncing || data.conducted <= 0) {
            return WidgetBadge(
                text = "SYNCING",
                color = context.getColor(R.color.text_muted),
                background = R.drawable.status_background_neutral
            )
        }
        val status = attendanceStatus(data.overallPercentage, data.targetPct)
        return WidgetBadge(
            text = status.label,
            color = context.getColor(status.colorRes()),
            background = status.backgroundRes()
        )
    }

    /** The line under the badge: what the verdict means in practice. */
    private fun statusDetail(data: WidgetData, hasSnapshot: Boolean): String {
        if (data.isSyncing) return if (hasSnapshot) "updating…" else "connecting…"
        if (!hasSnapshot) return "no classes yet"
        if (data.isStale()) return "cached ${shortAge(data.fetchedAt)}"

        if (data.overallPercentage >= data.targetPct && data.safeSkipPeriods > 0) {
            return "${data.safeSkipPeriods} period${if (data.safeSkipPeriods == 1) "" else "s"} to skip"
        }
        if (data.classesNeededToRecover > 0) {
            return "need ${data.classesNeededToRecover} class" +
                if (data.classesNeededToRecover == 1) "" else "es"
        }
        if (data.overallPercentage >= data.targetPct) return "no skips left"
        return "below target"
    }

    private fun shortAge(fetchedAt: Long): String {
        if (fetchedAt <= 0L) return "data"
        val age = (System.currentTimeMillis() - fetchedAt).coerceAtLeast(0L)
        val minutes = age / 60_000L
        return when {
            minutes < 1 -> "now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 24 * 60 -> "${minutes / 60}h ago"
            else -> "${minutes / (24 * 60)}d ago"
        }
    }

    private fun chipColorRes(tone: WidgetChipTone): Int = when (tone) {
        WidgetChipTone.SAFE -> R.color.safe_emerald
        WidgetChipTone.WARNING -> R.color.warning_amber
        WidgetChipTone.DANGER -> R.color.danger_rose
        WidgetChipTone.NEUTRAL -> R.color.text_muted
    }

    private fun chipBackgroundRes(tone: WidgetChipTone): Int = when (tone) {
        WidgetChipTone.SAFE -> R.drawable.status_background_safe
        WidgetChipTone.WARNING -> R.drawable.status_background_warning
        WidgetChipTone.DANGER -> R.drawable.status_background_danger
        WidgetChipTone.NEUTRAL -> R.drawable.status_background_neutral
    }

    /**
     * Split the hero percentage across three TextViews: white integer, verdict-
     * coloured fraction, muted percent sign. Both widget layouts share it.
     */
    private fun bindPercentage(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        numberId: Int,
        fractionId: Int,
        suffixId: Int
    ) {
        val hasSnapshot = data.conducted > 0
        if (hasSnapshot) {
            val raw = formatPercentage(data.overallPercentage).removeSuffix("%")
            val fraction = if ('.' in raw) ".${raw.substringAfter('.')}" else ""
            views.setTextViewText(numberId, raw.substringBefore('.'))
            views.setTextViewText(fractionId, fraction)
            views.setViewVisibility(
                fractionId,
                if (fraction.isEmpty()) View.GONE else View.VISIBLE
            )
            views.setTextViewText(suffixId, "%")
            views.setViewVisibility(suffixId, View.VISIBLE)
        } else {
            views.setTextViewText(numberId, "—")
            views.setViewVisibility(fractionId, View.GONE)
            views.setViewVisibility(suffixId, View.GONE)
        }
        views.setTextColor(
            numberId,
            context.getColor(if (hasSnapshot) R.color.text_primary else R.color.text_muted)
        )
        views.setTextColor(
            fractionId,
            statusColor(context, data.overallPercentage, data.targetPct)
        )
        views.setTextColor(suffixId, context.getColor(R.color.text_muted))
    }

    /**
     * Swap one of four pre-coloured bars into view. [barIds] order must be
     * safe, warning, danger, neutral.
     */
    private fun bindProgress(
        context: Context,
        views: RemoteViews,
        data: WidgetData,
        barIds: IntArray
    ) {
        val hasSnapshot = data.conducted > 0
        val progress = data.overallPercentage.roundToInt().coerceIn(0, 100)
        val active = when {
            data.isSyncing || !hasSnapshot -> barIds.last()
            else -> when (attendanceStatus(data.overallPercentage, data.targetPct)) {
                AttendanceStatus.SAFE -> barIds[0]
                AttendanceStatus.BORDER -> barIds[1]
                AttendanceStatus.DANGER -> barIds[2]
            }
        }
        barIds.forEach { id ->
            views.setProgressBar(id, 100, progress, false)
            views.setViewVisibility(id, if (id == active) View.VISIBLE else View.GONE)
        }
    }

    private fun statusColor(
        context: Context,
        percentage: Double,
        targetPct: Double
    ): Int = context.getColor(
        attendanceStatus(percentage, targetPct).colorRes()
    )

    private suspend fun toast(context: Context, message: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}

