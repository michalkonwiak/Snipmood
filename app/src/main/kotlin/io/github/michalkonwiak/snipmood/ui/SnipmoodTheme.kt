package io.github.michalkonwiak.snipmood.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.settings.Appearance

private val darkColors = darkColorScheme(
	primary = Color.White,
	onPrimary = Color.Black,
	primaryContainer = Color(0xFF2A2A2A),
	onPrimaryContainer = Color.White,
	secondary = Color.White,
	onSecondary = Color.Black,
	secondaryContainer = Color(0xFF2A2A2A),
	onSecondaryContainer = Color.White,
	background = Color.Black,
	onBackground = Color.White,
	surface = Color.Black,
	onSurface = Color.White,
	surfaceVariant = Color(0xFF262626),
	onSurfaceVariant = Color(0xFFADADAD),
	surfaceContainerLowest = Color.Black,
	surfaceContainerLow = Color(0xFF121212),
	surfaceContainer = Color(0xFF1A1A1A),
	surfaceContainerHigh = Color(0xFF232323),
	surfaceContainerHighest = Color(0xFF2E2E2E),
	outline = Color(0xFF8C8C8C),
	outlineVariant = Color(0xFF303030),
	surfaceTint = Color.Unspecified,
	error = Color(0xFFFF7A6E),
	onError = Color.Black,
)

private val lightColors = lightColorScheme(
	primary = Color.Black,
	onPrimary = Color.White,
	primaryContainer = Color(0xFFE6E6E6),
	onPrimaryContainer = Color.Black,
	secondary = Color.Black,
	onSecondary = Color.White,
	secondaryContainer = Color(0xFFE6E6E6),
	onSecondaryContainer = Color.Black,
	background = Color.White,
	onBackground = Color.Black,
	surface = Color.White,
	onSurface = Color.Black,
	surfaceVariant = Color(0xFFE8E8E8),
	onSurfaceVariant = Color(0xFF595959),
	surfaceContainerLowest = Color.White,
	surfaceContainerLow = Color(0xFFF5F5F5),
	surfaceContainer = Color(0xFFEFEFEF),
	surfaceContainerHigh = Color(0xFFE7E7E7),
	surfaceContainerHighest = Color(0xFFDDDDDD),
	outline = Color(0xFF6E6E6E),
	outlineVariant = Color(0xFFDADADA),
	surfaceTint = Color.Unspecified,
	error = Color(0xFFB3261E),
	onError = Color.White,
)

private val shapes = Shapes(
	extraSmall = RoundedCornerShape(8.dp),
	small = RoundedCornerShape(12.dp),
	medium = RoundedCornerShape(16.dp),
	large = RoundedCornerShape(22.dp),
	extraLarge = RoundedCornerShape(28.dp),
)

@Composable
internal fun Appearance.isDark(): Boolean = when (this) {
	Appearance.SYSTEM -> isSystemInDarkTheme()
	Appearance.LIGHT -> false
	Appearance.DARK -> true
}

@Composable
internal fun SnipmoodTheme(appearance: Appearance = Appearance.DARK, content: @Composable () -> Unit) {
	MaterialTheme(
		colorScheme = if (appearance.isDark()) darkColors else lightColors,
		shapes = shapes,
		typography = snipmoodTypography,
		content = content,
	)
}

/** The image and its controls: below it on a phone, beside it in a wide window. */
@Composable
internal fun Workspace(
	modifier: Modifier = Modifier,
	preview: @Composable (Modifier) -> Unit,
	controls: @Composable (Modifier) -> Unit,
) {
	BoxWithConstraints(modifier) {
		if (maxWidth >= 720.dp || (maxWidth >= 560.dp && maxHeight < 420.dp)) {
			val controlsWidth = (maxWidth * 0.42f).coerceAtMost(380.dp)
			Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
				preview(Modifier.weight(1f).fillMaxHeight())
				controls(Modifier.width(controlsWidth).fillMaxHeight())
			}
		} else {
			val controlsHeight = maxHeight * 0.54f
			Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				preview(Modifier.weight(1f).fillMaxWidth())
				controls(Modifier.fillMaxWidth().heightIn(max = controlsHeight))
			}
		}
	}
}
