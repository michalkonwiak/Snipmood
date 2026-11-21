package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun ExportPreviewScreen(
	exported: Bitmap,
	saveOutcome: SaveOutcome?,
	onBack: () -> Unit,
	onShare: () -> Unit,
	onSave: () -> Unit,
	onSaveAsFile: () -> Unit,
) {
	val image = remember(exported) { exported.asImageBitmap() }
	Column(
		modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
		verticalArrangement = Arrangement.spacedBy(12.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		Text(stringResource(R.string.export_preview_title), style = MaterialTheme.typography.titleLarge)
		Image(
			bitmap = image,
			contentDescription = stringResource(R.string.export_preview_image),
			contentScale = ContentScale.Fit,
			modifier = Modifier.weight(1f).fillMaxWidth(),
		)
		Text(stringResource(R.string.export_preview_note), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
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
		Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
			OutlinedButton(onClick = onBack) { Text(stringResource(R.string.back_to_editing)) }
			OutlinedButton(onClick = onSave) { Text(stringResource(R.string.save)) }
			Button(onClick = onShare) { Text(stringResource(R.string.share)) }
		}
		TextButton(onClick = onSaveAsFile) { Text(stringResource(R.string.save_as_file)) }
	}
}
