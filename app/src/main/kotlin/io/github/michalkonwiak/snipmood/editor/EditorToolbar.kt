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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.GestureResult
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.RedactionMethod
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
	val onCancelCrop: () -> Unit = {},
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

/** The editor's tools. They have the same height while cropping, so switching never resizes the image. */
@Composable
fun EditorToolbar(state: HomeState.Open, history: EditHistory, actions: EditorActions, modifier: Modifier) {
	Column(modifier) {
		key(state.cropping) {
			Column(
				Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(min = 188.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
			) {
				if (state.cropping) {
					Text(stringResource(R.string.crop_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
					Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						TonalButton(stringResource(R.string.crop_reset), actions.onResetCrop, Modifier.weight(1f), enabled = history.current.crop != null)
						PrimaryButton(stringResource(R.string.crop_done), { actions.onCropping(false) }, Modifier.weight(1f))
					}
				} else {
					CoverPanel(state, actions)
				}
			}
		}
	}
}

@Composable
private fun CoverPanel(state: HomeState.Open, actions: EditorActions) {
	TonalButton(stringResource(R.string.smart_hide), actions.onScan, Modifier.fillMaxWidth(), icon = Icons.Find)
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
	Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
		TonalButton(stringResource(R.string.crop), { actions.onCropping(true) }, Modifier.weight(1f), icon = Icons.Crop)
		TonalButton(stringResource(R.string.rotate), actions.onRotate, Modifier.weight(1f), icon = Icons.Rotate)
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
