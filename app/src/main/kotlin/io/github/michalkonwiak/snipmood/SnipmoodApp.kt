package io.github.michalkonwiak.snipmood

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.core.CROP_REGION_ID
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.asCropEditing
import io.github.michalkonwiak.snipmood.editor.EditorActions
import io.github.michalkonwiak.snipmood.editor.EditorCanvas
import io.github.michalkonwiak.snipmood.editor.EditorToolbar
import io.github.michalkonwiak.snipmood.ui.diagnosticCode
import io.github.michalkonwiak.snipmood.ui.messageRes

@Composable
fun SnipmoodApp(
	firstRunVisible: Boolean,
	onFirstRunDone: () -> Unit,
	onShowFirstRun: () -> Unit,
	state: HomeState,
	onPickScreenshot: () -> Unit,
	onResume: () -> Unit,
	onClose: () -> Unit,
	onExport: () -> Unit,
	onShare: (ExportArtifact) -> Unit,
	editor: EditorActions = EditorActions(),
) {
	MaterialTheme {
		Surface(Modifier.fillMaxSize()) {
			if (firstRunVisible) {
				FirstRunScreen(onDone = onFirstRunDone)
				return@Surface
			}
			val exportedSession = (state as? HomeState.Open)?.session as? SessionState.Exported
			val exportView = (state as? HomeState.Open)?.exportView
			if (state is HomeState.Open && state.showingExport && exportedSession != null && exportView != null) {
				ExportPreviewScreen(
					exported = exportView,
					saveOutcome = state.saveOutcome,
					onBack = { editor.onShowExport(false) },
					onShare = { onShare(exportedSession.artifact) },
					onSave = editor.onSave,
					onSaveAsFile = editor.onSaveAsFile,
				)
				return@Surface
			}
			Column(
				modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
				horizontalAlignment = Alignment.CenterHorizontally,
			) {
				Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
				when (state) {
					HomeState.Starting -> CircularProgressIndicator()
					is HomeState.Idle -> if (state.resumable != null) {
						state.thumbnail?.let { thumbnail ->
							Image(
								bitmap = thumbnail.asImageBitmap(),
								contentDescription = stringResource(R.string.continue_editing_thumbnail),
								modifier = Modifier.height(160.dp),
							)
						}
						OutlinedButton(onClick = onResume) { Text(stringResource(R.string.continue_editing)) }
					}
					HomeState.Importing -> CircularProgressIndicator()
					is HomeState.Open -> {
						val history = state.history
						val document = (history ?: return@Column).current
						EditorCanvas(
							rendered = state.previews.rendered,
							document = if (state.cropping) document.asCropEditing() else document,
							selected = if (state.cropping) CROP_REGION_ID else state.selected,
							dimOutsideSelection = state.cropping,
							template = !state.cropping,
							fill = state.fill,
							description = stringResource(R.string.imported_screenshot),
							onGesture = editor.onGesture,
							modifier = Modifier.weight(1f).fillMaxWidth(),
						)
						EditorToolbar(state, history, editor)
					}
					is HomeState.Failed -> Text(
						stringResource(R.string.failure_with_code, stringResource(state.reason.messageRes()), state.reason.diagnosticCode()),
						textAlign = TextAlign.Center,
					)
				}
				if (state is HomeState.Open) {
					state.exportFailure?.let { reason ->
						Text(stringResource(R.string.failure_with_code, stringResource(reason.messageRes()), reason.diagnosticCode()))
					}
					Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
						OutlinedButton(onClick = onClose) { Text(stringResource(R.string.close_screenshot)) }
						when (state.session) {
							is SessionState.Exported -> Button(onClick = { editor.onShowExport(true) }) { Text(stringResource(R.string.view_export)) }
							is SessionState.Exporting -> {
								CircularProgressIndicator()
								TextButton(onClick = editor.onCancelExport) { Text(stringResource(R.string.cancel_export)) }
							}
							else -> Button(onClick = onExport) { Text(stringResource(R.string.export)) }
						}
					}
				}
				if (state !is HomeState.Open) {
					Button(onClick = onPickScreenshot, enabled = state != HomeState.Importing && state != HomeState.Starting) {
						Text(stringResource(R.string.pick_screenshot))
					}
					Text(stringResource(R.string.share_hint), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
					TextButton(onClick = onShowFirstRun) { Text(stringResource(R.string.privacy_info)) }
				}
			}
		}
	}
}
