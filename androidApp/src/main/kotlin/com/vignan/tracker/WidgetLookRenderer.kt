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
        val shortCard = safeHdp < 118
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
            DisplayState.SAFE -> "SSR"
            DisplayState.BORDER -> "SR"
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
        // Warm brownish radial glow from top-left (exact HTML finish)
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

        // Subtle vertical editorial ledger rules every 56dp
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

        // Top inset warm highlight line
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

        val padX = (if (compact) 14f else 17f) * u
        val padY = (if (layout == WidgetLayout.MINIMAL) 12f else 14f) * u
        val left = card.left + padX
        val right = card.right - padX

        // Top row: roll/label + transparent bordered pill + refresh icon
        val topCy = card.top + padY + 9f * u
        val headerLabel = if (layout == WidgetLayout.FULL && !compact) "${d.rollUpper} · ${d.firstNameUpper}" else "ATTENDANCE"
        drawText(canvas, headerLabel, left, topCy + 3f * u, f.monoBold, (if (compact) 8.5f else 9.5f) * u, p.fg2, letterSpacing = 0.08f)

        var rx = right
        if (layout != WidgetLayout.MINIMAL) {
            val icoR = 11f * u
            drawRefreshButton(canvas, rx - icoR, topCy, icoR, u, f.monoBold, p.borderHi, p.fg2)
            rx -= icoR * 2f + 6f * u
        }
        drawPill(canvas, rx, topCy, "● ${d.statusLabel}", f.monoBold, 8f * u, d.statusColor, Color.TRANSPARENT, p.borderHi, 99f * u, u, alignRight = true)

        // Hero percentage (serif) + ratio/skips on right
        val heroSize = (when {
            layout == WidgetLayout.MINIMAL -> 52f
            compact -> 48f
            else -> 56f
        }) * u
        val fracSize = heroSize * 0.45f
        val heroBaseline = when (layout) {
            WidgetLayout.MINIMAL -> card.centerY() + heroSize * 0.46f
            WidgetLayout.STANDARD -> card.top + padY + 23f * u + heroSize * 0.80f
            WidgetLayout.FULL -> card.top + padY + 20f * u + heroSize * 0.78f
        }
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.serif, heroSize, f.serif, fracSize, p.fg, d.statusColor)

        val ratioColor = if (d.hasSnapshot) p.fg else p.muted
        drawText(canvas, d.ratioSpaced, right, heroBaseline - 15f * u, f.monoBold, 11.5f * u, ratioColor, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 3f * u, f.mono, 8.5f * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (layout == WidgetLayout.MINIMAL) return

        // Thin 1.5dp hairline progress bar
        val barY = heroBaseline + 9f * u
        drawProgressBar(canvas, left, barY, right - left, 1.8f * u, 1.8f * u, p.border, d.statusColor, d.pctFloat)

        // Today chips
        val chipsY = barY + 8f * u
        drawChipRow(canvas, left, chipsY, right - left, d.chips, d.todayFallback, f.monoBold, 7.8f * u, 16.5f * u, 5f * u, u, poster = false, p = p)

        if (layout == WidgetLayout.FULL) {
            val footY = card.bottom - padY - 1.5f * u
            val footLeft = d.flashText ?: "Warm Ledger · ${d.subText}"
            drawText(canvas, footLeft, left, footY, f.mono, 8.2f * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted)
            if (d.timeTextLower.isNotEmpty()) {
                drawText(canvas, d.timeTextLower, right, footY, f.mono, 8.2f * u, p.muted, Paint.Align.RIGHT)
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

        val padX = (if (compact) 14f else 17f) * u
        val padY = (if (layout == WidgetLayout.MINIMAL) 12f else 13f) * u
        val left = card.left + padX
        val right = card.right - padX

        // Top row
        val topCy = card.top + padY + 9f * u
        val title = if (layout == WidgetLayout.FULL) d.identityUpper else "ATTENDANCE"
        drawText(canvas, title, left, topCy + 3f * u, f.monoBold, 8.5f * u, p.muted, letterSpacing = 0.12f)
        var rx = right
        if (layout != WidgetLayout.MINIMAL) {
            val icoR = 10.5f * u
            drawRefreshButton(canvas, rx - icoR, topCy, icoR, u, f.mono, p.border, p.fg2)
            rx -= icoR * 2f + 6f * u
        }
        drawPill(canvas, rx, topCy, "● ${d.statusLabel}", f.monoBold, 8f * u, d.statusColor, d.statusBg, d.statusBorder, 99f * u, u, alignRight = true)

        // Hero
        val heroSize = (if (compact) 40f else 46f) * u
        val fracSize = heroSize * 0.44f
        val heroBaseline = when (layout) {
            WidgetLayout.MINIMAL -> card.centerY() + heroSize * 0.44f
            else -> card.top + padY + 20f * u + heroSize * 0.78f
        }
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.spaceBold, heroSize, f.spaceBold, fracSize, p.fg, d.statusColor, letterSpacing = -0.04f)
        drawText(canvas, d.ratio, right, heroBaseline - 14f * u, f.monoBold, 11f * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.subText, right, heroBaseline - 2.5f * u, f.mono, 8.3f * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (layout == WidgetLayout.MINIMAL) return

        // Progress bar
        val barY = heroBaseline + 8f * u
        drawProgressBar(canvas, left, barY, right - left, 4.5f * u, 99f * u, p.track, d.statusColor, d.pctFloat)

        if (layout == WidgetLayout.FULL) {
            // Floating elevated buffer strip with safe skips + up to 2 chips
            val stripTop = barY + 9f * u
            val stripBot = (card.bottom - padY + 1f * u).coerceAtLeast(stripTop + 31f * u)
            val strip = RectF(left, stripTop, right, stripBot)
            fillRounded(canvas, strip, 13f * u, p.elev)
            strokeRounded(canvas, strip, 13f * u, 1f * u, p.border)

            val stripLabel = when (d.state) {
                DisplayState.DANGER -> "TO RECOVER"
                DisplayState.SYNCING -> "STATUS"
                else -> "SAFE BUFFER"
            }
            drawText(canvas, stripLabel, strip.left + 11f * u, strip.centerY() - 3f * u, f.monoBold, 7.0f * u, p.muted, letterSpacing = 0.10f)
            drawText(canvas, d.flashText ?: d.skipsShort, strip.left + 11f * u, strip.centerY() + 9.5f * u, f.spaceBold, 12f * u, d.flashColor.takeIf { d.flashText != null } ?: d.statusColor)

            // Right-aligned compact chips (max 2)
            val chipSubset = d.chips.take(if (compact) 1 else 2)
            if (chipSubset.isNotEmpty()) {
                drawChipsRightAligned(canvas, strip.right - 9f * u, strip.centerY(), chipSubset, f.monoBold, 7.4f * u, 16f * u, 4f * u, u, p)
            }
        } else {
            drawChipRow(canvas, left, barY + 11f * u, right - left, d.chips, d.todayFallback, f.monoBold, 7.8f * u, 16.5f * u, 5f * u, u, poster = false, p = p)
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

        val bandH = 30f * u
        canvas.save()
        canvas.clipPath(clip)
        // Inverted top header band
        canvas.drawRect(card.left, card.top, card.right, card.top + bandH, Paint().apply { color = p.accent })
        // Punched lanyard slot centered inside top of band
        val slotW = 34f * u
        val slotH = 4f * u
        val slot = RectF(card.centerX() - slotW / 2f, card.top + 5f * u, card.centerX() + slotW / 2f, card.top + 5f * u + slotH)
        canvas.drawRoundRect(slot, slotH / 2f, slotH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(p.accentFg, 0.28f) })
        canvas.restore()
        strokeRounded(canvas, card, r, 1f * u, p.border)

        val padX = (if (compact) 14f else 16f) * u
        val left = card.left + padX
        val right = card.right - padX

        // Band text
        val bandTextY = card.top + bandH - 8f * u
        val bandTitle = if (compact) d.firstNameUpper else "${d.firstNameUpper} · ${d.rollUpper}"
        drawText(canvas, bandTitle, left, bandTextY, f.monoBold, 8.6f * u, p.accentFg, letterSpacing = 0.08f)
        drawText(canvas, d.statusLabel, right, bandTextY, f.monoBold, 8.2f * u, withAlpha(p.accentFg, 0.78f), Paint.Align.RIGHT, letterSpacing = 0.08f)

        // Body
        val bodyTop = card.top + bandH + 10f * u
        val heroSize = (if (compact) 42f else 48f) * u
        val fracSize = heroSize * 0.44f
        val heroBaseline = when (layout) {
            WidgetLayout.MINIMAL -> (card.top + bandH + card.bottom) / 2f + heroSize * 0.36f
            else -> bodyTop + heroSize * 0.78f
        }
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.archivoBlack, heroSize, f.archivoBlack, fracSize, p.fg, d.statusColor, letterSpacing = -0.03f)
        drawText(canvas, d.ratioSpaced, right, heroBaseline - 14f * u, f.monoBold, 11.5f * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 2f * u, f.monoBold, 9f * u, d.flashColor.takeIf { d.flashText != null } ?: d.statusColor, Paint.Align.RIGHT)

        if (layout == WidgetLayout.MINIMAL) return

        // Square-ish 6dp monochrome bar
        val barY = heroBaseline + 10f * u
        drawProgressBar(canvas, left, barY, right - left, 5.5f * u, 3.5f * u, p.track, p.fg, d.pctFloat)

        // Chips + timestamp footer
        val rowY = (card.bottom - 12f * u - 16.5f * u).coerceAtLeast(barY + 11f * u)
        val availW = if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) right - left - 38f * u else right - left
        drawChipRow(canvas, left, rowY, availW, d.chips, d.todayFallback, f.monoBold, 7.8f * u, 16.5f * u, 5f * u, u, poster = false, p = p)
        if (layout == WidgetLayout.FULL && d.timeText.isNotEmpty()) {
            drawText(canvas, d.timeText, right, rowY + 11.5f * u, f.mono, 8.5f * u, p.muted, Paint.Align.RIGHT)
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
        // Subtle 20dp grid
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
        // Dark magnetic stripe across top
        val stripeH = 5f * u
        canvas.drawRect(card.left, card.top, card.right, card.top + stripeH, Paint().apply {
            color = if (p.isLight) 0x24121216 else 0xFF050506.toInt()
        })
        canvas.drawLine(card.left, card.top + stripeH, card.right, card.top + stripeH, Paint().apply {
            color = p.border
            strokeWidth = 1f * u
        })
        // Dog-ear triangle corner fold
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

        val padX = (if (compact) 14f else 16f) * u
        val left = card.left + padX
        val right = card.right - padX

        val topY = card.top + 20f * u
        drawText(canvas, "01/ ATTENDANCE", left, topY, f.monoBold, 8.2f * u, p.muted, letterSpacing = 0.11f)
        drawText(canvas, "↻ TAP", right - 12f * u, topY, f.monoBold, 8f * u, p.fg2, Paint.Align.RIGHT)

        val heroSize = (if (compact) 40f else 46f) * u
        val fracSize = heroSize * 0.45f
        val heroBaseline = when (layout) {
            WidgetLayout.MINIMAL -> card.centerY() + heroSize * 0.46f
            else -> topY + heroSize * 0.90f + 8f * u
        }
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.monoBold, heroSize, f.monoBold, fracSize, p.fg, d.statusColor, letterSpacing = -0.04f)
        // Right side: square pill + skips line
        drawPill(canvas, right, heroBaseline - 22f * u, d.statusLabel, f.monoBold, 8f * u, d.statusColor, d.statusBg, d.statusBorder, 5f * u, u, alignRight = true)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 3f * u, f.mono, 8.5f * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (layout == WidgetLayout.MINIMAL) return

        val barY = heroBaseline + 10f * u
        drawProgressBar(canvas, left, barY, right - left, 4.5f * u, 99f * u, p.track, d.statusColor, d.pctFloat)

        if (layout == WidgetLayout.FULL) {
            val rowY = (card.bottom - 12f * u - 16.5f * u).coerceAtLeast(barY + 11f * u)
            drawChipRow(canvas, left, rowY, right - left, d.chips, d.todayFallback, f.monoBold, 7.8f * u, 16.5f * u, 5f * u, u, poster = false, p = p)
        } else {
            val metaY = (card.bottom - 12f * u).coerceAtLeast(barY + 18f * u)
            drawText(canvas, "ATT / HELD", left, metaY, f.monoBold, 7.5f * u, p.muted, letterSpacing = 0.10f)
            drawText(canvas, d.ratioSpaced, right, metaY, f.monoBold, 10f * u, p.fg2, Paint.Align.RIGHT)
        }
    }

    // =========================================================================
    // 5. WALLET PASS — Boarding Ticket (true transparent C-cutouts + barcode)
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
        val padX = (if (compact) 14f else 16f) * u
        val left = card.left + padX
        val right = card.right - padX

        val isMin = layout == WidgetLayout.MINIMAL
        val notchR = 8.5f * u
        val perfY = when (layout) {
            WidgetLayout.FULL -> card.top + card.height() * 0.56f
            WidgetLayout.STANDARD -> card.top + card.height() * 0.62f
            WidgetLayout.MINIMAL -> card.bottom // no perforation on minimal
        }

        val ticketPath = if (isMin) {
            roundedPath(card, r)
        } else {
            walletTicketPath(card, r, perfY, notchR)
        }

        // Fill card body
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, card.top, 0f, card.bottom, p.bg1, p.bg2, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(ticketPath, bgPaint)

        // Subtle tinted lower stub + dashed perforation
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

        // Outer contoured border (follows rounded corners AND C-cutouts!)
        canvas.drawPath(
            ticketPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1f * u
                color = p.border
            },
        )

        // Top stub content
        val topLabelY = card.top + (if (isMin) 20f else 18f) * u
        drawText(canvas, "BOARDING PASS · VIIT", left, topLabelY, f.monoBold, 7.8f * u, p.muted, letterSpacing = 0.11f)
        drawText(canvas, d.skipPrefix, right, topLabelY, f.monoBold, 7.8f * u, p.muted, Paint.Align.RIGHT, letterSpacing = 0.11f)

        val heroSize = (when {
            isMin -> 46f
            compact -> 38f
            else -> 42f
        }) * u
        val fracSize = heroSize * 0.44f
        val heroBaseline = if (isMin) card.centerY() + heroSize * 0.45f else topLabelY + heroSize * 0.86f + 3f * u
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.archivoBlack, heroSize, f.archivoBlack, fracSize, p.fg, d.statusColor)

        val skipSize = (if (isMin) 34f else 29f) * u
        drawText(canvas, d.skipNum, right, heroBaseline - 7f * u, f.archivoBlack, skipSize, d.statusColor, Paint.Align.RIGHT)
        drawText(canvas, "PERIODS", right, heroBaseline + 1.5f * u, f.monoBold, 7.0f * u, p.muted, Paint.Align.RIGHT, letterSpacing = 0.10f)

        if (isMin) return

        // Progress rail inside top stub
        val barY = (perfY - 12f * u).coerceAtLeast(heroBaseline + 6f * u)
        drawProgressBar(canvas, left, barY, right - left, 4f * u, 2.5f * u, p.track, d.statusColor, d.pctFloat)

        // Bottom stub: 3 columns (PRESENT, STATUS, PASS ID)
        val colLabelY = perfY + 15f * u
        val colValY = colLabelY + 12f * u
        drawText(canvas, "PRESENT", left, colLabelY, f.monoBold, 7.0f * u, p.muted, letterSpacing = 0.10f)
        drawText(canvas, d.ratio, left, colValY, f.monoBold, 10.5f * u, p.fg)

        val midX = card.centerX()
        drawText(canvas, "STATUS", midX, colLabelY, f.monoBold, 7.0f * u, p.muted, Paint.Align.CENTER, letterSpacing = 0.10f)
        drawText(canvas, d.flashText?.uppercase(Locale.US) ?: d.statusLabel, midX, colValY, f.monoBold, 10.2f * u, d.flashColor.takeIf { d.flashText != null } ?: d.statusColor, Paint.Align.CENTER)

        drawText(canvas, "PASS ID", right, colLabelY, f.monoBold, 7.0f * u, p.muted, Paint.Align.RIGHT, letterSpacing = 0.10f)
        drawText(canvas, d.passId, right, colValY, f.monoBold, 10.5f * u, p.fg, Paint.Align.RIGHT)

        if (layout == WidgetLayout.FULL) {
            // Repeating barcode bars
            val bcTop = colValY + 7f * u
            val bcBot = (card.bottom - 10f * u).coerceAtLeast(bcTop + 10f * u)
            drawBarcode(canvas, left, bcTop, right - left, bcBot - bcTop, u, withAlpha(p.fg, 0.80f))
        }
    }

    private fun walletTicketPath(rect: RectF, r: Float, perfY: Float, notchR: Float): Path {
        return Path().apply {
            // Top-left corner → top edge → top-right corner
            moveTo(rect.left + r, rect.top)
            lineTo(rect.right - r, rect.top)
            arcTo(RectF(rect.right - 2 * r, rect.top, rect.right, rect.top + 2 * r), -90f, 90f, false)
            // Right edge down to notch, inward semicircular arc
            lineTo(rect.right, perfY - notchR)
            arcTo(RectF(rect.right - notchR, perfY - notchR, rect.right + notchR, perfY + notchR), -90f, -180f, false)
            // Lower right edge → bottom-right corner
            lineTo(rect.right, rect.bottom - r)
            arcTo(RectF(rect.right - 2 * r, rect.bottom - 2 * r, rect.right, rect.bottom), 0f, 90f, false)
            // Bottom edge → bottom-left corner
            lineTo(rect.left + r, rect.bottom)
            arcTo(RectF(rect.left, rect.bottom - 2 * r, rect.left + 2 * r, rect.bottom), 90f, 90f, false)
            // Left edge up to notch, inward semicircular arc
            lineTo(rect.left, perfY + notchR)
            arcTo(RectF(rect.left - notchR, perfY - notchR, rect.left + notchR, perfY + notchR), 90f, -180f, false)
            // Upper left edge → top-left corner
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
            val drawBar = (i % 2 == 0)
            if (drawBar) {
                canvas.drawRect(cx, y, minOf(cx + barW, x + w), y + h, paint)
            }
            cx += barW
            i++
        }
    }

    // =========================================================================
    // 6. HOLO CARD — Brushed Titanium Foil (gradient rim + soft glare + SSR)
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
        // Diagonal silver titanium sheen + radial glare hotspot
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

        // Brushed titanium gradient border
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

        val padX = (if (compact) 14f else 17f) * u
        val padY = (if (layout == WidgetLayout.MINIMAL) 12f else 14f) * u
        val left = card.left + padX
        val right = card.right - padX

        val topCy = card.top + padY + 8f * u
        drawText(canvas, "TITANIUM · ${d.rarity}", left, topCy + 3f * u, f.monoBold, 8.2f * u, p.muted, letterSpacing = 0.12f)
        drawPill(canvas, right, topCy, "● ${d.rarity} · ${d.statusLabel}", f.monoBold, 7.8f * u, d.statusColor, d.statusBg, d.statusBorder, 99f * u, u, alignRight = true)

        val heroSize = (if (compact) 44f else 52f) * u
        val fracSize = heroSize * 0.42f
        val heroBaseline = when (layout) {
            WidgetLayout.MINIMAL -> card.centerY() + heroSize * 0.44f
            else -> card.top + padY + 20f * u + heroSize * 0.80f
        }
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.spaceBold, heroSize, f.spaceBold, fracSize, p.fg, d.statusColor, letterSpacing = -0.04f)
        drawText(canvas, d.ratioSpaced, right, heroBaseline - 14f * u, f.monoBold, 11.5f * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        drawText(canvas, d.flashText ?: d.skipsShort, right, heroBaseline - 2.5f * u, f.mono, 8.5f * u, d.flashColor.takeIf { d.flashText != null } ?: p.muted, Paint.Align.RIGHT)

        if (layout == WidgetLayout.MINIMAL) return

        // Metallic progress bar
        val barY = heroBaseline + 10f * u
        val barRect = RectF(left, barY, right, barY + 5f * u)
        fillRounded(canvas, barRect, 99f * u, p.track)
        if (d.pctFloat > 0f) {
            val fillRect = RectF(left, barY, left + (right - left) * d.pctFloat, barY + 5f * u)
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

        if (layout == WidgetLayout.FULL) {
            val rowY = (card.bottom - padY - 16.5f * u).coerceAtLeast(barY + 11f * u)
            drawChipRow(canvas, left, rowY, right - left, d.chips, d.todayFallback, f.monoBold, 7.8f * u, 16.5f * u, 5f * u, u, poster = false, p = p)
        } else {
            val metaY = (card.bottom - padY + 1f * u).coerceAtLeast(barY + 17f * u)
            drawText(canvas, d.subText.uppercase(Locale.US), left, metaY, f.monoBold, 7.6f * u, p.muted, letterSpacing = 0.10f)
            if (d.timeText.isNotEmpty()) {
                drawText(canvas, d.timeText, right, metaY, f.mono, 8.2f * u, p.muted, Paint.Align.RIGHT)
            }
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

        val padX = (if (compact) 13f else 15f) * u
        val padY = (if (layout == WidgetLayout.MINIMAL) 11f else 12f) * u
        val left = card.left + padX
        val right = card.right - padX

        // Top row: inverted stamp + bold status word
        val topCy = card.top + padY + 7.5f * u
        drawStamp(canvas, left, topCy, "01 / LIVE", f.monoBold, 7.8f * u, p.accent, p.accentFg, u, alignRight = false)
        drawText(canvas, d.statusLabel, right, topCy + 3f * u, f.monoBold, 8.8f * u, d.statusColor, Paint.Align.RIGHT, letterSpacing = 0.08f)

        // Hero: huge condensed Anton number + ratio + inverted skip stamp
        val heroSize = (if (compact) 56f else 66f) * u
        val fracSize = heroSize * 0.44f
        val heroBaseline = when (layout) {
            WidgetLayout.MINIMAL -> card.centerY() + heroSize * 0.46f
            else -> card.top + padY + 17f * u + heroSize * 0.84f
        }
        drawHeroPct(canvas, d.pctInt, d.pctFrac, left, heroBaseline, f.anton, heroSize, f.anton, fracSize, p.fg, p.fg)

        drawText(canvas, d.ratio, right, heroBaseline - 22f * u, f.monoBold, 11f * u, if (d.hasSnapshot) p.fg else p.muted, Paint.Align.RIGHT)
        val stampLabel = d.flashText?.uppercase(Locale.US) ?: "${d.skipPrefix} ${d.skipNum}"
        drawStamp(canvas, right, heroBaseline - 8f * u, stampLabel, f.monoBold, 7.8f * u, p.accent, p.accentFg, u, alignRight = true)

        if (layout == WidgetLayout.MINIMAL) return

        // Sharp horizontal divider rule
        val divY = (card.bottom - padY - 24f * u).coerceAtLeast(heroBaseline + 8f * u)
        canvas.drawLine(left, divY, right, divY, Paint().apply {
            color = p.border
            strokeWidth = 1.5f * u
        })

        if (layout == WidgetLayout.FULL) {
            val rowY = divY + 8f * u
            val availW = if (d.timeText.isNotEmpty()) right - left - 36f * u else right - left
            drawChipRow(canvas, left, rowY, availW, d.chips, d.todayFallback, f.monoBold, 7.8f * u, 16.5f * u, 5f * u, u, poster = true, p = p)
            if (d.timeText.isNotEmpty()) {
                drawText(canvas, d.timeText, right, rowY + 11.5f * u, f.monoBold, 8.2f * u, p.muted, Paint.Align.RIGHT)
            }
        } else {
            val barY = divY + 10f * u
            val barRect = RectF(left, barY, right, barY + 6f * u)
            fillRounded(canvas, barRect, 1f * u, p.track)
            strokeRounded(canvas, barRect, 1f * u, 1f * u, p.border)
            if (d.pctFloat > 0f) {
                canvas.drawRect(left, barY, left + (right - left) * d.pctFloat, barY + 6f * u, Paint().apply { color = p.fg })
            }
        }
    }

    // =========================================================================
    // Drawing Helpers
    // =========================================================================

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
