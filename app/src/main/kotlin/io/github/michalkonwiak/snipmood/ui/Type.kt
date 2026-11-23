package io.github.michalkonwiak.snipmood.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.michalkonwiak.snipmood.R

@OptIn(ExperimentalTextApi::class)
private fun face(weight: Int) = Font(
	R.font.atkinson_hyperlegible_next,
	weight = FontWeight(weight),
	variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** One family for everything: the most legible letters there are, next to solid bars that hide them. */
internal val interfaceFamily = FontFamily(face(400), face(500), face(600), face(700), face(800))

private fun style(size: Int, line: Int, weight: Int, tracking: TextUnit = 0.em) = TextStyle(
	fontFamily = interfaceFamily,
	fontSize = size.sp,
	lineHeight = line.sp,
	fontWeight = FontWeight(weight),
	letterSpacing = tracking,
)

internal val snipmoodTypography = Typography(
	displayLarge = style(48, 50, 800, (-0.035).em),
	displayMedium = style(40, 43, 800, (-0.032).em),
	displaySmall = style(33, 37, 800, (-0.028).em),
	headlineLarge = style(30, 34, 700, (-0.024).em),
	headlineMedium = style(26, 31, 700, (-0.02).em),
	headlineSmall = style(22, 27, 700, (-0.016).em),
	titleLarge = style(20, 25, 700, (-0.012).em),
	titleMedium = style(17, 22, 600, (-0.008).em),
	titleSmall = style(15, 20, 600),
	bodyLarge = style(17, 25, 400),
	bodyMedium = style(15, 22, 400),
	bodySmall = style(13, 18, 400),
	labelLarge = style(16, 20, 600),
	labelMedium = style(13, 17, 600),
	labelSmall = style(12, 15, 600),
)
