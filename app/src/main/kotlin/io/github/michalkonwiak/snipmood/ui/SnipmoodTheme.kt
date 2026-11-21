package io.github.michalkonwiak.snipmood.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ink = Color(0xFFF4F4F4)
private val muted = Color(0xFFA8A8A8)
private val rule = Color(0xFF2C2C2C)

private val colors = darkColorScheme(
	primary = ink,
	onPrimary = Color.Black,
	primaryContainer = Color(0xFF262626),
	onPrimaryContainer = ink,
	secondary = ink,
	onSecondary = Color.Black,
	secondaryContainer = Color(0xFF262626),
	onSecondaryContainer = ink,
	background = Color.Black,
	onBackground = ink,
	surface = Color.Black,
	onSurface = ink,
	surfaceVariant = Color(0xFF222222),
	onSurfaceVariant = muted,
	surfaceContainer = Color(0xFF111111),
	surfaceContainerHigh = Color(0xFF191919),
	outline = Color(0xFF808080),
	outlineVariant = rule,
	surfaceTint = Color.Unspecified,
	error = Color(0xFFFFB4AB),
)

private val shapes = Shapes(
	extraSmall = RoundedCornerShape(6.dp),
	small = RoundedCornerShape(8.dp),
	medium = RoundedCornerShape(10.dp),
	large = RoundedCornerShape(12.dp),
)

@Composable
internal fun SnipmoodTheme(content: @Composable () -> Unit) {
	MaterialTheme(colorScheme = colors, shapes = shapes, content = content)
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
				VerticalDivider(Modifier.fillMaxHeight())
				controls(Modifier.weight(0.7f).fillMaxHeight())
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
