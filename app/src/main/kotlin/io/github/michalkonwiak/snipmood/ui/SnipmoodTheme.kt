package io.github.michalkonwiak.snipmood.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val lightColors = lightColorScheme(
	primary = Color(0xFF27584B),
	onPrimary = Color.White,
	primaryContainer = Color(0xFFDAEEE4),
	onPrimaryContainer = Color(0xFF163B30),
	secondary = Color(0xFF465D52),
	onSecondary = Color.White,
	secondaryContainer = Color(0xFFDCEBE0),
	onSecondaryContainer = Color(0xFF203B30),
	background = Color(0xFFF5F5EF),
	onBackground = Color(0xFF181F1C),
	surface = Color(0xFFFCFDF9),
	onSurface = Color(0xFF181F1C),
	surfaceVariant = Color(0xFFE3EBE4),
	onSurfaceVariant = Color(0xFF46534C),
	surfaceContainer = Color(0xFFE9EEE9),
	outline = Color(0xFF69776F),
	outlineVariant = Color(0xFFC6D2C9),
)

private val darkColors = darkColorScheme(
	primary = Color(0xFFA7D6C4),
	onPrimary = Color(0xFF17382E),
	primaryContainer = Color(0xFF264A3E),
	onPrimaryContainer = Color(0xFFD4F1E5),
	secondary = Color(0xFFBDD0C5),
	onSecondary = Color(0xFF263F34),
	secondaryContainer = Color(0xFF344B40),
	onSecondaryContainer = Color(0xFFDDEFE4),
	background = Color(0xFF141C19),
	onBackground = Color(0xFFE5EEE8),
	surface = Color(0xFF1E2A25),
	onSurface = Color(0xFFE5EEE8),
	surfaceVariant = Color(0xFF303F37),
	onSurfaceVariant = Color(0xFFC0CCC4),
	surfaceContainer = Color(0xFF26332D),
	outline = Color(0xFF92A197),
	outlineVariant = Color(0xFF405148),
)

private val shapes = Shapes(
	medium = RoundedCornerShape(16.dp),
	large = RoundedCornerShape(22.dp),
	extraLarge = RoundedCornerShape(28.dp),
)

@Composable
internal fun SnipmoodTheme(content: @Composable () -> Unit) {
	MaterialTheme(
		colorScheme = if (isSystemInDarkTheme()) darkColors else lightColors,
		shapes = shapes,
		content = content,
	)
}

@Composable
internal fun WorkPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Surface(
		modifier = modifier,
		shape = MaterialTheme.shapes.large,
		color = colors.surface.copy(alpha = 0.86f),
		contentColor = colors.onSurface,
		border = BorderStroke(1.dp, colors.outlineVariant),
		content = content,
	)
}

@Composable
internal fun Workspace(
	modifier: Modifier = Modifier,
	preview: @Composable (Modifier) -> Unit,
	controls: @Composable (Modifier) -> Unit,
) {
	BoxWithConstraints(modifier) {
		if (maxWidth >= 640.dp) {
			Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
				preview(Modifier.weight(1f).fillMaxHeight())
				controls(Modifier.weight(0.7f).fillMaxHeight())
			}
		} else {
			val controlsHeight = maxHeight * 0.54f
			Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				preview(Modifier.weight(1f).fillMaxWidth())
				controls(Modifier.fillMaxWidth().heightIn(max = controlsHeight))
			}
		}
	}
}
