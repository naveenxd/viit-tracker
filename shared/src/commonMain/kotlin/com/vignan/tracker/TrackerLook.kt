package com.vignan.tracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * App-wide visual look. Controls backdrops, card geometry, borders, nav dock,
 * headers, and hero treatments across every screen — not just Profile.
 */
internal val LocalAppLook = staticCompositionLocalOf { ProfileStyle.CLASSIC }

private val HoloTeal = Color(0xFF5EEAD4)
private val HoloSilver = Color(0xFFCBD2DC)

enum class LookSurfaceTier {
    STANDARD,
    HERO,
    INSET,
}

@Immutable
internal data class LookSpec(
    val cardRadius: Dp,
    val insetRadius: Dp,
    val pillShape: Shape,
    val navDockRadius: Dp,
    val navPillShape: Shape,
    val headerButtonShape: Shape,
    val isSharpEditorial: Boolean,
)

internal fun lookSpecOf(look: ProfileStyle): LookSpec = when (look) {
    ProfileStyle.CLASSIC -> LookSpec(
        cardRadius = 14.dp,
        insetRadius = 10.dp,
        pillShape = CircleShape,
        navDockRadius = 26.dp,
        navPillShape = CircleShape,
        headerButtonShape = CircleShape,
        isSharpEditorial = false,
    )
    ProfileStyle.COVER -> LookSpec(
        cardRadius = 22.dp,
        insetRadius = 14.dp,
        pillShape = CircleShape,
        navDockRadius = 26.dp,
        navPillShape = CircleShape,
        headerButtonShape = CircleShape,
        isSharpEditorial = false,
    )
    ProfileStyle.LANYARD -> LookSpec(
        cardRadius = 24.dp,
        insetRadius = 14.dp,
        pillShape = RoundedCornerShape(10.dp),
        navDockRadius = 24.dp,
        navPillShape = RoundedCornerShape(20.dp),
        headerButtonShape = RoundedCornerShape(12.dp),
        isSharpEditorial = false,
    )
    ProfileStyle.FLIP -> LookSpec(
        cardRadius = 16.dp,
        insetRadius = 10.dp,
        pillShape = RoundedCornerShape(8.dp),
        navDockRadius = 16.dp,
        navPillShape = RoundedCornerShape(12.dp),
        headerButtonShape = RoundedCornerShape(10.dp),
        isSharpEditorial = false,
    )
    ProfileStyle.WALLET -> LookSpec(
        cardRadius = 20.dp,
        insetRadius = 10.dp,
        pillShape = RoundedCornerShape(8.dp),
        navDockRadius = 20.dp,
        navPillShape = RoundedCornerShape(16.dp),
        headerButtonShape = RoundedCornerShape(10.dp),
        isSharpEditorial = false,
    )
    ProfileStyle.HOLO -> LookSpec(
        cardRadius = 20.dp,
        insetRadius = 12.dp,
        pillShape = RoundedCornerShape(10.dp),
        navDockRadius = 22.dp,
        navPillShape = RoundedCornerShape(18.dp),
        headerButtonShape = RoundedCornerShape(12.dp),
        isSharpEditorial = false,
    )
    ProfileStyle.POSTER -> LookSpec(
        cardRadius = 4.dp,
        insetRadius = 2.dp,
        pillShape = RoundedCornerShape(3.dp),
        navDockRadius = 6.dp,
        navPillShape = RoundedCornerShape(2.dp),
        headerButtonShape = RoundedCornerShape(4.dp),
        isSharpEditorial = true,
    )
}

/**
 * Ticket silhouette with inward semicircular C-cutouts at [notchY] on both
 * vertical edges. Clipping and stroking with this shape ensures the border
 * follows the C-notches cleanly without ever drawing across the cutout.
 */
internal class TicketCardShape(
    private val cornerRadius: Dp = 20.dp,
    private val notchRadius: Dp = 10.dp,
    private val notchY: () -> Float,
) : Shape {
    private val cachedPath = Path()

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val r = with(density) { cornerRadius.toPx() }.coerceAtMost(minOf(w, h) / 2f)
        val nr = with(density) { notchRadius.toPx() }.coerceAtMost(minOf(w / 3f, h / 4f))
        val ny = notchY().takeIf { it > r + nr && it < h - r - nr } ?: (h * 0.34f).coerceIn(r + nr + 1f, h - r - nr - 1f)

        cachedPath.reset()
        cachedPath.apply {
            moveTo(r, 0f)
            lineTo(w - r, 0f)
            arcTo(Rect(w - 2f * r, 0f, w, 2f * r), -90f, 90f, false)

            lineTo(w, ny - nr)
            // Right edge C-notch sweeping inward (counter-clockwise from top to bottom).
            arcTo(Rect(w - nr, ny - nr, w + nr, ny + nr), -90f, -180f, false)

            lineTo(w, h - r)
            arcTo(Rect(w - 2f * r, h - 2f * r, w, h), 0f, 90f, false)
            lineTo(r, h)
            arcTo(Rect(0f, h - 2f * r, 2f * r, h), 90f, 90f, false)

            lineTo(0f, ny + nr)
            // Left edge C-notch sweeping inward (counter-clockwise from bottom to top).
            arcTo(Rect(-nr, ny - nr, nr, ny + nr), 90f, -180f, false)

            lineTo(0f, r)
            arcTo(Rect(0f, 0f, 2f * r, 2f * r), 180f, 90f, false)
            close()
        }
        return Outline.Generic(cachedPath)
    }
}

/** Dashed tear-line that reports its vertical center to a parent [TicketCardShape]. */
@Composable
internal fun TicketTearLine(
    onCenterY: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dash = TrackerColors.HairlineBorderLight
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .onGloballyPositioned { coords ->
                onCenterY(coords.positionInParent().y + coords.size.height / 2f)
            }
    ) {
        val y = size.height / 2f
        drawLine(
            dash,
            Offset(14.dp.toPx(), y),
            Offset(size.width - 14.dp.toPx(), y),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
        )
    }
}

/**
 * Full-page atmospheric texture behind every screen. Drawn only; never
 * intercepts touches and never triggers recomposition.
 */
@Composable
internal fun Modifier.appBackdrop(look: ProfileStyle = LocalAppLook.current): Modifier {
    val line = TrackerColors.HairlineBorder
    val ink = TrackerColors.PrimaryWhite
    val isLight = TrackerColors.isLight
    val page = clipToBounds()
    return when (look) {
        ProfileStyle.CLASSIC -> this
        ProfileStyle.COVER -> page.diagonalHatch(line, 18.dp)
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
                    drawCircle(ink.copy(alpha = 0.08f), dot, Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        ProfileStyle.HOLO -> page.drawWithCache {
            val sheenAlpha = if (isLight) 0.05f else 0.07f
            val brush = Brush.linearGradient(
                listOf(
                    HoloTeal.copy(alpha = sheenAlpha),
                    Color.Transparent,
                    HoloSilver.copy(alpha = sheenAlpha * 0.8f),
                    Color.Transparent,
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            onDrawBehind { drawRect(brush) }
        }
        ProfileStyle.POSTER -> page.drawBehind {
            rotate(-8f) {
                listOf(0.28f to 68.dp, 0.74f to 34.dp).forEach { (at, height) ->
                    drawRect(
                        ink.copy(alpha = 0.038f),
                        Offset(-size.width, size.height * at),
                        Size(size.width * 3, height.toPx()),
                    )
                }
            }
        }
    }
}

/**
 * Applies the active look's card surface, corner radius, and border treatment
 * to any container across the app.
 */
@Composable
internal fun Modifier.lookCard(
    tier: LookSurfaceTier = LookSurfaceTier.STANDARD,
    cornerOverride: Dp? = null,
    look: ProfileStyle = LocalAppLook.current,
): Modifier {
    val spec = lookSpecOf(look)
    val radius = cornerOverride ?: when (tier) {
        LookSurfaceTier.INSET -> spec.insetRadius
        LookSurfaceTier.STANDARD, LookSurfaceTier.HERO -> spec.cardRadius
    }
    val shape = RoundedCornerShape(radius)
    val isLight = TrackerColors.isLight

    val bg = when (look) {
        ProfileStyle.HOLO -> when {
            isLight && tier == LookSurfaceTier.HERO -> Color(0xFFF0F4F8)
            isLight && tier == LookSurfaceTier.INSET -> Color(0xFFE7ECF2)
            isLight -> Color(0xFFF6F8FB)
            tier == LookSurfaceTier.HERO -> Color(0xFF13161C)
            tier == LookSurfaceTier.INSET -> Color(0xFF181C24)
            else -> Color(0xFF0E1116)
        }
        else -> when (tier) {
            LookSurfaceTier.HERO -> TrackerColors.SurfaceCard
            LookSurfaceTier.INSET -> TrackerColors.SurfaceElevated
            LookSurfaceTier.STANDARD -> TrackerColors.SurfaceDark
        }
    }

    return when (look) {
        ProfileStyle.COVER -> {
            val borderColor = if (tier == LookSurfaceTier.HERO) TrackerColors.HairlineBorderLight else TrackerColors.HairlineBorder
            val base = this.clip(shape).background(bg)
            val textured = when (tier) {
                LookSurfaceTier.HERO -> base.diagonalHatch(TrackerColors.HairlineBorderLight.copy(alpha = 0.65f), 14.dp)
                LookSurfaceTier.STANDARD -> base.diagonalHatch(TrackerColors.HairlineBorder.copy(alpha = 0.55f), 16.dp)
                LookSurfaceTier.INSET -> base
            }
            textured.border(1.dp, borderColor, shape)
        }

        ProfileStyle.LANYARD -> this
            .clip(shape)
            .background(bg)
            .drawBehind {
                if (tier != LookSurfaceTier.INSET) {
                    // Top-edge badge highlight + subtle lanyard collar band.
                    drawRect(
                        color = TrackerColors.PrimaryWhite.copy(alpha = if (isLight) 0.35f else 0.05f),
                        size = Size(size.width, 5.dp.toPx()),
                    )
                    drawLine(
                        color = TrackerColors.PrimaryWhite.copy(alpha = if (isLight) 0.65f else 0.16f),
                        start = Offset(radius.toPx() * 0.45f, 1.5f),
                        end = Offset(size.width - radius.toPx() * 0.45f, 1.5f),
                        strokeWidth = 3f,
                    )
                }
            }
            .border(1.dp, TrackerColors.HairlineBorderLight, shape)

        ProfileStyle.FLIP -> {
            val borderColor = TrackerColors.HairlineBorderLight
            val stripeColor = TrackerColors.PureBlack.copy(alpha = if (isLight) 0.08f else 0.55f)
            val cornerAccent = TrackerColors.PrimaryWhite.copy(alpha = if (tier == LookSurfaceTier.HERO) 0.24f else 0.14f)
            this
                .clip(shape)
                .background(bg)
                .drawBehind {
                    if (tier != LookSurfaceTier.INSET) {
                        // Top smart-card magnetic strip + top-right flip-corner fold.
                        val stripH = 5.dp.toPx()
                        drawRect(color = stripeColor, size = Size(size.width, stripH))
                        drawLine(
                            color = TrackerColors.HairlineBorderLight,
                            start = Offset(0f, stripH),
                            end = Offset(size.width, stripH),
                            strokeWidth = 1f,
                        )
                        val foldSize = 14.dp.toPx()
                        val fold = Path().apply {
                            moveTo(size.width - foldSize, 0f)
                            lineTo(size.width, 0f)
                            lineTo(size.width, foldSize)
                            close()
                        }
                        drawPath(fold, color = cornerAccent)
                    }
                }
                .border(1.dp, borderColor, shape)
        }

        ProfileStyle.WALLET -> this
            .clip(shape)
            .background(bg)
            .drawBehind {
                if (tier != LookSurfaceTier.INSET) {
                    // Crisp ticket-stub vertical perforation strip on the left.
                    val x = 9.dp.toPx()
                    drawLine(
                        color = TrackerColors.HairlineBorderLight,
                        start = Offset(x, 12.dp.toPx()),
                        end = Offset(x, (size.height - 12.dp.toPx()).coerceAtLeast(12.dp.toPx())),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                    )
                }
            }
            .border(1.dp, TrackerColors.HairlineBorderLight, shape)

        ProfileStyle.HOLO -> {
            val borderColor = if (isLight) Color(0xFFCBD5E1) else Color(0xFF28303D)
            val specularColor = if (isLight) Color.White.copy(alpha = 0.90f) else HoloSilver.copy(alpha = 0.24f)
            this
                .clip(shape)
                .background(bg)
                .drawBehind {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, specularColor, HoloTeal.copy(alpha = 0.32f), Color.Transparent)
                        ),
                        start = Offset(0f, 1.5f),
                        end = Offset(size.width, 1.5f),
                        strokeWidth = 2.5f,
                    )
                }
                .border(1.dp, borderColor, shape)
        }

        ProfileStyle.POSTER -> {
            val borderColor = if (tier == LookSurfaceTier.HERO) {
                TrackerColors.PrimaryWhite.copy(alpha = 0.75f)
            } else {
                TrackerColors.HairlineBorderLight
            }
            val borderWidth = if (tier == LookSurfaceTier.HERO) 1.5.dp else 1.dp
            this
                .clip(shape)
                .background(bg)
                .drawBehind {
                    if (tier != LookSurfaceTier.INSET) {
                        drawRect(
                            color = TrackerColors.PrimaryWhite.copy(alpha = if (tier == LookSurfaceTier.HERO) 0.9f else 0.35f),
                            size = Size(size.width, if (tier == LookSurfaceTier.HERO) 3.dp.toPx() else 2.dp.toPx()),
                        )
                    }
                }
                .border(borderWidth, borderColor, shape)
        }

        ProfileStyle.CLASSIC -> {
            val borderColor = if (tier == LookSurfaceTier.HERO) TrackerColors.HairlineBorderLight else TrackerColors.HairlineBorder
            this.clip(shape).background(bg).border(1.dp, borderColor, shape)
        }
    }
}

@Composable
internal fun Modifier.lookSegmentedTrack(look: ProfileStyle = LocalAppLook.current): Modifier {
    val spec = lookSpecOf(look)
    val outer = RoundedCornerShape(spec.navDockRadius)
    val isLight = TrackerColors.isLight
    val bg = if (look == ProfileStyle.HOLO) {
        if (isLight) Color(0xFFF6F8FB) else Color(0xFF0E1116)
    } else TrackerColors.SurfaceDark
    val border = when (look) {
        ProfileStyle.POSTER -> TrackerColors.PrimaryWhite.copy(alpha = 0.75f)
        ProfileStyle.HOLO -> if (isLight) Color(0xFFCBD5E1) else Color(0xFF28303D)
        else -> TrackerColors.HairlineBorder
    }
    return this
        .clip(outer)
        .background(bg)
        .border(if (look == ProfileStyle.POSTER) 1.5.dp else 1.dp, border, outer)
}

/**
 * Look-aware hero/major card container that renders each look's signature
 * structural chrome (Lanyard slot, Flip magnetic stripe, Cover banner,
 * Wallet true C-cutout ticket with tear line, Holo metallic, Poster editorial).
 */
@Composable
internal fun LookFeatureCard(
    tag: String,
    modifier: Modifier = Modifier,
    look: ProfileStyle = LocalAppLook.current,
    headerTrailing: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (look) {
        ProfileStyle.WALLET -> {
            var tearCenterY by remember { mutableStateOf(-1f) }
            val ticketShape = remember {
                TicketCardShape(cornerRadius = 22.dp, notchRadius = 10.dp, notchY = { tearCenterY })
            }
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(ticketShape)
                    .background(TrackerColors.SurfaceCard)
                    .border(1.dp, TrackerColors.HairlineBorderLight, ticketShape)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tag,
                        color = TrackerColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (!headerTrailing.isNullOrBlank()) {
                        Text(
                            text = headerTrailing,
                            color = TrackerColors.TextSubtle,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                TicketTearLine(onCenterY = { tearCenterY = it })
                Column(
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 16.dp),
                    content = content,
                )
            }
        }

        ProfileStyle.LANYARD -> Column(
            modifier = modifier.fillMaxWidth().lookCard(tier = LookSurfaceTier.HERO, look = look),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(width = 56.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.PureBlack)
                        .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tag,
                        color = TrackerColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (!headerTrailing.isNullOrBlank()) {
                        Text(headerTrailing, color = TrackerColors.TextSubtle, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(TrackerColors.HairlineBorder))
            }
            Column(modifier = Modifier.padding(16.dp), content = content)
        }

        ProfileStyle.FLIP -> Column(
            modifier = modifier.fillMaxWidth().lookCard(tier = LookSurfaceTier.HERO, look = look),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .background(TrackerColors.PureBlack)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tag,
                    color = TrackerColors.TextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                    modifier = Modifier.weight(1f),
                )
                if (!headerTrailing.isNullOrBlank()) {
                    Text(headerTrailing, color = TrackerColors.TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
            Column(modifier = Modifier.padding(16.dp), content = content)
        }

        ProfileStyle.COVER -> Column(
            modifier = modifier.fillMaxWidth().lookCard(tier = LookSurfaceTier.HERO, look = look),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(TrackerColors.SurfaceElevated, TrackerColors.SurfaceCard)))
                    .diagonalHatch(TrackerColors.HairlineBorderLight)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tag,
                    color = TrackerColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f),
                )
                if (!headerTrailing.isNullOrBlank()) {
                    Text(headerTrailing, color = TrackerColors.TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
            Column(modifier = Modifier.padding(16.dp), content = content)
        }

        else -> Column(
            modifier = modifier.fillMaxWidth().lookCard(tier = LookSurfaceTier.HERO, look = look).padding(16.dp),
            content = content,
        )
    }
}
