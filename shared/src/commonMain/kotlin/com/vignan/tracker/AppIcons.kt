package com.vignan.tracker

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import viit_tracker.shared.generated.resources.Res
import viit_tracker.shared.generated.resources.icon_preview_backbencher
import viit_tracker.shared.generated.resources.icon_preview_dots
import viit_tracker.shared.generated.resources.icon_preview_holo
import viit_tracker.shared.generated.resources.icon_preview_notebook
import viit_tracker.shared.generated.resources.icon_preview_percent
import viit_tracker.shared.generated.resources.icon_preview_pixel
import viit_tracker.shared.generated.resources.icon_preview_quarter
import viit_tracker.shared.generated.resources.icon_preview_terminal
import kotlin.math.abs

enum class AppIcon(
    val id: String,
    val aliasName: String,
    val label: String,
    val tagline: String,
    val previewRes: DrawableResource,
    val glowColor: Color,
    val isDefault: Boolean = false
) {
    NOTEBOOK(
        id = "notebook",
        aliasName = "IconNotebook",
        label = "Notebook Doodle",
        tagline = "Ruled paper, blue ink tally, and red hand-drawn circle.",
        previewRes = Res.drawable.icon_preview_notebook,
        glowColor = Color(0xFF93C5FD),
        isDefault = true
    ),
    BACKBENCHER(
        id = "backbencher",
        aliasName = "IconBackbencher",
        label = "Cuter Backbencher",
        tagline = "Peeking student with sparkly eyes, blush, and tiny paws.",
        previewRes = Res.drawable.icon_preview_backbencher,
        glowColor = Color(0xFF5EEAD4)
    ),
    PIXEL(
        id = "pixel",
        aliasName = "IconPixel",
        label = "Pixel Backbencher",
        tagline = "8-bit indie peeking student behind a wooden desk.",
        previewRes = Res.drawable.icon_preview_pixel,
        glowColor = Color(0xFF2DD4BF)
    ),
    TERMINAL(
        id = "terminal",
        aliasName = "IconTerminal",
        label = "Terminal 75",
        tagline = "Crisp green 75 with shell prompt on matte obsidian.",
        previewRes = Res.drawable.icon_preview_terminal,
        glowColor = Color(0xFF7CFF8A)
    ),
    QUARTER(
        id = "quarter",
        aliasName = "IconQuarter",
        label = "Bunked Quarter",
        tagline = "Three classes attended, one coral slice jumped.",
        previewRes = Res.drawable.icon_preview_quarter,
        glowColor = Color(0xFFFF6B4A)
    ),
    DOTS(
        id = "dots",
        aliasName = "IconDots",
        label = "Creative Dot V",
        tagline = "5×5 attendance matrix lighting up a teal V.",
        previewRes = Res.drawable.icon_preview_dots,
        glowColor = Color(0xFF5EEAD4)
    ),
    HOLO(
        id = "holo",
        aliasName = "IconHolo",
        label = "Aesthetic Holo",
        tagline = "Translucent mint-to-lavender capsules forming a soft V.",
        previewRes = Res.drawable.icon_preview_holo,
        glowColor = Color(0xFFB69CE8)
    ),
    PERCENT(
        id = "percent",
        aliasName = "IconPercent",
        label = "Percent Story",
        tagline = "Solid dot for attended, dashed ring for skipped.",
        previewRes = Res.drawable.icon_preview_percent,
        glowColor = Color(0xFF6366F1)
    );

    companion object {
        fun fromId(id: String?): AppIcon =
            entries.firstOrNull { it.id == id } ?: NOTEBOOK
    }
}

/**
 * Editorial bottom-sheet carousel for switching the Android launcher icon.
 * Icons float cleanly over a subtle mood-matched radial stage with a live
 * Square/Round preview toggle and a tap-to-jump thumbnail strip.
 */
@Composable
internal fun AppIconPickerSheet(
    visible: Boolean,
    selected: AppIcon,
    onSelect: (AppIcon) -> Unit,
    onDismiss: () -> Unit
) {
    if (!visible) return

    TrackerSheet(onDismiss = onDismiss) {
        val icons = AppIcon.entries
        val scope = rememberCoroutineScope()
        val pagerState = rememberPagerState(
            initialPage = icons.indexOf(selected).coerceAtLeast(0)
        ) { icons.size }
        val current = icons[pagerState.currentPage]
        var roundPreview by remember { mutableStateOf(false) }
        val glow by animateColorAsState(
            targetValue = current.glowColor,
            animationSpec = motionTween(Motion.Base),
            label = "iconGlow"
        )
        val iconCorner by animateDpAsState(
            targetValue = if (roundPreview) 88.dp else 44.dp,
            animationSpec = motionTween(Motion.Base),
            label = "iconCorner"
        )
        val thumbCorner by animateDpAsState(
            targetValue = if (roundPreview) 18.dp else 10.dp,
            animationSpec = motionTween(Motion.Base),
            label = "thumbCorner"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            // Header row with compact Square/Round shape toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LAUNCHER ICON",
                        color = TrackerColors.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Pick your vibe",
                        color = TrackerColors.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = (-0.5).sp
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(TrackerColors.SurfaceElevated)
                        .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(false to "Square", true to "Round").forEach { (isRound, text) ->
                        val active = roundPreview == isRound
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) TrackerColors.PrimaryWhite else Color.Transparent)
                                .pressClickable { roundPreview = isRound }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = text,
                                color = if (active) TrackerColors.PureBlack else TrackerColors.TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.SansSerif
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Open ambient stage — icons float directly with soft mood glow and launcher label
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(252.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                glow.copy(alpha = 0.24f),
                                glow.copy(alpha = 0.06f),
                                Color.Transparent
                            ),
                            radius = 390f
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 88.dp),
                    pageSpacing = 22.dp
                ) { page ->
                    val icon = icons[page]
                    val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    val distance = abs(signedOffset).coerceIn(0f, 1f)
                    val iconShape = RoundedCornerShape(iconCorner)
                    val isActiveIcon = icon == selected

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - 0.24f * distance
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - 0.56f * distance
                                translationY = distance * 22f
                                rotationZ = signedOffset * -3.5f
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(168.dp)
                                .aspectRatio(1f)
                                .shadow(
                                    elevation = if (distance < 0.3f) 24.dp else 6.dp,
                                    shape = iconShape,
                                    ambientColor = icon.glowColor.copy(alpha = 0.35f),
                                    spotColor = icon.glowColor.copy(alpha = 0.35f),
                                    clip = false
                                )
                                .clip(iconShape)
                                .border(
                                    width = if (isActiveIcon) 2.dp else 1.dp,
                                    color = if (isActiveIcon) Color.White.copy(alpha = 0.55f)
                                    else Color.White.copy(alpha = 0.12f),
                                    shape = iconShape
                                )
                        ) {
                            Image(
                                painter = painterResource(icon.previewRes),
                                contentDescription = icon.label,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "VIIT Tracker",
                                color = TrackerColors.TextPrimary.copy(alpha = 0.90f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif
                            )
                            if (isActiveIcon) {
                                Text(
                                    text = "ACTIVE",
                                    color = TrackerColors.PureBlack,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.6.sp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(TrackerColors.PrimaryWhite)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            } else if (icon.isDefault) {
                                Text(
                                    text = "DEFAULT",
                                    color = TrackerColors.TextSecondary,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.6.sp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(TrackerColors.SurfaceElevated)
                                        .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Focused icon name + description
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = current.label,
                    color = TrackerColors.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (-0.3).sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = current.tagline,
                    color = TrackerColors.TextMuted,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.SansSerif,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }

            Spacer(Modifier.height(16.dp))

            // Quick-jump thumbnail strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                icons.forEachIndexed { index, icon ->
                    val isFocused = index == pagerState.currentPage
                    val scale by animateFloatAsState(
                        targetValue = if (isFocused) 1.08f else 0.94f,
                        animationSpec = motionTween(Motion.Fast),
                        label = "thumbScale"
                    )
                    val shape = RoundedCornerShape(thumbCorner)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                alpha = if (isFocused) 1f else 0.56f
                            }
                            .clip(shape)
                            .border(
                                width = if (isFocused) 2.dp else 1.dp,
                                color = if (isFocused) glow else TrackerColors.HairlineBorderLight,
                                shape = shape
                            )
                            .pressClickable {
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                            .padding(if (isFocused) 2.dp else 0.dp)
                    ) {
                        Image(
                            painter = painterResource(icon.previewRes),
                            contentDescription = icon.label,
                            modifier = Modifier.fillMaxSize().clip(shape),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Primary action button + concise launcher note
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isSelected = current == selected
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) TrackerColors.SurfaceElevated else TrackerColors.PrimaryWhite
                        )
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) TrackerColors.HairlineBorderLight else Color.Transparent,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .pressClickable(enabled = !isSelected) {
                            onSelect(current)
                            onDismiss()
                        }
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isSelected) "Current icon" else "Set as app icon",
                        color = if (isSelected) TrackerColors.TextMuted else TrackerColors.PureBlack,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    )
                }

                Text(
                    text = "Splash follows on Android 12+ · Launchers may briefly refresh shortcuts.",
                    color = TrackerColors.TextSubtle,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
