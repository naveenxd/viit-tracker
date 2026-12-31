package com.vignan.tracker

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LoginScreen(
    rollNumber: String,
    onRollNumberChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    isPasswordVisible: Boolean,
    onTogglePasswordVisibility: () -> Unit,
    rememberMe: Boolean = true,
    onRememberMeChange: (Boolean) -> Unit = {},
    isLoading: Boolean,
    errorMessage: String? = null,
    onSubmit: () -> Unit
) {
    val scrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current
    val passwordFocusRequester = remember { FocusRequester() }
    val look = LocalAppLook.current
    val spec = lookSpecOf(look)
    val fonts = rememberLookFonts(look)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TrackerColors.PureBlack)
            .appBackdrop()
            .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.height(if (look == ProfileStyle.COVER || look == ProfileStyle.POSTER) 28.dp else 64.dp))

        // Distinct hero lockup matching each active app look
        when (look) {
            ProfileStyle.CLASSIC -> {
                Text(
                    text = "●  VIGNAN'S IIT",
                    color = TrackerColors.SafeEmerald,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.6.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Attendance\nLedger",
                    color = TrackerColors.TextPrimary,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Normal,
                    fontFamily = FontFamily.Serif,
                    lineHeight = 44.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Portal attendance, safe skips & register — offline-first.",
                    color = TrackerColors.TextMuted,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }
            ProfileStyle.COVER -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF1F232A), Color(0xFF111317))))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(26.dp))
                        .padding(horizontal = 20.dp, vertical = 28.dp)
                ) {
                    Text(
                        text = "●  SAFE-BUNK COMPANION",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.6.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Know before\nyou skip.",
                        color = Color(0xFFF4F4F5),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        lineHeight = 36.sp,
                        letterSpacing = (-1.2).sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Your VIIT portal, rebuilt for speed.",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }
            ProfileStyle.WALLET -> {
                var tearCenterY by remember { mutableStateOf(-1f) }
                val ticketShape = remember {
                    TicketCardShape(cornerRadius = 18.dp, notchRadius = 10.dp, notchY = { tearCenterY })
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ticketShape)
                        .background(TrackerColors.SurfaceCard)
                        .border(1.dp, TrackerColors.HairlineBorderLight, ticketShape)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "BOARDING PASS · PORTAL",
                            color = TrackerColors.TextMuted,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("VIIT", color = TrackerColors.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.SansSerif)
                                Text("CAMPUS", color = TrackerColors.TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                            Text("─────▸", color = TrackerColors.TextMuted, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${AppSettings.targetPct.toInt()}%", color = TrackerColors.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.SansSerif)
                                Text("TARGET", color = TrackerColors.TextMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    TicketTearLine(onCenterY = { tearCenterY = it })
                    CompactBarcodeStrip(
                        code = "VIIT-TRACKER",
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                    )
                }
            }
            ProfileStyle.POSTER -> {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(TrackerColors.PrimaryWhite)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "VIIT · UNOFFICIAL",
                        color = TrackerColors.PureBlack,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "TRACK\nEVERY\nCLASS.",
                    color = TrackerColors.TextPrimary,
                    fontSize = 68.sp,
                    fontWeight = fonts.displayWeight,
                    fontFamily = fonts.display,
                    lineHeight = 64.sp,
                    letterSpacing = 0.5.sp
                )
            }
            ProfileStyle.LANYARD -> {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(TrackerColors.SurfaceElevated)
                            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(TrackerColors.SurfaceCard)
                            .border(1.dp, TrackerColors.HairlineBorderLight, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TrackerColors.PrimaryWhite)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(TrackerColors.PureBlack.copy(alpha = 0.25f))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("VIGNAN'S IIT", color = TrackerColors.PureBlack.copy(alpha = 0.65f), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 1.2.sp)
                                    Text("Student Check-In", color = TrackerColors.PureBlack, fontSize = 20.sp, fontWeight = FontWeight.Black, fontFamily = fonts.display)
                                }
                                Text("ID", color = TrackerColors.PureBlack, fontSize = 11.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                            }
                        }
                        Text(
                            text = "Sign in with your portal roll number to load your live attendance badge.",
                            color = TrackerColors.TextSecondary,
                            fontSize = 12.sp,
                            fontFamily = fonts.body,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            ProfileStyle.FLIP -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .lookCard(tier = LookSurfaceTier.HERO, look = ProfileStyle.FLIP)
                        .padding(18.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("01/ PORTAL DECK", color = TrackerColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp)
                        Text("LOCAL VAULT", color = TrackerColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("viit-tracker", color = TrackerColors.TextPrimary, fontSize = 32.sp, fontWeight = fonts.displayWeight, fontFamily = fonts.display, letterSpacing = (-0.8).sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Precision attendance, instant projections, zero cloud storage.", color = TrackerColors.TextMuted, fontSize = 12.sp, fontFamily = FontFamily.SansSerif)
                }
            }
            ProfileStyle.HOLO -> {
                val isLight = TrackerColors.isLight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .lookCard(tier = LookSurfaceTier.HERO, look = ProfileStyle.HOLO)
                        .padding(20.dp)
                ) {
                    Text(
                        text = "TITANIUM · PORTAL",
                        color = TrackerColors.TextSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.6.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "viit-tracker",
                        color = TrackerColors.TextPrimary,
                        fontSize = 34.sp,
                        fontWeight = fonts.displayWeight,
                        fontFamily = fonts.display,
                        letterSpacing = (-1).sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Smoked titanium edition · Encrypted on device.",
                        color = if (isLight) TrackerColors.TextSecondary else TrackerColors.TextMuted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Sign-in form styled with the active app look
        LookFeatureCard(
            tag = "PORTAL ACCESS",
            headerTrailing = "VIIT",
            look = look
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Inline Error
            if (!errorMessage.isNullOrBlank()) {
                val errShape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).chipRadius)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(errShape)
                        .background(TrackerColors.DangerRoseSubtle)
                        .border(1.dp, TrackerColors.DangerRose.copy(alpha = 0.25f), errShape)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(TrackerColors.DangerRose)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = errorMessage,
                        color = TrackerColors.TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }

            // Roll Number
            AuthField(
                label = "REGISTRATION NUMBER",
                value = rollNumber,
                onValueChange = { onRollNumberChange(it.uppercase().trim()) },
                placeholder = "e.g. 22B91A0501",
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = TrackerColors.TextPrimary
                ),
                trailing = {
                    if (rollNumber.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .pressClickable { onRollNumberChange("") }
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "✕", color = TrackerColors.TextMuted, fontSize = 12.sp)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { passwordFocusRequester.requestFocus() }
                )
            )

            // Password
            AuthField(
                label = "PASSWORD",
                value = password,
                onValueChange = onPasswordChange,
                placeholder = "Portal password",
                modifier = Modifier.focusRequester(passwordFocusRequester),
                textStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.sp,
                    color = TrackerColors.TextPrimary
                ),
                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailing = {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .pressClickable { onTogglePasswordVisibility() }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEyeIcon(
                            isVisible = isPasswordVisible,
                            color = if (isPasswordVisible) TrackerColors.TextSecondary else TrackerColors.TextMuted
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus()
                    onSubmit()
                })
            )

            // Keep Me Logged In
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(pressedScale = 0.99f) { onRememberMeChange(!rememberMe) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CleanCheckbox(
                    checked = rememberMe,
                    onCheckedChange = onRememberMeChange
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Keep me signed in",
                    color = TrackerColors.TextMuted,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }

            // Sign In Button
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSubmit()
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(spec.insetRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TrackerColors.PrimaryWhite,
                    contentColor = TrackerColors.PureBlack,
                    disabledContainerColor = TrackerColors.SurfaceElevated,
                    disabledContentColor = TrackerColors.TextMuted
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        color = TrackerColors.PureBlack,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (spec.isSharpEditorial) "SIGNING IN…" else "Signing in…",
                        color = TrackerColors.PureBlack,
                        fontSize = 13.sp,
                        fontWeight = if (spec.isSharpEditorial) FontWeight.Black else FontWeight.SemiBold,
                        fontFamily = if (look == ProfileStyle.WALLET || look == ProfileStyle.FLIP) FontFamily.Monospace else FontFamily.SansSerif
                    )
                } else {
                    Text(
                        text = if (spec.isSharpEditorial) "SIGN IN" else "Sign in",
                        color = TrackerColors.PureBlack,
                        fontSize = 13.sp,
                        fontWeight = if (spec.isSharpEditorial) FontWeight.Black else FontWeight.SemiBold,
                        fontFamily = if (look == ProfileStyle.WALLET || look == ProfileStyle.FLIP) FontFamily.Monospace else FontFamily.SansSerif
                    )
                }
            }
            }
        }

        Spacer(modifier = Modifier.height(36.dp))
        FooterBadge()
        Spacer(modifier = Modifier.height(24.dp))
    }
}

// ---------------------------------------------------------------- Auth Field

@Composable
private fun AuthField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle,
    trailing: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = TrackerColors.TextMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            trailingIcon = trailing,
            placeholder = {
                Text(
                    text = placeholder,
                    color = TrackerColors.TextSubtle,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif
                )
            },
            textStyle = textStyle,
            visualTransformation = visualTransformation,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = TrackerColors.SurfaceInput,
                unfocusedContainerColor = TrackerColors.SurfaceInput,
                focusedBorderColor = TrackerColors.BorderFocused,
                unfocusedBorderColor = TrackerColors.HairlineBorder,
                focusedTextColor = TrackerColors.TextPrimary,
                unfocusedTextColor = TrackerColors.TextPrimary,
                cursorColor = TrackerColors.TextPrimary
            ),
            shape = RoundedCornerShape(lookSpecOf(LocalAppLook.current).insetRadius),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions
        )
    }
}

// ---------------------------------------------------------------- Clean Checkbox

@Composable
internal fun CleanCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (checked) TrackerColors.PrimaryWhite else TrackerColors.SurfaceInput,
        animationSpec = tween(durationMillis = 150),
        label = "checkboxBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) TrackerColors.PrimaryWhite else TrackerColors.HairlineBorderLight,
        animationSpec = tween(durationMillis = 150),
        label = "checkboxBorder"
    )

    val checkboxRadius = if (lookSpecOf(LocalAppLook.current).isSharpEditorial) 2.dp else 4.dp
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(RoundedCornerShape(checkboxRadius))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(checkboxRadius))
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Canvas(modifier = Modifier.size(10.dp)) {
                val w = size.width
                val h = size.height
                val strokeW = 1.8.dp.toPx()
                val checkPath = Path().apply {
                    moveTo(w * 0.15f, h * 0.52f)
                    lineTo(w * 0.42f, h * 0.82f)
                    lineTo(w * 0.88f, h * 0.22f)
                }
                drawPath(
                    path = checkPath,
                    color = TrackerColors.PureBlack,
                    style = Stroke(
                        width = strokeW,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}
