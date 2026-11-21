package io.github.michalkonwiak.snipmood.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.Background
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.Presets
import io.github.michalkonwiak.snipmood.core.Style

data class BackgroundOption(val background: Background, @param:StringRes val name: Int)

private fun solid(argb: Long) = Background.Solid(OpaqueColor(argb.toInt()))

private fun gradient(start: Long, end: Long, angle: Int) = Background.LinearGradient(OpaqueColor(start.toInt()), OpaqueColor(end.toInt()), angle)

val backgroundOptions: List<BackgroundOption> = listOf(
	BackgroundOption(Style.Default.background, R.string.background_midnight),
	BackgroundOption(solid(0xFFFFFFFF), R.string.background_white),
	BackgroundOption(solid(0xFF000000), R.string.background_black),
	BackgroundOption(solid(0xFFF3E8FF), R.string.background_lilac),
	BackgroundOption(gradient(0xFF7F5AF0, 0xFFFF8E53, 135), R.string.background_sunset),
	BackgroundOption(gradient(0xFF00C6FF, 0xFF0072FF, 90), R.string.background_ocean),
	BackgroundOption(gradient(0xFFF7971E, 0xFFFFD200, 45), R.string.background_mango),
	BackgroundOption(gradient(0xFF11998E, 0xFF38EF7D, 120), R.string.background_mint),
	BackgroundOption(gradient(0xFFFC466B, 0xFF3F5EFB, 60), R.string.background_neon),
	BackgroundOption(gradient(0xFF232526, 0xFF414345, 90), R.string.background_graphite),
	BackgroundOption(gradient(0xFFFFAFBD, 0xFFFFC3A0, 150), R.string.background_peach),
	BackgroundOption(gradient(0xFF8E2DE2, 0xFF4A00E0, 30), R.string.background_grape),
)

@StringRes
fun PresetId.label(): Int = when (this) {
	PresetId.STORY_9_16 -> R.string.preset_story
	PresetId.SQUARE_1_1 -> R.string.preset_square
	PresetId.CHAT_CARD -> R.string.preset_chat_card
}

@Composable
fun StylePanel(preset: PresetId, style: Style, onPreset: (PresetId) -> Unit, onStyle: (Style) -> Unit) {
	Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
		Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			for (option in Presets.all) {
				FilterChip(
					selected = option.id == preset,
					onClick = { onPreset(option.id) },
					label = { Text(stringResource(option.id.label())) },
				)
			}
		}
		Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
			for (option in backgroundOptions) {
				val name = stringResource(option.name)
				val chosen = option.background == style.background
				Box(
					Modifier
						.size(36.dp)
						.clip(CircleShape)
						.background(option.background.brush())
						.border(if (chosen) 3.dp else 1.dp, if (chosen) Color(0xFF6750A4) else Color.Gray, CircleShape)
						.selectable(selected = chosen, role = Role.RadioButton, onClick = { onStyle(style.copy(background = option.background)) })
						.semantics { contentDescription = name },
				)
			}
		}
		StyleSlider(R.string.style_padding, style.paddingFraction, Style.MAX_PADDING) { onStyle(style.copy(paddingFraction = it)) }
		StyleSlider(R.string.style_corners, style.cornerRadiusFraction, Style.MAX_CORNER_RADIUS) { onStyle(style.copy(cornerRadiusFraction = it)) }
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			Text(stringResource(R.string.style_shadow))
			Switch(checked = style.shadow, onCheckedChange = { onStyle(style.copy(shadow = it)) })
		}
	}
}

@Composable
private fun StyleSlider(@StringRes label: Int, value: Float, max: Float, onCommit: (Float) -> Unit) {
	val name = stringResource(label)
	val state = remember(value, max) { SliderState(value, 0, 0f..max) }
	val commit by rememberUpdatedState(onCommit)
	Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
		Text(name)
		Slider(
			state,
			onValueChange = { state.value = it },
			onValueChangeFinished = { if (state.value != value) commit(state.value) },
			modifier = Modifier.semantics { contentDescription = name },
		)
	}
}

@Composable
private fun Background.brush(): Brush = when (this) {
	is Background.Solid -> Brush.linearGradient(listOf(Color(color.argb), Color(color.argb)))
	is Background.LinearGradient -> Brush.linearGradient(listOf(Color(start.argb), Color(end.argb)))
}
