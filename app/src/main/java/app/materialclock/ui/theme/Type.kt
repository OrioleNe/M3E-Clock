package app.materialclock.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.materialclock.R

/**
 * The Material 3 Expressive type scale, driven off a single bundled variable font.
 *
 * ## Why one font and not two
 *
 * The published M3 type scale names **two** families: `Google Sans` for Display, Headline and
 * Title-Large, and `Google Sans Text` for the other nine of fifteen styles (every piece of body
 * copy, every list item, every button label). **Google Sans Text is not licensed for third-party
 * use.** It carries no license grant in its binary and does not appear in the Google Fonts
 * catalogue; `fonts.googleapis.com` will serve it if asked by name, but being served is not being
 * licensed. That endpoint exists for Google's own properties.
 *
 * Google Sans Flex *is* OFL-1.1, and the Sans/Sans-Text split is fundamentally an optical-size
 * distinction. The spec's own tokens set `opsz` equal to the font size for all fifteen styles, so
 * driving the `opsz` axis reproduces both roles exactly rather than approximating them. That is
 * what this file does, and it is why every style below carries an explicit optical size.
 *
 * Full evidence: `docs/reference/18-google-fonts-licensing-verified.md` in the parent suite.
 *
 * The clock's own numerals are **not** set in this font: they are drawn geometry, because no
 * licensable face is narrow enough. See `ui/digits/ClockDigits.kt`. Everything else (titles,
 * labels, city names) is Google Sans Flex.
 *
 * ## Where the numbers come from
 *
 * Sizes and line heights are identical in both sources and are not in dispute. Tracking is taken
 * from the **published Google Sans scale**, not from `androidx.compose.material3.tokens`
 * `TypeScaleTokens` (v0_103), because those values are tuned for Roboto, adding up to +0.5sp of
 * letter-spacing at small sizes to compensate for a typeface we are not shipping. With a correct
 * `opsz` the optical-size axis already does that work; adding Roboto's tracking on top would
 * over-space the whole UI.
 *
 * Emphasized weights (Medium for display/headline/title-large, Bold for the rest) do come from the
 * androidx tokens, and agree with the spec's note that the emphasized set "differs mainly in wght".
 *
 * Source table: `docs/reference/98-type-scale-tokens-parsed.md`.
 */

/** Weights we instantiate per optical size. Enough that a call-site `fontWeight` override picks a
 *  real cut instead of triggering synthetic bold. */
private val INSTANTIATED_WEIGHTS = intArrayOf(400, 500, 600, 700)

private val familyCache = HashMap<Int, FontFamily>()

/**
 * A [FontFamily] of Google Sans Flex pinned to one optical size.
 *
 * `opsz` is clamped to the axis range published for the font (6–144); the merged binary we bundle
 * exposes `opsz` 6..144 and `wght` 1..1000 and nothing else, which is exactly the axis set the
 * documented type scale needs, since every style sets `wdth`, `GRAD`, `ROND`, `slnt`, `CRSV`,
 * `FILL` and `HEXP` to their defaults.
 */
private fun googleSansFlex(opticalSize: Float): FontFamily = familyCache.getOrPut(opticalSize.toInt()) {
    val opsz = opticalSize.coerceIn(6f, 144f)
    FontFamily(
        INSTANTIATED_WEIGHTS.map { w ->
            Font(
                resId = R.font.google_sans_flex,
                weight = FontWeight(w),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(w),
                    FontVariation.Setting("opsz", opsz),
                ),
            )
        },
    )
}

/** Builds one style with its optical size locked to its point size, per the spec's tokens. */
// Ba kiểu chữ chuẩn của app (Google Sans Flex, opsz tự động theo cỡ chữ).
private class Axes(val wght: Int, val wdth: Float, val rond: Float, val slnt: Float)

private val HEADING1 = Axes(wght = 1000, wdth = 151f, rond = 100f, slnt = 0f)   // 28
// Heading 1 thu hẹp: dùng cho chữ nằm trong ô nhỏ, vẫn đậm và tròn nhưng không bị cắt chữ.
private val HEADING1_COMPACT = Axes(wght = 700, wdth = 100f, rond = 100f, slnt = 0f)
private val HEADING2 = Axes(wght = 400, wdth = 100f, rond = 100f, slnt = 0f)      // 22
private val HEADING3 = Axes(wght = 300, wdth = 100f, rond = 100f, slnt = 0f)  // 18 (không nghiêng)

private val axesCache = HashMap<String, FontFamily>()

private fun style(size: Int, lineHeight: Int, axes: Axes, extraWeight: Int = 0, tracking: Double = 0.0): TextStyle {
    val wght = (axes.wght + extraWeight).coerceIn(1, 1000)
    val key = "$size/$wght/${axes.wdth}/${axes.rond}/${axes.slnt}"
    val family = axesCache.getOrPut(key) {
        FontFamily(
            Font(
                resId = R.font.google_sans_flex,
                weight = FontWeight(wght),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(wght),
                    FontVariation.Setting("opsz", size.toFloat().coerceIn(1f, 144f)),
                    FontVariation.Setting("wdth", axes.wdth),
                    FontVariation.Setting("ROND", axes.rond),
                    FontVariation.Setting("slnt", axes.slnt),
                ),
            ),
        )
    }
    return TextStyle(
        fontFamily = family,
        fontWeight = FontWeight(wght),
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking.sp,
    )
}

/**
 * The time of an alarm that is switched off: light and square-cornered, where an armed alarm's is
 * heavy and fully round. The difference in the letterform, not only in the colour, is what says
 * the alarm is off.
 */
private val ALARM_OFF = Axes(wght = 300, wdth = 100f, rond = 0f, slnt = 0f)
val alarmTimeOffStyle: TextStyle = style(26, 32, ALARM_OFF)

fun clockTypography(): Typography = Typography().copy(
    // Heading 1: 28, rộng 151, đậm 1000, tròn 100
    displayLarge = style(26, 32, HEADING1_COMPACT),
    displayMedium = style(26, 32, HEADING1_COMPACT),
    displaySmall = style(26, 32, HEADING1_COMPACT),
    headlineLarge = style(26, 32, HEADING1_COMPACT),
    headlineMedium = style(26, 32, HEADING1_COMPACT),
    headlineSmall = style(28, 36, HEADING1),
    // Heading 2: 22, rộng 100, đậm 400
    titleLarge = style(22, 28, HEADING2),
    titleMedium = style(16, 24, HEADING2, 100),
    titleSmall = style(14, 20, HEADING2, 100),
    labelLarge = style(14, 20, HEADING2, 100),
    labelMedium = style(12, 16, HEADING2, 100, 0.1),
    labelSmall = style(11, 16, HEADING2, 100, 0.1),
    // Heading 3: 18, nghiêng -10, đậm 300, tròn 100
    bodyLarge = style(18, 24, HEADING3),
    bodyMedium = style(16, 22, HEADING3),
    bodySmall = style(14, 20, HEADING3, tracking = 0.1),

    displayLargeEmphasized = style(26, 32, HEADING1_COMPACT),
    displayMediumEmphasized = style(26, 32, HEADING1_COMPACT),
    displaySmallEmphasized = style(26, 32, HEADING1_COMPACT),
    headlineLargeEmphasized = style(26, 32, HEADING1_COMPACT),
    headlineMediumEmphasized = style(26, 32, HEADING1_COMPACT),
    headlineSmallEmphasized = style(28, 36, HEADING1),
    titleLargeEmphasized = style(22, 28, HEADING2, 300),
    titleMediumEmphasized = style(16, 24, HEADING2, 300),
    titleSmallEmphasized = style(14, 20, HEADING2, 300),
    bodyLargeEmphasized = style(18, 24, HEADING3, 200),
    bodyMediumEmphasized = style(16, 22, HEADING3, 200),
    bodySmallEmphasized = style(14, 20, HEADING3, 200, 0.1),
    labelLargeEmphasized = style(14, 20, HEADING2, 300),
    labelMediumEmphasized = style(12, 16, HEADING2, 300, 0.1),
    labelSmallEmphasized = style(11, 16, HEADING2, 300, 0.1),
)
