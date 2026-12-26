package space.nicart.watchbox.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Extended type scale for WatchBox surfaces pairing [DisplayFont] (Outfit) headers with
 * [UiFont] (Plus Jakarta Sans) UI elements and tabular numerals (`tnum`).
 */
@Immutable
data class WbTypeScale(
    val labelXs: TextStyle,
    val labelSm: TextStyle,
    val bodySm: TextStyle,
    val bodyMd: TextStyle,
    val bodyLg: TextStyle,
    val titleSm: TextStyle,
    val titleMd: TextStyle,
    val titleLg: TextStyle,
    val displaySm: TextStyle,
    val displayMd: TextStyle,
    val tabularSm: TextStyle,
    val tabularMd: TextStyle,
    val editorialCardTitle: TextStyle,
    val eyebrow: TextStyle,
)

fun wbTypeScale(): WbTypeScale = WbTypeScale(
    labelXs = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.labelXs,
        lineHeight = WbTokens.Type.labelXsLine,
        fontWeight = FontWeight.SemiBold,
    ),
    labelSm = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.labelSm,
        lineHeight = WbTokens.Type.labelSmLine,
        fontWeight = FontWeight.SemiBold,
    ),
    bodySm = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.bodySm,
        lineHeight = WbTokens.Type.bodySmLine,
        fontWeight = FontWeight.Normal,
    ),
    bodyMd = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.bodyMd,
        lineHeight = WbTokens.Type.bodyMdLine,
        fontWeight = FontWeight.Normal,
    ),
    bodyLg = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.bodyLg,
        lineHeight = WbTokens.Type.bodyLgLine,
        fontWeight = FontWeight.Normal,
    ),
    titleSm = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.titleSm,
        lineHeight = WbTokens.Type.titleSmLine,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    titleMd = TextStyle(
        fontFamily = DisplayFont,
        fontSize = WbTokens.Type.titleMd,
        lineHeight = WbTokens.Type.titleMdLine,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLg = TextStyle(
        fontFamily = DisplayFont,
        fontSize = WbTokens.Type.titleLg,
        lineHeight = WbTokens.Type.titleLgLine,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    displaySm = TextStyle(
        fontFamily = DisplayFont,
        fontSize = WbTokens.Type.displaySm,
        lineHeight = WbTokens.Type.displaySmLine,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    displayMd = TextStyle(
        fontFamily = DisplayFont,
        fontSize = WbTokens.Type.displayMd,
        lineHeight = WbTokens.Type.displayMdLine,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    tabularSm = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.labelSm,
        lineHeight = WbTokens.Type.labelSmLine,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    tabularMd = TextStyle(
        fontFamily = UiFont,
        fontSize = WbTokens.Type.bodyMd,
        lineHeight = WbTokens.Type.bodyMdLine,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    editorialCardTitle = TextStyle(
        fontFamily = DisplayFont,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp,
    ),
    eyebrow = TextStyle(
        fontFamily = UiFont,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.8.sp,
    ),
)

internal val LocalWbTypeScale = staticCompositionLocalOf { wbTypeScale() }
