package com.vignan.tracker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import viit_tracker.shared.generated.resources.Res
import viit_tracker.shared.generated.resources.anton_regular
import viit_tracker.shared.generated.resources.archivo_black
import viit_tracker.shared.generated.resources.archivo_extrabold
import viit_tracker.shared.generated.resources.archivo_semibold
import viit_tracker.shared.generated.resources.space_grotesk_bold
import viit_tracker.shared.generated.resources.space_grotesk_medium

@Immutable
internal data class LookFonts(
    val display: FontFamily,
    val displayWeight: FontWeight,
    val body: FontFamily,
    val number: FontFamily,
    val numberWeight: FontWeight,
    val mono: FontFamily = FontFamily.Monospace,
)

/**
 * Resolves real bundled display/body fonts for each [ProfileStyle].
 *
 * Kept `@Composable` so non-Compose JVM unit tests calling `lookSpecOf()` never
 * try to load Compose Resources. `CLASSIC` intentionally stays on the exact
 * existing Serif/Sans pairing the user loves.
 */
@Composable
internal fun rememberLookFonts(look: ProfileStyle = LocalAppLook.current): LookFonts {
    val anton = FontFamily(Font(Res.font.anton_regular, FontWeight.Normal))
    val archivo = FontFamily(
        Font(Res.font.archivo_semibold, FontWeight.SemiBold),
        Font(Res.font.archivo_extrabold, FontWeight.ExtraBold),
        Font(Res.font.archivo_black, FontWeight.Black),
    )
    val spaceGrotesk = FontFamily(
        Font(Res.font.space_grotesk_medium, FontWeight.Medium),
        Font(Res.font.space_grotesk_bold, FontWeight.Bold),
    )

    return remember(look, anton, archivo, spaceGrotesk) {
        when (look) {
            ProfileStyle.CLASSIC -> LookFonts(
                display = FontFamily.Serif,
                displayWeight = FontWeight.Normal,
                body = FontFamily.SansSerif,
                number = FontFamily.Serif,
                numberWeight = FontWeight.Normal,
            )
            ProfileStyle.COVER -> LookFonts(
                display = spaceGrotesk,
                displayWeight = FontWeight.Bold,
                body = FontFamily.SansSerif,
                number = spaceGrotesk,
                numberWeight = FontWeight.Bold,
            )
            ProfileStyle.LANYARD -> LookFonts(
                display = archivo,
                displayWeight = FontWeight.ExtraBold,
                body = archivo,
                number = archivo,
                numberWeight = FontWeight.Black,
            )
            ProfileStyle.FLIP -> LookFonts(
                display = spaceGrotesk,
                displayWeight = FontWeight.Bold,
                body = FontFamily.SansSerif,
                number = FontFamily.Monospace,
                numberWeight = FontWeight.Bold,
            )
            ProfileStyle.WALLET -> LookFonts(
                display = archivo,
                displayWeight = FontWeight.Black,
                body = archivo,
                number = archivo,
                numberWeight = FontWeight.Black,
            )
            ProfileStyle.HOLO -> LookFonts(
                display = spaceGrotesk,
                displayWeight = FontWeight.Bold,
                body = FontFamily.SansSerif,
                number = spaceGrotesk,
                numberWeight = FontWeight.Bold,
            )
            ProfileStyle.POSTER -> LookFonts(
                display = anton,
                displayWeight = FontWeight.Normal, // Anton ships as a single ultra-bold condensed face.
                body = archivo,
                number = anton,
                numberWeight = FontWeight.Normal,
            )
        }
    }
}
