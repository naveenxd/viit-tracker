package com.vignan.tracker

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader

/**
 * Renders crisp, launcher-safe card backdrop bitmaps for non-Classic widget looks.
 * Classic continues to use `@drawable/widget_card_bg` directly.
 */
internal object WidgetLookRenderer {

    fun renderBackdrop(look: ProfileStyle, widthDp: Int, heightDp: Int, density: Float): Bitmap {
        val rawW = (widthDp.coerceAtLeast(120) * density).toInt()
        val rawH = (heightDp.coerceAtLeast(80) * density).toInt()
        val scale = minOf(1f, 960f / maxOf(rawW, rawH).coerceAtLeast(1))
        val w = (rawW * scale).toInt().coerceAtLeast(120)
        val h = (rawH * scale).toInt().coerceAtLeast(80)
        val px = density * scale

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val inset = 2f * px
        val rect = RectF(inset, inset, w - inset, h - inset)

        when (look) {
            ProfileStyle.WALLET -> drawWalletTicket(canvas, rect, px)
            ProfileStyle.HOLO -> drawHoloCard(canvas, rect, px)
            ProfileStyle.COVER -> drawCoverCard(canvas, rect, px)
            ProfileStyle.LANYARD -> drawLanyardCard(canvas, rect, px)
            ProfileStyle.FLIP -> drawFlipCard(canvas, rect, px)
            ProfileStyle.POSTER -> drawPosterCard(canvas, rect, px)
            ProfileStyle.CLASSIC -> drawClassicCard(canvas, rect, px)
        }
        return bmp
    }

    private fun drawClassicCard(canvas: Canvas, rect: RectF, px: Float) {
        val r = 18f * px
        fillRoundedGradient(canvas, rect, r, 0xFF17181B.toInt(), 0xFF0A0A0B.toInt())
        strokeRounded(canvas, rect, r, 1f * px, 0xFF42464F.toInt())
    }

    private fun drawCoverCard(canvas: Canvas, rect: RectF, px: Float) {
        val r = 22f * px
        fillRoundedGradient(canvas, rect, r, 0xFF16171C.toInt(), 0xFF0A0A0D.toInt())
        val clipPath = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        val hatch = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF252830.toInt()
            strokeWidth = 1f * px
        }
        val step = 14f * px
        val span = rect.height()
        var x = rect.left - span
        while (x < rect.right + span) {
            canvas.drawLine(x, rect.bottom, x + span, rect.top, hatch)
            x += step
        }
        canvas.restore()
        strokeRounded(canvas, rect, r, 1f * px, 0xFF42464F.toInt())
    }

    fun renderWalletTearLine(widthDp: Int, density: Float): Bitmap {
        val w = ((widthDp - 4).coerceAtLeast(120) * density).toInt().coerceAtMost(960)
        val h = (18f * density).toInt().coerceAtLeast(16)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val nr = (h / 2f) - 1f * density
        val cy = h / 2f

        // Ticket strip body with inward semicircular C-cutouts on both edges.
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w.toFloat(), 0f)
            arcTo(RectF(w - nr, cy - nr, w + nr, cy + nr), -90f, -180f, false)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            arcTo(RectF(-nr, cy - nr, nr, cy + nr), 90f, -180f, false)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF141519.toInt() })

        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
            color = 0xFF42464F.toInt()
        }
        canvas.drawArc(RectF(w - nr, cy - nr, w + nr, cy + nr), -90f, -180f, false, edgePaint)
        canvas.drawArc(RectF(-nr, cy - nr, nr, cy + nr), 90f, -180f, false, edgePaint)

        val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E424C.toInt()
            strokeWidth = 1.2f * density
            pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
        }
        canvas.drawLine(nr + 6f * density, cy, w - nr - 6f * density, cy, dash)
        return bmp
    }

    private fun drawLanyardCard(canvas: Canvas, rect: RectF, px: Float) {
        val r = 24f * px
        fillRoundedGradient(canvas, rect, r, 0xFF16171C.toInt(), 0xFF0B0B0E.toInt())
        // Punched lanyard slot kept inside the top inset padding so it never touches text.
        val slotW = 34f * px
        val slotH = 3.5f * px
        val slotRect = RectF(
            rect.centerX() - slotW / 2f,
            rect.top + 3.5f * px,
            rect.centerX() + slotW / 2f,
            rect.top + 3.5f * px + slotH,
        )
        canvas.drawRoundRect(slotRect, slotH / 2f, slotH / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF050507.toInt() })
        strokeRounded(canvas, slotRect, slotH / 2f, 0.8f * px, 0xFF454954.toInt())
        strokeRounded(canvas, rect, r, 1f * px, 0xFF454954.toInt())
    }

    private fun drawFlipCard(canvas: Canvas, rect: RectF, px: Float) {
        val r = 16f * px
        fillRoundedGradient(canvas, rect, r, 0xFF16171C.toInt(), 0xFF0A0A0D.toInt())
        val clipPath = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        // Compact 5dp magnetic stripe + top-right flip-corner fold kept clear of header text.
        val stripe = Paint().apply { color = 0xFF060608.toInt() }
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + 5f * px, stripe)
        val stripeRule = Paint().apply {
            color = 0xFF2D3039.toInt()
            strokeWidth = 0.8f * px
        }
        canvas.drawLine(rect.left, rect.top + 5f * px, rect.right, rect.top + 5f * px, stripeRule)
        val fold = Path().apply {
            moveTo(rect.right - 14f * px, rect.top)
            lineTo(rect.right, rect.top)
            lineTo(rect.right, rect.top + 14f * px)
            close()
        }
        canvas.drawPath(fold, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF })
        canvas.restore()
        strokeRounded(canvas, rect, r, 1f * px, 0xFF454954.toInt())
    }

    private fun drawWalletTicket(canvas: Canvas, rect: RectF, px: Float) {
        val r = 20f * px
        fillRoundedGradient(canvas, rect, r, 0xFF17181C.toInt(), 0xFF0B0B0D.toInt())
        strokeRounded(canvas, rect, r, 1f * px, 0xFF42464F.toInt())
    }

    private fun drawHoloCard(canvas: Canvas, rect: RectF, px: Float) {
        val r = 20f * px
        fillRoundedGradient(canvas, rect, r, 0xFF171C26.toInt(), 0xFF0C0F14.toInt())
        val clipPath = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(0x165EEAD4, Color.TRANSPARENT, 0x14CBD2DC, Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(rect, sheen)
        canvas.restore()
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * px
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(0xFF4A5A6A.toInt(), 0xFF3E6B6B.toInt(), 0xFF2D3846.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, r, r, borderPaint)
    }

    private fun drawPosterCard(canvas: Canvas, rect: RectF, px: Float) {
        val r = 6f * px
        fillRoundedGradient(canvas, rect, r, 0xFF0E0E10.toInt(), 0xFF0A0A0B.toInt())
        val clipPath = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(rect.left, rect.top, rect.right, rect.top + 3.5f * px, Paint().apply { color = 0xFFEDEDED.toInt() })
        canvas.restore()
        strokeRounded(canvas, rect, r, 1.5f * px, 0xFFD4D4D8.toInt())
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
}
