package com.vignan.tracker

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.glance.appwidget.updateAll

private val StyleKey = intPreferencesKey("widget_style")

/** Style ids cycled by the in-widget style button. */
internal object WidgetStyles {
    const val DETAILED = 0
    const val MINIMAL = 1
    const val TODAY = 2
    fun next(current: Int) = (current + 1) % 3
    fun label(style: Int) = when (style) {
        MINIMAL -> "Minimal"
        TODAY -> "Today"
        else -> "Detailed"
    }
}

class AttendanceGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: androidx.glance.appwidget.SizeMode =
        androidx.glance.appwidget.SizeMode.Responsive(
            setOf(
                DpSize(180.dp, 100.dp),
                DpSize(250.dp, 150.dp),
                DpSize(320.dp, 180.dp),
            )
        )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AppContextProvider.context = context.applicationContext
        val data = WidgetDataLoader.loadCached(context) ?: WidgetData.syncing()
        provideContent {
            AttendanceWidgetContent(data)
        }
    }

    @Composable
    private fun AttendanceWidgetContent(data: WidgetData) {
        val prefs = currentState<Preferences>()
        val style = prefs[StyleKey] ?: WidgetStyles.DETAILED
        val size = LocalSize.current
        val fontScale = LocalContext.current.resources.configuration.fontScale
        val layout = WidgetLayoutSize(
            width = size.width.value.toInt(),
            height = size.height.value.toInt(),
            fontScale = fontScale
        )
        val bg = ColorProvider(TrackerColors.SurfaceDark)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bg)
                .cornerRadius(18.dp)
                .padding(14.dp)
                .clickable(actionRunCallback<RefreshWidgetAction>())
        ) {
            // Header: name / roll + style button
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = if (data.isSyncing) "Syncing…" else data.studentName.ifBlank { "VIIT Tracker" },
                        style = TextStyle(color = ColorProvider(TrackerColors.TextPrimary), fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    if (layout.showClasses && data.rollNumber.isNotBlank()) {
                        Text(
                            text = data.rollNumber,
                            style = TextStyle(color = ColorProvider(TrackerColors.TextMuted), fontSize = 10.sp),
                            maxLines = 1
                        )
                    }
                }
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(10.dp)
                        .background(ColorProvider(TrackerColors.SurfaceElevated))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clickable(actionRunCallback<CycleStyleAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = WidgetStyles.label(style),
                        style = TextStyle(color = ColorProvider(TrackerColors.TextSecondary), fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }

            Spacer(GlanceModifier.size(6.dp))

            when {
                data.isSyncing -> {
                    Text(
                        text = "Updating attendance…",
                        style = TextStyle(color = ColorProvider(TrackerColors.TextMuted), fontSize = 12.sp),
                        maxLines = 2
                    )
                }
                style == WidgetStyles.MINIMAL -> {
                    Text(
                        text = formatPercentage(data.overallPercentage),
                        style = TextStyle(
                            color = ColorProvider(TrackerColors.TextPrimary),
                            fontSize = layout.percentageSize.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    if (layout.showCaptions) {
                        Text(
                            text = "ATTENDANCE · ${data.attended}/${data.conducted}",
                            style = TextStyle(color = ColorProvider(TrackerColors.TextMuted), fontSize = 9.sp),
                            maxLines = 1
                        )
                    }
                }
                style == WidgetStyles.TODAY -> {
                    if (layout.showToday) {
                        TodayRows(data)
                    } else {
                        Text(
                            text = formatPercentage(data.overallPercentage),
                            style = TextStyle(color = ColorProvider(TrackerColors.TextPrimary), fontSize = layout.percentageSize.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                }
                else -> {
                    // Detailed (default): big %, attended/held, safe skips, today chips
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatPercentage(data.overallPercentage),
                            style = TextStyle(
                                color = ColorProvider(TrackerColors.TextPrimary),
                                fontSize = layout.percentageSize.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = " %",
                            style = TextStyle(color = ColorProvider(TrackerColors.TextMuted), fontSize = 12.sp),
                            maxLines = 1
                        )
                    }
                    if (layout.showDetails) {
                        val line = if (data.safeSkipPeriods > 0) {
                            "Safe to skip ${data.safeSkipPeriods} period${if (data.safeSkipPeriods == 1) "" else "s"} · target ${formatPercentage(data.targetPct)}"
                        } else if (data.classesNeededToRecover > 0) {
                            "Need ${data.classesNeededToRecover} class${if (data.classesNeededToRecover == 1) "" else "es"} to recover · target ${formatPercentage(data.targetPct)}"
                        } else {
                            "Attended ${data.attended}/${data.conducted} · target ${formatPercentage(data.targetPct)}"
                        }
                        Text(
                            text = line,
                            style = TextStyle(color = ColorProvider(TrackerColors.TextSecondary), fontSize = 10.sp),
                            maxLines = 1
                        )
                    }
                    if (layout.showToday) {
                        Spacer(GlanceModifier.size(4.dp))
                        TodayRows(data)
                    }
                }
            }

            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "Tap widget to refresh · style button changes look",
                style = TextStyle(color = ColorProvider(TrackerColors.TextMuted), fontSize = 8.sp),
                maxLines = 1
            )
        }
    }

    @Composable
    private fun TodayRows(data: WidgetData) {
        Column {
            when {
                data.todayNoClasses -> Text(
                    text = "No classes logged today",
                    style = TextStyle(color = ColorProvider(TrackerColors.TextMuted), fontSize = 10.sp),
                    maxLines = 1
                )
                data.todayNoRecords -> Text(
                    text = "No records for today yet",
                    style = TextStyle(color = ColorProvider(TrackerColors.TextMuted), fontSize = 10.sp),
                    maxLines = 1
                )
                else -> data.todayChips.take(3).forEach { chip ->
                    Text(
                        text = chip.label,
                        style = TextStyle(
                            color = ColorProvider(
                                when (chip.tone) {
                                    WidgetChipTone.SAFE -> TrackerColors.SafeEmerald
                                    WidgetChipTone.DANGER -> TrackerColors.DangerRose
                                    WidgetChipTone.WARNING -> TrackerColors.WarningAmber
                                    else -> TrackerColors.TextSecondary
                                }
                            ),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

class AttendanceGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AttendanceGlanceWidget()
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        AppContextProvider.context = context.applicationContext
        if (!WidgetRefreshGateHolder.gate.tryStart()) return
        try {
            val result = withContext(Dispatchers.IO) {
                AttendanceRepository().fetchLiveAttendance(
                    source = AttendanceSnapshotSource.WIDGET
                )
            }
            val message = result.fold(
                onSuccess = { "Attendance updated" },
                onFailure = { err ->
                    if (err is ApiError.InvalidCredentials) "Session expired — log in to refresh"
                    else "Update failed — showing cached data"
                }
            )
            withContext(Dispatchers.Main) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
            AttendanceGlanceWidget().update(context, glanceId)
        } finally {
            WidgetRefreshGateHolder.gate.finish()
        }
    }
}

class CycleStyleAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                val current = this[StyleKey] ?: WidgetStyles.DETAILED
                this[StyleKey] = WidgetStyles.next(current)
            }
        }
        AttendanceGlanceWidget().update(context, glanceId)
    }
}

internal object WidgetRefreshGateHolder {
    val gate = WidgetRefreshGate()
}

/** Small facade used by the app and the periodic worker. */
internal object GlanceWidgetUpdater {
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    private val observing = java.util.concurrent.atomic.AtomicBoolean(false)

    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { AttendanceGlanceWidget().updateAll(appContext) }
            startObserving(appContext)
        }
    }

    suspend fun refresh(context: Context, fromTap: Boolean) {
        AppContextProvider.context = context.applicationContext
        if (!WidgetRefreshGateHolder.gate.tryStart()) return
        try {
            val result = AttendanceRepository().fetchLiveAttendance(
                source = AttendanceSnapshotSource.WIDGET
            )
            if (fromTap) {
                val message = result.fold(
                    onSuccess = { "Attendance updated" },
                    onFailure = { err ->
                        if (err is ApiError.InvalidCredentials) "Session expired — log in to refresh"
                        else "Update failed — showing cached data"
                    }
                )
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
            AttendanceGlanceWidget().updateAll(context.applicationContext)
        } finally {
            WidgetRefreshGateHolder.gate.finish()
        }
    }

    private fun startObserving(context: Context) {
        if (!observing.compareAndSet(false, true)) return
        scope.launch {
            AttendanceCache.snapshot.collect { entry ->
                if (entry == null || entry.source == AttendanceSnapshotSource.WIDGET) return@collect
                runCatching { AttendanceGlanceWidget().updateAll(context) }
            }
        }
        scope.launch {
            AttendanceCache.invalidations.collect { event ->
                if (event.source != AttendanceSnapshotSource.WIDGET) {
                    runCatching { AttendanceGlanceWidget().updateAll(context) }
                }
            }
        }
    }
}
