package com.vignan.tracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


private val Mono = FontFamily.Monospace
private val Sans = FontFamily.SansSerif

private val HoloInk = Color(0xFF0C0D0F)
private val HoloInkTop = Color(0xFF17191D)
private val HoloText = Color(0xFFF3F4F6)
private val HoloMuted = Color(0xFF9AA0A9)

/**
 * A collectible that responds to the phone's own movement.
 *
 * The card turns a few degrees toward the tilt, a soft glare slides across it,
 * a thin metallic edge rotates around the border and the guilloche lines drift
 * the opposite way for parallax. All of it is read in draw/graphics lambdas, so
 * the sensor never forces a recomposition. With motion off, or no sensor, the
 * card simply rests with a fixed highlight.
 */
@Composable
fun HoloHero(data: ProfileHeroData, modifier: Modifier, active: Boolean) {
    val tilt = rememberDeviceTilt(enabled = active)
    val accent = attendanceAccent(data)
    val cardShape = RoundedCornerShape(24.dp)

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .aspectRatio(0.66f)
                .graphicsLayer {
                    val t = tilt.value
                    rotationY = t.x * 13f
                    rotationX = -t.y * 13f
                    cameraDistance = 16f * density
                    shadowElevation = 14.dp.toPx()
                    shape = cardShape
                    clip = false
                }
                .clip(cardShape)
                .background(Brush.verticalGradient(listOf(HoloInkTop, HoloInk)))
                .drawWithCache {
                    // Pre-build concentric guilloche rings once and translate with parallax.
                    val ringStroke = Stroke(1f)
                    val ringColor = TitaniumSilver.copy(alpha = 0.07f)
                    val w = size.width
                    val h = size.height
                    val radii = buildList {
                        var r = 24f
                        while (r < w * 1.15f) {
                            add(r)
                            r += 18f
                        }
                    }
                    val cx = w * 0.5f
                    val cy = h * 0.34f
                    onDrawBehind {
                        val t = tilt.value
                        translate(left = -t.x * w * 0.05f, top = -t.y * h * 0.05f) {
                            val center = Offset(cx, cy)
                            radii.forEach { r ->
                                drawCircle(ringColor, r, center, style = ringStroke)
                            }
                        }
                    }
                }
                .drawWithTiltFoil(tilt)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "VIGNAN", color = HoloMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    fontFamily = Mono, letterSpacing = 3.sp
                )
                Text(
                    data.admissionNo?.let { "No. $it" } ?: "STUDENT", color = HoloMuted, fontSize = 10.sp,
                    fontFamily = Mono, letterSpacing = 1.sp
                )
            }

            Box(
                modifier = Modifier.graphicsLayer {
                    val t = tilt.value
                    translationX = t.x * 7.dp.toPx()
                    translationY = t.y * 7.dp.toPx()
                },
                contentAlignment = Alignment.Center
            ) {
                Monogram(
                    initials = data.initials, size = 92.dp, ring = accent, ringWidth = 2.dp,
                    textColor = HoloText, background = Color(0xFF14161A)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    data.name, color = HoloText, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = Sans, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 25.sp
                )
                Text(data.rollNo, color = HoloMuted, fontSize = 12.sp, fontFamily = Mono)
                Text(
                    data.courseLine, color = HoloMuted, fontSize = 11.sp, fontFamily = Sans,
                    textAlign = TextAlign.Center, maxLines = 2
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(12.dp))
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoloStat("ATT.", if (data.hasAttendance) formatPercentage(data.pct) else "—", accent, Modifier.weight(1f))
                HoloStat(
                    "BACKLOGS", data.backlogs,
                    if (data.backlogsClear) TrackerColors.SafeEmerald else TrackerColors.DangerRose,
                    Modifier.weight(1f)
                )
                HoloStat(
                    "DUES", if (data.isDue) data.dueLabel else "₹0",
                    if (data.isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald,
                    Modifier.weight(1.2f)
                )
            }
        }
    }
}

/** Metallic edge and a sliding glare, cached in drawWithCache and translated by [tilt]. */
private fun Modifier.drawWithTiltFoil(
    tilt: androidx.compose.runtime.State<Offset>
): Modifier = this.drawWithCache {
    val w = size.width
    val h = size.height
    val radius = 24.dp.toPx()
    val poolRadius = w * 0.75f
    val glareBrush = Brush.linearGradient(
        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.09f), TitaniumHighlight.copy(alpha = 0.06f), Color.Transparent),
        start = Offset(w * 0.05f, 0f),
        end = Offset(w * 0.65f, h)
    )
    val poolBrush = Brush.radialGradient(
        colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
        center = Offset.Zero,
        radius = poolRadius
    )
    val rimBrush = Brush.linearGradient(
        listOf(
            TitaniumSilver.copy(alpha = 0.40f),
            TitaniumHighlight.copy(alpha = 0.25f),
            TitaniumSilver.copy(alpha = 0.18f),
        )
    )
    val rimStroke = Stroke(1.2.dp.toPx())
    val corner = CornerRadius(radius)

    onDrawWithContent {
        drawContent()
        val t = tilt.value
        translate(left = -t.x * w * 0.9f, top = -t.y * h * 0.4f) {
            drawRect(brush = glareBrush, topLeft = Offset(-w, -h), size = Size(w * 3f, h * 3f))
        }
        translate(left = w * (0.5f + t.x * 0.5f), top = h * (0.3f + t.y * 0.5f)) {
            drawCircle(brush = poolBrush, radius = poolRadius, center = Offset.Zero)
        }
        drawRoundRect(brush = rimBrush, cornerRadius = corner, style = rimStroke)
    }
}

@Composable
private fun HoloStat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = HoloMuted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, fontFamily = Sans, letterSpacing = 1.2.sp, maxLines = 1)
        Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Sans, maxLines = 1, softWrap = false)
    }
}

// ============================================================================
// Poster
// ============================================================================

@Composable
fun PosterHero(data: ProfileHeroData, modifier: Modifier, interactive: Boolean) {
    val accent = attendanceAccent(data)
    val words = data.name.trim().split(" ").filter { it.isNotBlank() }
    val top = words.firstOrNull() ?: data.name
    val bottom = words.drop(1).joinToString(" ")
    val bandText = remember(data) {
        listOfNotNull(data.rollNo, data.admissionNo?.let { "ADM $it" }, data.semester.takeIf { it != "—" }, data.entrance, data.seatType)
            .joinToString("  ✦  ").uppercase() + "  ✦  "
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(TrackerColors.SurfaceCard)
            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(22.dp))
    ) {
        // Size the type from the width and the longest word, so a long name
        // shrinks instead of clipping.
        val longest = maxOf(top.length, bottom.split(" ").maxOfOrNull { it.length } ?: 0).coerceAtLeast(5)
        val nameSize = ((maxWidth.value - 40f) / (longest * 0.64f)).coerceIn(40f, 92f)

        Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp)) {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Text(
                    top.uppercase(),
                    style = TextStyle(
                        color = TrackerColors.TextPrimary,
                        drawStyle = Stroke(width = 3f),
                        fontSize = nameSize.sp,
                        lineHeight = (nameSize * 0.9f).sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = Sans,
                        letterSpacing = (-nameSize * 0.04f).sp
                    ),
                    maxLines = 1, softWrap = false
                )
                if (bottom.isNotBlank()) {
                    Text(
                        bottom.uppercase(),
                        color = TrackerColors.TextPrimary,
                        fontSize = nameSize.sp,
                        lineHeight = (nameSize * 0.9f).sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = Sans,
                        letterSpacing = (-nameSize * 0.04f).sp,
                        maxLines = 1, softWrap = false
                    )
                }
            }

            // Tilted band; the text drifts when motion is on and is simply
            // clipped when it is off.
            Box(
                modifier = Modifier
                    .padding(vertical = 22.dp)
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = -3f; scaleX = 1.08f }
                    .background(accent)
                    .padding(vertical = 9.dp)
            ) {
                Text(
                    text = bandText + bandText + bandText,
                    color = TrackerColors.PureBlack,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = Mono,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = if (motionAnimates()) {
                        Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 36.dp, spacing = androidx.compose.foundation.MarqueeSpacing(0.dp))
                    } else Modifier
                )
            }

            Column(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column {
                    Text(
                        text = if (data.hasAttendance) formatPercentage(data.pct) else "—",
                        color = accent, fontSize = 62.sp, lineHeight = 64.sp,
                        fontWeight = FontWeight.Black, fontFamily = Sans,
                        letterSpacing = (-2).sp, maxLines = 1, softWrap = false
                    )
                    Text(
                        text = if (data.hasAttendance) "${data.attended} OF ${data.held} CLASSES ATTENDED" else "REGISTER ACTIVE",
                        color = TrackerColors.TextSecondary, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, fontFamily = Mono, letterSpacing = 1.2.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PosterFigure("BACKLOGS", data.backlogs, if (data.backlogsClear) "Clear record" else "Pending",
                        if (data.backlogsClear) TrackerColors.SafeEmerald else TrackerColors.DangerRose, Modifier.weight(0.8f))
                    PosterFigure("FEE DUES", if (data.isDue) data.dueLabel else "₹0", if (data.isDue) "Pending" else "Settled",
                        if (data.isDue) TrackerColors.WarningAmber else TrackerColors.SafeEmerald, Modifier.weight(1.2f))
                }
                Text(
                    data.courseLine, color = TrackerColors.TextSecondary, fontSize = 12.sp,
                    fontWeight = FontWeight.Medium, fontFamily = Sans, maxLines = 2
                )
                RollLine(data, interactive)
            }
        }
    }
}

@Composable
private fun PosterFigure(label: String, value: String, caption: String, color: Color, modifier: Modifier) {
    Column(modifier = modifier) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(color))
        Spacer(Modifier.height(8.dp))
        CaptionLabel(label)
        Text(
            value, color = TrackerColors.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Black,
            fontFamily = Sans, maxLines = 1, softWrap = false
        )
        Text(caption, color = TrackerColors.TextMuted, fontSize = 11.sp, fontFamily = Sans)
    }
}
