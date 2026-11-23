package io.github.michalkonwiak.snipmood.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.HomeState
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.RebuildState
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.GestureResult
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.Style

data class EditorActions(
	val onGesture: (GestureResult) -> Unit = {},
	val onUndo: () -> Unit = {},
	val onRedo: () -> Unit = {},
	val onDelete: () -> Unit = {},
	val onFill: (OpaqueColor) -> Unit = {},
	val onRotate: () -> Unit = {},
	val onCropping: (Boolean) -> Unit = {},
	val onResetCrop: () -> Unit = {},
	val onPreset: (PresetId) -> Unit = {},
	val onStyle: (Style) -> Unit = {},
	val onShowExport: (Boolean) -> Unit = {},
	val onCancelExport: () -> Unit = {},
	val onSave: () -> Unit = {},
	val onSaveAsFile: () -> Unit = {},
	val onScan: () -> Unit = {},
	val onCloseDetection: () -> Unit = {},
	val onAcceptFinding: (FindingId) -> Unit = {},
	val onRejectFinding: (FindingId) -> Unit = {},
	val onAcceptHighConfidence: () -> Unit = {},
	val onRebuild: () -> Unit = {},
	val onEditRebuild: ((RebuildState.Review) -> RebuildState.Review) -> Unit = {},
	val onApplyRebuild: () -> Unit = {},
	val onCloseRebuild: () -> Unit = {},
)

data class FillOption(val color: OpaqueColor, @param:StringRes val name: Int)

val fillOptions: List<FillOption> = listOf(
	FillOption(OpaqueColor.Black, R.string.fill_black),
	FillOption(OpaqueColor(0xFFFFFFFF.toInt()), R.string.fill_white),
	FillOption(OpaqueColor(0xFF6B6B6B.toInt()), R.string.fill_gray),
	FillOption(OpaqueColor(0xFFD32F2F.toInt()), R.string.fill_red),
	FillOption(OpaqueColor(0xFF1E63D6.toInt()), R.string.fill_blue),
	FillOption(OpaqueColor(0xFFF5C400.toInt()), R.string.fill_yellow),
)

@Composable
fun EditorToolbar(state: HomeState.Open, history: EditHistory, actions: EditorActions, modifier: Modifier) {
	var panel by rememberSaveable { mutableStateOf(EditorPanel.COVER) }
	Column(modifier) {
		if (!state.cropping) {
			SecondaryTabRow(selectedTabIndex = panel.ordinal, divider = {}) {
				Tab(
					selected = panel == EditorPanel.COVER,
					onClick = { panel = EditorPanel.COVER },
					text = { Text(stringResource(R.string.panel_cover)) },
				)
				Tab(
					selected = panel == EditorPanel.STYLE,
					onClick = { panel = EditorPanel.STYLE },
					text = { Text(stringResource(R.string.panel_style)) },
				)
			}
		}
		key(panel, state.cropping) {
			val scroll = rememberScrollState()
			val scope = rememberCoroutineScope()
			Column(
				Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll),
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					TextButton(onClick = actions.onUndo, enabled = history.canUndo) { Text(stringResource(R.string.undo)) }
					TextButton(onClick = actions.onRedo, enabled = history.canRedo) { Text(stringResource(R.string.redo)) }
					TextButton(onClick = actions.onRotate) { Text(stringResource(R.string.rotate)) }
					TextButton(onClick = { actions.onCropping(!state.cropping) }) {
						Text(stringResource(if (state.cropping) R.string.crop_done else R.string.crop))
					}
				}
				if (state.cropping) {
					TextButton(onClick = actions.onResetCrop, enabled = history.current.crop != null) { Text(stringResource(R.string.crop_reset)) }
				} else when (panel) {
					EditorPanel.COVER -> CoverPanel(state, actions)
					EditorPanel.STYLE -> StylePanel(history.current.preset, history.current.style, actions.onPreset, actions.onStyle)
				}
			}
			if (!state.cropping && panel == EditorPanel.STYLE && scroll.maxValue in 1 until Int.MAX_VALUE) {
				HorizontalDivider()
				val more = scroll.canScrollForward
				TextButton(
					modifier = Modifier.align(Alignment.End),
					contentPadding = PaddingValues(horizontal = 12.dp),
					onClick = {
						scope.launch {
							scroll.animateScrollTo(if (more) (scroll.value + scroll.viewportSize).coerceAtMost(scroll.maxValue) else 0)
						}
					},
				) {
					Text(stringResource(if (more) R.string.more_style_options else R.string.style_back_to_top))
				}
			}
		}
	}
}

private enum class EditorPanel { COVER, STYLE }

@Composable
private fun CoverPanel(state: HomeState.Open, actions: EditorActions) {
	// The hint and the Delete button share one slot, so selecting a cover never moves the image under the finger.
	Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
		if (state.selected != null) {
			TextButton(onClick = actions.onDelete) { Text(stringResource(R.string.delete_cover)) }
		} else {
			Text(
				stringResource(R.string.cover_draw_hint),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
	}
	// The ring shows the color of the selected cover, or the color the next cover will get.
	val shown = when (val method = state.history?.current?.redactions?.firstOrNull { it.id == state.selected }?.method) {
		is RedactionMethod.SolidFill -> method.color
		null -> state.fill
	}
	Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
		for (option in fillOptions) {
			EditorSwatch(
				name = stringResource(option.name),
				chosen = option.color == shown,
				brush = SolidColor(Color(option.color.argb)),
				onClick = { actions.onFill(option.color) },
			)
		}
	}
}

@Composable
internal fun EditorSwatch(name: String, chosen: Boolean, brush: Brush, onClick: () -> Unit) {
	val ring = if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
	Box(
		Modifier.size(48.dp).clip(CircleShape)
			.selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
			.semantics { contentDescription = name },
		contentAlignment = Alignment.Center,
	) {
		Box(Modifier.size(34.dp).then(ring), contentAlignment = Alignment.Center) {
			Box(
				Modifier.size(24.dp).background(brush, CircleShape)
					.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
			)
		}
	}
}
