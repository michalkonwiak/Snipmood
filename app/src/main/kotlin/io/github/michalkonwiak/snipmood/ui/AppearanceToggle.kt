package io.github.michalkonwiak.snipmood.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.settings.Appearance
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun AppearanceToggle(appearance: Appearance, onAppearance: (Appearance) -> Unit) {
	val dark = appearance == Appearance.DARK
	val label = stringResource(R.string.appearance)
	val current = stringResource(if (dark) R.string.appearance_dark else R.string.appearance_light)
	val ink = MaterialTheme.colorScheme.onSurface
	IconButton(
		onClick = { onAppearance(if (dark) Appearance.LIGHT else Appearance.DARK) },
		modifier = Modifier.semantics {
			contentDescription = label
			stateDescription = current
		},
	) {
		Canvas(Modifier.size(20.dp)) {
			val stroke = 1.5.dp.toPx()
			if (dark) {
				drawCircle(ink, radius = size.minDimension * 0.22f, style = Stroke(stroke))
				for (ray in 0 until 8) {
					val angle = ray * Math.PI / 4
					val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
					drawLine(ink, center + direction * (size.width * 0.36f), center + direction * (size.width * 0.46f), stroke, StrokeCap.Round)
				}
			} else {
				val w = size.width
				val h = size.height
				val moon = Path().apply {
					moveTo(w * 0.69f, h * 0.13f)
					cubicTo(w * 0.36f, h * 0.02f, w * 0.09f, h * 0.28f, w * 0.09f, h * 0.54f)
					cubicTo(w * 0.09f, h * 0.93f, w * 0.64f, h * 1.05f, w * 0.89f, h * 0.65f)
					cubicTo(w * 0.51f, h * 0.80f, w * 0.30f, h * 0.35f, w * 0.69f, h * 0.13f)
					close()
				}
				drawPath(moon, ink)
			}
		}
	}
}
