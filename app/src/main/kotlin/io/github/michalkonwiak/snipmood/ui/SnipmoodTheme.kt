package io.github.michalkonwiak.snipmood.ui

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.settings.Appearance

private val darkInk = Color(0xFFF5F5F5)
private val lightInk = Color(0xFF191919)

private val darkColors = darkColorScheme(
	primary = darkInk,
	onPrimary = lightInk,
	primaryContainer = Color(0xFF2D2D2D),
	onPrimaryContainer = darkInk,
	secondary = darkInk,
	onSecondary = lightInk,
	secondaryContainer = Color(0xFF2D2D2D),
	onSecondaryContainer = darkInk,
	background = Color(0xFF101010),
	onBackground = darkInk,
	surface = Color(0xFF101010),
	onSurface = darkInk,
	surfaceVariant = Color(0xFF222222),
	onSurfaceVariant = Color(0xFFACACAC),
	surfaceContainerLow = Color(0xFF151515),
	surfaceContainer = Color(0xFF1C1C1C),
	surfaceContainerHigh = Color(0xFF252525),
	outline = Color(0xFF8A8A8A),
	outlineVariant = Color(0xFF363636),
	surfaceTint = Color.Unspecified,
	error = darkInk,
	onError = lightInk,
)

private val lightColors = lightColorScheme(
	primary = lightInk,
	onPrimary = darkInk,
	primaryContainer = Color(0xFFE5E5E5),
	onPrimaryContainer = lightInk,
	secondary = lightInk,
	onSecondary = darkInk,
	secondaryContainer = Color(0xFFE5E5E5),
	onSecondaryContainer = lightInk,
	background = Color(0xFFF8F8F8),
	onBackground = lightInk,
	surface = Color(0xFFF8F8F8),
	onSurface = lightInk,
	surfaceVariant = Color(0xFFE9E9E9),
	onSurfaceVariant = Color(0xFF565656),
	surfaceContainerLow = Color(0xFFF1F1F1),
	surfaceContainer = Color(0xFFEAEAEA),
	surfaceContainerHigh = Color(0xFFDFDFDF),
	outline = Color(0xFF676767),
	outlineVariant = Color(0xFFD3D3D3),
	surfaceTint = Color.Unspecified,
	error = lightInk,
	onError = darkInk,
)

private val shapes = Shapes(
	extraSmall = RoundedCornerShape(6.dp),
	small = RoundedCornerShape(8.dp),
	medium = RoundedCornerShape(10.dp),
	large = RoundedCornerShape(12.dp),
)

@Composable
internal fun SnipmoodTheme(appearance: Appearance = Appearance.DARK, content: @Composable () -> Unit) {
	val colors = when (appearance) {
		Appearance.LIGHT -> lightColors
		Appearance.DARK -> darkColors
	}
	MaterialTheme(colorScheme = colors, shapes = shapes, content = content)
}

@Composable
internal fun Workspace(
	modifier: Modifier = Modifier,
	preview: @Composable (Modifier) -> Unit,
	controls: @Composable (Modifier) -> Unit,
) {
	BoxWithConstraints(modifier) {
		if (maxWidth >= 720.dp || (maxWidth >= 560.dp && maxHeight < 420.dp)) {
			val controlsWidth = (maxWidth * 0.42f).coerceAtMost(360.dp)
			Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
				preview(Modifier.weight(1f).fillMaxHeight())
				VerticalDivider(Modifier.fillMaxHeight())
				controls(Modifier.width(controlsWidth).fillMaxHeight())
			}
		} else {
			val controlsHeight = maxHeight * 0.54f
			Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				preview(Modifier.weight(1f).fillMaxWidth())
				HorizontalDivider()
				controls(Modifier.fillMaxWidth().heightIn(max = controlsHeight))
			}
		}
	}
}
