package io.github.michalkonwiak.snipmood.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.TonalButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.Background
import io.github.michalkonwiak.snipmood.core.Caption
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

/** The picture's shape: one tile per format, drawn in its proportions, and the two tools that change the screenshot. */
@Composable
internal fun FormatPanel(preset: PresetId, actions: EditorActions) {
	Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
		for (option in Presets.all) FormatTile(option.id, option.id == preset, Modifier.weight(1f)) { actions.onPreset(option.id) }
	}
	Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
		TonalButton(stringResource(R.string.crop), { actions.onCropping(true) }, Modifier.weight(1f), icon = Icons.Crop)
		TonalButton(stringResource(R.string.rotate), actions.onRotate, Modifier.weight(1f), icon = Icons.Rotate)
	}
}

@Composable
private fun FormatTile(preset: PresetId, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	val ink = if (chosen) colors.onPrimary else colors.onSurface
	val (width, height) = when (preset) {
		PresetId.STORY_9_16 -> 16.dp to 28.dp
		PresetId.SQUARE_1_1 -> 24.dp to 24.dp
		PresetId.CHAT_CARD -> 22.dp to 28.dp
	}
	Row(
		modifier
			.clip(MaterialTheme.shapes.medium)
			.background(if (chosen) colors.primary else colors.surfaceContainerHigh)
			.selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
			.heightIn(min = 60.dp)
			.padding(horizontal = 8.dp, vertical = 8.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
	) {
		Box(Modifier.size(width, height).border(2.dp, ink, RoundedCornerShape(5.dp)))
		Text(stringResource(preset.label()), style = MaterialTheme.typography.labelMedium, color = ink)
	}
}

@Composable
internal fun BackgroundPanel(style: Style, onStyle: (Style) -> Unit) {
	FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween, maxItemsInEachRow = 6) {
		for (option in backgroundOptions) {
			EditorSwatch(
				name = stringResource(option.name),
				chosen = option.background == style.background,
				brush = option.background.brush(),
				onClick = { onStyle(style.copy(background = option.background)) },
			)
		}
	}
}

@Composable
internal fun FramePanel(style: Style, onPreview: (Style) -> Unit, onStyle: (Style) -> Unit) {
	Column(Modifier.fillMaxWidth()) {
		StyleSlider(R.string.style_padding, style.paddingFraction, Style.MAX_PADDING, { onPreview(style.copy(paddingFraction = it)) }) { onStyle(style.copy(paddingFraction = it)) }
		StyleSlider(R.string.style_corners, style.cornerRadiusFraction, Style.MAX_CORNER_RADIUS, { onPreview(style.copy(cornerRadiusFraction = it)) }) { onStyle(style.copy(cornerRadiusFraction = it)) }
		Row(
			Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = style.shadow, role = Role.Switch) { onStyle(style.copy(shadow = it)) },
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(stringResource(R.string.style_shadow), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
			Switch(checked = style.shadow, onCheckedChange = null)
		}
	}
}

@Composable
internal fun CaptionField(style: Style, onPreview: (Style) -> Unit, onStyle: (Style) -> Unit) {
	var draft by rememberSaveable(style.caption) { mutableStateOf(style.caption?.text.orEmpty()) }
	var committed by remember(style.caption) { mutableStateOf(style.caption) }
	val focus = LocalFocusManager.current
	fun commit() {
		val next = draft.trim().takeIf { it.isNotEmpty() }?.let(::Caption)
		if (next == committed) return
		committed = next
		onStyle(style.copy(caption = next))
	}
	val leaving by rememberUpdatedState { commit() }
	DisposableEffect(Unit) { onDispose { leaving() } }
	OutlinedTextField(
		value = draft,
		onValueChange = { text ->
			if (text.length <= Caption.MAX_LENGTH) {
				draft = text
				onPreview(style.copy(caption = text.trim().takeIf { it.isNotEmpty() }?.let(::Caption)))
			}
		},
		label = { Text(stringResource(R.string.style_caption)) },
		supportingText = { Text(stringResource(R.string.style_caption_count, draft.length, Caption.MAX_LENGTH)) },
		maxLines = 3,
		keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
		keyboardActions = KeyboardActions(onDone = {
			commit()
			focus.clearFocus()
		}),
		modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) commit() },
	)
}

@Composable
private fun StyleSlider(@StringRes label: Int, value: Float, max: Float, onPreview: (Float) -> Unit, onCommit: (Float) -> Unit) {
	val name = stringResource(label)
	val state = remember(value, max) { SliderState(value, 0, 0f..max) }
	val commit by rememberUpdatedState(onCommit)
	Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
		Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.widthIn(min = 104.dp))
		Slider(
			state,
			onValueChange = {
				state.value = it
				onPreview(it)
			},
			onValueChangeFinished = { if (state.value != value) commit(state.value) },
			modifier = Modifier.weight(1f).semantics { contentDescription = name },
		)
	}
}

@Composable
private fun Background.brush(): Brush = when (this) {
	is Background.Solid -> Brush.linearGradient(listOf(Color(color.argb), Color(color.argb)))
	is Background.LinearGradient -> Brush.linearGradient(listOf(Color(start.argb), Color(end.argb)))
}
