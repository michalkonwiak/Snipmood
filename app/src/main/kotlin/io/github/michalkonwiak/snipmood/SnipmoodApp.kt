package io.github.michalkonwiak.snipmood

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.michalkonwiak.snipmood.core.CROP_REGION_ID
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.core.UserDecision
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.asCropEditing
import io.github.michalkonwiak.snipmood.editor.EditorActions
import io.github.michalkonwiak.snipmood.editor.EditorCanvas
import io.github.michalkonwiak.snipmood.editor.EditorToolbar
import io.github.michalkonwiak.snipmood.editor.SmartHideReview
import io.github.michalkonwiak.snipmood.ui.SnipmoodTheme
import io.github.michalkonwiak.snipmood.ui.Workspace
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
	SnipmoodTheme {
		val colors = MaterialTheme.colorScheme
		Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.onBackground) {
			Box(
				Modifier.fillMaxSize().safeDrawingPadding(),
				contentAlignment = Alignment.TopCenter,
			) {
				when {
					firstRunVisible -> FirstRunScreen(onDone = onFirstRunDone)
					state is HomeState.Open -> {
						val exported = state.session as? SessionState.Exported
						val exportView = state.exportView
						if (state.showingExport && exported != null && exportView != null) {
							ExportPreviewScreen(
								exported = exportView,
								saveOutcome = state.saveOutcome,
								onBack = { editor.onShowExport(false) },
								onShare = { onShare(exported.artifact) },
								onSave = editor.onSave,
								onSaveAsFile = editor.onSaveAsFile,
							)
						} else {
							EditorScreen(state, editor, onClose, onExport)
						}
					}
					else -> HomeScreen(state, onPickScreenshot, onResume, onShowFirstRun)
				}
			}
		}
	}
}

@Composable
private fun HomeScreen(state: HomeState, onPick: () -> Unit, onResume: () -> Unit, onPrivacy: () -> Unit) {
	val busy = state == HomeState.Starting || state == HomeState.Importing
	Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
		Column(
			Modifier.widthIn(max = 432.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
			verticalArrangement = Arrangement.spacedBy(22.dp),
		) {
			Text(
				stringResource(R.string.app_name),
				style = MaterialTheme.typography.displayMedium,
				letterSpacing = (-1.8).sp,
				fontWeight = FontWeight.Medium,
				modifier = Modifier.semantics { heading() },
			)
			if (state is HomeState.Idle && state.resumable != null) {
				state.thumbnail?.let { thumbnail ->
					Image(
						thumbnail.asImageBitmap(),
						stringResource(R.string.continue_editing_thumbnail),
						Modifier.heightIn(max = 128.dp).clip(MaterialTheme.shapes.small),
					)
				}
				Button(
					onClick = onResume,
					modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
					shape = MaterialTheme.shapes.medium,
				) {
					Text(stringResource(R.string.continue_editing), textAlign = TextAlign.Center)
				}
				TextButton(onClick = onPick) { Text(stringResource(R.string.pick_screenshot)) }
			} else {
				Button(
					onClick = onPick,
					enabled = !busy,
					modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
					shape = MaterialTheme.shapes.medium,
				) {
					Text(stringResource(R.string.pick_screenshot), textAlign = TextAlign.Center)
				}
			}
			if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
			if (state is HomeState.Failed) {
				Text(
					stringResource(R.string.failure_with_code, stringResource(state.reason.messageRes()), state.reason.diagnosticCode()),
					color = MaterialTheme.colorScheme.error,
					style = MaterialTheme.typography.bodyMedium,
				)
			}
			Column {
				Text(
					stringResource(R.string.share_hint),
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					style = MaterialTheme.typography.bodyMedium,
				)
				TextButton(
					onClick = onPrivacy,
					shape = RectangleShape,
					contentPadding = PaddingValues(vertical = 8.dp),
				) {
					Text(stringResource(R.string.privacy_info))
				}
			}
		}
	}
}

@Composable
private fun EditorScreen(state: HomeState.Open, editor: EditorActions, onClose: () -> Unit, onExport: () -> Unit) {
	val reviewing = state.detection != DetectionRun.NotRun
	val pending = (state.detection as? DetectionRun.Completed)?.findings.orEmpty().filter { it.decision == UserDecision.Pending }
	var findingIndex by rememberSaveable { mutableIntStateOf(0) }
	val focusedIndex = findingIndex.coerceAtMost((pending.size - 1).coerceAtLeast(0))
	val scan = {
		findingIndex = 0
		editor.onScan()
	}
	BackHandler(enabled = reviewing, onBack = editor.onCloseDetection)
	Column(
		Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp),
	) {
		FlowRow(
			Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			itemVerticalAlignment = Alignment.CenterVertically,
		) {
			if (reviewing) {
				Text(stringResource(R.string.smart_hide), style = MaterialTheme.typography.titleMedium)
				TextButton(onClick = editor.onCloseDetection) {
					Text(stringResource(if (state.detection is DetectionRun.Running) R.string.cancel_export else R.string.smart_hide_done))
				}
			} else {
				TextButton(onClick = onClose) { Text(stringResource(R.string.close_screenshot)) }
				if (!state.cropping && state.history != null) {
					TextButton(onClick = scan) { Text(stringResource(R.string.smart_hide)) }
				}
				when (state.session) {
					is SessionState.Exported -> Button(onClick = { editor.onShowExport(true) }, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.view_export)) }
					is SessionState.Exporting -> TextButton(onClick = editor.onCancelExport) { Text(stringResource(R.string.cancel_export)) }
					else -> Button(onClick = onExport, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.export)) }
				}
			}
		}
		val history = state.history
		if (history == null) {
			Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
				CircularProgressIndicator()
			}
			return@Column
		}
		val document = history.current
		Workspace(
			modifier = Modifier.weight(1f).fillMaxWidth(),
			preview = { viewport ->
				EditorCanvas(
					rendered = state.previews.rendered,
					document = if (state.cropping) document.asCropEditing() else document,
					selected = if (state.cropping) CROP_REGION_ID else state.selected,
					dimOutsideSelection = state.cropping,
					template = !state.cropping,
					fill = state.fill,
					description = stringResource(R.string.imported_screenshot),
					onGesture = editor.onGesture,
					modifier = viewport,
					coverActions = !state.cropping && !reviewing,
					editingEnabled = !reviewing,
					findings = pending,
					focusedFinding = pending.getOrNull(focusedIndex)?.id,
				)
			},
			controls = { panel ->
				if (reviewing) {
					SmartHideReview(state.detection, pending, focusedIndex, { findingIndex = it }, scan, editor, panel)
				} else Column(
					panel.verticalScroll(rememberScrollState()),
					verticalArrangement = Arrangement.spacedBy(4.dp),
				) {
					state.exportFailure?.let { reason ->
						Text(
							stringResource(R.string.failure_with_code, stringResource(reason.messageRes()), reason.diagnosticCode()),
							color = MaterialTheme.colorScheme.error,
						)
					}
					EditorToolbar(state, history, editor)
				}
			},
		)
	}
}
