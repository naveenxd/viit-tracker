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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/** Full-page texture behind the profile. Delegates to the app-wide backdrop. */
@Composable
internal fun Modifier.profileBackdrop(style: ProfileStyle): Modifier = appBackdrop(style)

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
    var tearCenterY by remember { mutableStateOf(-1f) }
    val ticketShape = remember {
        TicketCardShape(cornerRadius = 22.dp, notchRadius = 9.dp, notchY = { tearCenterY })
    }

    val frame = when {
        // No box at all: a heavy rule and the type do the work.
        style == ProfileStyle.POSTER -> base.drawBehind {
            drawRect(TrackerColors.PrimaryWhite, size = Size(size.width, 3.dp.toPx()))
        }
        style == ProfileStyle.WALLET && title != null -> base
            .clip(ticketShape)
            .background(TrackerColors.SurfaceDark)
            .border(1.dp, TrackerColors.HairlineBorderLight, ticketShape)
        else -> base.lookCard(tier = LookSurfaceTier.STANDARD, look = style)
    }
    val side = if (style == ProfileStyle.POSTER) 0.dp else padding

    Column(frame) {
        if (title != null) CardHeading(style, title, onWalletTearCenterY = { tearCenterY = it })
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
private fun CardHeading(
    style: ProfileStyle,
    title: String,
    onWalletTearCenterY: (Float) -> Unit = {},
) {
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

        // Ticket stub: heading, then a tear line aligned with TicketCardShape's C-cutouts.
        ProfileStyle.WALLET -> Column {
            heading(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                size = 10f, spacing = 2f, color = TrackerColors.TextMuted, font = FontFamily.Monospace
            )
            TicketTearLine(onCenterY = onWalletTearCenterY)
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
    }
}

/** The ABOUT / RECORDS switch. */
@Composable
internal fun ProfileTabs(active: ProfileSection, onSelect: (ProfileSection) -> Unit) {
    val style = LocalProfileStyle.current
    // Styles without a track put the selection straight on the page.
    val underline = style == ProfileStyle.COVER || style == ProfileStyle.POSTER
    val round = style == ProfileStyle.LANYARD || style == ProfileStyle.HOLO
    val inverted = style == ProfileStyle.WALLET || style == ProfileStyle.LANYARD
    val outer = if (round) CircleShape else RoundedCornerShape(if (style == ProfileStyle.WALLET) 14.dp else 8.dp)
    val inner = if (round) CircleShape else RoundedCornerShape(if (style == ProfileStyle.WALLET) 11.dp else 6.dp)

    val track = when {
        underline || style == ProfileStyle.FLIP -> Modifier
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
