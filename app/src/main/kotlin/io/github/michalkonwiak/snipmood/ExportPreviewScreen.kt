package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.Notice
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.ScreenBar
import io.github.michalkonwiak.snipmood.ui.TonalButton
import io.github.michalkonwiak.snipmood.ui.Workspace
import io.github.michalkonwiak.snipmood.ui.ZoomableImage

/** The exported file itself, and where it can go. One message at a time: what to check, then how saving went. */
@Composable
fun ExportPreviewScreen(
	exported: Bitmap,
	saveOutcome: SaveOutcome?,
	onBack: () -> Unit,
	onShare: () -> Unit,
	onSave: () -> Unit,
	onSaveAsFile: () -> Unit,
	saving: Boolean = false,
	full: ImageSize = ImageSize(exported.width, exported.height),
	covered: Boolean = false,
	detail: suspend (PixelRect) -> Bitmap? = { null },
) {
	BackHandler(onBack = onBack)
	val image = remember(exported) { exported.asImageBitmap() }
	Column(Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 8.dp)) {
		ScreenBar(stringResource(R.string.export_preview_title), Icons.Back, stringResource(R.string.back_to_editing), onBack)
		Workspace(
			modifier = Modifier.weight(1f).fillMaxWidth(),
			preview = { viewport ->
				ZoomableImage(
					image,
					stringResource(R.string.export_preview_image),
					viewport.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow),
					full,
					detail,
				)
			},
			controls = { panel ->
				Column(panel.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
					val failed = !saving && saveOutcome == SaveOutcome.FAILED
					Box {
						// The room the longest message needs, so saving never resizes the image above.
						for (text in messages) Notice(Icons.Info, stringResource(text), Modifier.fillMaxWidth().alpha(0f).clearAndSetSemantics {})
						Notice(
							if (saving) Icons.Save else when (saveOutcome) {
								null -> Icons.Look
								SaveOutcome.FAILED -> Icons.Info
								else -> Icons.Check
							},
							stringResource(
								if (saving) R.string.saving else when (saveOutcome) {
									null -> if (covered) R.string.export_preview_note_covers else R.string.export_preview_note
									SaveOutcome.SAVED_TO_GALLERY -> R.string.save_done
									SaveOutcome.SAVED_TO_FILE -> R.string.save_file_done
									SaveOutcome.FAILED -> R.string.save_failed
								},
							),
							Modifier.matchParentSize().semantics { liveRegion = LiveRegionMode.Polite },
							if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
						)
					}
					PrimaryButton(stringResource(R.string.share), onShare, Modifier.fillMaxWidth(), icon = Icons.Share)
					Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						TonalButton(stringResource(R.string.save), onSave, Modifier.weight(1f), icon = Icons.Save, enabled = !saving)
						TonalButton(stringResource(R.string.save_as_file), onSaveAsFile, Modifier.weight(1f), icon = Icons.File, enabled = !saving)
					}
				}
			},
		)
	}
}

private val messages = listOf(R.string.export_preview_note, R.string.export_preview_note_covers, R.string.saving, R.string.save_done, R.string.save_file_done, R.string.save_failed)
