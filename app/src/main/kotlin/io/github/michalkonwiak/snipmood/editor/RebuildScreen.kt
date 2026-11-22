package io.github.michalkonwiak.snipmood.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.RebuildState
import io.github.michalkonwiak.snipmood.core.Side
import io.github.michalkonwiak.snipmood.core.Transcript
import io.github.michalkonwiak.snipmood.core.TranscriptItem
import io.github.michalkonwiak.snipmood.render.RebuildOptions

/**
 * Rebuild mode (ADR-0007): the user checks what was read before anything is drawn. Every edit redraws the preview, and
 * only the reviewed transcript reaches the new image.
 */
@Composable
internal fun RebuildScreen(
	state: RebuildState,
	onEdit: (Transcript, RebuildOptions) -> Unit,
	onApply: () -> Unit,
	onClose: () -> Unit,
	onRetry: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
		FlowRow(
			Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			itemVerticalAlignment = Alignment.CenterVertically,
		) {
			TextButton(onClick = onClose) { Text(stringResource(R.string.rebuild_cancel)) }
			Text(stringResource(R.string.rebuild_title), style = MaterialTheme.typography.titleMedium)
			Button(
				onClick = onApply,
				enabled = state is RebuildState.Review && state.transcript.items.isNotEmpty(),
				shape = MaterialTheme.shapes.small,
			) { Text(stringResource(R.string.rebuild_apply)) }
		}
		when (state) {
			RebuildState.Closed -> Unit
			RebuildState.Reading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
					CircularProgressIndicator()
					Text(stringResource(R.string.rebuild_reading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
				}
			}
			RebuildState.Failed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Text(stringResource(R.string.rebuild_failed), color = MaterialTheme.colorScheme.error)
				OutlinedButton(onClick = onRetry, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.smart_hide_retry)) }
			}
			is RebuildState.Review -> Review(state, onEdit)
		}
	}
}

@Composable
private fun Review(state: RebuildState.Review, onEdit: (Transcript, RebuildOptions) -> Unit) {
	val transcript = state.transcript
	val options = state.options
	fun replace(index: Int, item: TranscriptItem?) =
		onEdit(Transcript(transcript.items.toMutableList().apply { if (item == null) removeAt(index) else set(index, item) }), options)
	Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		state.preview?.let { preview ->
			Image(
				preview.asImageBitmap(),
				contentDescription = stringResource(R.string.rebuild_preview),
				modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
					.padding(vertical = 4.dp),
				contentScale = ContentScale.Fit,
			)
		}
		Text(stringResource(R.string.rebuild_explanation), style = MaterialTheme.typography.bodyMedium)
		OutlinedTextField(
			value = options.themName,
			onValueChange = { onEdit(transcript, options.copy(themName = it.take(30))) },
			label = { Text(stringResource(R.string.rebuild_their_name)) },
			singleLine = true,
			modifier = Modifier.fillMaxWidth(),
		)
		SwitchRow(stringResource(R.string.rebuild_show_dates), options.showSeparators) { onEdit(transcript, options.copy(showSeparators = it)) }
		SwitchRow(stringResource(R.string.rebuild_dark), options.dark) { onEdit(transcript, options.copy(dark = it)) }
		if (transcript.items.isEmpty()) Text(stringResource(R.string.rebuild_empty))
		transcript.items.forEachIndexed { index, item ->
			Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					when (item) {
						is TranscriptItem.Message -> OutlinedButton(
							onClick = { replace(index, item.copy(side = if (item.side == Side.ME) Side.THEM else Side.ME)) },
							shape = MaterialTheme.shapes.small,
						) { Text(stringResource(if (item.side == Side.ME) R.string.rebuild_side_me else R.string.rebuild_side_them)) }
						is TranscriptItem.Separator -> Text(stringResource(R.string.rebuild_separator), style = MaterialTheme.typography.labelLarge)
					}
					TextButton(onClick = { replace(index, null) }) { Text(stringResource(R.string.rebuild_remove)) }
				}
				OutlinedTextField(
					value = when (item) {
						is TranscriptItem.Message -> item.text
						is TranscriptItem.Separator -> item.text
					},
					onValueChange = { text ->
						replace(
							index,
							when (item) {
								is TranscriptItem.Message -> item.copy(text = text)
								is TranscriptItem.Separator -> item.copy(text = text)
							},
						)
					},
					modifier = Modifier.fillMaxWidth(),
				)
			}
		}
	}
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
		Text(label, Modifier.weight(1f))
		Switch(checked = checked, onCheckedChange = onChange)
	}
}
