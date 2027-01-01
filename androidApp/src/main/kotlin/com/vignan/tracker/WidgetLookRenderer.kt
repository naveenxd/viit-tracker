package com.vignan.tracker

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** Resolved appearance variant for the home-screen widget. */
internal enum class WidgetThemeVariant { DARK, AMOLED, LIGHT }

private data class WidgetPalette(
    val bg1: Int,
    val bg2: Int,
    val elev: Int,
    val border: Int,
    val borderHi: Int,
    val fg: Int,
    val fg2: Int,
    val muted: Int,
    val accent: Int,
    val accentFg: Int,
    val track: Int,
    val safe: Int,
    val safeBg: Int,
    val warn: Int,
    val warnBg: Int,
    val danger: Int,
    val dangerBg: Int,
    val neutral: Int,
    val neutralBg: Int,
    val glow: Int = Color.TRANSPARENT,
    val topRule: Int = Color.TRANSPARENT,
    val botTint: Int = Color.TRANSPARENT,
    val isLight: Boolean = false,
)

private class WidgetFonts(
    val serif: Typeface,
    val serifBold: Typeface,
    val sans: Typeface,
    val sansBold: Typeface,
    val mono: Typeface,
    val monoBold: Typeface,
    val spaceBold: Typeface,
    val spaceMedium: Typeface,
    val archivoBlack: Typeface,
    val archivoExtraBold: Typeface,
    val anton: Typeface,
)

/**
 * Full-fidelity Canvas renderer for all 7 widget themes matching
 * `docs/widget-themes-design.html` across Dark, AMOLED, and Light modes,
 * Full / Standard / Minimal layouts, and 3x2 compact sizes.
 *
 * Rendering inside a single RemoteViews bitmap lets the home-screen widget use
 * the app's bundled display TTFs (Anton, Archivo, Space Grotesk), warm editorial
 * serif ledger styling for Classic, true transparent C-cutouts + barcode for
 * Wallet, brushed titanium gradients for Holo, inverted lanyard bands, and crisp
 * Swiss Poster stamps — none of which stock RemoteViews TextViews support.
 */
internal object WidgetLookRenderer {

    private const val FONT_ROOT = "composeResources/viit_tracker.shared.generated.resources/font/"
    private val fontCache = ConcurrentHashMap<String, Typeface>()

    fun resolveThemeVariant(context: Context): WidgetThemeVariant {
        val store = getCredentialStore()
        val mode = ThemeMode.fromId(store.peekThemeMode())
        val amoled = store.peekAmoledDark() ?: false
        val systemDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val isDark = when (mode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        return when {
            !isDark -> WidgetThemeVariant.LIGHT
            amoled -> WidgetThemeVariant.AMOLED
            else -> WidgetThemeVariant.DARK
        }
    }

    fun renderWidget(
        context: Context,
        look: ProfileStyle,
        theme: WidgetThemeVariant,
        layout: WidgetLayout,
        data: WidgetData,
        flash: WidgetFlash? = null,
        widthDp: Int,
        heightDp: Int,
        density: Float,
        maxDimensionPx: Float = 760f,
    ): Bitmap {
        val safeWdp = widthDp.coerceAtLeast(160)
        val safeHdp = heightDp.coerceAtLeast(90)
        val rawW = (safeWdp * density).toInt()
        val rawH = (safeHdp * density).toInt()
        val scale = minOf(1f, maxDimensionPx / maxOf(rawW, rawH).coerceAtLeast(1))
        val w = (rawW * scale).toInt().coerceAtLeast(160)
        val h = (rawH * scale).toInt().coerceAtLeast(90)

        // Compute layout density from real dp so proportions match the HTML design
        // cleanly at both 4x2 (~340×148dp) and 3x2 (~240×148dp) sizes.
        val u = minOf(w / safeWdp.toFloat(), h / safeHdp.toFloat())
        val compact = safeWdp < 250
        val shortCard = safeHdp < 94
        val effectiveLayout = when {
            layout == WidgetLayout.MINIMAL || shortCard -> WidgetLayout.MINIMAL
            layout == WidgetLayout.STANDARD -> WidgetLayout.STANDARD
            else -> WidgetLayout.FULL
        }

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val inset = 2f * u
        val card = RectF(inset, inset, w - inset, h - inset)
        val fonts = loadFonts(context)
        val palette = paletteFor(look, theme)
        val info = deriveDisplayInfo(data, flash, palette, compact)

        when (look) {
            ProfileStyle.CLASSIC -> drawClassic(canvas, card, u, palette, fonts, info, effectiveLayout, compact)
            ProfileStyle.COVER -> drawCover(canvas, card, u, palette, fonts, info, effectiveLayout, compact)
            ProfileStyle.LANYARD -> drawLanyard(canvas, card, u, palette, fonts, info, effectiveLayout, compact)
            ProfileStyle.FLIP -> drawFlip(canvas, card, u, palette, fonts, info, effectiveLayout, compact)
            ProfileStyle.WALLET -> drawWallet(canvas, card, u, palette, fonts, info, effectiveLayout, compact)
            ProfileStyle.HOLO -> drawHolo(canvas, card, u, palette, fonts, info, effectiveLayout, compact)
            ProfileStyle.POSTER -> drawPoster(canvas, card, u, palette, fonts, info, effectiveLayout, compact)
        }
        return bmp
    }

    /** Backwards-compatible backdrop entry point (e.g. for legacy previews). */
    fun renderBackdrop(look: ProfileStyle, widthDp: Int, heightDp: Int, density: Float): Bitmap {
        val rawW = (widthDp.coerceAtLeast(120) * density).toInt()
        val rawH = (heightDp.coerceAtLeast(80) * density).toInt()
        val scale = minOf(1f, 760f / maxOf(rawW, rawH).coerceAtLeast(1))
        val w = (rawW * scale).toInt().coerceAtLeast(120)
        val h = (rawH * scale).toInt().coerceAtLeast(80)
        val u = density * scale
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(2f * u, 2f * u, w - 2f * u, h - 2f * u)
        val p = paletteFor(look, WidgetThemeVariant.DARK)
        val r = when (look) {
            ProfileStyle.COVER -> 24f * u
            ProfileStyle.HOLO -> 20f * u
            ProfileStyle.LANYARD, ProfileStyle.WALLET -> 18f * u
            ProfileStyle.POSTER -> 4f * u
            else -> 16f * u
        }
        fillRoundedGradient(canvas, rect, r, p.bg1, p.bg2)
        strokeRounded(canvas, rect, r, 1f * u, p.border)
        return bmp
    }

    /** Legacy wallet tear strip retained if referenced by XML preview. */
    fun renderWalletTearLine(widthDp: Int, density: Float): Bitmap {
        val w = ((widthDp - 4).coerceAtLeast(120) * density).toInt().coerceAtMost(760)
        val h = (18f * density).toInt().coerceAtLeast(16)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cy = h / 2f
        val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E424C.toInt()
            strokeWidth = 1.2f * density
            pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
        }
        canvas.drawLine(8f * density, cy, w - 8f * density, cy, dash)
        return bmp
    }

    // =========================================================================
    // Display Info
    // =========================================================================

    private enum class DisplayState { SAFE, BORDER, DANGER, SYNCING }

    private data class ChipDisplay(
        val text: String,
        val posterText: String,
        val isAbsent: Boolean,
        val color: Int,
        val bg: Int,
        val border: Int,
    )

    private data class DisplayInfo(
        val state: DisplayState,
        val hasSnapshot: Boolean,
        val pctInt: String,
        val pctFrac: String,
        val pctFloat: Float,
        val ratio: String,
        val ratioSpaced: String,
        val statusLabel: String,
        val statusColor: Int,
        val statusBg: Int,
        val statusBorder: Int,
        val rarity: String,
        val skipsShort: String,
        val skipNum: String,
        val skipPrefix: String,
        val subText: String,
        val identityUpper: String,
        val firstNameUpper: String,
        val rollUpper: String,
        val passId: String,
        val timeText: String,
        val timeTextLower: String,
        val chips: List<ChipDisplay>,
        val todayFallback: String,
        val flashText: String?,
        val flashColor: Int,
    )

    private fun deriveDisplayInfo(
        data: WidgetData,
        flash: WidgetFlash?,
        p: WidgetPalette,
        compact: Boolean,
    ): DisplayInfo {
        val hasSnapshot = data.conducted > 0
        val status = if (hasSnapshot) attendanceStatus(data.overallPercentage, data.targetPct) else null
        val state = when {
            data.isSyncing || !hasSnapshot -> DisplayState.SYNCING
            status == AttendanceStatus.SAFE -> DisplayState.SAFE
            status == AttendanceStatus.BORDER -> DisplayState.BORDER
            else -> DisplayState.DANGER
        }
        val statusColor = when (state) {
            DisplayState.SAFE -> p.safe
            DisplayState.BORDER -> p.warn
            DisplayState.DANGER -> p.danger
            DisplayState.SYNCING -> p.neutral
        }
        val statusBg = when (state) {
            DisplayState.SAFE -> p.safeBg
            DisplayState.BORDER -> p.warnBg
            DisplayState.DANGER -> p.dangerBg
            DisplayState.SYNCING -> p.neutralBg
        }
        val statusBorder = withAlpha(statusColor, if (p.isLight) 0.42f else 0.48f)
        val rarity = when (state) {
            DisplayState.SAFE -> "SAFE"
            DisplayState.BORDER -> "BORDER"
            DisplayState.DANGER -> "RISK"
            DisplayState.SYNCING -> "SYNC"
        }
        val statusLabel = when (state) {
            DisplayState.SAFE -> "SAFE"
            DisplayState.BORDER -> "BORDER"
            DisplayState.DANGER -> "DANGER"
            DisplayState.SYNCING -> "SYNCING"
        }

        val pctInt: String
        val pctFrac: String
        if (hasSnapshot) {
            val raw = formatPercentage(data.overallPercentage).removeSuffix("%")
            pctInt = raw.substringBefore('.')
            pctFrac = if ('.' in raw) ".${raw.substringAfter('.')}%" else "%"
        } else {
            pctInt = "—"
            pctFrac = ""
        }

        val skipsShort: String
        val skipNum: String
        val skipPrefix: String
        val subText: String
        when {
            data.isSyncing -> {
                skipsShort = if (hasSnapshot) "updating…" else "connecting…"
                skipNum = "—"
                skipPrefix = "SYNC"
                subText = skipsShort
            }
            !hasSnapshot -> {
                skipsShort = "no classes"
                skipNum = "—"
                skipPrefix = "WAIT"
                subText = "No classes yet"
            }
            data.isStale() -> {
                val age = shortAge(data.fetchedAt)
                skipsShort = "cached $age"
                skipNum = if (data.safeSkipPeriods > 0) "${data.safeSkipPeriods}" else "${data.classesNeededToRecover}"
                skipPrefix = if (data.overallPercentage >= data.targetPct) "SKIP" else "NEED"
                subText = "Cached $age"
            }
            data.overallPercentage >= data.targetPct && data.safeSkipPeriods > 0 -> {
                skipsShort = "+${data.safeSkipPeriods} skips"
                skipNum = "${data.safeSkipPeriods}"
                skipPrefix = "SKIP"
                val days = (data.safeSkipPeriods / 6.0).roundToInt().coerceAtLeast(1)
                subText = if (data.safeSkipPeriods >= 6) "≈ ${days}d buffer" else "Safe margin"
            }
            data.classesNeededToRecover > 0 -> {
                skipsShort = "Attend ${data.classesNeededToRecover}"
                skipNum = "${data.classesNeededToRecover}"
                skipPrefix = "NEED"
                subText = "To reach ${data.targetPct.roundToInt()}%"
            }
            data.overallPercentage >= data.targetPct -> {
                skipsShort = "No skips left"
                skipNum = "0"
                skipPrefix = "SKIP"
                subText = "On target"
            }
            else -> {
                skipsShort = "Below target"
                skipNum = "0"
                skipPrefix = "NEED"
                subText = "Below target"
            }
        }

        val cleanName = data.studentName.trim().uppercase().ifBlank { "STUDENT" }
        val firstWord = cleanName.split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { "STUDENT" }
        val roll = data.rollNumber.trim().uppercase().ifBlank { "VIIT" }
        val passId = if (roll.length > 6) roll.takeLast(6) else roll

        val timeMs = data.fetchedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        val timeLower = if (data.fetchedAt > 0L) {
            SimpleDateFormat("h:mm a", Locale.US).format(Date(timeMs)).lowercase(Locale.US)
        } else ""
        val timeShort = if (data.fetchedAt > 0L) {
            SimpleDateFormat("HH:mm", Locale.US).format(Date(timeMs))
        } else ""

        val chipMax = if (compact) 2 else 3
        val chips = data.todayChips.take(chipMax).map { chip ->
            val code = chipStatusCode(chip)
            val col = when (chip.tone) {
                WidgetChipTone.SAFE -> p.safe
                WidgetChipTone.WARNING -> p.warn
                WidgetChipTone.DANGER -> p.danger
                WidgetChipTone.NEUTRAL -> p.neutral
            }
            val bg = when (chip.tone) {
                WidgetChipTone.SAFE -> p.safeBg
                WidgetChipTone.WARNING -> p.warnBg
                WidgetChipTone.DANGER -> p.dangerBg
                WidgetChipTone.NEUTRAL -> p.neutralBg
            }
            ChipDisplay(
                text = "${chip.subject} : $code",
                posterText = "${chip.subject}:$code",
                isAbsent = chip.tone == WidgetChipTone.DANGER,
                color = col,
                bg = bg,
                border = withAlpha(col, if (p.isLight) 0.42f else 0.45f),
            )
        }
        val extraCount = data.todayChips.size - chipMax
        val chipsWithMore = if (extraCount > 0) {
            chips + ChipDisplay(
                text = "+$extraCount",
                posterText = "+$extraCount",
                isAbsent = false,
                color = p.muted,
                bg = p.neutralBg,
                border = withAlpha(p.border, 0.85f),
            )
        } else chips

        val fallback = when {
            data.isSyncing -> "fetching today…"
            data.todayNoClasses -> "no classes logged yet"
            data.todayNoRecords -> "no subject marks yet"
            else -> "no classes today"
        }

        val flashColor = when {
            flash == null -> p.muted
            flash.ok -> p.safe
            else -> p.danger
        }

        return DisplayInfo(
            state = state,
            hasSnapshot = hasSnapshot,
            pctInt = pctInt,
            pctFrac = pctFrac,
            pctFloat = if (hasSnapshot) (data.overallPercentage / 100.0).toFloat().coerceIn(0f, 1f) else 0f,
            ratio = if (hasSnapshot) "${data.attended}/${data.conducted}" else "—/—",
            ratioSpaced = if (hasSnapshot) "${data.attended} / ${data.conducted}" else "— / —",
            statusLabel = statusLabel,
            statusColor = statusColor,
            statusBg = statusBg,
            statusBorder = statusBorder,
            rarity = rarity,
            skipsShort = skipsShort,
            skipNum = skipNum,
            skipPrefix = skipPrefix,
            subText = subText,
            identityUpper = if (compact) firstWord else cleanName,
            firstNameUpper = firstWord,
            rollUpper = roll,
            passId = passId,
            timeText = timeShort,
            timeTextLower = timeLower,
            chips = chipsWithMore,
            todayFallback = fallback,
            flashText = flash?.text,
            flashColor = flashColor,
        )
    }

    private fun chipStatusCode(chip: WidgetTodayChip): String = when {
        chip.present > 0 && chip.absent == 0 && chip.present <= 3 -> "P".repeat(chip.present)
        chip.absent > 0 && chip.present == 0 && chip.absent <= 3 -> "A".repeat(chip.absent)
        else -> chip.countLabel.replace(" ", "")
    }

    private fun shortAge(fetchedAt: Long): String {
        if (fetchedAt <= 0L) return "data"
        val age = (System.currentTimeMillis() - fetchedAt).coerceAtLeast(0L)
        val minutes = age / 60_000L
        return when {
            minutes < 1 -> "now"
            minutes < 60 -> "${minutes}m"
            minutes < 24 * 60 -> "${minutes / 60}h"
            else -> "${minutes / (24 * 60)}d"
        }
    }

    // =========================================================================
    // 1. CLASSIC — Warm Brownish-Espresso Editorial Finish
    // =========================================================================

    private fun drawClassic(
        canvas: Canvas,
        card: RectF,
        u: Float,
        p: WidgetPalette,
        f: WidgetFonts,
        d: DisplayInfo,
        layout: WidgetLayout,
        compact: Boolean,
    ) {
        val r = 16f * u
        val clip = roundedPath(card, r)
        fillRoundedGradient(canvas, card, r, p.bg1, p.bg2)

        canvas.save()
        canvas.clipPath(clip)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                card.left + card.width() * 0.15f,
                card.top,
                card.width() * 0.78f,
                intArrayOf(p.glow, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(card, glowPaint)

        val ruleColor = if (p.isLight) 0x0F786040 else 0x0EA08C6E
        val ledgerPaint = Paint().apply {
            color = ruleColor
            strokeWidth = 1f * u
        }
        var lx = card.left + 56f * u
        while (lx < card.right) {
            canvas.drawLine(lx, card.top, lx, card.bottom, ledgerPaint)
            lx += 56f * u
        }

        canvas.drawLine(
            card.left + r * 0.6f,
            card.top + 1f * u,
            card.right - r * 0.6f,
            card.top + 1f * u,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = p.topRule
                strokeWidth = 1f * u
            },
        )
        canvas.restore()
        strokeRounded(canvas, card, r, 1f * u, p.border)

        val hDp = card.height() / u
        val tight = hDp < 126f
        val padX = (if (compact) 14f else 16f) * u
        val padY = (if (tight) 10f else 13f) * u
        val left = card.left + padX
        val right = card.right - padX
        val top = card.top + padY
        val bottom = card.bottom - padY
        val innerH = bottom - top

        val isMin = layout == WidgetLayout.MINIMAL
        val isFull = layout == WidgetLayout.FULL
        val showFooter = isFull && !tight

        val headerH = 19f * u
        val barH = if (isMin) 0f else 2f * u
        val chipH = if (isMin) 0f else (if (tight) 15.5f else 17f) * u
        val footH = if (showFooter) 10f * u else 0f

        val fixedHero = (when {
            isMin -> minOf(56f, hDp * 0.44f)
            tight -> minOf(38f, hDp * 0.34f)
            compact -> 44f
            else -> 50f
        }) * u
        val heroCap = capHeightOf(f.serif, fixedHero, "82")
        val fracSize = fixedHero * 0.46f

        val sectionsH = headerH + heroCap + barH + chipH + footH
        val gaps = when {
            isMin -> 1
            showFooter -> 4
            else -> 3
        }
        val gap = ((innerH - sectionsH) / gaps).coerceIn(4f * u, 16f * u)
        val totalBlockH = sectionsH + gap * gaps
        val startY = top + (innerH - totalBlockH).coerceAtLeast(0f) / 2f

        // Header
        val topCy = startY + headerH / 2f
        val headerLabel = if (isFull && !compact) "${d.rollUpper} · ${d.firstNameUpper}" else "ATTENDANCE"
        drawText(canvas, headerLabel, left, topCy + 3f * u, f.monoBold, (if (compact) 8.2f else 9.0f) * u, p.fg2, letterSpacing = 0.08f)
        var rx = right
        if (!isMin) {
            val icoR = 9.5f * u
            drawRefreshButton(canvas, rx - icoR, topCy, icoR, u, f.monoBold, p.borderHi, p.fg2)
            rx -= icoR * 2f + 6f * u
        }
        drawPill(canvas, rx, topCy, "● ${d.statusLabel}", f.monoBold, 7.6f * u, d.statusColor, Color.TRANSPARENT, p.borderHi, 99f * u, u, alignRight = true)

        // Hero
        val heroTop = startY + headerH + gap
        val heroBaseline = heroTop + heroCap
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.serif, fixedHero, f.serif, fracSize, p.fg, d.statusColor)
        val ratioColor = if (d.hasSnapshot) p.fg else p.muted
        drawText(canvas, d.ratioSpaced, right, heroBaseline - 14f * u, f.monoBold, (if (tight) 10.5f else 11.5f) * u, ratioColor, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 2f * u, f.mono, (if (tight) 8f else 8.5f) * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (isMin) return

        // Progress bar
        val barY = heroBaseline + gap
        drawProgressBar(canvas, left, barY, right - left, barH, barH, p.border, d.statusColor, d.pctFloat)

        // Chips
        val chipsY = barY + barH + gap
        drawChipRow(canvas, left, chipsY, right - left, d.chips, d.todayFallback, f.monoBold, (if (tight) 7.2f else 7.8f) * u, chipH, 5f * u, u, poster = false, p = p)

        // Footer
        if (showFooter) {
            val footBaseline = chipsY + chipH + gap + 7.5f * u
            val footLeft = d.flashText ?: "Warm Ledger · ${d.subText}"
            drawText(canvas, footLeft, left, footBaseline, f.mono, 8.0f * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted)
            if (d.timeTextLower.isNotEmpty()) {
                drawText(canvas, d.timeTextLower, right, footBaseline, f.mono, 8.0f * u, p.muted, Paint.Align.RIGHT)
            }
        }
    }

    // =========================================================================
    // 2. COVER — Quiet Cinematic Charcoal (Space Grotesk + floating buffer pill)
    // =========================================================================

    private fun drawCover(
        canvas: Canvas,
        card: RectF,
        u: Float,
        p: WidgetPalette,
        f: WidgetFonts,
        d: DisplayInfo,
        layout: WidgetLayout,
        compact: Boolean,
    ) {
        val r = 24f * u
        val clip = roundedPath(card, r)
        fillRoundedGradient(canvas, card, r, p.bg1, p.bg2)
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawLine(
            card.left + r,
            card.top + 1f * u,
            card.right - r,
            card.top + 1f * u,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (p.isLight) 0xE6FFFFFF.toInt() else 0x1AFFFFFF
                strokeWidth = 1f * u
            },
        )
        canvas.restore()
        strokeRounded(canvas, card, r, 1f * u, p.border)

        val hDp = card.height() / u
        val tight = hDp < 126f
        val padX = (if (compact) 14f else 16f) * u
        val padY = (if (tight) 10f else 13f) * u
        val left = card.left + padX
        val right = card.right - padX
        val top = card.top + padY
        val bottom = card.bottom - padY
        val innerH = bottom - top

        val isMin = layout == WidgetLayout.MINIMAL
        val isFull = layout == WidgetLayout.FULL && !tight

        val headerH = 19f * u
        val barH = if (isMin) 0f else 4f * u
        val bottomH = when {
            isMin -> 0f
            isFull -> 32f * u
            else -> (if (tight) 15.5f else 17f) * u
        }

        val heroSize = (when {
            isMin -> minOf(50f, hDp * 0.42f)
            tight -> minOf(36f, hDp * 0.32f)
            compact -> 40f
            else -> 46f
        }) * u
        val heroCap = capHeightOf(f.spaceBold, heroSize, "82")
        val fracSize = heroSize * 0.44f

        val sectionsH = headerH + heroCap + barH + bottomH
        val gaps = if (isMin) 1 else 3
        val gap = ((innerH - sectionsH) / gaps).coerceIn(4f * u, 16f * u)
        val totalBlockH = sectionsH + gap * gaps
        val startY = top + (innerH - totalBlockH).coerceAtLeast(0f) / 2f

        // Header
        val topCy = startY + headerH / 2f
        val title = if (layout == WidgetLayout.FULL) d.identityUpper else "ATTENDANCE"
        drawText(canvas, title, left, topCy + 3f * u, f.monoBold, 8.3f * u, p.muted, letterSpacing = 0.12f)
        var rx = right
        if (!isMin) {
            val icoR = 9.5f * u
            drawRefreshButton(canvas, rx - icoR, topCy, icoR, u, f.monoBold, p.border, p.fg2)
            rx -= icoR * 2f + 6f * u
        }
        drawPill(canvas, rx, topCy, "● ${d.statusLabel}", f.monoBold, 7.6f * u, d.statusColor, d.statusBg, d.statusBorder, 99f * u, u, alignRight = true)

        // Hero
        val heroBaseline = startY + headerH + gap + heroCap
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.spaceBold, heroSize, f.spaceBold, fracSize, p.fg, d.statusColor, letterSpacing = -0.04f)
        drawText(canvas, d.ratio, right, heroBaseline - 13f * u, f.monoBold, (if (tight) 10.5f else 11.2f) * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.subText, right, heroBaseline - 1.5f * u, f.mono, (if (tight) 8f else 8.3f) * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (isMin) return

        // Progress bar
        val barY = heroBaseline + gap
        drawProgressBar(canvas, left, barY, right - left, barH, 99f * u, p.track, d.statusColor, d.pctFloat)

        val bottomTop = barY + barH + gap
        if (isFull) {
            val strip = RectF(left, bottomTop, right, bottomTop + bottomH)
            fillRounded(canvas, strip, 11f * u, p.elev)
            strokeRounded(canvas, strip, 11f * u, 1f * u, p.border)

            val stripLabel = when (d.state) {
                DisplayState.DANGER -> "TO RECOVER"
                DisplayState.SYNCING -> "STATUS"
                else -> "SAFE BUFFER"
            }
            drawText(canvas, stripLabel, strip.left + 10f * u, strip.centerY() - 3f * u, f.monoBold, 6.8f * u, p.muted, letterSpacing = 0.10f)
            drawText(canvas, d.flashText ?: d.skipsShort, strip.left + 10f * u, strip.centerY() + 9f * u, f.spaceBold, 11.5f * u, d.flashColor.takeIf { d.flashText != null } ?: d.statusColor)

            val chipSubset = d.chips.take(if (compact) 1 else 2)
            if (chipSubset.isNotEmpty()) {
                drawChipsRightAligned(canvas, strip.right - 8f * u, strip.centerY(), chipSubset, f.monoBold, 7.2f * u, 16f * u, 4f * u, u, p)
            }
        } else {
            drawChipRow(canvas, left, bottomTop, right - left, d.chips, d.todayFallback, f.monoBold, (if (tight) 7.2f else 7.8f) * u, bottomH, 5f * u, u, poster = false, p = p)
        }
    }

    // =========================================================================
    // 3. LANYARD ID — Matte Campus Pass (inverted header band + punch slot)
    // =========================================================================

    private fun drawLanyard(
        canvas: Canvas,
        card: RectF,
        u: Float,
        p: WidgetPalette,
        f: WidgetFonts,
        d: DisplayInfo,
        layout: WidgetLayout,
        compact: Boolean,
    ) {
        val r = 18f * u
        val clip = roundedPath(card, r)
        fillRoundedGradient(canvas, card, r, p.bg1, p.bg2)

        val hDp = card.height() / u
        val tight = hDp < 126f
        val bandH = (if (tight) 25f else 29f) * u
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(card.left, card.top, card.right, card.top + bandH, Paint().apply { color = p.accent })
        val slotW = 34f * u
        val slotH = 3.5f * u
        val slot = RectF(card.centerX() - slotW / 2f, card.top + 4.5f * u, card.centerX() + slotW / 2f, card.top + 4.5f * u + slotH)
        canvas.drawRoundRect(slot, slotH / 2f, slotH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(p.accentFg, 0.28f) })
        canvas.restore()
        strokeRounded(canvas, card, r, 1f * u, p.border)

        val padX = (if (compact) 14f else 16f) * u
        val left = card.left + padX
        val right = card.right - padX

        val bandTextY = card.top + bandH - (if (tight) 6.5f else 7.5f) * u
        val bandTitle = if (compact) d.firstNameUpper else "${d.firstNameUpper} · ${d.rollUpper}"
        drawText(canvas, bandTitle, left, bandTextY, f.monoBold, (if (tight) 8.0f else 8.6f) * u, p.accentFg, letterSpacing = 0.08f)
        drawText(canvas, d.statusLabel, right, bandTextY, f.monoBold, (if (tight) 7.6f else 8.2f) * u, withAlpha(p.accentFg, 0.78f), Paint.Align.RIGHT, letterSpacing = 0.08f)

        val isMin = layout == WidgetLayout.MINIMAL
        val padY = (if (tight) 10f else 13f) * u
        val bodyTop = card.top + bandH + padY
        val bodyBottom = card.bottom - padY
        val innerH = (bodyBottom - bodyTop).coerceAtLeast(24f * u)

        val heroSize = (when {
            isMin -> minOf(48f, (bodyBottom - bodyTop) / u * 0.56f)
            tight -> minOf(35f, hDp * 0.30f)
            compact -> 40f
            else -> 46f
        }) * u
        val heroCap = capHeightOf(f.archivoBlack, heroSize, "82")
        val fracSize = heroSize * 0.44f

        val barH = if (isMin) 0f else 5f * u
        val chipH = if (isMin) 0f else (if (tight) 15.5f else 17f) * u

        val sectionsH = heroCap + barH + chipH
        val gaps = if (isMin) 0 else 2
        val gap = if (gaps > 0) ((innerH - sectionsH) / gaps).coerceIn(5f * u, 16f * u) else 0f
        val startY = bodyTop + (innerH - (sectionsH + gap * gaps)).coerceAtLeast(0f) / 2f

        val heroBaseline = startY + heroCap
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.archivoBlack, heroSize, f.archivoBlack, fracSize, p.fg, d.statusColor, letterSpacing = -0.03f)
        drawText(canvas, d.ratioSpaced, right, heroBaseline - 13f * u, f.monoBold, (if (tight) 10.5f else 11.5f) * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 1.5f * u, f.monoBold, (if (tight) 8.2f else 9f) * u, d.flashColor.takeIf { d.flashText != null } ?: d.statusColor, Paint.Align.RIGHT)

        if (isMin) return

        val barY = heroBaseline + gap
        drawProgressBar(canvas, left, barY, right - left, barH, 3f * u, p.track, p.fg, d.pctFloat)

        val rowY = barY + barH + gap
        val availW = if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) right - left - 38f * u else right - left
        drawChipRow(canvas, left, rowY, availW, d.chips, d.todayFallback, f.monoBold, (if (tight) 7.2f else 7.8f) * u, chipH, 5f * u, u, poster = false, p = p)
        if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) {
            drawText(canvas, d.timeText, right, rowY + chipH * 0.72f, f.mono, 8.2f * u, p.muted, Paint.Align.RIGHT)
        }
    }

    // =========================================================================
    // 4. FLIP ID — Precision Matte Deck (grid + mag-stripe + dog-ear fold)
    // =========================================================================

    private fun drawFlip(
        canvas: Canvas,
        card: RectF,
        u: Float,
        p: WidgetPalette,
        f: WidgetFonts,
        d: DisplayInfo,
        layout: WidgetLayout,
        compact: Boolean,
    ) {
        val r = 16f * u
        val clip = roundedPath(card, r)
        fillRoundedGradient(canvas, card, r, p.bg1, p.bg2)

        canvas.save()
        canvas.clipPath(clip)
        val gridPaint = Paint().apply {
            color = if (p.isLight) 0x08000000 else 0x07FFFFFF
            strokeWidth = 1f * u
        }
        var gx = card.left + 20f * u
        while (gx < card.right) {
            canvas.drawLine(gx, card.top, gx, card.bottom, gridPaint)
            gx += 20f * u
        }
        var gy = card.top + 20f * u
        while (gy < card.bottom) {
            canvas.drawLine(card.left, gy, card.right, gy, gridPaint)
            gy += 20f * u
        }
        val stripeH = 5f * u
        canvas.drawRect(card.left, card.top, card.right, card.top + stripeH, Paint().apply {
            color = if (p.isLight) 0x24121216 else 0xFF050506.toInt()
        })
        canvas.drawLine(card.left, card.top + stripeH, card.right, card.top + stripeH, Paint().apply {
            color = p.border
            strokeWidth = 1f * u
        })
        val foldSize = 18f * u
        val fold = Path().apply {
            moveTo(card.right - foldSize, card.top)
            lineTo(card.right, card.top)
            lineTo(card.right, card.top + foldSize)
            close()
        }
        canvas.drawPath(fold, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (p.isLight) 0x38121216 else 0x47FFFFFF
        })
        canvas.restore()
        strokeRounded(canvas, card, r, 1f * u, p.border)

        val hDp = card.height() / u
        val tight = hDp < 126f
        val padX = (if (compact) 14f else 16f) * u
        val padTop = stripeH + (if (tight) 8f else 11f) * u
        val padBot = (if (tight) 10f else 13f) * u
        val left = card.left + padX
        val right = card.right - padX
        val top = card.top + padTop
        val bottom = card.bottom - padBot
        val innerH = bottom - top

        val isMin = layout == WidgetLayout.MINIMAL
        val headerH = 12f * u
        val barH = if (isMin) 0f else 4f * u
        val chipH = if (isMin) 0f else (if (tight) 15.5f else 17f) * u

        val heroSize = (when {
            isMin -> minOf(48f, hDp * 0.42f)
            tight -> minOf(35f, hDp * 0.30f)
            compact -> 39f
            else -> 44f
        }) * u
        val heroCap = capHeightOf(f.monoBold, heroSize, "82")
        val fracSize = heroSize * 0.45f

        val sectionsH = headerH + heroCap + barH + chipH
        val gaps = if (isMin) 1 else 3
        val gap = ((innerH - sectionsH) / gaps).coerceIn(5f * u, 16f * u)
        val startY = top + (innerH - (sectionsH + gap * gaps)).coerceAtLeast(0f) / 2f

        val topY = startY + headerH * 0.85f
        drawText(canvas, "01/ ATTENDANCE", left, topY, f.monoBold, 8.0f * u, p.muted, letterSpacing = 0.11f)
        drawText(canvas, "↻ TAP", right - 12f * u, topY, f.monoBold, 7.8f * u, p.fg2, Paint.Align.RIGHT)

        val heroBaseline = startY + headerH + gap + heroCap
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.monoBold, heroSize, f.monoBold, fracSize, p.fg, d.statusColor, letterSpacing = -0.04f)
        drawPill(canvas, right, heroBaseline - (if (tight) 18f else 21f) * u, d.statusLabel, f.monoBold, 7.6f * u, d.statusColor, d.statusBg, d.statusBorder, 5f * u, u, alignRight = true)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 1.5f * u, f.mono, (if (tight) 8f else 8.5f) * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (isMin) return

        val barY = heroBaseline + gap
        drawProgressBar(canvas, left, barY, right - left, barH, 99f * u, p.track, d.statusColor, d.pctFloat)

        val rowY = barY + barH + gap
        val showRatio = layout == WidgetLayout.FULL && !compact
        val availW = if (showRatio) right - left - 60f * u else right - left
        drawChipRow(canvas, left, rowY, availW, d.chips, d.todayFallback, f.monoBold, (if (tight) 7.2f else 7.8f) * u, chipH, 5f * u, u, poster = false, p = p)
        if (showRatio) {
            drawText(canvas, d.ratio, right, rowY + chipH * 0.72f, f.monoBold, 9.2f * u, p.fg2, Paint.Align.RIGHT)
        }
    }

    // =========================================================================
    // 5. WALLET PASS — Boarding Ticket (C-cutouts + chips + barcode)
    // =========================================================================

    private fun drawWallet(
        canvas: Canvas,
        card: RectF,
        u: Float,
        p: WidgetPalette,
        f: WidgetFonts,
        d: DisplayInfo,
        layout: WidgetLayout,
        compact: Boolean,
    ) {
        val r = 18f * u
        val hDp = card.height() / u
        val tight = hDp < 130f
        val showBarcode = layout == WidgetLayout.FULL && hDp >= 148f
        val padX = (if (compact) 14f else 16f) * u
        val left = card.left + padX
        val right = card.right - padX

        val isMin = layout == WidgetLayout.MINIMAL
        val notchR = (if (tight) 7f else 8.5f) * u
        val perfRatio = when {
            isMin -> 1f
            showBarcode -> 0.50f
            else -> 0.54f
        }
        val perfY = if (isMin) card.bottom else card.top + card.height() * perfRatio

        val ticketPath = if (isMin) roundedPath(card, r) else walletTicketPath(card, r, perfY, notchR)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, card.top, 0f, card.bottom, p.bg1, p.bg2, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(ticketPath, bgPaint)

        if (!isMin) {
            canvas.save()
            canvas.clipPath(ticketPath)
            canvas.drawRect(card.left, perfY, card.right, card.bottom, Paint().apply { color = p.botTint })
            canvas.restore()

            val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = p.border
                strokeWidth = 1.4f * u
                pathEffect = DashPathEffect(floatArrayOf(5f * u, 4f * u), 0f)
            }
            canvas.drawLine(card.left + notchR + 5f * u, perfY, card.right - notchR - 5f * u, perfY, dash)
        }

        canvas.drawPath(
            ticketPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1f * u
                color = p.border
            },
        )

        // Top stub evenly padded between card.top and perfY
        val stubPadTop = (if (tight) 9f else 11f) * u
        val stubPadBot = (if (tight) 7f else 9f) * u
        val stubBottom = if (isMin) card.bottom - 12f * u else perfY - stubPadBot
        val stubTop = card.top + stubPadTop
        val stubH = (stubBottom - stubTop).coerceAtLeast(24f * u)

        val eyebrowH = 9f * u
        val barH = if (isMin) 0f else 3.8f * u
        val heroSize = (when {
            isMin -> minOf(48f, hDp * 0.42f)
            tight -> minOf(30f, stubH / u * 0.50f)
            compact -> 34f
            else -> 38f
        }) * u
        val heroCap = capHeightOf(f.archivoBlack, heroSize, "82")
        val fracSize = heroSize * 0.44f
        val topGaps = if (isMin) 1 else 2
        val topGap = ((stubH - (eyebrowH + heroCap + barH)) / topGaps).coerceIn(3f * u, 10f * u)
        val topStart = stubTop + (stubH - (eyebrowH + heroCap + barH + topGap * topGaps)).coerceAtLeast(0f) / 2f

        val topLabelY = topStart + eyebrowH * 0.85f
        drawText(canvas, "BOARDING PASS · VIIT", left, topLabelY, f.monoBold, 7.4f * u, p.muted, letterSpacing = 0.11f)
        drawText(canvas, d.skipPrefix, right, topLabelY, f.monoBold, 7.4f * u, p.muted, Paint.Align.RIGHT, letterSpacing = 0.11f)

        val heroBaseline = topStart + eyebrowH + topGap + heroCap
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.archivoBlack, heroSize, f.archivoBlack, fracSize, p.fg, d.statusColor)

        val skipSize = (heroSize * 0.68f)
        drawText(canvas, d.skipNum, right, heroBaseline - 7f * u, f.archivoBlack, skipSize, d.statusColor, Paint.Align.RIGHT)
        drawText(canvas, "PERIODS", right, heroBaseline + 1.5f * u, f.monoBold, 6.8f * u, p.muted, Paint.Align.RIGHT, letterSpacing = 0.10f)

        if (isMin) return

        val barY = heroBaseline + topGap
        drawProgressBar(canvas, left, barY, right - left, barH, 2.5f * u, p.track, d.statusColor, d.pctFloat)

        // Bottom stub: 3 columns + TODAY CHIPS (+ compact barcode when tall enough)
        val botPadTop = (if (tight) 7f else 9f) * u
        val botPadBot = (if (tight) 8f else 10f) * u
        val botTop = perfY + botPadTop
        val botBottom = card.bottom - botPadBot
        val botH = (botBottom - botTop).coerceAtLeast(20f * u)

        val colsH = 19f * u
        val chipH = (if (tight) 14.5f else 16f) * u
        val bcH = if (showBarcode) 10f * u else 0f
        val botGaps = if (showBarcode) 2 else 1
        val botGap = ((botH - (colsH + chipH + bcH)) / botGaps).coerceIn(3.5f * u, 9f * u)
        val botStart = botTop + (botH - (colsH + chipH + bcH + botGap * botGaps)).coerceAtLeast(0f) / 2f

        val colLabelY = botStart + 6.5f * u
        val colValY = colLabelY + 11.5f * u
        drawText(canvas, "PRESENT", left, colLabelY, f.monoBold, 6.8f * u, p.muted, letterSpacing = 0.10f)
        drawText(canvas, d.ratio, left, colValY, f.monoBold, 10.0f * u, p.fg)

        val midX = card.centerX()
        drawText(canvas, "STATUS", midX, colLabelY, f.monoBold, 6.8f * u, p.muted, Paint.Align.CENTER, letterSpacing = 0.10f)
        drawText(canvas, d.flashText?.uppercase(Locale.US) ?: d.statusLabel, midX, colValY, f.monoBold, 9.8f * u, d.flashColor.takeIf { d.flashText != null } ?: d.statusColor, Paint.Align.CENTER)

        drawText(canvas, "PASS ID", right, colLabelY, f.monoBold, 6.8f * u, p.muted, Paint.Align.RIGHT, letterSpacing = 0.10f)
        drawText(canvas, d.passId, right, colValY, f.monoBold, 10.0f * u, p.fg, Paint.Align.RIGHT)

        val chipsY = botStart + colsH + botGap
        drawChipRow(canvas, left, chipsY, right - left, d.chips, d.todayFallback, f.monoBold, (if (tight) 7.0f else 7.4f) * u, chipH, 4.5f * u, u, poster = false, p = p)

        if (showBarcode) {
            val bcY = chipsY + chipH + botGap
            drawBarcode(canvas, left, bcY, right - left, bcH, u, withAlpha(p.fg, 0.78f))
        }
    }

    private fun walletTicketPath(rect: RectF, r: Float, perfY: Float, notchR: Float): Path {
        return Path().apply {
            moveTo(rect.left + r, rect.top)
            lineTo(rect.right - r, rect.top)
            arcTo(RectF(rect.right - 2 * r, rect.top, rect.right, rect.top + 2 * r), -90f, 90f, false)
            lineTo(rect.right, perfY - notchR)
            arcTo(RectF(rect.right - notchR, perfY - notchR, rect.right + notchR, perfY + notchR), -90f, -180f, false)
            lineTo(rect.right, rect.bottom - r)
            arcTo(RectF(rect.right - 2 * r, rect.bottom - 2 * r, rect.right, rect.bottom), 0f, 90f, false)
            lineTo(rect.left + r, rect.bottom)
            arcTo(RectF(rect.left, rect.bottom - 2 * r, rect.left + 2 * r, rect.bottom), 90f, 90f, false)
            lineTo(rect.left, perfY + notchR)
            arcTo(RectF(rect.left - notchR, perfY - notchR, rect.left + notchR, perfY + notchR), 90f, -180f, false)
            lineTo(rect.left, rect.top + r)
            arcTo(RectF(rect.left, rect.top, rect.left + 2 * r, rect.top + 2 * r), 180f, 90f, false)
            close()
        }
    }

    private fun drawBarcode(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, u: Float, color: Int) {
        val paint = Paint().apply { this.color = color }
        val pattern = floatArrayOf(2f, 2f, 1f, 3f, 3f, 2f, 1f, 3f, 2f, 1.5f, 1.5f, 3f)
        var cx = x
        var i = 0
        while (cx < x + w) {
            val barW = pattern[i % pattern.size] * u
            if (i % 2 == 0) {
                canvas.drawRect(cx, y, minOf(cx + barW, x + w), y + h, paint)
            }
            cx += barW
            i++
        }
    }

    // =========================================================================
    // 6. HOLO CARD — Brushed Titanium Foil (gradient rim + soft glare + status)
    // =========================================================================

    private fun drawHolo(
        canvas: Canvas,
        card: RectF,
        u: Float,
        p: WidgetPalette,
        f: WidgetFonts,
        d: DisplayInfo,
        layout: WidgetLayout,
        compact: Boolean,
    ) {
        val r = 20f * u
        val clip = roundedPath(card, r)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(card.left, card.top, card.right, card.bottom, p.bg1, p.bg2, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(card, r, r, bgPaint)

        canvas.save()
        canvas.clipPath(clip)
        val glare = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                card.left + card.width() * 0.28f,
                card.top + card.height() * 0.18f,
                card.width() * 0.62f,
                intArrayOf(if (p.isLight) 0x50FFFFFF else 0x34FFFFFF, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(card, glare)
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                card.left, card.top, card.right, card.bottom,
                intArrayOf(if (p.isLight) 0x100F172A else 0x1AE2E8F0, Color.TRANSPARENT, if (p.isLight) 0x10475569 else 0x14CBD5E1),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(card, sheen)
        canvas.restore()

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * u
            shader = LinearGradient(
                card.left, card.top, card.right, card.bottom,
                if (p.isLight) {
                    intArrayOf(0x520F172A, 0x2094A3B8, 0x3D0F172A)
                } else {
                    intArrayOf(0x9EE2E8F0.toInt(), 0x2494A3B8, 0x85CBD5E1.toInt())
                },
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(card, r, r, rimPaint)

        val hDp = card.height() / u
        val tight = hDp < 126f
        val padX = (if (compact) 14f else 16f) * u
        val padY = (if (tight) 10f else 13f) * u
        val left = card.left + padX
        val right = card.right - padX
        val top = card.top + padY
        val bottom = card.bottom - padY
        val innerH = bottom - top

        val isMin = layout == WidgetLayout.MINIMAL
        val headerH = 18f * u
        val barH = if (isMin) 0f else 4.5f * u
        val chipH = if (isMin) 0f else (if (tight) 15.5f else 17f) * u

        val heroSize = (when {
            isMin -> minOf(52f, hDp * 0.44f)
            tight -> minOf(36f, hDp * 0.32f)
            compact -> 42f
            else -> 48f
        }) * u
        val heroCap = capHeightOf(f.spaceBold, heroSize, "82")
        val fracSize = heroSize * 0.42f

        val sectionsH = headerH + heroCap + barH + chipH
        val gaps = if (isMin) 1 else 3
        val gap = ((innerH - sectionsH) / gaps).coerceIn(5f * u, 16f * u)
        val startY = top + (innerH - (sectionsH + gap * gaps)).coerceAtLeast(0f) / 2f

        val topCy = startY + headerH / 2f
        drawText(canvas, "TITANIUM · ${d.rarity}", left, topCy + 3f * u, f.monoBold, 8.0f * u, p.muted, letterSpacing = 0.12f)
        drawPill(canvas, right, topCy, "● ${d.rarity} · ${d.statusLabel}", f.monoBold, 7.6f * u, d.statusColor, d.statusBg, d.statusBorder, 99f * u, u, alignRight = true)

        val heroBaseline = startY + headerH + gap + heroCap
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.spaceBold, heroSize, f.spaceBold, fracSize, p.fg, d.statusColor, letterSpacing = -0.04f)
        drawText(canvas, d.ratioSpaced, right, heroBaseline - 13f * u, f.monoBold, (if (tight) 10.5f else 11.5f) * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 1.5f * u, f.mono, (if (tight) 8f else 8.5f) * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (isMin) return

        val barY = heroBaseline + gap
        val barRect = RectF(left, barY, right, barY + barH)
        fillRounded(canvas, barRect, 99f * u, p.track)
        if (d.pctFloat > 0f) {
            val fillRect = RectF(left, barY, left + (right - left) * d.pctFloat, barY + barH)
            val metalFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    fillRect.left, fillRect.top, fillRect.right, fillRect.top,
                    if (p.isLight) 0xFF475569.toInt() else 0xFFCBD5E1.toInt(),
                    if (p.isLight) 0xFF0F172A.toInt() else 0xFFF8FAFC.toInt(),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(fillRect, 99f * u, 99f * u, metalFill)
        }

        val rowY = barY + barH + gap
        val availW = if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) right - left - 38f * u else right - left
        drawChipRow(canvas, left, rowY, availW, d.chips, d.todayFallback, f.monoBold, (if (tight) 7.2f else 7.8f) * u, chipH, 5f * u, u, poster = false, p = p)
        if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) {
            drawText(canvas, d.timeText, right, rowY + chipH * 0.72f, f.mono, 8.2f * u, p.muted, Paint.Align.RIGHT)
        }
    }

    // =========================================================================
    // 7. POSTER — Monochrome Swiss Print (Anton condensed + sharp 4dp + stamps)
    // =========================================================================

    private fun drawPoster(
        canvas: Canvas,
        card: RectF,
        u: Float,
        p: WidgetPalette,
        f: WidgetFonts,
        d: DisplayInfo,
        layout: WidgetLayout,
        compact: Boolean,
    ) {
        val r = 4f * u
        fillRoundedGradient(canvas, card, r, p.bg1, p.bg2)
        strokeRounded(canvas, card, r, 1.5f * u, p.border)

        val hDp = card.height() / u
        val tight = hDp < 126f
        val padX = (if (compact) 13f else 15f) * u
        val padY = (if (tight) 10f else 12f) * u
        val left = card.left + padX
        val right = card.right - padX
        val top = card.top + padY
        val bottom = card.bottom - padY
        val innerH = bottom - top

        val isMin = layout == WidgetLayout.MINIMAL
        val headerH = 15f * u
        val divH = if (isMin) 0f else 1.5f * u
        val chipH = if (isMin) 0f else (if (tight) 15.5f else 17f) * u

        val heroSize = (when {
            isMin -> minOf(62f, hDp * 0.52f)
            tight -> minOf(44f, hDp * 0.40f)
            compact -> 52f
            else -> 60f
        }) * u
        val heroCap = capHeightOf(f.anton, heroSize, "82")
        val fracSize = heroSize * 0.44f

        val sectionsH = headerH + heroCap + divH + chipH
        val gaps = if (isMin) 1 else 3
        val gap = ((innerH - sectionsH) / gaps).coerceIn(5f * u, 16f * u)
        val startY = top + (innerH - (sectionsH + gap * gaps)).coerceAtLeast(0f) / 2f

        val topCy = startY + headerH / 2f
        drawStamp(canvas, left, topCy, "01 / LIVE", f.monoBold, 7.6f * u, p.accent, p.accentFg, u, alignRight = false)
        drawText(canvas, d.statusLabel, right, topCy + 3f * u, f.monoBold, 8.6f * u, d.statusColor, Paint.Align.RIGHT, letterSpacing = 0.08f)

        val heroBaseline = startY + headerH + gap + heroCap
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.anton, heroSize, f.anton, fracSize, p.fg, p.fg)

        drawText(canvas, d.ratio, right, heroBaseline - 21f * u, f.monoBold, (if (tight) 10.2f else 11f) * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        val stampLabel = d.flashText?.uppercase(Locale.US) ?: "${d.skipPrefix} ${d.skipNum}"
        drawStamp(canvas, right, heroBaseline - 7.5f * u, stampLabel, f.monoBold, 7.6f * u, p.accent, p.accentFg, u, alignRight = true)

        if (isMin) return

        val divY = heroBaseline + gap
        canvas.drawLine(left, divY, right, divY, Paint().apply {
            color = p.border
            strokeWidth = divH
        })

        val rowY = divY + divH + gap
        val availW = if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) right - left - 36f * u else right - left
        drawChipRow(canvas, left, rowY, availW, d.chips, d.todayFallback, f.monoBold, (if (tight) 7.2f else 7.8f) * u, chipH, 5f * u, u, poster = true, p = p)
        if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) {
            drawText(canvas, d.timeText, right, rowY + chipH * 0.72f, f.monoBold, 8.0f * u, p.muted, Paint.Align.RIGHT)
        }
    }

    // =========================================================================
    // Drawing Helpers
    // =========================================================================

    private fun capHeightOf(typeface: Typeface, textSize: Float, sample: String = "8"): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSize
        }
        val bounds = android.graphics.Rect()
        paint.getTextBounds(sample, 0, sample.length, bounds)
        return bounds.height().toFloat().coerceAtLeast(textSize * 0.65f)
    }

    private fun drawHeroPct(
        canvas: Canvas,
        intPart: String,
        fracPart: String,
        x: Float,
        baseline: Float,
        intTypeface: Typeface,
        intSize: Float,
        fracTypeface: Typeface,
        fracSize: Float,
        intColor: Int,
        fracColor: Int,
        letterSpacing: Float = -0.02f,
    ) {
        val intPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = intTypeface
            textSize = intSize
            color = intColor
            this.letterSpacing = letterSpacing
        }
        canvas.drawText(intPart, x, baseline, intPaint)
        if (fracPart.isNotEmpty()) {
            val fracX = x + intPaint.measureText(intPart) + 1f
            val fracPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fracTypeface
                textSize = fracSize
                color = fracColor
            }
            canvas.drawText(fracPart, fracX, baseline, fracPaint)
        }
    }

    private fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        baseline: Float,
        typeface: Typeface,
        size: Float,
        color: Int,
        align: Paint.Align = Paint.Align.LEFT,
        letterSpacing: Float = 0f,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = size
            this.color = color
            textAlign = align
            this.letterSpacing = letterSpacing
        }
        canvas.drawText(text, x, baseline, paint)
    }

    private fun drawPill(
        canvas: Canvas,
        anchorX: Float,
        cy: Float,
        text: String,
        typeface: Typeface,
        size: Float,
        fg: Int,
        bg: Int,
        border: Int,
        radius: Float,
        u: Float,
        alignRight: Boolean,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = size
            color = fg
            letterSpacing = 0.06f
        }
        val tw = paint.measureText(text)
        val padH = 6.5f * u
        val h = 16.5f * u
        val w = tw + padH * 2f
        val left = if (alignRight) anchorX - w else anchorX
        val rect = RectF(left, cy - h / 2f, left + w, cy + h / 2f)
        if (bg != Color.TRANSPARENT) fillRounded(canvas, rect, radius, bg)
        strokeRounded(canvas, rect, radius, 1f * u, border)
        val baseline = cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
        canvas.drawText(text, left + padH, baseline, paint)
    }

    private fun drawStamp(
        canvas: Canvas,
        anchorX: Float,
        cy: Float,
        text: String,
        typeface: Typeface,
        size: Float,
        bg: Int,
        fg: Int,
        u: Float,
        alignRight: Boolean,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = size
            color = fg
            letterSpacing = 0.08f
        }
        val tw = paint.measureText(text)
        val padH = 5.5f * u
        val h = 14.5f * u
        val w = tw + padH * 2f
        val left = if (alignRight) anchorX - w else anchorX
        val rect = RectF(left, cy - h / 2f, left + w, cy + h / 2f)
        fillRounded(canvas, rect, 2f * u, bg)
        val baseline = cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
        canvas.drawText(text, left + padH, baseline, paint)
    }

    private fun drawRefreshButton(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        u: Float,
        typeface: Typeface,
        borderColor: Int,
        fgColor: Int,
    ) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * u
            color = borderColor
        }
        canvas.drawCircle(cx, cy, radius, stroke)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 12.5f * u
            color = fgColor
            textAlign = Paint.Align.CENTER
        }
        val baseline = cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
        canvas.drawText("↻", cx, baseline, paint)
    }

    private fun drawProgressBar(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        r: Float,
        track: Int,
        fill: Int,
        fraction: Float,
    ) {
        fillRounded(canvas, RectF(x, y, x + w, y + h), r, track)
        val fw = (w * fraction.coerceIn(0f, 1f))
        if (fw > 0.5f) {
            fillRounded(canvas, RectF(x, y, x + fw, y + h), r, fill)
        }
    }

    private fun drawChipRow(
        canvas: Canvas,
        startX: Float,
        topY: Float,
        maxWidth: Float,
        chips: List<ChipDisplay>,
        fallback: String,
        typeface: Typeface,
        textSize: Float,
        height: Float,
        gap: Float,
        u: Float,
        poster: Boolean,
        p: WidgetPalette,
    ) {
        if (chips.isEmpty()) {
            drawText(canvas, fallback, startX, topY + height * 0.72f, typeface, textSize, p.muted)
            return
        }
        var cx = startX
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSize
        }
        val padH = 5.5f * u
        val rad = if (poster) 2f * u else 5.5f * u
        for (chip in chips) {
            val label = if (poster) chip.posterText else chip.text
            val w = paint.measureText(label) + padH * 2f
            if (cx + w > startX + maxWidth + 0.5f) break
            val rect = RectF(cx, topY, cx + w, topY + height)
            if (poster) {
                if (chip.isAbsent) {
                    fillRounded(canvas, rect, rad, p.accent)
                    paint.color = p.accentFg
                } else {
                    strokeRounded(canvas, rect, rad, 1f * u, p.border)
                    paint.color = p.fg
                }
            } else {
                fillRounded(canvas, rect, rad, chip.bg)
                strokeRounded(canvas, rect, rad, 1f * u, chip.border)
                paint.color = chip.color
            }
            val baseline = rect.centerY() - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
            canvas.drawText(label, cx + padH, baseline, paint)
            cx += w + gap
        }
    }

    private fun drawChipsRightAligned(
        canvas: Canvas,
        endX: Float,
        cy: Float,
        chips: List<ChipDisplay>,
        typeface: Typeface,
        textSize: Float,
        height: Float,
        gap: Float,
        u: Float,
        p: WidgetPalette,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSize
        }
        val padH = 5f * u
        var rx = endX
        for (chip in chips.asReversed()) {
            val w = paint.measureText(chip.text) + padH * 2f
            val left = rx - w
            val rect = RectF(left, cy - height / 2f, rx, cy + height / 2f)
            fillRounded(canvas, rect, 5.5f * u, chip.bg)
            strokeRounded(canvas, rect, 5.5f * u, 1f * u, chip.border)
            paint.color = chip.color
            val baseline = cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
            canvas.drawText(chip.text, left + padH, baseline, paint)
            rx = left - gap
        }
    }

    private fun roundedPath(rect: RectF, r: Float): Path =
        Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }

    private fun fillRounded(canvas: Canvas, rect: RectF, r: Float, color: Int) {
        canvas.drawRoundRect(rect, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun fillRoundedGradient(canvas: Canvas, rect: RectF, r: Float, top: Int, bottom: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, rect.top, 0f, rect.bottom, top, bottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(rect, r, r, paint)
    }

    private fun strokeRounded(canvas: Canvas, rect: RectF, r: Float, strokePx: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            this.color = color
        }
        canvas.drawRoundRect(rect, r, r, paint)
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    // =========================================================================
    // Fonts (loaded directly from shared composeResources inside APK assets)
    // =========================================================================

    private fun loadFonts(context: Context): WidgetFonts {
        val am = context.assets
        fun assetFont(name: String, fallback: Typeface): Typeface =
            fontCache.getOrPut(name) {
                runCatching { Typeface.createFromAsset(am, FONT_ROOT + name) }.getOrDefault(fallback)
            }
        val mono = Typeface.MONOSPACE
        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val sans = Typeface.SANS_SERIF
        val sansBold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val serif = Typeface.SERIF
        val serifBold = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        return WidgetFonts(
            serif = serif,
            serifBold = serifBold,
            sans = sans,
            sansBold = sansBold,
            mono = mono,
            monoBold = monoBold,
            spaceBold = assetFont("space_grotesk_bold.ttf", sansBold),
            spaceMedium = assetFont("space_grotesk_medium.ttf", sans),
            archivoBlack = assetFont("archivo_black.ttf", sansBold),
            archivoExtraBold = assetFont("archivo_extrabold.ttf", sansBold),
            anton = assetFont("anton_regular.ttf", sansBold),
        )
    }

    // =========================================================================
    // Exact Theme Palettes (matching docs/widget-themes-design.html & Theme.kt)
    // =========================================================================

    private fun paletteFor(look: ProfileStyle, theme: WidgetThemeVariant): WidgetPalette {
        val isLight = theme == WidgetThemeVariant.LIGHT
        val safe = if (isLight) 0xFF15803D.toInt() else 0xFF22C55E.toInt()
        val safeBg = if (isLight) 0x1F15803D else 0x2422C55E
        val warn = if (isLight) 0xFFB45309.toInt() else 0xFFF59E0B.toInt()
        val warnBg = if (isLight) 0x1FB45309 else 0x26F59E0B
        val danger = if (isLight) 0xFFDC2626.toInt() else 0xFFEF4444.toInt()
        val dangerBg = if (isLight) 0x1FDC2626 else 0x26EF4444
        val track = if (isLight) 0x1A000000 else 0x1FFFFFFF
        val neutral = if (isLight) 0xFF68707D.toInt() else 0xFF8A8F9B.toInt()
        val neutralBg = if (isLight) 0x14000000 else 0x14FFFFFF

        return when (look) {
            ProfileStyle.CLASSIC -> when (theme) {
                WidgetThemeVariant.DARK -> WidgetPalette(
                    bg1 = 0xFF1C1915.toInt(), bg2 = 0xFF100F0D.toInt(), elev = 0xFF24211B.toInt(),
                    border = 0xFF3B352B.toInt(), borderHi = 0xFF5A5244.toInt(),
                    fg = 0xFFF3EFE6.toInt(), fg2 = 0xFFC5BDB0.toInt(), muted = 0xFF938A7C.toInt(),
                    accent = 0xFFF3EFE6.toInt(), accentFg = 0xFF100F0D.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = 0xFF938A7C.toInt(), neutralBg = neutralBg,
                    glow = 0x24A4845C, topRule = 0x47B89870,
                )
                WidgetThemeVariant.AMOLED -> WidgetPalette(
                    bg1 = 0xFF0B0A08.toInt(), bg2 = 0xFF000000.toInt(), elev = 0xFF171410.toInt(),
                    border = 0xFF2C271F.toInt(), borderHi = 0xFF463E32.toInt(),
                    fg = 0xFFF3EFE6.toInt(), fg2 = 0xFFBFB6A6.toInt(), muted = 0xFF8A8274.toInt(),
                    accent = 0xFFF3EFE6.toInt(), accentFg = 0xFF000000.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = 0xFF8A8274.toInt(), neutralBg = neutralBg,
                    glow = 0x14A4845C, topRule = 0x33B89870,
                )
                WidgetThemeVariant.LIGHT -> WidgetPalette(
                    bg1 = 0xFFFFFEFA.toInt(), bg2 = 0xFFF4EFE3.toInt(), elev = 0xFFEBE4D5.toInt(),
                    border = 0xFFCFC6B4.toInt(), borderHi = 0xFFB5A994.toInt(),
                    fg = 0xFF1B1915.toInt(), fg2 = 0xFF4E483E.toInt(), muted = 0xFF70685B.toInt(),
                    accent = 0xFF1B1915.toInt(), accentFg = 0xFFFCFAF5.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = 0xFF70685B.toInt(), neutralBg = neutralBg,
                    glow = 0x0F8C704A, topRule = 0x2E786040, isLight = true,
                )
            }

            ProfileStyle.COVER -> when (theme) {
                WidgetThemeVariant.DARK -> WidgetPalette(
                    bg1 = 0xFF1E222A.toInt(), bg2 = 0xFF111317.toInt(), elev = 0xFF22262F.toInt(),
                    border = 0x1AFFFFFF, borderHi = 0x33FFFFFF,
                    fg = 0xFFF4F5F7.toInt(), fg2 = 0xFFB4B8C2.toInt(), muted = 0xFF8A8F9B.toInt(),
                    accent = 0xFFF4F5F7.toInt(), accentFg = 0xFF111317.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                )
                WidgetThemeVariant.AMOLED -> WidgetPalette(
                    bg1 = 0xFF0B0B0D.toInt(), bg2 = 0xFF000000.toInt(), elev = 0xFF151518.toInt(),
                    border = 0xFF222227.toInt(), borderHi = 0xFF34343C.toInt(),
                    fg = 0xFFF2F2F3.toInt(), fg2 = 0xFFA8A8B2.toInt(), muted = 0xFF84848D.toInt(),
                    accent = 0xFFFFFFFF.toInt(), accentFg = 0xFF000000.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = 0xFF84848D.toInt(), neutralBg = neutralBg,
                )
                WidgetThemeVariant.LIGHT -> WidgetPalette(
                    bg1 = 0xFFFFFFFF.toInt(), bg2 = 0xFFEEF0F4.toInt(), elev = 0xFFE6E9EF.toInt(),
                    border = 0xFFD9DDE6.toInt(), borderHi = 0xFFB8BFCC.toInt(),
                    fg = 0xFF121417.toInt(), fg2 = 0xFF4B515C.toInt(), muted = 0xFF68707D.toInt(),
                    accent = 0xFF121417.toInt(), accentFg = 0xFFFFFFFF.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                    isLight = true,
                )
            }

            ProfileStyle.LANYARD -> when (theme) {
                WidgetThemeVariant.DARK -> WidgetPalette(
                    bg1 = 0xFF181B20.toInt(), bg2 = 0xFF0F1114.toInt(), elev = 0xFF21252C.toInt(),
                    border = 0xFF333842.toInt(), borderHi = 0xFF454A56.toInt(),
                    fg = 0xFFF3F4F6.toInt(), fg2 = 0xFFB4B8C2.toInt(), muted = 0xFF8A8F9B.toInt(),
                    accent = 0xFFF3F4F6.toInt(), accentFg = 0xFF0D0E10.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                )
                WidgetThemeVariant.AMOLED -> WidgetPalette(
                    bg1 = 0xFF0B0B0D.toInt(), bg2 = 0xFF000000.toInt(), elev = 0xFF151518.toInt(),
                    border = 0xFF222227.toInt(), borderHi = 0xFF34343C.toInt(),
                    fg = 0xFFF2F2F3.toInt(), fg2 = 0xFFA8A8B2.toInt(), muted = 0xFF84848D.toInt(),
                    accent = 0xFFFFFFFF.toInt(), accentFg = 0xFF000000.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = 0xFF84848D.toInt(), neutralBg = neutralBg,
                )
                WidgetThemeVariant.LIGHT -> WidgetPalette(
                    bg1 = 0xFFFFFFFF.toInt(), bg2 = 0xFFF1F3F6.toInt(), elev = 0xFFE7EAEF.toInt(),
                    border = 0xFFCBD1DB.toInt(), borderHi = 0xFFB0B8C5.toInt(),
                    fg = 0xFF141619.toInt(), fg2 = 0xFF4B515C.toInt(), muted = 0xFF68707D.toInt(),
                    accent = 0xFF141619.toInt(), accentFg = 0xFFFFFFFF.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                    isLight = true,
                )
            }

            ProfileStyle.FLIP -> when (theme) {
                WidgetThemeVariant.DARK -> WidgetPalette(
                    bg1 = 0xFF17171A.toInt(), bg2 = 0xFF0E0E10.toInt(), elev = 0xFF202024.toInt(),
                    border = 0xFF34343C.toInt(), borderHi = 0xFF484852.toInt(),
                    fg = 0xFFF4F4F5.toInt(), fg2 = 0xFFB4B4BC.toInt(), muted = 0xFF8A8A94.toInt(),
                    accent = 0xFFF4F4F5.toInt(), accentFg = 0xFF0E0E10.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                )
                WidgetThemeVariant.AMOLED -> WidgetPalette(
                    bg1 = 0xFF0B0B0D.toInt(), bg2 = 0xFF000000.toInt(), elev = 0xFF151518.toInt(),
                    border = 0xFF222227.toInt(), borderHi = 0xFF34343C.toInt(),
                    fg = 0xFFF2F2F3.toInt(), fg2 = 0xFFA8A8B2.toInt(), muted = 0xFF84848D.toInt(),
                    accent = 0xFFFFFFFF.toInt(), accentFg = 0xFF000000.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = 0xFF84848D.toInt(), neutralBg = neutralBg,
                )
                WidgetThemeVariant.LIGHT -> WidgetPalette(
                    bg1 = 0xFFFFFFFF.toInt(), bg2 = 0xFFF2F2F5.toInt(), elev = 0xFFE7E7EC.toInt(),
                    border = 0xFFC9C9D2.toInt(), borderHi = 0xFFAFAFB9.toInt(),
                    fg = 0xFF121214.toInt(), fg2 = 0xFF4B4B54.toInt(), muted = 0xFF686872.toInt(),
                    accent = 0xFF121214.toInt(), accentFg = 0xFFFFFFFF.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                    isLight = true,
                )
            }

            ProfileStyle.WALLET -> when (theme) {
                WidgetThemeVariant.DARK -> WidgetPalette(
                    bg1 = 0xFF18181B.toInt(), bg2 = 0xFF111113.toInt(), elev = 0xFF1F1F22.toInt(),
                    border = 0xFF37373C.toInt(), borderHi = 0xFF4B4B52.toInt(),
                    fg = 0xFFF4F4F2.toInt(), fg2 = 0xFFB8B8B2.toInt(), muted = 0xFF8E8E88.toInt(),
                    accent = 0xFFF4F4F2.toInt(), accentFg = 0xFF111113.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                    botTint = 0x07FFFFFF,
                )
                WidgetThemeVariant.AMOLED -> WidgetPalette(
                    bg1 = 0xFF0B0B0D.toInt(), bg2 = 0xFF000000.toInt(), elev = 0xFF151518.toInt(),
                    border = 0xFF222227.toInt(), borderHi = 0xFF34343C.toInt(),
                    fg = 0xFFF2F2F3.toInt(), fg2 = 0xFFA8A8B2.toInt(), muted = 0xFF84848D.toInt(),
                    accent = 0xFFFFFFFF.toInt(), accentFg = 0xFF000000.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = 0xFF84848D.toInt(), neutralBg = neutralBg,
                    botTint = 0x07FFFFFF,
                )
                WidgetThemeVariant.LIGHT -> WidgetPalette(
                    bg1 = 0xFFFCFBF9.toInt(), bg2 = 0xFFF1EFE9.toInt(), elev = 0xFFE9E6DE.toInt(),
                    border = 0xFFC9C3B7.toInt(), borderHi = 0xFFB2AA9C.toInt(),
                    fg = 0xFF141413.toInt(), fg2 = 0xFF4D4B45.toInt(), muted = 0xFF6B6860.toInt(),
                    accent = 0xFF141413.toInt(), accentFg = 0xFFFCFBF9.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                    botTint = 0x07000000, isLight = true,
                )
            }

            ProfileStyle.HOLO -> when (theme) {
                WidgetThemeVariant.DARK -> WidgetPalette(
                    bg1 = 0xFF1A1E26.toInt(), bg2 = 0xFF0D1015.toInt(), elev = 0xFF232833.toInt(),
                    border = 0x57E2E8F0, borderHi = 0x80E2E8F0.toInt(),
                    fg = 0xFFF1F5F9.toInt(), fg2 = 0xFFB6C2D1.toInt(), muted = 0xFF8A96A8.toInt(),
                    accent = 0xFFF1F5F9.toInt(), accentFg = 0xFF0D1015.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                )
                WidgetThemeVariant.AMOLED -> WidgetPalette(
                    bg1 = 0xFF0C0F14.toInt(), bg2 = 0xFF000000.toInt(), elev = 0xFF151921.toInt(),
                    border = 0x38CBD5E1, borderHi = 0x60CBD5E1,
                    fg = 0xFFF1F5F9.toInt(), fg2 = 0xFFAAB6C4.toInt(), muted = 0xFF7D899B.toInt(),
                    accent = 0xFFF1F5F9.toInt(), accentFg = 0xFF000000.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                )
                WidgetThemeVariant.LIGHT -> WidgetPalette(
                    bg1 = 0xFFFFFFFF.toInt(), bg2 = 0xFFE7ECF2.toInt(), elev = 0xFFDCE3EC.toInt(),
                    border = 0x380F172A, borderHi = 0x5C0F172A,
                    fg = 0xFF0F172A.toInt(), fg2 = 0xFF475569.toInt(), muted = 0xFF64748B.toInt(),
                    accent = 0xFF0F172A.toInt(), accentFg = 0xFFFFFFFF.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                    isLight = true,
                )
            }

            ProfileStyle.POSTER -> when (theme) {
                WidgetThemeVariant.DARK -> WidgetPalette(
                    bg1 = 0xFF121212.toInt(), bg2 = 0xFF0A0A0A.toInt(), elev = 0xFF1D1D1D.toInt(),
                    border = 0xFFE6E6E0.toInt(), borderHi = 0xFFFFFFFF.toInt(),
                    fg = 0xFFF4F4EF.toInt(), fg2 = 0xFFD0D0C8.toInt(), muted = 0xFF9A9A92.toInt(),
                    accent = 0xFFF4F4EF.toInt(), accentFg = 0xFF0A0A0A.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                )
                WidgetThemeVariant.AMOLED -> WidgetPalette(
                    bg1 = 0xFF080808.toInt(), bg2 = 0xFF000000.toInt(), elev = 0xFF141414.toInt(),
                    border = 0xFFE6E6E0.toInt(), borderHi = 0xFFFFFFFF.toInt(),
                    fg = 0xFFF4F4EF.toInt(), fg2 = 0xFFD0D0C8.toInt(), muted = 0xFF96968E.toInt(),
                    accent = 0xFFF4F4EF.toInt(), accentFg = 0xFF000000.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                )
                WidgetThemeVariant.LIGHT -> WidgetPalette(
                    bg1 = 0xFFFAF9F5.toInt(), bg2 = 0xFFEFEDE6.toInt(), elev = 0xFFE4E1D8.toInt(),
                    border = 0xFF141414.toInt(), borderHi = 0xFF000000.toInt(),
                    fg = 0xFF141414.toInt(), fg2 = 0xFF3F3F3C.toInt(), muted = 0xFF666661.toInt(),
                    accent = 0xFF141414.toInt(), accentFg = 0xFFFAF9F5.toInt(),
                    track = track, safe = safe, safeBg = safeBg, warn = warn, warnBg = warnBg,
                    danger = danger, dangerBg = dangerBg, neutral = neutral, neutralBg = neutralBg,
                    isLight = true,
                )
            }
        }
    }
}
