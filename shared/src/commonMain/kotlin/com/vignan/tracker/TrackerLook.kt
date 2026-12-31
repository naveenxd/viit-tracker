package com.vignan.tracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

/**
 * Shared brushed-titanium highlight tokens for the Holo look.
 * Centralized here so no screen invents its own hex literal.
 */
internal val TitaniumSilver = Color(0xFFCBD5E1)
internal val TitaniumHighlight = Color(0xFFE2E8F0)
internal val TitaniumBorderDark = Color(0xFF3A4454)
internal val TitaniumBorderLight = Color(0xFFBAC3D0)

enum class LookSurfaceTier {
    STANDARD,
    HERO,
    INSET,
}

@Immutable
internal data class LookSpec(
    val cardRadius: Dp,
    val insetRadius: Dp,
    val chipRadius: Dp,
    val pillShape: Shape,
    /** Always pill-family floating dock (>= 18.dp) across every style. */
    val navDockRadius: Dp,
    val navPillShape: Shape,
    val navPillInverted: Boolean,
    val headerButtonShape: Shape,
    val cardBorderWidth: Dp,
    val displayFont: FontFamily,
    val displayWeight: FontWeight,
    val displayTracking: Float,
    val heroNumberFont: FontFamily,
    val heroNumberWeight: FontWeight,
    val isSharpEditorial: Boolean,
)

internal fun lookSpecOf(look: ProfileStyle): LookSpec = when (look) {
    ProfileStyle.CLASSIC -> LookSpec(
        cardRadius = 10.dp,
        insetRadius = 6.dp,
        chipRadius = 6.dp,
        pillShape = CircleShape,
        navDockRadius = 26.dp,
        navPillShape = CircleShape,
        navPillInverted = false,
        headerButtonShape = CircleShape,
        cardBorderWidth = 1.dp,
        displayFont = FontFamily.Serif,
        displayWeight = FontWeight.Normal,
        displayTracking = -0.3f,
        heroNumberFont = FontFamily.Serif,
        heroNumberWeight = FontWeight.Normal,
        isSharpEditorial = false,
    )
    ProfileStyle.COVER -> LookSpec(
        cardRadius = 22.dp,
        insetRadius = 14.dp,
        chipRadius = 10.dp,
        pillShape = CircleShape,
        navDockRadius = 26.dp,
        navPillShape = CircleShape,
        navPillInverted = false,
        headerButtonShape = CircleShape,
        cardBorderWidth = 1.dp,
        displayFont = FontFamily.SansSerif,
        displayWeight = FontWeight.Bold,
        displayTracking = -0.5f,
        heroNumberFont = FontFamily.SansSerif,
        heroNumberWeight = FontWeight.Bold,
        isSharpEditorial = false,
    )
    ProfileStyle.LANYARD -> LookSpec(
        cardRadius = 16.dp,
        insetRadius = 10.dp,
        chipRadius = 8.dp,
        pillShape = RoundedCornerShape(10.dp),
        navDockRadius = 22.dp,
        navPillShape = RoundedCornerShape(17.dp),
        navPillInverted = true,
        headerButtonShape = RoundedCornerShape(11.dp),
        cardBorderWidth = 1.dp,
        displayFont = FontFamily.SansSerif,
        displayWeight = FontWeight.ExtraBold,
        displayTracking = -0.2f,
        heroNumberFont = FontFamily.SansSerif,
        heroNumberWeight = FontWeight.Black,
        isSharpEditorial = false,
    )
    ProfileStyle.FLIP -> LookSpec(
        cardRadius = 16.dp,
        insetRadius = 10.dp,
        chipRadius = 8.dp,
        pillShape = RoundedCornerShape(10.dp),
        navDockRadius = 18.dp,
        navPillShape = RoundedCornerShape(13.dp),
        navPillInverted = false,
        headerButtonShape = RoundedCornerShape(10.dp),
        cardBorderWidth = 1.dp,
        displayFont = FontFamily.SansSerif,
        displayWeight = FontWeight.Bold,
        displayTracking = -0.3f,
        heroNumberFont = FontFamily.Monospace,
        heroNumberWeight = FontWeight.Bold,
        isSharpEditorial = false,
    )
    ProfileStyle.WALLET -> LookSpec(
        cardRadius = 18.dp,
        insetRadius = 8.dp,
        chipRadius = 6.dp,
        pillShape = RoundedCornerShape(8.dp),
        navDockRadius = 20.dp,
        navPillShape = RoundedCornerShape(15.dp),
        navPillInverted = true,
        headerButtonShape = RoundedCornerShape(10.dp),
        cardBorderWidth = 1.dp,
        displayFont = FontFamily.SansSerif,
        displayWeight = FontWeight.Bold,
        displayTracking = -0.2f,
        heroNumberFont = FontFamily.Monospace,
        heroNumberWeight = FontWeight.Black,
        isSharpEditorial = false,
    )
    ProfileStyle.HOLO -> LookSpec(
        cardRadius = 20.dp,
        insetRadius = 12.dp,
        chipRadius = 10.dp,
        pillShape = CircleShape,
        navDockRadius = 26.dp,
        navPillShape = CircleShape,
        navPillInverted = false,
        headerButtonShape = CircleShape,
        cardBorderWidth = 1.dp,
        displayFont = FontFamily.SansSerif,
        displayWeight = FontWeight.Bold,
        displayTracking = -0.4f,
        heroNumberFont = FontFamily.SansSerif,
        heroNumberWeight = FontWeight.Bold,
        isSharpEditorial = false,
    )
    ProfileStyle.POSTER -> LookSpec(
        cardRadius = 4.dp,
        insetRadius = 2.dp,
        chipRadius = 2.dp,
        pillShape = RoundedCornerShape(3.dp),
        // Bottom nav remains strictly a floating pill capsule across every look.
        navDockRadius = 26.dp,
        navPillShape = CircleShape,
        navPillInverted = true,
        headerButtonShape = RoundedCornerShape(4.dp),
        cardBorderWidth = 1.5.dp,
        displayFont = FontFamily.SansSerif,
        displayWeight = FontWeight.Black,
        displayTracking = 0.6f,
        heroNumberFont = FontFamily.SansSerif,
        heroNumberWeight = FontWeight.Black,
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
        ProfileStyle.CLASSIC -> page.drawBehind {
            // Subtle warm editorial column guides.
            val step = 48.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(line.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
        }
        ProfileStyle.COVER -> page.drawWithCache {
            val glowAlpha = if (isLight) 0.03f else 0.05f
            val brush = Brush.verticalGradient(
                listOf(ink.copy(alpha = glowAlpha), Color.Transparent),
                startY = 0f,
                endY = size.height * 0.38f,
            )
            onDrawBehind { drawRect(brush) }
        }
        ProfileStyle.LANYARD -> page.drawBehind {
            val step = 18.dp.toPx()
            val dot = 1.1.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawCircle(line.copy(alpha = 0.7f), dot, Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        ProfileStyle.FLIP -> page.drawBehind {
            // Precision matte graph-paper grid.
            val step = 28.dp.toPx()
            val grid = line.copy(alpha = if (isLight) 0.45f else 0.35f)
            var x = step
            while (x < size.width) {
                drawLine(grid, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }
        ProfileStyle.WALLET -> page.drawBehind {
            val step = 18.dp.toPx()
            val dot = 1.1.dp.toPx()
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawCircle(ink.copy(alpha = 0.06f), dot, Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        ProfileStyle.HOLO -> page.drawWithCache {
            val sheenAlpha = if (isLight) 0.045f else 0.06f
            val brush = Brush.linearGradient(
                listOf(
                    TitaniumHighlight.copy(alpha = sheenAlpha),
                    Color.Transparent,
                    TitaniumSilver.copy(alpha = sheenAlpha * 0.7f),
                    Color.Transparent,
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
            onDrawBehind { drawRect(brush) }
        }
        ProfileStyle.POSTER -> page.drawBehind {
            rotate(-6f) {
                listOf(0.28f to 52.dp, 0.76f to 26.dp).forEach { (at, height) ->
                    drawRect(
                        ink.copy(alpha = 0.025f),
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

    val bg = when (tier) {
        LookSurfaceTier.HERO -> TrackerColors.SurfaceCard
        LookSurfaceTier.INSET -> TrackerColors.SurfaceElevated
        LookSurfaceTier.STANDARD -> TrackerColors.SurfaceDark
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
            val borderColor = if (isLight) TitaniumBorderLight else TitaniumBorderDark
            val specularColor = if (isLight) Color.White.copy(alpha = 0.90f) else TitaniumHighlight.copy(alpha = 0.28f)
            this
                .clip(shape)
                .background(bg)
                .drawBehind {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, specularColor, TitaniumSilver.copy(alpha = 0.26f), Color.Transparent)
                        ),
                        start = Offset(0f, 1.5f),
                        end = Offset(size.width, 1.5f),
                        strokeWidth = 2f,
                    )
                }
                .border(1.dp, borderColor, shape)
        }

        ProfileStyle.POSTER -> {
            val borderColor = if (tier == LookSurfaceTier.HERO) {
                TrackerColors.HairlineBorderLight
            } else {
                TrackerColors.HairlineBorder
            }
            val borderWidth = if (tier == LookSurfaceTier.HERO) spec.cardBorderWidth else 1.dp
            this
                .clip(shape)
                .background(bg)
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
    val border = when (look) {
        ProfileStyle.POSTER -> TrackerColors.HairlineBorderLight
        ProfileStyle.HOLO -> if (TrackerColors.isLight) TitaniumBorderLight else TitaniumBorderDark
        else -> TrackerColors.HairlineBorder
    }
    return this
        .clip(outer)
        .background(TrackerColors.SurfaceDark)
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
            // Inverted monochrome campus-ID header band with punch slot
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TrackerColors.PrimaryWhite)
                    .padding(top = 10.dp, bottom = 10.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(width = 40.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(TrackerColors.PureBlack.copy(alpha = 0.28f))
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tag,
                        color = TrackerColors.PureBlack,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.6.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (!headerTrailing.isNullOrBlank()) {
                        Text(
                            headerTrailing,
                            color = TrackerColors.PureBlack.copy(alpha = 0.72f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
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

        ProfileStyle.POSTER -> Column(
            modifier = modifier.fillMaxWidth().lookCard(tier = LookSurfaceTier.HERO, look = look).padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(TrackerColors.PrimaryWhite)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = tag,
                        color = TrackerColors.PureBlack,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.9.sp,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (!headerTrailing.isNullOrBlank()) {
                    Text(
                        text = headerTrailing.uppercase(),
                        color = TrackerColors.TextSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
            content()
        }

        else -> Column(
            modifier = modifier.fillMaxWidth().lookCard(tier = LookSurfaceTier.HERO, look = look).padding(16.dp),
            content = content,
        )
    }
}
