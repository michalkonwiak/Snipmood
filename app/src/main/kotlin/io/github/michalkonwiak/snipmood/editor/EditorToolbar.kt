package io.github.michalkonwiak.snipmood.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import io.github.michalkonwiak.snipmood.core.TranscriptItem
import io.github.michalkonwiak.snipmood.ui.IconAction
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.TonalButton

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
	val onPreviewStyle: (Style) -> Unit = {},
	val onCancelCrop: () -> Unit = {},
	val onUndoRemoval: () -> Unit = {},
	val onInsertMessage: (Int, TranscriptItem.Message) -> Unit = { _, _ -> },
	val onStay: () -> Unit = {},
	val onRegenerate: () -> Unit = {},
	val onShowExport: (Boolean) -> Unit = {},
	val onCancelExport: () -> Unit = {},
	val onSave: () -> Unit = {},
	val onSaveAsFile: () -> Unit = {},
	val onScan: () -> Unit = {},
	val onCloseDetection: () -> Unit = {},
	val onAcceptFinding: (FindingId) -> Unit = {},
	val onRejectFinding: (FindingId) -> Unit = {},
	val onUndoAnswer: () -> Unit = {},
	val onAcceptAll: (Set<FindingId>) -> Unit = {},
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

/** The tool panels, in dock order. */
private enum class EditorPanel(@param:StringRes val label: Int, val icon: ImageVector) {
	COVER(R.string.panel_cover, Icons.Cover),
	FORMAT(R.string.style_format, Icons.Format),
	BACKGROUND(R.string.style_background, Icons.Background),
	FRAME(R.string.panel_frame, Icons.Frame),
	CAPTION(R.string.style_caption, Icons.Caption),
}

/**
 * The editor's tools: one panel and a dock that switches between panels. Every panel has the same height, so switching
 * or selecting never resizes the image.
 */
@Composable
fun EditorToolbar(state: HomeState.Open, history: EditHistory, actions: EditorActions, modifier: Modifier) {
	var panel by rememberSaveable { mutableStateOf(EditorPanel.COVER) }
	Column(modifier) {
		key(panel, state.cropping) {
			Column(
				Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(min = 148.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
			) {
				val style = history.current.style
				if (state.cropping) {
					Text(stringResource(R.string.crop_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
					Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						TonalButton(stringResource(R.string.crop_reset), actions.onResetCrop, Modifier.weight(1f), enabled = history.current.crop != null)
						PrimaryButton(stringResource(R.string.crop_done), { actions.onCropping(false) }, Modifier.weight(1f))
					}
				} else when (panel) {
					EditorPanel.COVER -> CoverPanel(state, actions)
					EditorPanel.FORMAT -> FormatPanel(history.current.preset, actions)
					EditorPanel.BACKGROUND -> BackgroundPanel(style, actions.onStyle)
					EditorPanel.FRAME -> FramePanel(style, actions.onPreviewStyle, actions.onStyle)
					EditorPanel.CAPTION -> CaptionField(style, actions.onPreviewStyle, actions.onStyle)
				}
			}
		}
		if (!state.cropping) {
			// Large text keeps its size: the dock takes a second row, so every tool stays in sight.
			val large = LocalDensity.current.fontScale > 1.25f
			FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp).selectableGroup(), maxItemsInEachRow = if (large) 3 else EditorPanel.entries.size) {
				for (option in EditorPanel.entries) DockItem(option, option == panel, Modifier.weight(1f)) { panel = option }
			}
		}
	}
}

@Composable
private fun DockItem(panel: EditorPanel, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Column(
		modifier
			.clip(MaterialTheme.shapes.medium)
			.selectable(selected = chosen, role = Role.Tab, onClick = onClick)
			.heightIn(min = 60.dp)
			.padding(vertical = 6.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
	) {
		Box(
			Modifier.size(width = 52.dp, height = 30.dp).background(if (chosen) colors.primary else Color.Transparent, CircleShape),
			contentAlignment = Alignment.Center,
		) {
			Icon(panel.icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = if (chosen) colors.onPrimary else colors.onSurfaceVariant)
		}
		Text(
			stringResource(panel.label),
			style = MaterialTheme.typography.labelSmall,
			color = if (chosen) colors.onSurface else colors.onSurfaceVariant,
			maxLines = 1,
			modifier = Modifier.padding(horizontal = 4.dp),
		)
	}
}

@Composable
private fun CoverPanel(state: HomeState.Open, actions: EditorActions) {
	Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
		TonalButton(stringResource(R.string.smart_hide), actions.onScan, Modifier.weight(1f), icon = Icons.Find)
		TonalButton(stringResource(R.string.rebuild_action), actions.onRebuild, Modifier.weight(1f), icon = Icons.Redraw)
	}
	// The ring shows the color of the selected cover, or the color the next cover will get.
	val shown = when (val method = state.history?.current?.redactions?.firstOrNull { it.id == state.selected }?.method) {
		is RedactionMethod.SolidFill -> method.color
		null -> state.fill
	}
	Row(verticalAlignment = Alignment.CenterVertically) {
		Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup()) {
			for (option in fillOptions) {
				EditorSwatch(
					name = stringResource(option.name),
					chosen = option.color == shown,
					brush = SolidColor(Color(option.color.argb)),
					onClick = { actions.onFill(option.color) },
				)
			}
		}
		// Always there, so selecting a cover moves nothing.
		IconAction(Icons.Trash, stringResource(R.string.delete_cover), actions.onDelete, enabled = state.selected != null)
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
		Box(Modifier.size(38.dp).then(ring), contentAlignment = Alignment.Center) {
			Box(
				Modifier.size(28.dp).background(brush, CircleShape)
					.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
			)
		}
	}
}
