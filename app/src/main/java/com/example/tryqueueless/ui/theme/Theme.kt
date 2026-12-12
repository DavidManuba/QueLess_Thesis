package com.example.tryqueueless.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.luminance
import com.example.tryqueueless.A11ySettings
import com.example.tryqueueless.AppTheme
import com.example.tryqueueless.ColorVision
import kotlin.math.pow

/** Extra colors Material 3 doesn't have (success, warning, priority, banners, alert frame). */
@Immutable
data class ExtendedColors(
    val successContainer: Color,
    val onSuccessContainer: Color,
    val success: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val priorityContainer: Color,
    val onPriorityContainer: Color,
    val alertFlash: Color,
    /** Non-null only in High contrast: every card gets a visible border. */
    val cardBorder: Color?,
    /** Big promo-style banners (top and bottom of the gradient) and their text/button. */
    val bannerTop: Color,
    val bannerBottom: Color,
    val onBanner: Color,
    val bannerButton: Color,
    val onBannerButton: Color,
    /** Voucher-style cards (PWD perks). */
    val voucher: Color,
    val onVoucher: Color,
    val voucherEdge: Color,
    /** Member card on the "Me" screen. */
    val memberTop: Color,
    val memberBottom: Color,
    val onMember: Color
)

val LocalExtendedColors = staticCompositionLocalOf { standardExtended }

private val standardScheme = lightColorScheme(
    primary = Cocoa, onPrimary = Color.White,
    primaryContainer = Latte, onPrimaryContainer = OnLatte,
    secondary = Caramel, onSecondary = Color.White,
    secondaryContainer = Sandstone, onSecondaryContainer = OnSandstone,
    tertiary = Navy, onTertiary = Color.White,
    tertiaryContainer = NavyContainer, onTertiaryContainer = OnNavyContainer,
    background = Cream, onBackground = Ink,
    surface = Cream, onSurface = Ink,
    surfaceVariant = Color(0xFFEDE3D6), onSurfaceVariant = InkSoft,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFCF7),
    surfaceContainer = Color(0xFFF2EADF),
    surfaceContainerHigh = Color(0xFFECE2D5),
    surfaceContainerHighest = Color(0xFFE5D9CA),
    outline = Outline, outlineVariant = Color(0xFFDCCFC0),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B)
)

private val standardExtended = ExtendedColors(
    successContainer = SuccessContainer, onSuccessContainer = OnSuccessContainer, success = SuccessGreen,
    warningContainer = WarningContainer, onWarningContainer = OnWarningContainer,
    priorityContainer = NavyContainer, onPriorityContainer = OnNavyContainer,
    alertFlash = AlertAmber, cardBorder = null,
    bannerTop = BannerTop, bannerBottom = BannerBottom, onBanner = OnBanner,
    bannerButton = BannerButton, onBannerButton = BannerBottom,
    voucher = Voucher, onVoucher = OnVoucher, voucherEdge = VoucherEdge,
    memberTop = MemberTop, memberBottom = MemberBottom, onMember = Color.White
)

private val calmScheme = lightColorScheme(
    primary = Sage, onPrimary = Color.White,
    primaryContainer = SageContainer, onPrimaryContainer = OnSageContainer,
    secondary = Sand, onSecondary = Color.White,
    secondaryContainer = SandContainer, onSecondaryContainer = Color(0xFF251A08),
    tertiary = Color(0xFF55657A), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCE4EF), onTertiaryContainer = Color(0xFF111D2B),
    background = CalmBackground, onBackground = CalmInk,
    surface = CalmBackground, onSurface = CalmInk,
    surfaceVariant = Color(0xFFE6E3DA), onSurfaceVariant = Color(0xFF4A4E49),
    surfaceContainerLowest = Color(0xFFFBFAF6),
    surfaceContainerLow = Color(0xFFF8F7F2),
    surfaceContainer = Color(0xFFEAE7E0),
    surfaceContainerHigh = Color(0xFFE4E1D9),
    surfaceContainerHighest = Color(0xFFDEDBD3),
    outline = Color(0xFF7A7E78), outlineVariant = Color(0xFFCAC7BE),
    error = Color(0xFF9C3B33), onError = Color.White,
    errorContainer = Color(0xFFF5DCD8), onErrorContainer = Color(0xFF3B0A06)
)

private val calmExtended = ExtendedColors(
    successContainer = Color(0xFFDCEBDD), onSuccessContainer = Color(0xFF14261A), success = Color(0xFF3D6B4A),
    warningContainer = Color(0xFFF1E4CC), onWarningContainer = Color(0xFF33240B),
    priorityContainer = Color(0xFFDCE4EF), onPriorityContainer = Color(0xFF111D2B),
    alertFlash = Color(0xFFD9B26A), cardBorder = null,
    // Flat, muted banners (no strong gradient)
    bannerTop = Color(0xFF5E6F63), bannerBottom = Color(0xFF55665A), onBanner = Color(0xFFF4F1EA),
    bannerButton = Color(0xFFE4EBE3), onBannerButton = Color(0xFF233128),
    voucher = SandContainer, onVoucher = Color(0xFF2E2414), voucherEdge = Color(0xFFBFAE8E),
    memberTop = Color(0xFF55657A), memberBottom = Color(0xFF4C5B6F), onMember = Color.White
)

private val darkScheme = darkColorScheme(
    primary = LatteLight, onPrimary = Color(0xFF3A2312),
    primaryContainer = Color(0xFF4A3122), onPrimaryContainer = Color(0xFFF6E3CE),
    secondary = Color(0xFFE2C08E), onSecondary = Color(0xFF3B2708),
    secondaryContainer = Color(0xFF4D3A22), onSecondaryContainer = Color(0xFFF6E2C2),
    tertiary = Color(0xFFB7C8E8), onTertiary = Color(0xFF13284A),
    tertiaryContainer = Color(0xFF2B3F60), onTertiaryContainer = NavyContainer,
    background = Espresso, onBackground = Color(0xFFEDE3DA),
    surface = Espresso, onSurface = Color(0xFFEDE3DA),
    surfaceVariant = Color(0xFF3B302A), onSurfaceVariant = Color(0xFFC9B8AA),
    surfaceContainerLowest = Color(0xFF110D0B),
    surfaceContainerLow = EspressoSurface,
    surfaceContainer = Color(0xFF261F1A),
    surfaceContainerHigh = Color(0xFF302823),
    surfaceContainerHighest = Color(0xFF3A312B),
    outline = Color(0xFF9C8C80), outlineVariant = Color(0xFF3B302A)
)

private val darkExtended = ExtendedColors(
    successContainer = Color(0xFF0F5223), onSuccessContainer = Color(0xFFB7F0C2), success = Color(0xFF8FD9A0),
    warningContainer = Color(0xFF5A3A00), onWarningContainer = Color(0xFFFFDDB3),
    priorityContainer = Color(0xFF2B3F60), onPriorityContainer = NavyContainer,
    alertFlash = AlertAmber, cardBorder = null,
    bannerTop = Color(0xFF4A3122), bannerBottom = Color(0xFF2A1C13), onBanner = Color(0xFFF6E9DA),
    bannerButton = LatteLight, onBannerButton = Color(0xFF2A1C13),
    voucher = Color(0xFF3A2C20), onVoucher = Color(0xFFF1DFC4), voucherEdge = Color(0xFF8A6D45),
    memberTop = Color(0xFF24344D), memberBottom = Color(0xFF1A2638), onMember = Color.White
)

private val highContrastScheme = darkColorScheme(
    primary = HcYellow, onPrimary = HcBlack,
    primaryContainer = HcYellow, onPrimaryContainer = HcBlack,
    secondary = HcWhite, onSecondary = HcBlack,
    secondaryContainer = HcYellow, onSecondaryContainer = HcBlack,
    tertiary = HcYellow, onTertiary = HcBlack,
    tertiaryContainer = HcBlack, onTertiaryContainer = HcYellow,
    background = HcBlack, onBackground = HcWhite,
    surface = HcBlack, onSurface = HcWhite,
    surfaceVariant = HcBlack, onSurfaceVariant = HcWhite,
    surfaceContainerLowest = HcBlack,
    surfaceContainerLow = HcBlack,
    surfaceContainer = HcBlack,
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF2A2A2A),
    outline = HcWhite, outlineVariant = HcWhite,
    error = Color(0xFFFF6B6B), onError = HcBlack,
    errorContainer = HcBlack, onErrorContainer = Color(0xFFFF9C9C)
)

private val highContrastExtended = ExtendedColors(
    successContainer = HcBlack, onSuccessContainer = HcWhite, success = HcYellow,
    warningContainer = HcBlack, onWarningContainer = HcYellow,
    priorityContainer = HcBlack, onPriorityContainer = HcYellow,
    alertFlash = HcWhite, cardBorder = HcYellow,
    bannerTop = HcBlack, bannerBottom = HcBlack, onBanner = HcWhite,
    bannerButton = HcYellow, onBannerButton = HcBlack,
    voucher = HcBlack, onVoucher = HcYellow, voucherEdge = HcYellow,
    memberTop = HcBlack, memberBottom = HcBlack, onMember = HcWhite
)

val QueueLessShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

fun schemeFor(theme: AppTheme): ColorScheme = when (theme) {
    AppTheme.STANDARD -> standardScheme
    AppTheme.CALM -> calmScheme
    AppTheme.DARK -> darkScheme
    AppTheme.HIGH_CONTRAST -> highContrastScheme
}

fun extendedFor(theme: AppTheme): ExtendedColors = when (theme) {
    AppTheme.STANDARD -> standardExtended
    AppTheme.CALM -> calmExtended
    AppTheme.DARK -> darkExtended
    AppTheme.HIGH_CONTRAST -> highContrastExtended
}

/* ======================= Color-blind friendly colors =======================
 * Each color-blind type gets its OWN full palette (buttons, banners, bottom bar, cards,
 * status colors), built only from colors that type can tell apart:
 *   Deuteranopia / Protanopia (red-green): blue + orange
 *   Tritanopia (blue-yellow): crimson + teal
 *   Monochromacy: every color becomes the gray with the same brightness
 * Text and icons always say the same thing, so color is never the only clue. */

private class VisionPalette(
    val primary: Color, val onPrimary: Color, val primaryContainer: Color, val onPrimaryContainer: Color,
    val secondary: Color, val onSecondary: Color, val secondaryContainer: Color, val onSecondaryContainer: Color,
    val tertiary: Color, val onTertiary: Color, val tertiaryContainer: Color, val onTertiaryContainer: Color,
    val error: Color, val onError: Color, val errorContainer: Color, val onErrorContainer: Color,
    val bannerTop: Color, val bannerBottom: Color, val onBanner: Color, val bannerButton: Color, val onBannerButton: Color,
    val memberTop: Color, val memberBottom: Color, val onMember: Color,
    val voucher: Color, val onVoucher: Color, val voucherEdge: Color,
    val success: Color, val successContainer: Color, val onSuccessContainer: Color,
    val warningContainer: Color, val onWarningContainer: Color,
    val priorityContainer: Color, val onPriorityContainer: Color,
    val alertFlash: Color,
    /** Light themes only: page and card colors (null = keep the theme's own). */
    val surfaces: Surfaces? = null
)

private class Surfaces(
    val background: Color, val onBackground: Color, val variant: Color, val onVariant: Color,
    val lowest: Color, val low: Color, val mid: Color, val high: Color, val highest: Color,
    val outline: Color, val outlineVariant: Color
)

private val coolSurfaces = Surfaces(
    background = Color(0xFFF3F5F9), onBackground = Color(0xFF1B1F27),
    variant = Color(0xFFE3E8F0), onVariant = Color(0xFF4A5160),
    lowest = Color.White, low = Color(0xFFFCFDFF), mid = Color(0xFFEEF1F6), high = Color(0xFFE8ECF2), highest = Color(0xFFE1E6EE),
    outline = Color(0xFF737B8A), outlineVariant = Color(0xFFCBD3DF)
)

private val rosySurfaces = Surfaces(
    background = Color(0xFFF8F6F6), onBackground = Color(0xFF241A1D),
    variant = Color(0xFFEEE6E8), onVariant = Color(0xFF57494D),
    lowest = Color.White, low = Color(0xFFFFFCFC), mid = Color(0xFFF3EEEF), high = Color(0xFFEDE7E8), highest = Color(0xFFE6DFE1),
    outline = Color(0xFF85777B), outlineVariant = Color(0xFFD9CCD0)
)

/** Red-green (deuteranopia and protanopia): blue + orange. Protanopia: a brighter blue and lighter orange. */
private fun blueOrange(protan: Boolean, dark: Boolean): VisionPalette {
    val blue = if (protan) Color(0xFF0F5C99) else Color(0xFF1D4F91)
    val orange = if (protan) Color(0xFF8F5600) else Color(0xFF8A4B00)
    return if (!dark) VisionPalette(
        primary = blue, onPrimary = Color.White, primaryContainer = Color(0xFFD9E6F7), onPrimaryContainer = Color(0xFF0A1F3D),
        secondary = orange, onSecondary = Color.White, secondaryContainer = Color(0xFFFFE3C2), onSecondaryContainer = Color(0xFF2E1600),
        tertiary = Color(0xFF16325C), onTertiary = Color.White, tertiaryContainer = Color(0xFFD6E0F0), onTertiaryContainer = Color(0xFF0A1A33),
        error = if (protan) Color(0xFFA15C00) else Color(0xFFB34700), onError = Color.White,
        errorContainer = Color(0xFFFFE0CC), onErrorContainer = Color(0xFF3A1400),
        bannerTop = if (protan) Color(0xFF1F6A9E) else Color(0xFF2B5C9E), bannerBottom = if (protan) Color(0xFF123F63) else Color(0xFF183A6B),
        onBanner = Color.White, bannerButton = Color(0xFFFFD7A8), onBannerButton = Color(0xFF2E1600),
        memberTop = orange, memberBottom = Color(0xFF5C3200), onMember = Color.White,
        voucher = Color(0xFFFFE9C9), onVoucher = Color(0xFF2E1600), voucherEdge = Color(0xFFD9963F),
        success = blue, successContainer = Color(0xFFD9E6F7), onSuccessContainer = Color(0xFF0A1F3D),
        warningContainer = Color(0xFFFFF1A8), onWarningContainer = Color(0xFF332B00),
        priorityContainer = Color(0xFFFFE3C2), onPriorityContainer = Color(0xFF2E1600),
        alertFlash = Color(0xFFFFB000),
        surfaces = coolSurfaces
    ) else VisionPalette(
        primary = if (protan) Color(0xFF9FD0F5) else Color(0xFFA9C7F0), onPrimary = Color(0xFF0A1F3D),
        primaryContainer = Color(0xFF1D3D6B), onPrimaryContainer = Color(0xFFD9E6F7),
        secondary = Color(0xFFFFB870), onSecondary = Color(0xFF3A1C00), secondaryContainer = Color(0xFF5C3200), onSecondaryContainer = Color(0xFFFFE3C2),
        tertiary = Color(0xFFB8CCF0), onTertiary = Color(0xFF0A1A33), tertiaryContainer = Color(0xFF26406B), onTertiaryContainer = Color(0xFFD6E0F0),
        error = Color(0xFFFFB27A), onError = Color(0xFF3A1400), errorContainer = Color(0xFF5A2A00), onErrorContainer = Color(0xFFFFE0CC),
        bannerTop = if (protan) Color(0xFF1F6A9E) else Color(0xFF2B5C9E), bannerBottom = if (protan) Color(0xFF123F63) else Color(0xFF183A6B),
        onBanner = Color.White, bannerButton = Color(0xFFFFD7A8), onBannerButton = Color(0xFF2E1600),
        memberTop = Color(0xFF8A4B00), memberBottom = Color(0xFF5C3200), onMember = Color.White,
        voucher = Color(0xFF4A3000), onVoucher = Color(0xFFFFE3C2), voucherEdge = Color(0xFFA86A1F),
        success = Color(0xFFA9C7F0), successContainer = Color(0xFF1D3D6B), onSuccessContainer = Color(0xFFD9E6F7),
        warningContainer = Color(0xFF4D4200), onWarningContainer = Color(0xFFFFF1A8),
        priorityContainer = Color(0xFF5C3200), onPriorityContainer = Color(0xFFFFE3C2),
        alertFlash = Color(0xFFFFB000)
    )
}

/** Blue-yellow (tritanopia): crimson + teal. */
private fun crimsonTeal(dark: Boolean): VisionPalette = if (!dark) VisionPalette(
    primary = Color(0xFFA1123F), onPrimary = Color.White, primaryContainer = Color(0xFFFFD9E2), onPrimaryContainer = Color(0xFF3E0014),
    secondary = Color(0xFF00676B), onSecondary = Color.White, secondaryContainer = Color(0xFFC4ECEC), onSecondaryContainer = Color(0xFF002022),
    tertiary = Color(0xFF7A0F33), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFD9E2), onTertiaryContainer = Color(0xFF3E0014),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B),
    bannerTop = Color(0xFFA1123F), bannerBottom = Color(0xFF6A0C2A), onBanner = Color.White,
    bannerButton = Color(0xFFC4ECEC), onBannerButton = Color(0xFF002022),
    memberTop = Color(0xFF00676B), memberBottom = Color(0xFF00474A), onMember = Color.White,
    voucher = Color(0xFFFFE4EA), onVoucher = Color(0xFF3E0014), voucherEdge = Color(0xFFE58AA3),
    success = Color(0xFF00676B), successContainer = Color(0xFFC4ECEC), onSuccessContainer = Color(0xFF002022),
    warningContainer = Color(0xFFFFDDE4), onWarningContainer = Color(0xFF3E0016),
    priorityContainer = Color(0xFFC4ECEC), onPriorityContainer = Color(0xFF002022),
    alertFlash = Color(0xFFD81B60),
    surfaces = rosySurfaces
) else VisionPalette(
    primary = Color(0xFFFFB1C3), onPrimary = Color(0xFF5E0A26), primaryContainer = Color(0xFF7A0F33), onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFF7FD8D8), onSecondary = Color(0xFF003739), secondaryContainer = Color(0xFF00474A), onSecondaryContainer = Color(0xFFC4ECEC),
    tertiary = Color(0xFFFFB1C3), onTertiary = Color(0xFF5E0A26), tertiaryContainer = Color(0xFF5E0A26), onTertiaryContainer = Color(0xFFFFD9E2),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    bannerTop = Color(0xFFA1123F), bannerBottom = Color(0xFF6A0C2A), onBanner = Color.White,
    bannerButton = Color(0xFFC4ECEC), onBannerButton = Color(0xFF002022),
    memberTop = Color(0xFF00676B), memberBottom = Color(0xFF00474A), onMember = Color.White,
    voucher = Color(0xFF5C1A2B), onVoucher = Color(0xFFFFE4EA), voucherEdge = Color(0xFFB05A72),
    success = Color(0xFF7FD8D8), successContainer = Color(0xFF00474A), onSuccessContainer = Color(0xFFC4ECEC),
    warningContainer = Color(0xFF5C1A2B), onWarningContainer = Color(0xFFFFDDE4),
    priorityContainer = Color(0xFF00474A), onPriorityContainer = Color(0xFFC4ECEC),
    alertFlash = Color(0xFFFF8FA8)
)

private fun ColorScheme.withPalette(p: VisionPalette): ColorScheme {
    val s = copy(
        primary = p.primary, onPrimary = p.onPrimary, primaryContainer = p.primaryContainer, onPrimaryContainer = p.onPrimaryContainer,
        inversePrimary = p.primaryContainer, surfaceTint = p.primary,
        secondary = p.secondary, onSecondary = p.onSecondary, secondaryContainer = p.secondaryContainer, onSecondaryContainer = p.onSecondaryContainer,
        tertiary = p.tertiary, onTertiary = p.onTertiary, tertiaryContainer = p.tertiaryContainer, onTertiaryContainer = p.onTertiaryContainer,
        error = p.error, onError = p.onError, errorContainer = p.errorContainer, onErrorContainer = p.onErrorContainer
    )
    val f = p.surfaces ?: return s
    return s.copy(
        background = f.background, onBackground = f.onBackground,
        surface = f.background, onSurface = f.onBackground,
        surfaceVariant = f.variant, onSurfaceVariant = f.onVariant,
        surfaceContainerLowest = f.lowest, surfaceContainerLow = f.low, surfaceContainer = f.mid,
        surfaceContainerHigh = f.high, surfaceContainerHighest = f.highest,
        outline = f.outline, outlineVariant = f.outlineVariant
    )
}

private fun ExtendedColors.withPalette(p: VisionPalette): ExtendedColors = copy(
    success = p.success, successContainer = p.successContainer, onSuccessContainer = p.onSuccessContainer,
    warningContainer = p.warningContainer, onWarningContainer = p.onWarningContainer,
    priorityContainer = p.priorityContainer, onPriorityContainer = p.onPriorityContainer,
    alertFlash = p.alertFlash,
    bannerTop = p.bannerTop, bannerBottom = p.bannerBottom, onBanner = p.onBanner,
    bannerButton = p.bannerButton, onBannerButton = p.onBannerButton,
    voucher = p.voucher, onVoucher = p.onVoucher, voucherEdge = p.voucherEdge,
    memberTop = p.memberTop, memberBottom = p.memberBottom, onMember = p.onMember
)

fun visionColors(scheme: ColorScheme, ext: ExtendedColors, vision: ColorVision): Pair<ColorScheme, ExtendedColors> {
    val dark = scheme.background.luminance() < 0.5f
    val palette = when (vision) {
        ColorVision.NORMAL -> return scheme to ext
        ColorVision.MONOCHROMACY -> return scheme.gray() to ext.gray()
        ColorVision.DEUTERANOPIA -> blueOrange(protan = false, dark = dark)
        ColorVision.PROTANOPIA -> blueOrange(protan = true, dark = dark)
        ColorVision.TRITANOPIA -> crimsonTeal(dark)
    }
    return scheme.withPalette(palette) to ext.withPalette(palette)
}

/** Colors shown in the little color wheel next to each color-blind choice. */
fun visionPreview(vision: ColorVision): List<Color> {
    val (s, e) = visionColors(standardScheme, standardExtended, vision)
    return listOf(s.primary, e.bannerBottom, s.secondary, e.memberBottom, s.error, e.alertFlash, e.voucherEdge, s.tertiary)
}

private fun lin(c: Float) = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun Color.toGray(): Color {
    val y = 0.2126f * lin(red) + 0.7152f * lin(green) + 0.0722f * lin(blue)
    val v = if (y <= 0.0031308f) 12.92f * y else 1.055f * y.pow(1f / 2.4f) - 0.055f
    val g = v.coerceIn(0f, 1f)
    return Color(g, g, g, alpha)
}

private fun ColorScheme.gray(): ColorScheme = copy(
    primary = primary.toGray(), onPrimary = onPrimary.toGray(),
    primaryContainer = primaryContainer.toGray(), onPrimaryContainer = onPrimaryContainer.toGray(),
    inversePrimary = inversePrimary.toGray(),
    secondary = secondary.toGray(), onSecondary = onSecondary.toGray(),
    secondaryContainer = secondaryContainer.toGray(), onSecondaryContainer = onSecondaryContainer.toGray(),
    tertiary = tertiary.toGray(), onTertiary = onTertiary.toGray(),
    tertiaryContainer = tertiaryContainer.toGray(), onTertiaryContainer = onTertiaryContainer.toGray(),
    background = background.toGray(), onBackground = onBackground.toGray(),
    surface = surface.toGray(), onSurface = onSurface.toGray(),
    surfaceVariant = surfaceVariant.toGray(), onSurfaceVariant = onSurfaceVariant.toGray(),
    surfaceTint = surfaceTint.toGray(),
    inverseSurface = inverseSurface.toGray(), inverseOnSurface = inverseOnSurface.toGray(),
    error = error.toGray(), onError = onError.toGray(),
    errorContainer = errorContainer.toGray(), onErrorContainer = onErrorContainer.toGray(),
    outline = outline.toGray(), outlineVariant = outlineVariant.toGray(),
    scrim = scrim.toGray(),
    surfaceBright = surfaceBright.toGray(), surfaceDim = surfaceDim.toGray(),
    surfaceContainer = surfaceContainer.toGray(),
    surfaceContainerHigh = surfaceContainerHigh.toGray(),
    surfaceContainerHighest = surfaceContainerHighest.toGray(),
    surfaceContainerLow = surfaceContainerLow.toGray(),
    surfaceContainerLowest = surfaceContainerLowest.toGray()
)

private fun ExtendedColors.gray(): ExtendedColors = copy(
    successContainer = successContainer.toGray(), onSuccessContainer = onSuccessContainer.toGray(), success = success.toGray(),
    warningContainer = warningContainer.toGray(), onWarningContainer = onWarningContainer.toGray(),
    priorityContainer = priorityContainer.toGray(), onPriorityContainer = onPriorityContainer.toGray(),
    alertFlash = alertFlash.toGray(), cardBorder = cardBorder?.toGray(),
    bannerTop = bannerTop.toGray(), bannerBottom = bannerBottom.toGray(), onBanner = onBanner.toGray(),
    bannerButton = bannerButton.toGray(), onBannerButton = onBannerButton.toGray(),
    voucher = voucher.toGray(), onVoucher = onVoucher.toGray(), voucherEdge = voucherEdge.toGray(),
    memberTop = memberTop.toGray(), memberBottom = memberBottom.toGray(), onMember = onMember.toGray()
)

/**
 * App theme driven by the accessibility settings.
 * Text size: we multiply the phone's own font scale by the in-app
 * text size (100%–200%), so EVERY Text in the app grows, not just a few.
 */
@Composable
fun QueueLessTheme(settings: A11ySettings, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val scaled = Density(base.density, base.fontScale * settings.textScale)
    // High contrast (black / white / yellow) already works for every kind of color blindness.
    val vision = if (settings.theme == AppTheme.HIGH_CONTRAST) ColorVision.NORMAL else settings.colorVision
    val (scheme, ext) = visionColors(schemeFor(settings.theme), extendedFor(settings.theme), vision)

    MaterialTheme(
        colorScheme = scheme,
        typography = buildTypography(settings.readableFont),
        shapes = QueueLessShapes
    ) {
        CompositionLocalProvider(
            LocalDensity provides scaled,
            LocalExtendedColors provides ext,
            content = content
        )
    }
}
