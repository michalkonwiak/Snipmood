package io.github.michalkonwiak.snipmood.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.settings.Appearance

@Composable
internal fun AppearanceMenu(appearance: Appearance, onAppearance: (Appearance) -> Unit) {
	var expanded by remember { mutableStateOf(false) }
	val label = stringResource(R.string.appearance)
	val current = stringResource(appearance.label())
	val ink = MaterialTheme.colorScheme.onSurface
	Box {
		IconButton(
			onClick = { expanded = true },
			modifier = Modifier.semantics {
				contentDescription = label
				stateDescription = current
			},
		) {
			Canvas(Modifier.size(20.dp)) {
				val stroke = 1.5.dp.toPx()
				val diameter = size.minDimension - stroke
				val inset = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2)
				drawCircle(ink, radius = diameter / 2, style = Stroke(stroke))
				drawArc(ink, -90f, 180f, true, topLeft = inset, size = Size(diameter, diameter))
			}
		}
		DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
			for (option in Appearance.entries) {
				DropdownMenuItem(
					text = { Text(stringResource(option.label())) },
					trailingIcon = if (option == appearance) ({ Text("✓") }) else null,
					modifier = Modifier.semantics { selected = option == appearance },
					onClick = {
						expanded = false
						onAppearance(option)
					},
				)
			}
		}
	}
}

private fun Appearance.label(): Int = when (this) {
	Appearance.LIGHT -> R.string.appearance_light
	Appearance.DARK -> R.string.appearance_dark
}
