package io.github.michalkonwiak.snipmood

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.michalkonwiak.snipmood.core.CROP_REGION_ID
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.core.UserDecision
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.asCropEditing
import io.github.michalkonwiak.snipmood.editor.EditorActions
import io.github.michalkonwiak.snipmood.editor.RebuildScreen
import io.github.michalkonwiak.snipmood.editor.EditorCanvas
import io.github.michalkonwiak.snipmood.editor.EditorToolbar
import io.github.michalkonwiak.snipmood.editor.SmartHideReview
import io.github.michalkonwiak.snipmood.identity.IdentityActions
import io.github.michalkonwiak.snipmood.identity.IdentityScreen
import io.github.michalkonwiak.snipmood.identity.IdentityState
import io.github.michalkonwiak.snipmood.settings.Appearance
import io.github.michalkonwiak.snipmood.settings.SettingsActions
import io.github.michalkonwiak.snipmood.settings.SettingsScreen
import io.github.michalkonwiak.snipmood.ui.AppearanceToggle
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
	appearance: Appearance = Appearance.DARK,
	onAppearance: (Appearance) -> Unit = {},
	identity: IdentityState = IdentityState.Closed,
	identityActions: IdentityActions = IdentityActions(),
	settingsVisible: Boolean = false,
	settings: SettingsActions = SettingsActions(),
) {
	SnipmoodTheme(appearance) {
		val appearanceControl: @Composable () -> Unit = { AppearanceToggle(appearance, onAppearance) }
		val colors = MaterialTheme.colorScheme
		Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.onBackground) {
			Box(
				Modifier.fillMaxSize().safeDrawingPadding(),
				contentAlignment = Alignment.TopCenter,
			) {
				when {
					firstRunVisible -> FirstRunScreen(onDone = onFirstRunDone, appearanceControl = appearanceControl)
					settingsVisible -> SettingsScreen(settings, appearanceControl)
					identity != IdentityState.Closed -> IdentityScreen(identity, identityActions, appearanceControl)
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
								appearanceControl = appearanceControl,
							)
						} else {
							EditorScreen(state, editor, onClose, onExport, appearanceControl, identityActions.open)
						}
					}
					else -> HomeScreen(state, onPickScreenshot, onResume, onShowFirstRun, appearanceControl, identityActions.open, settings.open)
				}
			}
		}
	}
}

@Composable
private fun HomeScreen(
	state: HomeState,
	onPick: () -> Unit,
	onResume: () -> Unit,
	onPrivacy: () -> Unit,
	appearanceControl: @Composable () -> Unit,
	onIdentity: () -> Unit,
	onSettings: () -> Unit,
) {
	val busy = state == HomeState.Starting || state == HomeState.Importing
	val idle = state as? HomeState.Idle
	val resumable = idle?.resumable != null
	Column(
		Modifier.widthIn(max = 760.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
	) {
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			Text(
				stringResource(R.string.app_name),
				modifier = Modifier.weight(1f),
				style = MaterialTheme.typography.titleMedium,
				fontWeight = FontWeight.SemiBold,
			)
			appearanceControl()
		}
		HorizontalDivider()
		BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
			val showIllustration = maxHeight >= 420.dp && LocalDensity.current.fontScale < 1.5f && !resumable
			Column(
				Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
				verticalArrangement = Arrangement.spacedBy(18.dp),
			) {
				if (showIllustration) RedactionIllustration(Modifier.fillMaxWidth().height(124.dp))
				Text(
					stringResource(R.string.home_title),
					style = MaterialTheme.typography.displayMedium,
					fontFamily = FontFamily.Serif,
					letterSpacing = (-1.2).sp,
					modifier = Modifier.semantics { heading() },
				)
				idle?.thumbnail?.let { thumbnail ->
					Image(
						thumbnail.asImageBitmap(),
						stringResource(R.string.continue_editing_thumbnail),
						Modifier.heightIn(max = 112.dp).clip(MaterialTheme.shapes.small),
					)
				}
				Button(
					onClick = if (resumable) onResume else onPick,
					enabled = !busy,
					modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
					shape = MaterialTheme.shapes.medium,
					contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
				) {
					Row(
						Modifier.fillMaxWidth(),
						horizontalArrangement = Arrangement.spacedBy(12.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						Text(
							stringResource(if (resumable) R.string.continue_editing else R.string.pick_screenshot),
							modifier = Modifier.weight(1f),
						)
						if (busy) {
							CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
						} else {
							val ink = LocalContentColor.current
							Canvas(Modifier.size(18.dp)) {
								val start = Offset(size.width * 0.18f, center.y)
								val end = Offset(size.width * 0.8f, center.y)
								val stroke = 1.5.dp.toPx()
								drawLine(ink, start, end, stroke, StrokeCap.Round)
								drawLine(ink, end, Offset(center.x, size.height * 0.22f), stroke, StrokeCap.Round)
								drawLine(ink, end, Offset(center.x, size.height * 0.78f), stroke, StrokeCap.Round)
							}
						}
					}
				}
				if (resumable) TextButton(onClick = onPick) { Text(stringResource(R.string.pick_screenshot)) }
				if (state is HomeState.Failed) {
					Text(
						stringResource(R.string.failure_with_code, stringResource(state.reason.messageRes()), state.reason.diagnosticCode()),
						color = MaterialTheme.colorScheme.error,
						style = MaterialTheme.typography.bodyMedium,
					)
				}
				Text(
					stringResource(R.string.share_hint),
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					style = MaterialTheme.typography.bodyMedium,
				)
			}
		}
		HorizontalDivider()
		FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
			TextButton(onClick = onPrivacy, shape = RectangleShape, contentPadding = PaddingValues(vertical = 8.dp)) {
				Text(stringResource(R.string.privacy_info))
			}
			TextButton(onClick = onIdentity, shape = RectangleShape, contentPadding = PaddingValues(vertical = 8.dp)) {
				Text(stringResource(R.string.identity_title))
			}
			TextButton(onClick = onSettings, shape = RectangleShape, contentPadding = PaddingValues(vertical = 8.dp)) {
				Text(stringResource(R.string.settings))
			}
		}
	}
}

@Composable
private fun RedactionIllustration(modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	Canvas(modifier) {
		val line = 1.dp.toPx()
		val sheetStart = Offset(size.width * 0.11f, size.height * 0.12f)
		val sheetSize = Size(size.width * 0.75f, size.height * 0.76f)
		drawRect(colors.surfaceContainerLow, topLeft = sheetStart, size = sheetSize)
		drawRect(colors.outlineVariant, topLeft = sheetStart, size = sheetSize, style = Stroke(line))

		val inset = size.width * 0.08f
		val startX = sheetStart.x + inset
		val stripe = size.height * 0.085f
		drawRect(colors.outlineVariant, Offset(startX, size.height * 0.32f), Size(size.width * 0.33f, stripe))
		drawRect(colors.outlineVariant, Offset(startX, size.height * 0.68f), Size(size.width * 0.44f, stripe))
		val maskTop = size.height * 0.46f
		val maskRight = startX + size.width * 0.49f
		val maskBottom = maskTop + size.height * 0.14f
		drawRect(colors.onSurface, Offset(startX, maskTop), Size(maskRight - startX, maskBottom - maskTop))
		val gap = 3.dp.toPx()
		val arm = 8.dp.toPx()
		for (horizontal in listOf(-1, 1)) for (vertical in listOf(-1, 1)) {
			val x = if (horizontal < 0) startX - gap else maskRight + gap
			val y = if (vertical < 0) maskTop - gap else maskBottom + gap
			val corner = Offset(x, y)
			drawLine(colors.onSurface, corner, Offset(x - horizontal * arm, y), line)
			drawLine(colors.onSurface, corner, Offset(x, y - vertical * arm), line)
		}
		drawLine(colors.outlineVariant, Offset(maskRight + gap + 4.dp.toPx(), maskTop), Offset(size.width * 0.96f, maskTop), line)
	}
}

@Composable
private fun EditorScreen(
	state: HomeState.Open,
	editor: EditorActions,
	onClose: () -> Unit,
	onExport: () -> Unit,
	appearanceControl: @Composable () -> Unit,
	onIdentity: () -> Unit,
) {
	val reviewing = state.detection != DetectionRun.NotRun
	val pending = (state.detection as? DetectionRun.Completed)?.findings.orEmpty().filter { it.decision == UserDecision.Pending }
	var findingIndex by rememberSaveable { mutableIntStateOf(0) }
	val focusedIndex = findingIndex.coerceAtMost((pending.size - 1).coerceAtLeast(0))
	val scan = {
		findingIndex = 0
		editor.onScan()
	}
	val wideBar = LocalConfiguration.current.screenWidthDp >= 600
	val showTools = !reviewing && !state.cropping && state.history != null
	val imageTools: @Composable () -> Unit = {
		OutlinedButton(onClick = scan, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.smart_hide)) }
		OutlinedButton(onClick = editor.onRebuild, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.rebuild_action)) }
	}
	BackHandler(enabled = reviewing, onBack = editor.onCloseDetection)
	BackHandler(enabled = state.rebuild != RebuildState.Closed, onBack = editor.onCloseRebuild)
	if (state.rebuild != RebuildState.Closed) {
		RebuildScreen(
			state = state.rebuild,
			onEdit = editor.onEditRebuild,
			onApply = editor.onApplyRebuild,
			onClose = editor.onCloseRebuild,
			onRetry = {
				editor.onCloseRebuild()
				editor.onRebuild()
			},
			modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
		)
		return
	}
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
				appearanceControl()
				TextButton(onClick = editor.onCloseDetection) {
					Text(stringResource(if (state.detection is DetectionRun.Running) R.string.cancel_export else R.string.smart_hide_done))
				}
			} else {
				// Close on the left, Export always in the top right corner, whatever the width or text size.
				Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					TextButton(onClick = onClose) { Text(stringResource(R.string.close_screenshot)) }
					if (wideBar && showTools) imageTools()
					Spacer(Modifier.weight(1f))
					appearanceControl()
					when (state.session) {
						is SessionState.Exported -> Button(onClick = { editor.onShowExport(true) }, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.view_export)) }
						is SessionState.Exporting -> TextButton(onClick = editor.onCancelExport) { Text(stringResource(R.string.cancel_export)) }
						else -> Button(onClick = onExport, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.export)) }
					}
				}
			}
		}
		if (!wideBar && showTools) {
			// On phones the whole-image tools get their own row that scrolls sideways, so adding one never reflows
			// the top bar. Wide windows have room for them in the top bar itself.
			Row(
				Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) { imageTools() }
		}
		val history = state.history
		if (history == null) {
			Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
				CircularProgressIndicator()
			}
			return@Column
		}
		val document = history.current
		state.exportFailure?.let { reason ->
			Text(
				stringResource(R.string.failure_with_code, stringResource(reason.messageRes()), reason.diagnosticCode()),
				color = MaterialTheme.colorScheme.error,
			)
		}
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
					modifier = viewport.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large),
					coverActions = !state.cropping && !reviewing,
					editingEnabled = !reviewing,
					findings = pending,
					covers = document.redactions,
					focusedFinding = pending.getOrNull(focusedIndex)?.id,
				)
			},
			controls = { panel ->
				if (reviewing) {
					SmartHideReview(state.detection, pending, focusedIndex, { findingIndex = it }, scan, editor, panel, onIdentity)
				} else {
					EditorToolbar(state, history, editor, panel)
				}
			},
		)
	}
}
