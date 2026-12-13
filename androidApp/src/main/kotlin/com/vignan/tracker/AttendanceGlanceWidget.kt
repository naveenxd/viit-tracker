package com.vignan.tracker

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.text.FontFamily
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------
// Shared look: ported from the old RemoteViews widget (widget_attendance.xml).
// Dark card, identity + verdict pill on top, big mono percentage, classes,
// progress rail, today chips, and a tap-anywhere refresh. Three separate
// widgets reuse the same pieces at different sizes of detail.
// ---------------------------------------------------------------------------

private fun titleCaseName(raw: String): String =
    raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { it.titlecase() }
    }

/** Verdict pill colours, mirroring the old status_background_* drawables. */
private data class Verdict(val label: String, val color: Color, val detail: String)

private fun verdictFor(data: WidgetData): Verdict {
    val hasSnapshot = data.conducted > 0
    if (data.isSyncing || !hasSnapshot) {
        return Verdict(
            label = "SYNCING",
            color = TrackerColors.TextMuted,
            detail = if (data.isSyncing) {
                if (hasSnapshot) "updating…" else "connecting…"
            } else "no classes yet"
        )
    }
    val status = attendanceStatus(data.overallPercentage, data.targetPct)
    val color = when (status) {
        AttendanceStatus.SAFE -> TrackerColors.SafeEmerald
        AttendanceStatus.BORDER -> TrackerColors.WarningAmber
        AttendanceStatus.DANGER -> TrackerColors.DangerRose
    }
    val detail = when {
        data.overallPercentage >= data.targetPct && data.safeSkipPeriods > 0 ->
            "${data.safeSkipPeriods} period${if (data.safeSkipPeriods == 1) "" else "s"} to skip"
        data.classesNeededToRecover > 0 ->
            "need ${data.classesNeededToRecover} class${if (data.classesNeededToRecover == 1) "" else "es"}"
        data.overallPercentage >= data.targetPct -> "no skips left"
        else -> "below target"
    }
    return Verdict(status.label, color, detail)
}

/** Split "68.74" into integer part and ".74" fraction, like the dashboard hero. */
private fun splitPercentage(pct: Double): Pair<String, String> {
    val text = formatPercentage(pct)
    val dot = text.indexOf('.')
    return if (dot < 0) text to "" else text.substring(0, dot) to text.substring(dot)
}

@Composable
private fun WidgetCard(content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xFF101114)))
            .cornerRadius(18.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionRunCallback<RefreshWidgetAction>())
    ) {
        content()
    }
}

@Composable
private fun IdentityHeader(data: WidgetData, verdict: Verdict) {
    Row(verticalAlignment = Alignment.Top) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = titleCaseName(data.studentName).ifBlank { "Student" },
                style = TextStyle(
                    color = ColorProvider(TrackerColors.TextPrimary),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = data.rollNumber.ifBlank { "—" },
                style = TextStyle(
                    color = ColorProvider(TrackerColors.TextMuted),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Box(
                modifier = GlanceModifier
                    .cornerRadius(999.dp)
                    .background(ColorProvider(verdict.color.copy(alpha = 0.12f)))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = verdict.label,
                    style = TextStyle(
                        color = ColorProvider(verdict.color),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(GlanceModifier.height(3.dp))
            Text(
                text = verdict.detail,
                style = TextStyle(
                    color = ColorProvider(TrackerColors.TextMuted),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HeroPercentage(data: WidgetData, verdict: Verdict) {
    val (whole, fraction) = splitPercentage(data.overallPercentage)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = whole,
            style = TextStyle(
                color = ColorProvider(TrackerColors.TextPrimary),
                fontFamily = FontFamily.Monospace,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        if (fraction.isNotEmpty()) {
            Text(
                text = fraction,
                style = TextStyle(
                    color = ColorProvider(verdict.color),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
        Text(
            text = "%",
            style = TextStyle(
                color = ColorProvider(TrackerColors.TextMuted),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(GlanceModifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            val hasSnapshot = data.conducted > 0
            Text(
                text = if (hasSnapshot) "${data.attended} / ${data.conducted}" else "— / —",
                style = TextStyle(
                    color = ColorProvider(
                        if (hasSnapshot) TrackerColors.TextSecondary else TrackerColors.TextMuted
                    ),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = "ATTED / HELD",
                style = TextStyle(
                    color = ColorProvider(TrackerColors.TextMuted),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
    Text(
        text = "ATTENDANCE",
        style = TextStyle(
            color = ColorProvider(TrackerColors.TextMuted),
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold
        ),
        maxLines = 1
    )
}

@Composable
private fun ProgressBar(data: WidgetData, verdict: Verdict) {
    val pct = data.overallPercentage.coerceIn(0.0, 100.0)
    // Glance boxes size to content, and a fill fraction needs a custom layout.
    // Use 50 fixed segments: widths are exact dp from the widget width pool,
    // so the filled part reads as a true proportion of the track at any size.
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(3.dp)
            .cornerRadius(999.dp)
            .background(ColorProvider(Color(0xFF26282E)))
    ) {
        val filled = (pct / 2.0).toInt() // 0..50 segments
        repeat(50) { index ->
            val isFilled = index < filled
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxSize()
                    .background(
                        ColorProvider(
                            if (isFilled) verdict.color else Color.Transparent
                        )
                    )
            ) {}
        }
    }
}

@Composable
private fun TodayChips(data: WidgetData) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "TODAY",
            style = TextStyle(
                color = ColorProvider(TrackerColors.TextMuted),
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(GlanceModifier.width(7.dp))
        if (data.todayChips.isEmpty()) {
            Text(
                text = when {
                    data.isSyncing -> "fetching today…"
                    data.todayNoClasses -> "no classes logged yet"
                    data.todayNoRecords -> "no subject marks yet"
                    else -> "no classes today"
                },
                style = TextStyle(
                    color = ColorProvider(TrackerColors.TextMuted),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        } else {
            data.todayChips.take(3).forEach { chip ->
                val color = when (chip.tone) {
                    WidgetChipTone.SAFE -> TrackerColors.SafeEmerald
                    WidgetChipTone.WARNING -> TrackerColors.WarningAmber
                    WidgetChipTone.DANGER -> TrackerColors.DangerRose
                    WidgetChipTone.NEUTRAL -> TrackerColors.TextMuted
                }
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(ColorProvider(color.copy(alpha = 0.12f)))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = chip.label,
                        style = TextStyle(
                            color = ColorProvider(color),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
                Spacer(GlanceModifier.width(4.dp))
            }
            val overflow = data.todayChips.size - 3
            if (overflow > 0) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(ColorProvider(TrackerColors.TextMuted.copy(alpha = 0.12f)))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+$overflow",
                        style = TextStyle(
                            color = ColorProvider(TrackerColors.TextMuted),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
            text = "↻",
            style = TextStyle(
                color = ColorProvider(TrackerColors.TextMuted),
                fontSize = 12.sp
            ),
            maxLines = 1
        )
    }
}

private val DetailedSizes = SizeMode.Responsive(
    setOf(DpSize(250.dp, 150.dp), DpSize(320.dp, 180.dp))
)
private val SmallSizes = SizeMode.Responsive(
    setOf(DpSize(180.dp, 100.dp), DpSize(250.dp, 150.dp))
)

/** Full old widget: identity, verdict, hero %, classes, progress, today chips. */
class AttendanceDetailedWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = DetailedSizes
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AppContextProvider.context = context.applicationContext
        val data = WidgetDataLoader.loadCached(context) ?: WidgetData.syncing()
        provideContent {
            val verdict = verdictFor(data)
            WidgetCard {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    IdentityHeader(data, verdict)
                    Spacer(GlanceModifier.height(7.dp))
                    HeroPercentage(data, verdict)
                    Spacer(GlanceModifier.height(8.dp))
                    ProgressBar(data, verdict)
                    Spacer(GlanceModifier.defaultWeight())
                    TodayChips(data)
                }
            }
        }
    }
}

/** Small widget: identity, verdict, big %, classes. No progress or chips. */
class AttendanceMinimalWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SmallSizes
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AppContextProvider.context = context.applicationContext
        val data = WidgetDataLoader.loadCached(context) ?: WidgetData.syncing()
        provideContent {
            val verdict = verdictFor(data)
            WidgetCard {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    IdentityHeader(data, verdict)
                    Spacer(GlanceModifier.defaultWeight())
                    HeroPercentage(data, verdict)
                }
            }
        }
    }
}

/** Today widget: identity, verdict, and the per-subject today chips. */
class AttendanceTodayWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SmallSizes
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        AppContextProvider.context = context.applicationContext
        val data = WidgetDataLoader.loadCached(context) ?: WidgetData.syncing()
        provideContent {
            val verdict = verdictFor(data)
            WidgetCard {
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    IdentityHeader(data, verdict)
                    Spacer(GlanceModifier.defaultWeight())
                    TodayChips(data)
                }
            }
        }
    }
}

class AttendanceDetailedReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AttendanceDetailedWidget()
}

class AttendanceMinimalReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AttendanceMinimalWidget()
}

class AttendanceTodayReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AttendanceTodayWidget()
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
            updateAllWidgets(context)
        } finally {
            WidgetRefreshGateHolder.gate.finish()
        }
    }
}

internal object WidgetRefreshGateHolder {
    val gate = WidgetRefreshGate()
}

internal suspend fun updateAllWidgets(context: Context) {
    val appContext = context.applicationContext
    runCatching { AttendanceDetailedWidget().updateAll(appContext) }
    runCatching { AttendanceMinimalWidget().updateAll(appContext) }
    runCatching { AttendanceTodayWidget().updateAll(appContext) }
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
            runCatching { updateAllWidgets(appContext) }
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
            updateAllWidgets(context.applicationContext)
        } finally {
            WidgetRefreshGateHolder.gate.finish()
        }
    }

    private fun startObserving(context: Context) {
        if (!observing.compareAndSet(false, true)) return
        scope.launch {
            AttendanceCache.snapshot.collect { entry ->
                if (entry == null || entry.source == AttendanceSnapshotSource.WIDGET) return@collect
                runCatching { updateAllWidgets(context) }
            }
        }
        scope.launch {
            AttendanceCache.invalidations.collect { event ->
                if (event.source != AttendanceSnapshotSource.WIDGET) {
                    runCatching { updateAllWidgets(context) }
                }
            }
        }
    }
}
