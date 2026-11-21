package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.ui.Workspace

@Composable
fun ExportPreviewScreen(
	exported: Bitmap,
	saveOutcome: SaveOutcome?,
	onBack: () -> Unit,
	onShare: () -> Unit,
	onSave: () -> Unit,
	onSaveAsFile: () -> Unit,
	appearanceControl: @Composable () -> Unit = {},
) {
	val image = remember(exported) { exported.asImageBitmap() }
	Column(
		Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		FlowRow(
			Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			itemVerticalAlignment = Alignment.CenterVertically,
		) {
			TextButton(onClick = onBack) { Text(stringResource(R.string.back_to_editing)) }
			Text(
				stringResource(R.string.export_preview_title),
				style = MaterialTheme.typography.titleLarge,
				modifier = Modifier.semantics { heading() },
			)
			appearanceControl()
		}
		Workspace(
			modifier = Modifier.weight(1f).fillMaxWidth(),
			preview = { viewport ->
				Image(
					bitmap = image,
					contentDescription = stringResource(R.string.export_preview_image),
					contentScale = ContentScale.Fit,
					modifier = viewport.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large),
				)
			},
			controls = { panel ->
				Column(
					panel.verticalScroll(rememberScrollState()),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Button(
						onClick = onShare,
						modifier = Modifier.fillMaxWidth(),
						shape = MaterialTheme.shapes.small,
					) {
						Text(stringResource(R.string.share))
					}
					FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						TextButton(onClick = onSave) { Text(stringResource(R.string.save)) }
						TextButton(onClick = onSaveAsFile) { Text(stringResource(R.string.save_as_file)) }
					}
					Text(
						stringResource(R.string.export_preview_note),
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						style = MaterialTheme.typography.bodyMedium,
					)
					saveOutcome?.let {
						Text(
							stringResource(
								when (it) {
									SaveOutcome.SAVED_TO_GALLERY -> R.string.save_done
									SaveOutcome.SAVED_TO_FILE -> R.string.save_file_done
									SaveOutcome.FAILED -> R.string.save_failed
								},
							),
							style = MaterialTheme.typography.bodyMedium,
							modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
						)
					}
				}
			},
		)
	}
}
