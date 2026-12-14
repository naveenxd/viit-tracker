package com.vignan.tracker

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** Width the previews lay a style out at before scaling it to the window. */
private val PREVIEW_LAYOUT_WIDTH = 360.dp

/**
 * The selected style, drawn for real (same composable as the profile page) and
 * scaled down into a fixed window, with the bottom faded out. Taps are ignored
 * so scrolling Settings never flips a card.
 */
@Composable
internal fun ProfileStylePreview(
    style: ProfileStyle,
    data: ProfileHeroData,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(214.dp)
            .clipToBounds()
            .profileBackdrop(style)
    ) {
        val scale = maxWidth / PREVIEW_LAYOUT_WIDTH
        Box(
            modifier = Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .width(PREVIEW_LAYOUT_WIDTH)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            ProfileHero(style = style, data = data, interactive = false)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, TrackerColors.SurfaceDark))
                )
        )
    }
}

/**
 * The whole profile page in one style, shrunk to fit a pager page: hero, tabs and
 * sample sections. Density is scaled (not the layer) so layout and scroll shrink too.
 */
@Composable
private fun ProfilePagePreview(
    style: ProfileStyle,
    data: ProfileHeroData,
    current: Boolean,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(TrackerColors.PureBlack)
            .border(1.dp, TrackerColors.HairlineBorderLight, shape)
    ) {
        val density = LocalDensity.current
        val scale = (maxWidth / PREVIEW_LAYOUT_WIDTH).coerceAtMost(1f) * 0.92f
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * scale, density.fontScale),
            LocalProfileStyle provides style,
            LocalAppLook provides style
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .profileBackdrop(style)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ProfileHero(style = style, data = data, interactive = current, active = current)
                ProfileTabs(active = ProfileSection.ACADEMIC_BIO, onSelect = {})
                ProfileCard(title = "ENROLLMENT DETAILS") {
                    data.enrollment.forEach { (label, value) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, color = TrackerColors.TextSecondary, fontSize = 12.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                value, color = TrackerColors.TextPrimary, fontSize = 12.sp,
                                fontWeight = FontWeight.Medium, textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                // Keeps short heroes from leaving the frame half empty.
                ProfileCard(title = "CONDUCT") {
                    Text("No complaints", color = TrackerColors.TextPrimary, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * Bottom sheet of every style, one per page. Swipe sideways to browse; the
 * page in the middle is live (cards flip, the holo card tilts) and the rest dim
 * and shrink a little so the next one peeks in from the edge. Nothing is saved
 * until "Use this style".
 */
@Composable
internal fun ProfileStyleSheet(
    visible: Boolean,
    data: ProfileHeroData,
    selected: ProfileStyle,
    onSelect: (ProfileStyle) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    TrackerSheet(onDismiss = onDismiss) {
        val styles = ProfileStyle.entries
        val pagerState = rememberPagerState(
            initialPage = styles.indexOf(selected).coerceAtLeast(0)
        ) { styles.size }
        val current = styles[pagerState.currentPage]

        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Text(
                "App look", color = TrackerColors.TextPrimary, fontSize = 20.sp,
                fontWeight = FontWeight.Black, fontFamily = FontFamily.SansSerif,
                modifier = Modifier.padding(horizontal = 22.dp)
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                pageSpacing = 12.dp
            ) { page ->
                val distance = abs((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, 1f)
                val isCurrent = page == pagerState.currentPage
                ProfilePagePreview(
                    style = styles[page],
                    data = data,
                    current = isCurrent,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scale = 1f - 0.07f * distance
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - 0.55f * distance
                        }
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    current.label, color = TrackerColors.TextPrimary, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif
                )
                Text(
                    current.tagline, color = TrackerColors.TextMuted, fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif, textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    styles.forEachIndexed { index, _ ->
                        val on = index == pagerState.currentPage
                        val width by animateFloatAsState(
                            targetValue = if (on) 18f else 6f,
                            animationSpec = motionTween<Float>(Motion.Base),
                            label = "styleDot"
                        )
                        Box(
                            modifier = Modifier
                                .size(width = width.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (on) TrackerColors.PrimaryWhite else TrackerColors.HairlineBorderLight
                                )
                        )
                    }
                }
                val isSelected = current == selected
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) TrackerColors.SurfaceElevated else TrackerColors.PrimaryWhite
                        )
                        .pressClickable(enabled = !isSelected) {
                            onSelect(current)
                            onDismiss()
                        }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isSelected) "Current style" else "Use this style",
                        color = if (isSelected) TrackerColors.TextMuted else TrackerColors.PureBlack,
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif
                    )
                }
            }
        }
    }
}
