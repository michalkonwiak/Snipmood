package io.github.michalkonwiak.snipmood.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.EditCommand
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.GestureResult
import io.github.michalkonwiak.snipmood.core.Handle
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.withEdgeMoved
import io.github.michalkonwiak.snipmood.ui.Segmented
import io.github.michalkonwiak.snipmood.ui.TonalButton

private enum class Side(val handle: Handle, @param:StringRes val label: Int) {
	TOP(Handle.TOP, R.string.edge_top),
	BOTTOM(Handle.BOTTOM, R.string.edge_bottom),
	LEFT(Handle.LEFT, R.string.edge_left),
	RIGHT(Handle.RIGHT, R.string.edge_right),
}

/**
 * Moves one edge of a cover or of the crop, by a pixel or by ten, with the image in full view above. Sides are the ones
 * the user sees, at any rotation.
 */
@Composable
internal fun EdgePanel(
	title: String,
	document: EditDocument,
	region: RedactionRegion,
	minSide: Int,
	onGesture: (GestureResult) -> Unit,
	modifier: Modifier,
	footer: @Composable () -> Unit,
) {
	var side by rememberSaveable { mutableStateOf(Side.TOP) }
	Column(
		modifier.heightIn(min = 212.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
		Segmented(Side.entries, side, { stringResource(it.label) }, { side = it })
		Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
			for (step in listOf(-10, -1, 1, 10)) {
				val moved = document.withEdgeMoved(region.rect, side.handle, step, minSide)
				val spoken = stringResource(if (step > 0) R.string.edge_in else R.string.edge_out, stringResource(side.label), kotlin.math.abs(step))
				TonalButton(
					if (step > 0) "+$step" else "\u2212${-step}",
					{ moved?.let { onGesture(GestureResult.Command(EditCommand.UpdateRegion(region.id, it), select = region.id)) } },
					Modifier.weight(1f).semantics { contentDescription = spoken },
					enabled = moved != null,
				)
			}
		}
		Text(stringResource(R.string.edge_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
		footer()
	}
}
