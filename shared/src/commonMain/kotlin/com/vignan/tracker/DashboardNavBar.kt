package com.vignan.tracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- nav bar

@Composable
fun ExpressiveFloatingPillNavBar(
    selectedTab: MainNavTab,
    onTabSelected: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = MainNavTab.entries
    val selectedIndex = selectedTab.ordinal
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val tabGap = 2.dp
    val innerPad = 4.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 16.dp, start = 10.dp, end = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        // Five tabs no longer fit the old fixed 80dp capsule on a 360dp phone,
        // so the per-tab width shrinks to whatever the row can spare (capped at
        // the original 80dp for wide screens). 8dp = inner Surface padding.
        val gapTotal = tabGap * (tabs.size - 1)
        val tabWidth = ((maxWidth - innerPad * 2 - gapTotal) / tabs.size).coerceAtMost(80.dp)
        val slotPx = with(density) { (tabWidth + tabGap).toPx() }
        val innerPadPx = with(density) { innerPad.toPx() }
        val maxOffsetPx = slotPx * (tabs.size - 1)

        // Tap-and-hold drag scrubbing state
        var isScrubbing by remember { mutableStateOf(false) }
        var scrubIndex by remember { mutableIntStateOf(selectedIndex) }
        val pillOffsetPx = remember { Animatable(slotPx * selectedIndex) }
        val rubberBandPx = remember { Animatable(0f) }

        // Keep pill anchored cleanly when tab changes via normal tap or external state
        LaunchedEffect(selectedIndex, slotPx, isScrubbing) {
            if (!isScrubbing) {
                val target = slotPx * selectedIndex
                if (AppSettings.motionEnabled) {
                    pillOffsetPx.animateTo(
                        targetValue = target,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 340f)
                    )
                } else {
                    pillOffsetPx.snapTo(target)
                }
            }
        }

        val activeIndex = if (isScrubbing) scrubIndex else selectedIndex

        val dockScale by animateFloatAsState(
            targetValue = if (isScrubbing) 1.035f else 1f,
            animationSpec = motionSpring(dampingRatio = 0.72f, stiffness = 420f),
            label = "navDockScale"
        )
        val dockElevation by animateDpAsState(
            targetValue = if (isScrubbing) 16.dp else 8.dp,
            animationSpec = motionSpring(dampingRatio = 0.8f, stiffness = 380f),
            label = "navDockElevation"
        )
        val pillScaleX by animateFloatAsState(
            targetValue = if (isScrubbing) 1.1f else 1f,
            animationSpec = motionSpring(dampingRatio = 0.68f, stiffness = 460f),
            label = "navPillScaleX"
        )
        val pillScaleY by animateFloatAsState(
            targetValue = if (isScrubbing) 1.12f else 1f,
            animationSpec = motionSpring(dampingRatio = 0.68f, stiffness = 460f),
            label = "navPillScaleY"
        )

        val look = LocalAppLook.current
        val spec = lookSpecOf(look)
        val dockShape = RoundedCornerShape(spec.navDockRadius)
        val pillShape = spec.navPillShape
        val invertedPill = spec.navPillInverted
        val dockBg = TrackerColors.SurfaceDark
        val dockBorder = when {
            isScrubbing -> BorderStroke(1.2.dp, TrackerColors.PrimaryWhite.copy(alpha = 0.35f))
            look == ProfileStyle.POSTER -> BorderStroke(spec.cardBorderWidth, TrackerColors.HairlineBorderLight)
            look == ProfileStyle.HOLO -> BorderStroke(1.dp, if (TrackerColors.isLight) TitaniumBorderLight else TitaniumBorderDark)
            else -> BorderStroke(1.dp, TrackerColors.HairlineBorder)
        }
        val pillBg = if (invertedPill) TrackerColors.PrimaryWhite else TrackerColors.SurfaceElevated
        val pillBorder = when {
            isScrubbing && !invertedPill -> TrackerColors.PrimaryWhite.copy(alpha = 0.55f)
            invertedPill -> Color.Transparent
            look == ProfileStyle.HOLO -> TitaniumHighlight.copy(alpha = 0.32f)
            else -> TrackerColors.HairlineBorderLight
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Subtle floating preview pill above the dock while scrubbing
            AnimatedVisibility(
                visible = isScrubbing,
                enter = fadeIn(motionTween(Motion.Fast)) + scaleIn(
                    initialScale = 0.82f,
                    animationSpec = if (AppSettings.motionEnabled) {
                        spring(dampingRatio = 0.72f, stiffness = 500f)
                    } else {
                        motionTween(0)
                    }
                ) + slideInVertically(motionTween(Motion.Fast)) { it / 2 },
                exit = fadeOut(motionTween(Motion.Fast))
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .graphicsLayer {
                            translationX = (pillOffsetPx.value + rubberBandPx.value - maxOffsetPx / 2f) * 0.75f
                        }
                        .clip(CircleShape)
                        .background(TrackerColors.SurfaceElevated)
                        .border(1.dp, TrackerColors.HairlineBorderLight, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = tabs[activeIndex].label,
                        color = TrackerColors.TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.9.sp,
                        maxLines = 1
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = dockScale
                        scaleY = dockScale
                    }
            ) {
                Surface(
                    shape = dockShape,
                    color = dockBg,
                    shadowElevation = dockElevation,
                    border = dockBorder
                ) {
                    Box(
                        modifier = Modifier
                            .padding(innerPad)
                            .pointerInput(slotPx, maxOffsetPx, tabs.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset ->
                                        isScrubbing = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val raw = (startOffset.x - innerPadPx - slotPx / 2f)
                                        val clamped = raw.coerceIn(0f, maxOffsetPx)
                                        val idx = ((clamped / slotPx) + 0.5f).toInt().coerceIn(0, tabs.lastIndex)
                                        scrubIndex = idx
                                        scope.launch {
                                            rubberBandPx.snapTo(0f)
                                            if (AppSettings.motionEnabled) {
                                                pillOffsetPx.animateTo(
                                                    clamped,
                                                    spring(dampingRatio = 0.78f, stiffness = 620f)
                                                )
                                            } else {
                                                pillOffsetPx.snapTo(clamped)
                                            }
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val raw = change.position.x - innerPadPx - slotPx / 2f
                                        val clamped = raw.coerceIn(0f, maxOffsetPx)
                                        // Gentle rubber-band overscroll past the outer tabs
                                        val overflow = raw - clamped
                                        val rubber = overflow * 0.14f
                                        val idx = ((clamped / slotPx) + 0.5f).toInt().coerceIn(0, tabs.lastIndex)
                                        if (idx != scrubIndex) {
                                            scrubIndex = idx
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        scope.launch {
                                            pillOffsetPx.snapTo(clamped)
                                            rubberBandPx.snapTo(rubber)
                                        }
                                    },
                                    onDragEnd = {
                                        val targetIdx = scrubIndex
                                        val targetTab = tabs[targetIdx]
                                        isScrubbing = false
                                        scope.launch {
                                            if (AppSettings.motionEnabled) {
                                                rubberBandPx.animateTo(
                                                    0f,
                                                    spring(dampingRatio = 0.72f, stiffness = 380f)
                                                )
                                            } else {
                                                rubberBandPx.snapTo(0f)
                                            }
                                        }
                                        scope.launch {
                                            if (AppSettings.motionEnabled) {
                                                pillOffsetPx.animateTo(
                                                    slotPx * targetIdx,
                                                    spring(dampingRatio = 0.82f, stiffness = 360f)
                                                )
                                            } else {
                                                pillOffsetPx.snapTo(slotPx * targetIdx)
                                            }
                                        }
                                        if (targetTab != currentSelectedTab) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentOnTabSelected(targetTab)
                                        }
                                    },
                                    onDragCancel = {
                                        val fallbackIdx = currentSelectedTab.ordinal
                                        isScrubbing = false
                                        scope.launch {
                                            rubberBandPx.animateTo(0f, motionSpring())
                                        }
                                        scope.launch {
                                            pillOffsetPx.animateTo(slotPx * fallbackIdx, motionSpring())
                                        }
                                    }
                                )
                            }
                    ) {
                        // Sliding highlight capsule that glides between tabs and tracks finger while scrubbing
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset((pillOffsetPx.value + rubberBandPx.value).roundToInt(), 0)
                                }
                                .graphicsLayer {
                                    scaleX = pillScaleX
                                    scaleY = pillScaleY
                                }
                                .size(width = tabWidth, height = 42.dp)
                                .clip(pillShape)
                                .background(pillBg)
                                .border(1.dp, pillBorder, pillShape)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(tabGap),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val isActive = index == activeIndex
                                val isSelected = tab == selectedTab
                                val contentColor by animateColorAsState(
                                    targetValue = when {
                                        isActive && invertedPill -> TrackerColors.PureBlack
                                        isActive -> TrackerColors.PrimaryWhite
                                        else -> TrackerColors.TextMuted
                                    },
                                    animationSpec = motionTween(180, easing = FastOutSlowInEasing),
                                    label = "navTabColor-${tab.name}"
                                )
                                val iconScale by animateFloatAsState(
                                    targetValue = when {
                                        isScrubbing && isActive -> 1.18f
                                        isActive -> 1f
                                        else -> 0.94f
                                    },
                                    animationSpec = motionSpring(dampingRatio = 0.78f, stiffness = 380f),
                                    label = "navIconScale-${tab.name}"
                                )
                                val tabInteraction = remember { MutableInteractionSource() }
                                val accessibleLabel = remember(tab) {
                                    tab.label.lowercase().replaceFirstChar { it.uppercase() }
                                }

                                Box(
                                    modifier = Modifier
                                        .width(tabWidth)
                                        .height(42.dp)
                                        .clip(pillShape)
                                        .semantics(mergeDescendants = true) {
                                            role = Role.Tab
                                            selected = isSelected
                                            contentDescription = accessibleLabel
                                        }
                                        .pressFeedback(tabInteraction)
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = null
                                        ) { onTabSelected(tab) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    // Smooth fade + gentle scale crossfade without width-layout thrashing.
                                    val showLabel = isActive && !isScrubbing
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !showLabel,
                                        enter = fadeIn(
                                            animationSpec = motionTween(160, easing = FastOutSlowInEasing)
                                        ) + scaleIn(
                                            initialScale = 0.78f,
                                            animationSpec = motionTween(160, easing = FastOutSlowInEasing)
                                        ),
                                        exit = fadeOut(
                                            animationSpec = motionTween(110, easing = FastOutSlowInEasing)
                                        ) + scaleOut(
                                            targetScale = 0.78f,
                                            animationSpec = motionTween(110, easing = FastOutSlowInEasing)
                                        )
                                    ) {
                                        NavTabIcon(tab = tab, color = contentColor, scale = iconScale)
                                    }

                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = showLabel,
                                        enter = fadeIn(
                                            animationSpec = motionTween(190, delayMillis = 40, easing = FastOutSlowInEasing)
                                        ) + scaleIn(
                                            initialScale = 0.86f,
                                            animationSpec = motionTween(190, delayMillis = 40, easing = FastOutSlowInEasing)
                                        ),
                                        exit = fadeOut(
                                            animationSpec = motionTween(95, easing = FastOutSlowInEasing)
                                        ) + scaleOut(
                                            targetScale = 0.86f,
                                            animationSpec = motionTween(95, easing = FastOutSlowInEasing)
                                        )
                                    ) {
                                        Text(
                                            text = tab.label,
                                            color = contentColor,
                                            // Longer labels (ATTENDANCE, TIMETABLE) get a smaller
                                            // size so they still fit the capsule at larger
                                            // system font scales.
                                            fontSize = when {
                                                tab.label.length >= 10 -> 7.8.sp
                                                tab.label.length >= 9 -> 8.2.sp
                                                tab.label.length >= 8 -> 9.2.sp
                                                else -> 10.sp
                                            },
                                            fontWeight = if (invertedPill) FontWeight.Black else FontWeight.SemiBold,
                                            fontFamily = if (look == ProfileStyle.WALLET || look == ProfileStyle.FLIP) FontFamily.Monospace else FontFamily.SansSerif,
                                            letterSpacing = when {
                                                tab.label.length >= 9 -> 0.15.sp
                                                invertedPill -> 0.5.sp
                                                else -> 0.4.sp
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(tab: MainNavTab, color: Color, scale: Float = 1f) {
    Canvas(
        modifier = Modifier
            .size(20.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        // One shared stroke weight / corner radius for every glyph, so all five
        // icons read at the same optical weight at 18dp instead of each deriving
        // its own from a width fraction.
        val sw = 1.5.dp.toPx()
        val r = 2.dp.toPx()
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val inset = sw / 2f

        when (tab) {
            MainNavTab.HOME -> {
                // House: pitched roof over a boxed body
                val roof = Path().apply {
                    moveTo(w * 0.08f, h * 0.46f)
                    lineTo(w * 0.5f, h * 0.09f)
                    lineTo(w * 0.92f, h * 0.46f)
                }
                drawPath(roof, color, style = stroke)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.20f, h * 0.42f),
                    size = Size(w * 0.60f, h * 0.50f - inset),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
            }

            MainNavTab.ATTENDANCE -> {
                // Checklist: framed sheet with a title band and two ticked rows
                drawRoundRect(
                    color = color,
                    topLeft = Offset(inset, inset),
                    size = Size(w - sw, h - sw),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
                drawLine(color, Offset(w * 0.30f, h * 0.32f), Offset(w * 0.70f, h * 0.32f), sw, StrokeCap.Round)
                listOf(0.56f, 0.76f).forEach { y ->
                    drawCircle(color, radius = sw * 0.55f, center = Offset(w * 0.26f, h * y))
                    drawLine(color, Offset(w * 0.40f, h * y), Offset(w * 0.74f, h * y), sw * 0.85f, StrokeCap.Round)
                }
            }

            MainNavTab.REGISTER -> {
                // Table matrix: frame + header band + row/column rules
                drawRoundRect(
                    color = color,
                    topLeft = Offset(inset, inset),
                    size = Size(w - sw, h - sw),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
                drawLine(color, Offset(inset, h * 0.36f), Offset(w - inset, h * 0.36f), sw * 0.9f)
                drawLine(color, Offset(w * 0.5f, h * 0.36f), Offset(w * 0.5f, h - inset), sw * 0.9f)
                drawLine(color, Offset(inset, h * 0.68f), Offset(w - inset, h * 0.68f), sw * 0.9f)
            }

            MainNavTab.TIMETABLE -> {
                // Calendar: frame, header band, binder rings, day dots
                drawRoundRect(
                    color = color,
                    topLeft = Offset(inset, inset),
                    size = Size(w - sw, h - sw),
                    cornerRadius = CornerRadius(r, r),
                    style = stroke
                )
                drawLine(color, Offset(inset, h * 0.36f), Offset(w - inset, h * 0.36f), sw * 0.9f)
                drawLine(color, Offset(w * 0.32f, 0f), Offset(w * 0.32f, h * 0.20f), sw, StrokeCap.Round)
                drawLine(color, Offset(w * 0.68f, 0f), Offset(w * 0.68f, h * 0.20f), sw, StrokeCap.Round)
                listOf(0.28f, 0.50f, 0.72f).forEach { x ->
                    drawCircle(color, radius = sw * 0.6f, center = Offset(w * x, h * 0.60f))
                }
            }

            MainNavTab.PROFILE -> {
                // Person: head circle + shoulders
                drawCircle(
                    color = color,
                    radius = w * 0.19f,
                    center = Offset(w * 0.5f, h * 0.30f),
                    style = Stroke(width = sw)
                )
                val shoulders = Path().apply {
                    moveTo(w * 0.16f, h * 0.88f)
                    quadraticTo(w * 0.17f, h * 0.60f, w * 0.5f, h * 0.60f)
                    quadraticTo(w * 0.83f, h * 0.60f, w * 0.84f, h * 0.88f)
                }
                drawPath(shoulders, color, style = stroke)
            }
        }
    }
}
