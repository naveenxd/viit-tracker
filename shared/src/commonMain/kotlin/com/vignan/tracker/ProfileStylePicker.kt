package com.vignan.tracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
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
 * Full-height sheet of every style, one per page. Swipe sideways to browse; the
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
    AppBackHandler(enabled = visible, onBack = onDismiss)

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(motionTween<Float>(Motion.Base)),
            exit = fadeOut(motionTween<Float>(Motion.Base))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(motionTween<IntOffset>(Motion.Slow)) { it } +
                fadeIn(motionTween<Float>(Motion.Base)),
            exit = slideOutVertically(motionTween<IntOffset>(Motion.Medium)) { it } +
                fadeOut(motionTween<Float>(Motion.Fast))
        ) {
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            val styles = ProfileStyle.entries
            val pagerState = rememberPagerState(
                initialPage = styles.indexOf(selected).coerceAtLeast(0)
            ) { styles.size }
            val current = styles[pagerState.currentPage]
            var dragged by remember { mutableFloatStateOf(0f) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f)
                    .clip(sheetShape)
                    .background(TrackerColors.SurfaceDark)
                    .border(1.dp, TrackerColors.HairlineBorderLight, sheetShape)
                    // Swallow taps so the scrim underneath is not hit through the sheet.
                    .pointerInput(Unit) { detectTapGestures { } }
            ) {
                // Grabber: drag it down to close.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onVerticalDrag = { _, delta -> dragged += delta },
                                onDragEnd = {
                                    if (dragged > 120f) onDismiss()
                                    dragged = 0f
                                },
                                onDragCancel = { dragged = 0f }
                            )
                        }
                        .padding(top = 10.dp, bottom = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(TrackerColors.HairlineBorderLight)
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        "Profile style", color = TrackerColors.TextPrimary, fontSize = 22.sp,
                        fontWeight = FontWeight.Black, fontFamily = FontFamily.SansSerif
                    )
                    Text(
                        "Swipe to preview. Your own details are shown in each.",
                        color = TrackerColors.TextMuted, fontSize = 12.sp, fontFamily = FontFamily.SansSerif
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
                    pageSpacing = 14.dp
                ) { page ->
                    val distance = abs((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - 0.07f * distance
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - 0.55f * distance
                            }
                            .verticalScroll(rememberScrollState())
                    ) {
                        val isCurrent = page == pagerState.currentPage
                        ProfileHero(
                            style = styles[page],
                            data = data,
                            interactive = isCurrent,
                            active = isCurrent
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Spacer(Modifier.height(2.dp))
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
}
