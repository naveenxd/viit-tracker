package com.vignan.tracker

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Everything below the hero: page backdrop, section tabs and section cards,
// each drawn in the language of the selected [ProfileStyle].

internal val LocalProfileStyle = staticCompositionLocalOf { ProfileStyle.CLASSIC }

private val Teal = Color(0xFF5EEAD4)
private val Silver = Color(0xFFCBD2DC)

/** Full-page texture behind the profile. Drawn only, never intercepts touches. */
@Composable
internal fun Modifier.profileBackdrop(style: ProfileStyle): Modifier {
    val line = TrackerColors.HairlineBorder
    val ink = TrackerColors.PrimaryWhite
    val good = TrackerColors.SafeEmerald
    // Read inside the draw lambda only, so the drift never recomposes the page.
    val drift: State<Float> = if (style == ProfileStyle.AURORA && AppSettings.motionEnabled) {
        rememberInfiniteTransition(label = "pageAurora").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
            label = "pageAuroraDrift"
        )
    } else remember { mutableStateOf(0.5f) }

    // drawBehind is unclipped, so rings and rotated bands would spill past the page.
    val page = clipToBounds()
    return when (style) {
        ProfileStyle.CLASSIC -> this
        ProfileStyle.COVER -> page.diagonalHatch(line, 18.dp)
        // Woven weave, like the strap the card hangs from.
        ProfileStyle.LANYARD -> page.diagonalHatch(line.copy(alpha = 0.5f), 7.dp)
        ProfileStyle.FLIP -> page.drawBehind {
            val center = Offset(size.width, 0f)
            var r = 40.dp.toPx()
            while (r < size.height) {
                drawCircle(line, r, center, style = Stroke(2f))
                r += 28.dp.toPx()
            }
        }
        ProfileStyle.WALLET -> page.drawBehind {
            val step = 18.dp.toPx()
            val dot = 1.2.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawCircle(ink.copy(alpha = 0.09f), dot, Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        ProfileStyle.HOLO -> page.drawBehind {
            drawRect(
                Brush.linearGradient(
                    listOf(Teal.copy(alpha = 0.09f), Color.Transparent, Silver.copy(alpha = 0.07f), Color.Transparent, Teal.copy(alpha = 0.07f)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
            val center = Offset(size.width * 0.5f, size.height * 0.28f)
            var r = 30.dp.toPx()
            while (r < size.height * 0.8f) {
                drawCircle(Silver.copy(alpha = 0.08f), r, center, style = Stroke(1.5f))
                r += 20.dp.toPx()
            }
        }
        ProfileStyle.POSTER -> page.drawBehind {
            rotate(-8f) {
                listOf(0.30f to 70.dp, 0.72f to 36.dp).forEach { (at, height) ->
                    drawRect(
                        ink.copy(alpha = 0.04f),
                        Offset(-size.width, size.height * at),
                        Size(size.width * 3, height.toPx())
                    )
                }
            }
        }
        ProfileStyle.AURORA -> page.drawBehind {
            val v = drift.value
            fun glow(color: Color, x: Float, y: Float, radius: Float) {
                val center = Offset(size.width * x, size.height * y)
                drawCircle(
                    Brush.radialGradient(listOf(color, Color.Transparent), center, radius),
                    radius, center
                )
            }
            glow(good.copy(alpha = 0.20f), 0.15f + 0.35f * v, 0.12f, size.width * 0.9f)
            glow(ink.copy(alpha = 0.09f), 0.95f - 0.35f * v, 0.45f, size.width * 0.8f)
            glow(good.copy(alpha = 0.12f), 0.30f + 0.40f * v, 0.82f, size.width * 0.9f)
        }
    }
}

/**
 * A section of the profile page. [title] is null for cards that bring their own
 * heading (fee balance, account actions).
 */
@Composable
internal fun ProfileCard(
    title: String?,
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val style = LocalProfileStyle.current
    val base = modifier.fillMaxWidth()
    fun surface(radius: Dp, color: Color, border: Color): Modifier {
        val shape = RoundedCornerShape(radius)
        return base.clip(shape).background(color).border(1.dp, border, shape)
    }

    val frame = when (style) {
        ProfileStyle.CLASSIC -> surface(12.dp, TrackerColors.SurfaceDark, TrackerColors.HairlineBorder)
        ProfileStyle.COVER -> surface(22.dp, TrackerColors.SurfaceCard, TrackerColors.HairlineBorderLight)
        ProfileStyle.LANYARD -> base.idCardFace(RoundedCornerShape(26.dp))
        ProfileStyle.FLIP -> base.idCardFace(RoundedCornerShape(18.dp))
        ProfileStyle.WALLET -> base.idCardFace(RoundedCornerShape(24.dp))
        ProfileStyle.HOLO -> {
            val shape = RoundedCornerShape(20.dp)
            base.clip(shape).background(TrackerColors.SurfaceDark).border(
                1.5.dp,
                Brush.linearGradient(
                    listOf(Silver.copy(alpha = 0.6f), Color.Transparent, Teal.copy(alpha = 0.6f), Color.Transparent, Silver.copy(alpha = 0.4f))
                ),
                shape
            )
        }
        // No box at all: a heavy rule and the type do the work.
        ProfileStyle.POSTER -> base.drawBehind {
            drawRect(TrackerColors.PrimaryWhite, size = Size(size.width, 3.dp.toPx()))
        }
        ProfileStyle.AURORA -> surface(
            24.dp,
            TrackerColors.PrimaryWhite.copy(alpha = 0.06f),
            TrackerColors.PrimaryWhite.copy(alpha = 0.12f)
        )
    }
    val side = if (style == ProfileStyle.POSTER) 0.dp else padding

    Column(frame) {
        if (title != null) CardHeading(style, title)
        Column(
            modifier = Modifier.padding(
                start = side,
                end = side,
                top = if (title != null) 10.dp else if (style == ProfileStyle.LANYARD) padding + 10.dp else padding,
                bottom = padding
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun CardHeading(style: ProfileStyle, title: String) {
    @Composable
    fun heading(
        modifier: Modifier = Modifier,
        size: Float = 11f,
        spacing: Float = 0.6f,
        color: Color = TrackerColors.TextSecondary,
        font: FontFamily = FontFamily.SansSerif,
        weight: FontWeight = FontWeight.Bold,
        align: TextAlign = TextAlign.Start
    ) = Text(
        title, modifier = modifier, color = color, fontSize = size.sp, letterSpacing = spacing.sp,
        fontFamily = font, fontWeight = weight, textAlign = align, lineHeight = (size * 1.15f).sp
    )

    @Composable
    fun rule(modifier: Modifier = Modifier) =
        Box(modifier.fillMaxWidth().height(1.dp).background(TrackerColors.HairlineBorder))

    when (style) {
        ProfileStyle.CLASSIC -> Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            heading()
            rule()
        }

        // The cover banner in miniature.
        ProfileStyle.COVER -> Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(TrackerColors.SurfaceElevated, TrackerColors.SurfaceCard)))
                .diagonalHatch(TrackerColors.HairlineBorderLight)
                .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 10.dp)
        ) {
            heading(size = 18f, spacing = 0f, color = TrackerColors.TextPrimary, weight = FontWeight.Black)
        }

        // Punched slot for the strap.
        ProfileStyle.LANYARD -> Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier
                    .size(width = 58.dp, height = 9.dp)
                    .clip(CircleShape)
                    .background(TrackerColors.PureBlack)
                    .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape)
            )
            heading(Modifier.fillMaxWidth(), size = 10f, spacing = 2f, font = FontFamily.Monospace)
            rule()
        }

        // The magnetic stripe from the back of the flip card.
        ProfileStyle.FLIP -> Column(Modifier.padding(top = 16.dp)) {
            Box(Modifier.fillMaxWidth().background(TrackerColors.PureBlack).padding(horizontal = 16.dp, vertical = 9.dp)) {
                heading(size = 10f, spacing = 2f, color = TrackerColors.TextPrimary, font = FontFamily.Monospace)
            }
        }

        // Ticket stub: heading, then a tear line notched into both edges.
        ProfileStyle.WALLET -> Column {
            heading(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                size = 10f, spacing = 2f, color = TrackerColors.TextMuted, font = FontFamily.Monospace
            )
            val page = TrackerColors.PureBlack
            val dash = TrackerColors.HairlineBorderLight
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                val y = size.height / 2
                drawLine(
                    dash, Offset(14.dp.toPx(), y), Offset(size.width - 14.dp.toPx(), y),
                    strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                )
                listOf(0f, size.width).forEach { x ->
                    drawCircle(page, 9.dp.toPx(), Offset(x, y))
                    drawCircle(dash, 9.dp.toPx(), Offset(x, y), style = Stroke(1.5f))
                }
            }
        }

        ProfileStyle.HOLO -> Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            heading(size = 10f, spacing = 3f, color = TrackerColors.TextMuted, font = FontFamily.Monospace)
            Box(
                Modifier.fillMaxWidth().height(1.dp)
                    .background(Brush.horizontalGradient(listOf(Teal.copy(alpha = 0.7f), Silver.copy(alpha = 0.4f), Color.Transparent)))
            )
        }

        ProfileStyle.POSTER -> heading(
            Modifier.padding(top = 14.dp),
            size = 28f, spacing = -1f, color = TrackerColors.TextPrimary, weight = FontWeight.Black
        )

        ProfileStyle.AURORA -> heading(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp),
            size = 12f, spacing = 1.5f, color = TrackerColors.TextPrimary, align = TextAlign.Center
        )
    }
}

/** The ABOUT / RECORDS switch. */
@Composable
internal fun ProfileTabs(active: ProfileSection, onSelect: (ProfileSection) -> Unit) {
    val style = LocalProfileStyle.current
    // Styles without a track put the selection straight on the page.
    val underline = style == ProfileStyle.COVER || style == ProfileStyle.POSTER
    val round = style == ProfileStyle.LANYARD || style == ProfileStyle.AURORA || style == ProfileStyle.HOLO
    val inverted = style == ProfileStyle.WALLET || style == ProfileStyle.LANYARD
    val outer = if (round) CircleShape else RoundedCornerShape(if (style == ProfileStyle.WALLET) 14.dp else 8.dp)
    val inner = if (round) CircleShape else RoundedCornerShape(if (style == ProfileStyle.WALLET) 11.dp else 6.dp)

    val track = when {
        underline || style == ProfileStyle.FLIP -> Modifier
        style == ProfileStyle.AURORA -> Modifier
            .clip(outer)
            .background(TrackerColors.PrimaryWhite.copy(alpha = 0.06f))
            .border(1.dp, TrackerColors.PrimaryWhite.copy(alpha = 0.12f), outer)
            .padding(3.dp)
        else -> Modifier
            .clip(outer)
            .background(TrackerColors.SurfaceDark)
            .border(1.dp, TrackerColors.HairlineBorder, outer)
            .padding(3.dp)
    }

    Row(
        modifier = Modifier.fillMaxWidth().then(track),
        horizontalArrangement = Arrangement.spacedBy(if (style == ProfileStyle.FLIP) 8.dp else 4.dp)
    ) {
        ProfileSection.entries.forEach { section ->
            val on = section == active
            val ink = TrackerColors.PrimaryWhite
            val cell = when {
                underline -> Modifier.drawBehind {
                    val h = (if (on) 3.dp else 1.dp).toPx()
                    drawRect(
                        if (on) ink else TrackerColors.HairlineBorderLight,
                        Offset(0f, size.height - h), Size(size.width, h)
                    )
                }
                style == ProfileStyle.FLIP -> Modifier
                    .clip(inner)
                    .background(TrackerColors.SurfaceDark)
                    .border(1.dp, if (on) ink else TrackerColors.HairlineBorder, inner)
                !on -> Modifier.clip(inner)
                inverted -> Modifier.clip(inner).background(ink)
                style == ProfileStyle.HOLO -> Modifier.clip(inner)
                    .background(TrackerColors.SurfaceElevated)
                    .border(1.dp, Brush.horizontalGradient(listOf(Teal, Silver)), inner)
                else -> Modifier.clip(inner)
                    .background(TrackerColors.SurfaceElevated)
                    .border(1.dp, TrackerColors.HairlineBorderLight, inner)
            }
            Box(
                modifier = Modifier.weight(1f).then(cell).pressClickable { onSelect(section) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = section.label,
                    color = when {
                        on && inverted -> TrackerColors.PureBlack
                        on -> ink
                        else -> TrackerColors.TextMuted
                    },
                    fontSize = when (style) {
                        ProfileStyle.POSTER -> 18.sp
                        ProfileStyle.COVER -> 14.sp
                        else -> 11.sp
                    },
                    fontWeight = if (underline) FontWeight.Black else FontWeight.Bold,
                    fontFamily = if (style == ProfileStyle.WALLET || style == ProfileStyle.FLIP) {
                        FontFamily.Monospace
                    } else FontFamily.SansSerif,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}
