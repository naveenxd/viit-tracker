package com.vignan.tracker

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color

/**
 * The looks offered in Settings.
 *
 * [SYSTEM] is the default: the device's own dark-mode setting decides,
 * resolving to [DARK] or [LIGHT]. The true-black variant is not a fourth mode
 * — it is [AppSettings.amoledDark], a modifier that applies to whichever dark
 * appearance is in force, so it can never be picked while light is showing.
 *
 * [DARK] keeps the same structure as the true-black look but lifts every
 * surface a visible step off the page — the way most consumer apps render dark
 * mode — so cards read as cards without a bright accent. [LIGHT] is
 * deliberately not white-on-white: a soft grey page under off-white cards,
 * with the accent inverted to ink.
 */
enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System default"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        /**
         * Unknown or missing ids fall back to the default. "amoled" is a
         * leftover from when the true-black look was its own mode: it maps to
         * [DARK], and [AppSettings] turns the modifier on for it.
         */
        fun fromId(id: String?): ThemeMode = when (id) {
            LIGHT.id -> LIGHT
            DARK.id, "amoled" -> DARK
            else -> SYSTEM
        }
    }
}

/**
 * One complete set of the app's colour tokens.
 *
 * The tokens keep their original names for the ~300 call sites that already
 * use them; what each name means is a *role*, not a literal colour:
 *
 *   pureBlack        furthest-back surface — the page background
 *   surfaceDark      a standard card sitting on the page
 *   surfaceCard      a card lifted one more step (hero blocks)
 *   surfaceElevated  inset strips, chips and controls *inside* a card
 *   surfaceInput     text fields and dropdowns
 *   primaryWhite     the strongest accent (filled buttons, selected pills,
 *                    progress fill) — inverted to ink in light mode
 *   textPrimary..    body → decorative, in descending emphasis
 *   safeEmerald / warningAmber / dangerRose  verdict colours + their tints
 *
 * Each mode is written out in full rather than derived by transforming the
 * dark palette: light mode needs darker status hues and an inverted accent,
 * which no blanket filter produces.
 */
internal data class Palette(
    val isLight: Boolean,
    val pureBlack: Color,
    val surfaceDark: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val surfaceInput: Color,
    val hairlineBorder: Color,
    val hairlineBorderLight: Color,
    val borderFocused: Color,
    val primaryWhite: Color,
    val primaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textSubtle: Color,
    val safeEmerald: Color,
    val safeEmeraldSubtle: Color,
    val warningAmber: Color,
    val warningAmberSubtle: Color,
    val dangerRose: Color,
    val dangerRoseSubtle: Color
)

/** True black — opt-in on top of the dark look. Every surface sits within 0x00–0x17. */
private val AmoledPalette = Palette(
    isLight = false,
    pureBlack = Color(0xFF000000),
    surfaceDark = Color(0xFF0A0A0A),
    surfaceCard = Color(0xFF111111),
    surfaceElevated = Color(0xFF171717),
    surfaceInput = Color(0xFF0D0D0D),
    hairlineBorder = Color(0xFF1C1C1C),
    hairlineBorderLight = Color(0xFF282828),
    borderFocused = Color(0xFF424242),
    primaryWhite = Color(0xFFFFFFFF),
    primaryAccent = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFEDEDED),
    textSecondary = Color(0xFFA8A8A8),
    textMuted = Color(0xFF8A8A8A),
    textSubtle = Color(0xFF666666),
    safeEmerald = Color(0xFF22C55E),
    safeEmeraldSubtle = Color(0x1722C55E),
    warningAmber = Color(0xFFF59E0B),
    warningAmberSubtle = Color(0x1FF59E0B),
    dangerRose = Color(0xFFEF4444),
    dangerRoseSubtle = Color(0x17EF4444)
)

/**
 * Restrained look-specific palette factory.
 *
 * Every look gets its own subtle tonal ink/surface ramp (warm paper for Classic,
 * quiet charcoal for Cover, matte slate for Lanyard, precision graphite for Flip,
 * stone/titanium for Wallet, smoked titanium for Holo, pure ink/bone for Poster)
 * without loud neon accents or unreadable low-contrast gimmicks.
 */
internal fun resolvePalette(
    style: ProfileStyle,
    isDark: Boolean,
    amoledDark: Boolean,
): Palette {
    if (!isDark) {
        return when (style) {
            ProfileStyle.CLASSIC -> LightPalette.copy(
                pureBlack = Color(0xFFF5F2EA),
                surfaceDark = Color(0xFFFCFAF5),
                surfaceCard = Color(0xFFFFFEFA),
                surfaceElevated = Color(0xFFEDE8DC),
                surfaceInput = Color(0xFFFAF7F0),
                hairlineBorder = Color(0xFFDBD4C4),
                hairlineBorderLight = Color(0xFFC9C0AD),
                primaryWhite = Color(0xFF1B1915),
                primaryAccent = Color(0xFF1B1915),
                textPrimary = Color(0xFF1B1915),
            )
            ProfileStyle.COVER -> LightPalette.copy(
                pureBlack = Color(0xFFEFF0F3),
                surfaceDark = Color(0xFFFFFFFF),
                surfaceCard = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFF4F5F7),
                hairlineBorder = Color(0xFFDFE2E8),
                hairlineBorderLight = Color(0xFFCFD4DD),
            )
            ProfileStyle.LANYARD -> LightPalette.copy(
                pureBlack = Color(0xFFECEEF1),
                surfaceDark = Color(0xFFFFFFFF),
                surfaceCard = Color(0xFFFAFBFD),
                surfaceElevated = Color(0xFFE8EAEE),
                hairlineBorder = Color(0xFFD5D9E0),
                hairlineBorderLight = Color(0xFFC2C8D2),
            )
            ProfileStyle.FLIP -> LightPalette.copy(
                pureBlack = Color(0xFFF0F0F2),
                surfaceDark = Color(0xFFFFFFFF),
                surfaceCard = Color(0xFFFCFCFD),
                surfaceElevated = Color(0xFFE8E8EC),
                hairlineBorder = Color(0xFFDADADF),
                hairlineBorderLight = Color(0xFFC6C6CE),
            )
            ProfileStyle.WALLET -> LightPalette.copy(
                pureBlack = Color(0xFFEAE8E3),
                surfaceDark = Color(0xFFFCFBF9),
                surfaceCard = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE5E2DA),
                surfaceInput = Color(0xFFF8F6F1),
                hairlineBorder = Color(0xFFD4CFC4),
                hairlineBorderLight = Color(0xFFC1BBB0),
                primaryWhite = Color(0xFF141413),
                primaryAccent = Color(0xFF141413),
                textPrimary = Color(0xFF141413),
            )
            ProfileStyle.HOLO -> LightPalette.copy(
                pureBlack = Color(0xFFECEFF2),
                surfaceDark = Color(0xFFF6F8FA),
                surfaceCard = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFE2E8F0),
                surfaceInput = Color(0xFFF3F6F9),
                hairlineBorder = Color(0xFFCFD6E0),
                hairlineBorderLight = Color(0xFFBAC3D0),
                primaryWhite = Color(0xFF0F172A),
                primaryAccent = Color(0xFF0F172A),
                textPrimary = Color(0xFF0F172A),
            )
            ProfileStyle.POSTER -> LightPalette.copy(
                pureBlack = Color(0xFFF2F0EA),
                surfaceDark = Color(0xFFFAF9F5),
                surfaceCard = Color(0xFFFFFFFF),
                surfaceElevated = Color(0xFFEAE7DF),
                surfaceInput = Color(0xFFF7F5EF),
                hairlineBorder = Color(0xFFCAC5B9),
                hairlineBorderLight = Color(0xFF141414),
                borderFocused = Color(0xFF141414),
                primaryWhite = Color(0xFF141414),
                primaryAccent = Color(0xFF141414),
                textPrimary = Color(0xFF141414),
            )
        }
    }

    if (amoledDark) {
        return when (style) {
            ProfileStyle.CLASSIC -> AmoledPalette.copy(
                textPrimary = Color(0xFFF3EFE6),
                primaryWhite = Color(0xFFF3EFE6),
                primaryAccent = Color(0xFFF3EFE6),
                hairlineBorder = Color(0xFF23201B),
                hairlineBorderLight = Color(0xFF332E26),
            )
            ProfileStyle.HOLO -> AmoledPalette.copy(
                surfaceDark = Color(0xFF0B0D10),
                surfaceCard = Color(0xFF111419),
                surfaceElevated = Color(0xFF181C22),
                hairlineBorder = Color(0xFF232933),
                hairlineBorderLight = Color(0xFF323B48),
            )
            ProfileStyle.POSTER -> AmoledPalette.copy(
                textPrimary = Color(0xFFF4F4EF),
                primaryWhite = Color(0xFFF4F4EF),
                primaryAccent = Color(0xFFF4F4EF),
                hairlineBorder = Color(0xFF2B2B27),
                hairlineBorderLight = Color(0xFFBDBDB4),
            )
            else -> AmoledPalette
        }
    }

    return when (style) {
        ProfileStyle.CLASSIC -> DarkPalette.copy(
            pureBlack = Color(0xFF100F0D),
            surfaceDark = Color(0xFF171613),
            surfaceCard = Color(0xFF1C1A17),
            surfaceElevated = Color(0xFF24221D),
            surfaceInput = Color(0xFF141310),
            hairlineBorder = Color(0xFF2B2822),
            hairlineBorderLight = Color(0xFF3B362D),
            borderFocused = Color(0xFF5A5346),
            primaryWhite = Color(0xFFF3EFE6),
            primaryAccent = Color(0xFFF3EFE6),
            textPrimary = Color(0xFFF3EFE6),
        )
        ProfileStyle.COVER -> DarkPalette.copy(
            pureBlack = Color(0xFF0C0D0F),
            surfaceDark = Color(0xFF141619),
            surfaceCard = Color(0xFF1A1D22),
            surfaceElevated = Color(0xFF22262C),
            surfaceInput = Color(0xFF111316),
            hairlineBorder = Color(0xFF252930),
            hairlineBorderLight = Color(0xFF343A44),
        )
        ProfileStyle.LANYARD -> DarkPalette.copy(
            pureBlack = Color(0xFF0D0E10),
            surfaceDark = Color(0xFF15171A),
            surfaceCard = Color(0xFF1B1E23),
            surfaceElevated = Color(0xFF24282F),
            surfaceInput = Color(0xFF121417),
            hairlineBorder = Color(0xFF2A2E36),
            hairlineBorderLight = Color(0xFF3B414D),
        )
        ProfileStyle.FLIP -> DarkPalette.copy(
            pureBlack = Color(0xFF0C0C0D),
            surfaceDark = Color(0xFF141416),
            surfaceCard = Color(0xFF1A1A1D),
            surfaceElevated = Color(0xFF232327),
            surfaceInput = Color(0xFF111113),
            hairlineBorder = Color(0xFF2C2C32),
            hairlineBorderLight = Color(0xFF3D3D46),
        )
        ProfileStyle.WALLET -> DarkPalette.copy(
            pureBlack = Color(0xFF0B0B0C),
            surfaceDark = Color(0xFF141416),
            surfaceCard = Color(0xFF1A1A1C),
            surfaceElevated = Color(0xFF232326),
            surfaceInput = Color(0xFF111112),
            hairlineBorder = Color(0xFF2B2B2F),
            hairlineBorderLight = Color(0xFF3D3D43),
            primaryWhite = Color(0xFFF4F4F2),
            primaryAccent = Color(0xFFF4F4F2),
            textPrimary = Color(0xFFF4F4F2),
        )
        ProfileStyle.HOLO -> DarkPalette.copy(
            pureBlack = Color(0xFF090A0C),
            surfaceDark = Color(0xFF121418),
            surfaceCard = Color(0xFF181B21),
            surfaceElevated = Color(0xFF21252D),
            surfaceInput = Color(0xFF0F1115),
            hairlineBorder = Color(0xFF282F3B),
            hairlineBorderLight = Color(0xFF3A4454),
            primaryWhite = Color(0xFFE8EDF3),
            primaryAccent = Color(0xFFE8EDF3),
            textPrimary = Color(0xFFF1F5F9),
        )
        ProfileStyle.POSTER -> DarkPalette.copy(
            pureBlack = Color(0xFF0A0A0A),
            surfaceDark = Color(0xFF121212),
            surfaceCard = Color(0xFF171717),
            surfaceElevated = Color(0xFF222222),
            surfaceInput = Color(0xFF0F0F0F),
            hairlineBorder = Color(0xFF33332E),
            hairlineBorderLight = Color(0xFFD5D5CE),
            borderFocused = Color(0xFFF4F4EF),
            primaryWhite = Color(0xFFF4F4EF),
            primaryAccent = Color(0xFFF4F4EF),
            textPrimary = Color(0xFFF4F4EF),
        )
    }
}

/**
 * The palette in force.
 *
 * Combines the active [ProfileStyle] with the dark/light appearance and the
 * opt-in true-black modifier so every `TrackerColors.*` token stays coherent.
 */
private fun activePalette(): Palette = resolvePalette(
    style = AppSettings.profileStyle,
    isDark = AppSettings.isDarkNow,
    amoledDark = AppSettings.amoledDark,
)

/**
 * Ordinary dark mode: a soft-black page (#0E0E0F) under grey cards, with
 * hairlines bright enough to be seen. Same hues as AMOLED, so nothing else in
 * the app has to move — only the elevation ladder changes.
 */
private val DarkPalette = Palette(
    isLight = false,
    pureBlack = Color(0xFF0E0E0F),
    surfaceDark = Color(0xFF1A1A1C),
    surfaceCard = Color(0xFF202023),
    surfaceElevated = Color(0xFF27272A),
    surfaceInput = Color(0xFF161618),
    hairlineBorder = Color(0xFF2C2C30),
    hairlineBorderLight = Color(0xFF3A3A3F),
    borderFocused = Color(0xFF54545A),
    primaryWhite = Color(0xFFFFFFFF),
    primaryAccent = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFF2F2F3),
    textSecondary = Color(0xFFB0B0B4),
    textMuted = Color(0xFF8B8B90),
    textSubtle = Color(0xFF6B6B70),
    safeEmerald = Color(0xFF22C55E),
    safeEmeraldSubtle = Color(0x1522C55E),
    warningAmber = Color(0xFFF59E0B),
    warningAmberSubtle = Color(0x1FF59E0B),
    dangerRose = Color(0xFFEF4444),
    dangerRoseSubtle = Color(0x15EF4444)
)

/**
 * Light mode without the glare: a cool grey page (#F3F4F6) rather than white,
 * near-white but never #FFFFFF cards, and ink (#17191D) wherever the dark
 * themes use white. Status hues drop to their 600/700 weights so they still
 * clear 4.5:1 on a light card.
 *
 * Contrast on the card surface (#FCFCFD):
 *   ink accent ~15:1 · textPrimary ~15:1 · textSecondary ~7.6:1
 *   textMuted ~5.0:1 · textSubtle ~3.3:1 (decorative)
 *   emerald ~4.7:1 · amber ~5.0:1 · rose ~4.4:1
 */
private val LightPalette = Palette(
    isLight = true,
    pureBlack = Color(0xFFF3F4F6),
    surfaceDark = Color(0xFFFCFCFD),
    surfaceCard = Color(0xFFFEFEFE),
    surfaceElevated = Color(0xFFEDEFF2),
    surfaceInput = Color(0xFFFDFDFE),
    hairlineBorder = Color(0xFFE3E6EA),
    hairlineBorderLight = Color(0xFFD5D9DF),
    borderFocused = Color(0xFF9AA1AB),
    primaryWhite = Color(0xFF17191D),
    primaryAccent = Color(0xFF17191D),
    textPrimary = Color(0xFF191C20),
    textSecondary = Color(0xFF4F555E),
    textMuted = Color(0xFF6C727B),
    textSubtle = Color(0xFF8A9099),
    safeEmerald = Color(0xFF15803D),
    safeEmeraldSubtle = Color(0x1F15803D),
    warningAmber = Color(0xFFB45309),
    warningAmberSubtle = Color(0x1FB45309),
    dangerRose = Color(0xFFDC2626),
    dangerRoseSubtle = Color(0x1FDC2626)
)

/**
 * The palette in force.
 *
 * These used to be plain `val`s on a singleton. They are getters now because
 * the mode is Compose state ([AppSettings.themeMode]) and the look is
 * [AppSettings.profileStyle]: reading a token inside a composition subscribes
 * that composable to both theme and style changes — including canvas glyphs,
 * which re-read their colours in the draw phase.
 */
object TrackerColors {
    private val palette: Palette
        get() = activePalette()

    val isLight: Boolean get() = palette.isLight

    // Backgrounds
    val PureBlack: Color get() = palette.pureBlack
    val SurfaceDark: Color get() = palette.surfaceDark
    val SurfaceCard: Color get() = palette.surfaceCard
    val SurfaceElevated: Color get() = palette.surfaceElevated
    val SurfaceInput: Color get() = palette.surfaceInput

    // Borders
    val HairlineBorder: Color get() = palette.hairlineBorder
    val HairlineBorderLight: Color get() = palette.hairlineBorderLight
    val BorderFocused: Color get() = palette.borderFocused

    // Accent + text
    val PrimaryWhite: Color get() = palette.primaryWhite
    val PrimaryAccent: Color get() = palette.primaryAccent
    val TextPrimary: Color get() = palette.textPrimary
    val TextSecondary: Color get() = palette.textSecondary
    val TextMuted: Color get() = palette.textMuted
    val TextSubtle: Color get() = palette.textSubtle

    // Status
    val SafeEmerald: Color get() = palette.safeEmerald
    val SafeEmeraldSubtle: Color get() = palette.safeEmeraldSubtle
    val WarningAmber: Color get() = palette.warningAmber
    val WarningAmberSubtle: Color get() = palette.warningAmberSubtle
    val DangerRose: Color get() = palette.dangerRose
    val DangerRoseSubtle: Color get() = palette.dangerRoseSubtle
}

/** Material scheme mirroring the active palette, so Material widgets follow the theme. */
private fun trackerColorScheme(): ColorScheme =
    if (TrackerColors.isLight) {
        lightColorScheme(
            primary = TrackerColors.PrimaryWhite,
            onPrimary = TrackerColors.PureBlack,
            primaryContainer = TrackerColors.SurfaceElevated,
            onPrimaryContainer = TrackerColors.TextPrimary,
            background = TrackerColors.PureBlack,
            onBackground = TrackerColors.TextPrimary,
            surface = TrackerColors.SurfaceDark,
            onSurface = TrackerColors.TextPrimary,
            surfaceVariant = TrackerColors.SurfaceElevated,
            onSurfaceVariant = TrackerColors.TextSecondary,
            outline = TrackerColors.HairlineBorder,
            error = TrackerColors.DangerRose,
            onError = TrackerColors.PureBlack,
            errorContainer = TrackerColors.DangerRoseSubtle,
            onErrorContainer = TrackerColors.DangerRose
        )
    } else {
        darkColorScheme(
            primary = TrackerColors.PrimaryWhite,
            onPrimary = TrackerColors.PureBlack,
            primaryContainer = TrackerColors.SurfaceElevated,
            onPrimaryContainer = TrackerColors.TextPrimary,
            background = TrackerColors.PureBlack,
            onBackground = TrackerColors.TextPrimary,
            surface = TrackerColors.SurfaceDark,
            onSurface = TrackerColors.TextPrimary,
            surfaceVariant = TrackerColors.SurfaceElevated,
            onSurfaceVariant = TrackerColors.TextSecondary,
            outline = TrackerColors.HairlineBorder,
            error = TrackerColors.DangerRose,
            onError = TrackerColors.TextPrimary,
            errorContainer = TrackerColors.DangerRoseSubtle,
            onErrorContainer = TrackerColors.DangerRose
        )
    }

@Composable
fun TrackerTheme(content: @Composable () -> Unit) {
    // Keep the SYSTEM resolution in step with the OS. [AppSettings.primeSystemDark]
    // sets it before the first frame; this picks up any later change (system
    // theme toggle, configuration change) without restarting the app.
    val systemDark = systemIsDark()
    SideEffect { AppSettings.systemDark = systemDark }

    // Status/navigation bar icons have to flip with the theme: the app draws
    // edge to edge, so a light page under white system icons would vanish.
    ApplySystemBarStyle(isLight = TrackerColors.isLight)

    CompositionLocalProvider(LocalAppLook provides AppSettings.profileStyle) {
        MaterialTheme(
            colorScheme = trackerColorScheme(),
            content = content
        )
    }
}
