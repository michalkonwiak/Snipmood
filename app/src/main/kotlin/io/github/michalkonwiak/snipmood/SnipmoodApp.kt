package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.CROP_REGION_ID
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.core.Handle
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.pendingIn
import io.github.michalkonwiak.snipmood.core.asCropEditing
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.editor.EdgePanel
import io.github.michalkonwiak.snipmood.editor.EditorActions
import io.github.michalkonwiak.snipmood.editor.EditorCanvas
import io.github.michalkonwiak.snipmood.editor.EditorToolbar
import io.github.michalkonwiak.snipmood.editor.SmartHideReview
import io.github.michalkonwiak.snipmood.help.CloseContactCard
import io.github.michalkonwiak.snipmood.help.CloseContactScreen
import io.github.michalkonwiak.snipmood.help.ContactActions
import io.github.michalkonwiak.snipmood.help.ContactState
import io.github.michalkonwiak.snipmood.help.contact
import io.github.michalkonwiak.snipmood.identity.IdentityActions
import io.github.michalkonwiak.snipmood.legal.LegalScreen
import io.github.michalkonwiak.snipmood.identity.IdentityScreen
import io.github.michalkonwiak.snipmood.identity.IdentityState
import io.github.michalkonwiak.snipmood.settings.Appearance
import io.github.michalkonwiak.snipmood.settings.SettingsActions
import io.github.michalkonwiak.snipmood.settings.SettingsScreen
import io.github.michalkonwiak.snipmood.ui.CoverScene
import io.github.michalkonwiak.snipmood.ui.IconAction
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.ListRow
import io.github.michalkonwiak.snipmood.ui.Notice
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.ScanSweep
import io.github.michalkonwiak.snipmood.ui.ScreenBar
import io.github.michalkonwiak.snipmood.ui.SnipmoodTheme
import io.github.michalkonwiak.snipmood.ui.TonalButton
import io.github.michalkonwiak.snipmood.ui.Workspace
import io.github.michalkonwiak.snipmood.ui.diagnosticCode
import io.github.michalkonwiak.snipmood.ui.messageRes
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What is on screen. Each carries its own state, so a screen that is fading out keeps drawing what it had. */
private sealed interface Screen {
	data object Intro : Screen

	data object Settings : Screen

	data object Legal : Screen

	data class Identity(val state: IdentityState) : Screen

	data class Contact(val state: ContactState) : Screen

	data class Exported(val session: SessionState.Exported, val image: Bitmap, val outcome: SaveOutcome?, val saving: Boolean) : Screen

	data class Editor(val state: HomeState.Open) : Screen

	data class Home(val state: HomeState) : Screen
}

/** Editors of different screenshots share nothing. */
private fun Screen.place(): String = if (this is Screen.Editor) "editor-${state.sessionId.value}" else this::class.java.simpleName

private fun screenOf(intro: Boolean, settings: Boolean, legal: Boolean, identity: IdentityState, contact: ContactState?, state: HomeState): Screen {
	val exported = (state as? HomeState.Open)?.session as? SessionState.Exported
	val image = (state as? HomeState.Open)?.exportView
	return when {
		intro -> Screen.Intro
		contact != null -> Screen.Contact(contact)
		legal -> Screen.Legal
		identity != IdentityState.Closed -> Screen.Identity(identity)
		settings -> Screen.Settings
		state is HomeState.Open && state.showingExport && exported != null && image != null -> Screen.Exported(exported, image, state.saveOutcome, state.saving)
		state is HomeState.Open -> Screen.Editor(state)
		else -> Screen.Home(state)
	}
}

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
	contact: ContactState = ContactState.Ready(null),
	contactVisible: Boolean = false,
	contactActions: ContactActions = ContactActions(),
	legalVisible: Boolean = false,
	onCloseLegal: () -> Unit = {},
	onLeave: () -> Unit = {},
	exportDetail: suspend (ExportArtifact, PixelRect) -> Bitmap? = { _, _ -> null },
	replacing: Boolean = false,
	onReplace: () -> Unit = {},
	onKeepEdit: () -> Unit = {},
) {
	val places = rememberSaveableStateHolder()
	SnipmoodTheme(appearance) {
		val colors = MaterialTheme.colorScheme
		Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.onBackground) {
			Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
				if (replacing && !firstRunVisible) {
					ChoiceDialog(
						title = stringResource(R.string.replace_title),
						body = stringResource(R.string.replace_body),
						primary = stringResource(R.string.replace_keep),
						secondary = stringResource(R.string.replace_open),
						onPrimary = onKeepEdit,
						onSecondary = onReplace,
						onDismiss = onKeepEdit,
					)
				}
				AnimatedContent(
					targetState = screenOf(firstRunVisible, settingsVisible, legalVisible, identity, contact.takeIf { contactVisible }, state),
					contentKey = { it::class },
					transitionSpec = { (fadeIn(tween(220, 60)) + scaleIn(tween(220, 60), 0.98f)) togetherWith fadeOut(tween(120)) },
					contentAlignment = Alignment.TopCenter,
					label = "screen",
				) { screen ->
					// A screen that another one covers for a while comes back as it was left.
					places.SaveableStateProvider(screen.place()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
						when (screen) {
							Screen.Intro -> FirstRunScreen(
								onDone = {
									// Opened again, the introduction starts from its first page.
									places.removeState(Screen.Intro.place())
									onFirstRunDone()
								},
							)
							Screen.Settings -> SettingsScreen(settings, appearance, onAppearance, onShowFirstRun, identityActions.open, contactActions.open)
							is Screen.Identity -> IdentityScreen(screen.state, identityActions)
							is Screen.Contact -> CloseContactScreen(screen.state, contactActions)
							Screen.Legal -> LegalScreen(onCloseLegal)
							is Screen.Exported -> ExportPreviewScreen(
								exported = screen.image,
								saveOutcome = screen.outcome,
								onBack = { editor.onShowExport(false) },
								onShare = { onShare(screen.session.artifact) },
								onSave = editor.onSave,
								onSaveAsFile = editor.onSaveAsFile,
								saving = screen.saving,
								full = screen.session.artifact.size,
								covered = screen.session.editing.history.current.redactions.isNotEmpty(),
								detail = { exportDetail(screen.session.artifact, it) },
							)
							is Screen.Editor -> EditorScreen(screen.state, editor, onClose, onLeave, onExport, identityActions.open)
							is Screen.Home -> HomeScreen(screen.state, onPickScreenshot, onResume, settings.open, contact, contactActions)
						}
					} }
				}
			}
		}
	}
}

@Composable
private fun HomeScreen(state: HomeState, onPick: () -> Unit, onResume: () -> Unit, onSettings: () -> Unit, contact: ContactState, contactActions: ContactActions) {
	val busy = state == HomeState.Starting || state is HomeState.Importing
	val resumable = (state as? HomeState.Idle)?.resumable ?: (state as? HomeState.Failed)?.resumable
	val thumbnail = (state as? HomeState.Idle)?.thumbnail ?: (state as? HomeState.Failed)?.thumbnail
	Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
		Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
			Wordmark(Modifier.weight(1f))
			IconAction(Icons.Settings, stringResource(R.string.settings), onSettings)
		}
		BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
			// The close person's card needs room of its own, so the picture goes first when the window is short.
			val needed = when {
				contact.contact != null -> 720.dp
				contact is ContactState.Ready -> 560.dp
				else -> 460.dp
			}
			val roomy = maxHeight >= needed && LocalDensity.current.fontScale < 1.6f
			Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
				if (roomy) {
					Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
						when {
							resumable != null -> Resume(thumbnail, onResume)
							state is HomeState.Starting -> Unit
							else -> WholeOrNothing { CoverScene(active = true, Modifier.widthIn(max = 420.dp)) }
						}
					}
				}
				// Without the picture, the column fills the height, so the close person sits just above the main button
				// instead of leaving the lower half of the screen empty.
				// The column cannot use weights while it scrolls, so a minimum height and SpaceBetween do the job.
				val fill = if (roomy) Modifier else Modifier.heightIn(min = this@BoxWithConstraints.maxHeight)
				Column(
					Modifier.verticalScroll(rememberScrollState()).then(fill).padding(bottom = 20.dp),
					verticalArrangement = if (roomy) Arrangement.spacedBy(14.dp) else Arrangement.SpaceBetween,
				) {
					Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
						if (resumable == null || !roomy) {
							Text(stringResource(R.string.home_title), style = MaterialTheme.typography.displayMedium, modifier = Modifier.semantics { heading() })
						}
						Text(stringResource(R.string.share_hint), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
						if (!roomy && resumable != null) TonalButton(stringResource(R.string.continue_editing), onResume, Modifier.fillMaxWidth())
						if (state is HomeState.Failed) {
							Notice(
								Icons.Info,
								stringResource(R.string.failure_with_code, stringResource(state.reason.messageRes()), state.reason.diagnosticCode()),
								Modifier.semantics { liveRegion = LiveRegionMode.Polite },
								MaterialTheme.colorScheme.error,
							)
						}
					}
					Box(Modifier.padding(top = if (roomy) 0.dp else 14.dp)) { CloseContactEntry(contact, contactActions) }
				}
			}
		}
		Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp), contentAlignment = Alignment.Center) {
			PrimaryButton(
				stringResource(if (state is HomeState.Importing) R.string.opening else R.string.pick_screenshot),
				onPick,
				Modifier.fillMaxWidth(),
				icon = if (busy) null else Icons.Plus,
				enabled = !busy,
			)
		}
	}
}

/** Places [content] centered only when all of it fits. A picture cut in half reads as a broken screen. */
@Composable
private fun WholeOrNothing(content: @Composable () -> Unit) {
	Layout(content, Modifier.fillMaxSize()) { measurables, constraints ->
		val placeable = measurables.single().measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
		layout(constraints.maxWidth, constraints.maxHeight) {
			if (placeable.height <= constraints.maxHeight) {
				placeable.place((constraints.maxWidth - placeable.width) / 2, (constraints.maxHeight - placeable.height) / 2)
			}
		}
	}
}

/** Help that works without a screenshot: the saved close person, or a way to add one. */
@Composable
private fun CloseContactEntry(state: ContactState, actions: ContactActions) {
	val saved = state.contact
	Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
		when {
			saved != null -> CloseContactCard(saved, actions, Modifier.padding(16.dp))
			state is ContactState.Ready -> ListRow(Icons.Person, stringResource(R.string.contact_add), actions.open, detail = stringResource(R.string.contact_detail))
			state == ContactState.Unavailable -> ListRow(Icons.Info, stringResource(R.string.contact_title), actions.open, detail = stringResource(R.string.contact_unavailable))
			else -> Unit
		}
	}
}

/** The name with the last letters under a cover's edge: the app's mark. */
@Composable
private fun Wordmark(modifier: Modifier = Modifier) {
	Row(modifier, verticalAlignment = Alignment.CenterVertically) {
		Box(Modifier.size(width = 18.dp, height = 10.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall))
		Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 10.dp))
	}
}

/** The last edit, large enough to recognize, with its action right under it. */
@Composable
private fun Resume(thumbnail: Bitmap?, onResume: () -> Unit) {
	Surface(
		onClick = onResume,
		shape = MaterialTheme.shapes.extraLarge,
		color = MaterialTheme.colorScheme.surfaceContainer,
		modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
	) {
		Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
			if (thumbnail != null) {
				Image(
					thumbnail.asImageBitmap(),
					stringResource(R.string.continue_editing_thumbnail),
					Modifier.weight(1f, fill = false).heightIn(min = 120.dp, max = 360.dp).aspectRatio(thumbnail.width.toFloat() / thumbnail.height, matchHeightConstraintsFirst = true).align(Alignment.CenterHorizontally).clip(MaterialTheme.shapes.small),
					contentScale = ContentScale.Fit,
				)
			}
			Row(verticalAlignment = Alignment.CenterVertically) {
				Column(Modifier.weight(1f)) {
					Text(stringResource(R.string.continue_editing), style = MaterialTheme.typography.titleLarge)
					Text(stringResource(R.string.continue_editing_detail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
				}
				Icon(Icons.Next, contentDescription = null, modifier = Modifier.size(24.dp))
			}
		}
	}
}

@Composable
private fun EditorScreen(
	state: HomeState.Open,
	editor: EditorActions,
	onClose: () -> Unit,
	onLeave: () -> Unit,
	onExport: () -> Unit,
	onIdentity: () -> Unit,
) {
	val reviewing = state.detection != DetectionRun.NotRun
	val running = state.detection is DetectionRun.Running
	val pending = state.history?.current?.let { (state.detection as? DetectionRun.Completed)?.pendingIn(it) }.orEmpty()
	var findingIndex by rememberSaveable { mutableIntStateOf(0) }
	// The suggestions about to be covered together, shown before anything happens.
	var batch by rememberSaveable { mutableStateOf(false) }
	LaunchedEffect(reviewing) { if (!reviewing) batch = false }
	var confirmClose by rememberSaveable { mutableStateOf(false) }
	var canvasMenu by rememberSaveable { mutableStateOf(false) }
	// The panel below shows edge buttons instead of the tools.
	var edges by rememberSaveable { mutableStateOf(false) }
	var edge by rememberSaveable { mutableStateOf(Handle.TOP) }
	LaunchedEffect(state.selected, state.cropping) { if (state.selected == null && !state.cropping) edges = false }
	val likely = pending.filter { it.confidence == DetectionConfidence.HIGH }
	val batching = batch && reviewing && likely.isNotEmpty()
	var confirmLeaveReview by rememberSaveable { mutableStateOf(false) }
	val leaveReview = { if (pending.isEmpty()) editor.onCloseDetection() else confirmLeaveReview = true }
	val focusedIndex = findingIndex.coerceAtMost((pending.size - 1).coerceAtLeast(0))
	// After taking an answer back, the review returns to what it was about.
	var refocus by remember { mutableStateOf<Set<FindingId>?>(null) }
	LaunchedEffect(refocus, pending) {
		val wanted = refocus ?: return@LaunchedEffect
		val index = pending.indexOfFirst { it.id in wanted }
		if (index >= 0) {
			findingIndex = index
			refocus = null
		}
	}
	val scan = {
		findingIndex = 0
		batch = false
		editor.onScan()
	}
	val history = state.history
	val exporting = state.session is SessionState.Exporting
	// Nothing to lose without an edit, so closing asks only when there is one.
	val close = {
		when {
			// Closing a file being made means not making it; the edit stays.
			exporting -> editor.onCancelExport()
			state.worthKeeping -> confirmClose = true
			else -> onClose()
		}
	}
	// The place is restored on return, and the question that led away from it is not asked again.
	LaunchedEffect(Unit) { confirmClose = false }
	val closing = confirmClose || state.leaving || state.leaveFailed
	BackHandler(enabled = !reviewing && !exporting, onBack = close)
	BackHandler(enabled = state.cropping, onBack = editor.onCancelCrop)
	BackHandler(enabled = edges && (state.cropping || state.selected != null)) { edges = false }
	BackHandler(enabled = reviewing, onBack = leaveReview)
	BackHandler(enabled = batching) { batch = false }
	BackHandler(enabled = exporting, onBack = editor.onCancelExport)
	if (closing) {
		ChoiceDialog(
			title = stringResource(R.string.close_title),
			body = state.keptUntil?.let { until ->
				val locale = LocalConfiguration.current.locales[0]
				val time = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(ZoneId.systemDefault()).format(until)
				stringResource(R.string.close_body_until, time)
			} ?: stringResource(R.string.close_body),
			primary = stringResource(R.string.close_keep),
			secondary = stringResource(R.string.close_discard),
			onPrimary = onLeave,
			busy = state.leaving,
			error = if (state.leaveFailed) stringResource(R.string.close_failed) else null,
			onSecondary = {
				confirmClose = false
				onClose()
			},
			onDismiss = {
				confirmClose = false
				editor.onStay()
			},
		)
	}
	if (confirmLeaveReview && pending.isNotEmpty()) {
		ChoiceDialog(
			title = pluralStringResource(R.plurals.leave_review_title, pending.size, pending.size),
			body = stringResource(R.string.leave_review_body),
			primary = stringResource(R.string.leave_review_stay),
			secondary = stringResource(R.string.leave_review_leave),
			onPrimary = { confirmLeaveReview = false },
			onSecondary = {
				confirmLeaveReview = false
				editor.onCloseDetection()
			},
			onDismiss = { confirmLeaveReview = false },
		)
	}
	Column(Modifier.widthIn(max = 1120.dp).fillMaxSize().padding(horizontal = 8.dp)) {
		when {
			reviewing -> ScreenBar(
				stringResource(R.string.smart_hide),
				Icons.Close,
				stringResource(if (running) R.string.cancel_export else R.string.smart_hide_done),
				leaveReview,
			) {
				if (!running) {
					IconAction(Icons.Adjust, stringResource(R.string.zoom_and_pan), { canvasMenu = true })
				}
			}
			state.cropping -> ScreenBar(stringResource(R.string.crop), Icons.Close, stringResource(R.string.crop_cancel), editor.onCancelCrop) {
				IconAction(Icons.Adjust, stringResource(R.string.crop_edges), { edges = !edges })
			}
			else -> {
				val tools: @Composable () -> Unit = {
					IconAction(Icons.Undo, stringResource(R.string.undo), editor.onUndo, enabled = history?.canUndo == true)
					IconAction(Icons.Redo, stringResource(R.string.redo), editor.onRedo, enabled = history?.canRedo == true)
					IconAction(Icons.Adjust, stringResource(R.string.canvas_menu), { canvasMenu = true }, enabled = history != null)
				}
				// Large text widens the export button, so the tools take a row of their own and keep their size.
				val large = LocalDensity.current.fontScale > 1.25f
				Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
					IconAction(Icons.Close, stringResource(R.string.close_screenshot), close)
					Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) { if (!large) tools() }
					when {
						state.session is SessionState.Exported -> TopAction(stringResource(R.string.view_export)) { editor.onShowExport(true) }
						state.session is SessionState.Exporting -> TextButton(onClick = editor.onCancelExport) { Text(stringResource(R.string.cancel_export)) }
						else -> TopAction(stringResource(R.string.export), onExport)
					}
				}
				if (large) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { tools() }
			}
		}
		if (history == null) {
			Column(
				Modifier.weight(1f).fillMaxWidth(),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
			) {
				CircularProgressIndicator()
				Text(
					stringResource(R.string.exporting),
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
				)
			}
			return@Column
		}
		// Covers are drawn over the preview that is on screen, so both use the geometry it was rendered with.
		val document = if (state.cropping) {
			history.current
		} else {
			state.previews.shown.let { history.current.copy(crop = it.crop, rotation = it.rotation) }
		}
		state.exportFailure?.let { reason ->
			Notice(
				Icons.Info,
				stringResource(R.string.failure_with_code, stringResource(reason.messageRes()), reason.diagnosticCode()),
				Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
				MaterialTheme.colorScheme.error,
			)
		}
		if (state.exportHidden) {
			Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Notice(
					Icons.Info,
					stringResource(if (state.exportLoading) R.string.export_loading else R.string.export_hidden),
					Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
				)
				if (state.exportLoading) {
					LinearProgressIndicator(Modifier.fillMaxWidth())
				} else {
					TonalButton(stringResource(R.string.export_again), editor.onRegenerate, Modifier.fillMaxWidth())
				}
			}
		}
		Workspace(
			modifier = Modifier.weight(1f).fillMaxWidth(),
			preview = { viewport ->
				Box(viewport) {
					EditorCanvas(
						rendered = state.previews.rendered,
						document = if (state.cropping) document.asCropEditing() else document,
						selected = if (state.cropping) CROP_REGION_ID else state.selected,
						dimOutsideSelection = state.cropping,
						fill = state.fill,
						description = stringResource(R.string.imported_screenshot),
						onGesture = editor.onGesture,
						// Room for the handles, which can sit on the edge of the image.
						modifier = Modifier.matchParentSize().clipToBounds().padding(14.dp),
						coverActions = !state.cropping && !reviewing,
						editingEnabled = !reviewing,
						findings = pending,
						covers = document.redactions,
						edge = edge.takeIf { edges },
						menu = canvasMenu,
						onMenuClose = { canvasMenu = false },
						onEdges = { edges = true },
						focusedFinding = if (batching) null else pending.getOrNull(focusedIndex)?.id,
						marked = if (batching) likely.map { it.id }.toSet() else emptySet(),
					)
					AnimatedHint(
						visible = !reviewing && !state.cropping && document.redactions.isEmpty() && document.revision == 0L,
						modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
					) {
						Text(
							stringResource(R.string.cover_draw_hint),
							style = MaterialTheme.typography.titleSmall,
							color = Color.White,
							modifier = Modifier.background(Color(0xE6000000), MaterialTheme.shapes.medium).padding(horizontal = 16.dp, vertical = 12.dp),
						)
					}
					if (running) ScanSweep(Modifier.matchParentSize())
				}
			},
			controls = { panel ->
				if (reviewing) {
					SmartHideReview(
						state.detection,
						pending,
						focusedIndex,
						{ findingIndex = it },
						scan,
						editor.copy(
							onCloseDetection = leaveReview,
							onAcceptAll = { ids ->
								batch = false
								editor.onAcceptAll(ids)
							},
							onUndoAnswer = {
								refocus = state.answers.lastOrNull()
								batch = false
								editor.onUndoAnswer()
							},
						),
						panel,
						onIdentity,
						document,
						batching,
						{ batch = it },
						state.rulesChanged,
						state.answers.lastOrNull(),
					)
				} else if (edges && (state.cropping || state.selected != null)) {
					val editing = if (state.cropping) document.asCropEditing() else document
					editing.redactions.firstOrNull { state.cropping || it.id == state.selected }?.let { region ->
						EdgePanel(
							stringResource(if (state.cropping) R.string.crop_edges else R.string.edges_adjust),
							editing,
							region,
							if (state.cropping) EditDocument.MIN_CROP_SIDE else 1,
							editor.onGesture,
							panel,
							edge,
							{ edge = it },
						) { PrimaryButton(stringResource(R.string.crop_done), { edges = false }, Modifier.fillMaxWidth()) }
					}
				} else {
					EditorToolbar(state, history, editor.copy(onScan = scan), panel)
				}
			},
		)
	}
}

@Composable
private fun TopAction(text: String, onClick: () -> Unit) = Button(
	onClick = onClick,
	modifier = Modifier.padding(end = 4.dp).heightIn(min = 48.dp).padding(vertical = 3.dp),
	shape = CircleShape,
	contentPadding = PaddingValues(horizontal = 20.dp),
) { Text(text, style = MaterialTheme.typography.titleSmall) }

/** A question with a safe answer and one that gives something up. Tapping outside changes nothing. */
@Composable
internal fun ChoiceDialog(title: String, body: String, primary: String, secondary: String, onPrimary: () -> Unit, onSecondary: () -> Unit, onDismiss: () -> Unit, busy: Boolean = false, error: String? = null) {
	AlertDialog(
		onDismissRequest = { if (!busy) onDismiss() },
		title = { Text(title) },
		text = {
			Text(
				error ?: body,
				style = MaterialTheme.typography.bodyLarge,
				color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
			)
		},
		confirmButton = {
			Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				PrimaryButton(if (busy) stringResource(R.string.saving) else if (error != null) stringResource(R.string.smart_hide_retry) else primary, onPrimary, Modifier.fillMaxWidth(), enabled = !busy)
				TonalButton(secondary, onSecondary, Modifier.fillMaxWidth(), enabled = !busy, color = MaterialTheme.colorScheme.error)
			}
		},
		shape = MaterialTheme.shapes.extraLarge,
		containerColor = MaterialTheme.colorScheme.surfaceContainer,
	)
}

/** Outside any layout scope, so it is the plain fade rather than a column's slide. */
@Composable
private fun AnimatedHint(visible: Boolean, modifier: Modifier, content: @Composable AnimatedVisibilityScope.() -> Unit) =
	AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut(), content = content)
