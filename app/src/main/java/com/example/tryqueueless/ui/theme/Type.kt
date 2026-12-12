package com.example.tryqueueless.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em

/**
 * Material 3 type scale with a cafe feel: elegant serif HEADINGS, plain sans-serif BODY text
 * (body text stays sans-serif because it is easier to read in long lines and at small sizes).
 *
 * When "Easier-to-read font" is on, everything becomes sans-serif with extra letter spacing
 * and taller lines, which research on dyslexia shows helps reading.
 * (Text SIZE is handled separately in Theme.kt so it scales every screen.)
 */
fun buildTypography(readable: Boolean): Typography {
    val base = Typography()
    val headingFont = if (readable) FontFamily.SansSerif else FontFamily.Serif

    fun TextStyle.tune(weight: FontWeight? = null, heading: Boolean = false): TextStyle {
        var s = this
        if (weight != null) s = s.copy(fontWeight = weight)
        if (heading) s = s.copy(fontFamily = headingFont)
        if (readable) {
            s = s.copy(
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 0.06.em,
                lineHeight = 1.55.em
            )
        }
        return s
    }

    return Typography(
        displayLarge = base.displayLarge.tune(FontWeight.SemiBold, heading = true),
        displayMedium = base.displayMedium.tune(FontWeight.SemiBold, heading = true),
        displaySmall = base.displaySmall.tune(FontWeight.SemiBold, heading = true),
        headlineLarge = base.headlineLarge.tune(FontWeight.SemiBold, heading = true),
        headlineMedium = base.headlineMedium.tune(FontWeight.SemiBold, heading = true),
        headlineSmall = base.headlineSmall.tune(FontWeight.SemiBold, heading = true),
        titleLarge = base.titleLarge.tune(FontWeight.SemiBold, heading = true),
        titleMedium = base.titleMedium.tune(FontWeight.SemiBold),
        titleSmall = base.titleSmall.tune(FontWeight.Medium),
        bodyLarge = base.bodyLarge.tune(),
        bodyMedium = base.bodyMedium.tune(),
        bodySmall = base.bodySmall.tune(),
        labelLarge = base.labelLarge.tune(FontWeight.SemiBold),
        labelMedium = base.labelMedium.tune(FontWeight.Medium),
        labelSmall = base.labelSmall.tune(FontWeight.Medium)
    )
}
