package io.github.michalkonwiak.snipmood

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RuleId
import io.github.michalkonwiak.snipmood.core.RuleKind
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import io.github.michalkonwiak.snipmood.identity.IdentityForm
import io.github.michalkonwiak.snipmood.identity.IdentityRuleStore
import io.github.michalkonwiak.snipmood.identity.IdentityState
import kotlinx.coroutines.CancellationException
import io.github.michalkonwiak.snipmood.core.DetectionFailure
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.DocumentCodec
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RegionOrigin
import io.github.michalkonwiak.snipmood.core.UserDecision
import io.github.michalkonwiak.snipmood.detect.AvatarDetector
import io.github.michalkonwiak.snipmood.detect.BarcodeDetector
import io.github.michalkonwiak.snipmood.detect.Detector
import io.github.michalkonwiak.snipmood.detect.FaceDetector
import io.github.michalkonwiak.snipmood.detect.QrDetector
import io.github.michalkonwiak.snipmood.detect.SmartHide
import io.github.michalkonwiak.snipmood.detect.TextDetector
import io.github.michalkonwiak.snipmood.core.EditCommand
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.Style
import io.github.michalkonwiak.snipmood.core.asCropCommand
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.core.GestureResult
import io.github.michalkonwiak.snipmood.core.HistoryOutcome
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.SessionEvent
import io.github.michalkonwiak.snipmood.core.Transition
import io.github.michalkonwiak.snipmood.core.on
import io.github.michalkonwiak.snipmood.editor.Previews
import io.github.michalkonwiak.snipmood.editor.withoutCovers
import io.github.michalkonwiak.snipmood.export.ExportResult
import io.github.michalkonwiak.snipmood.export.SaveResult
import io.github.michalkonwiak.snipmood.export.saveToDocument
import io.github.michalkonwiak.snipmood.export.saveToGallery
import io.github.michalkonwiak.snipmood.export.exportSession
import io.github.michalkonwiak.snipmood.export.shareIntent
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.importing.OpenResult
import io.github.michalkonwiak.snipmood.render.DecodeResult
import io.github.michalkonwiak.snipmood.render.SourceDecoder
import io.github.michalkonwiak.snipmood.importing.openSession
import io.github.michalkonwiak.snipmood.importing.openStoredSession
import io.github.michalkonwiak.snipmood.importing.resumeThumbnail
import io.github.michalkonwiak.snipmood.log.LogEvent
import io.github.michalkonwiak.snipmood.log.SafeLog
import io.github.michalkonwiak.snipmood.session.SessionStore
import io.github.michalkonwiak.snipmood.session.SessionWrites
import io.github.michalkonwiak.snipmood.settings.AppSettings
import io.github.michalkonwiak.snipmood.settings.Appearance
import io.github.michalkonwiak.snipmood.core.ChatReader
import io.github.michalkonwiak.snipmood.core.LineGround
import io.github.michalkonwiak.snipmood.core.RimLocator
import io.github.michalkonwiak.snipmood.core.Transcript
import io.github.michalkonwiak.snipmood.core.TranscriptItem
import io.github.michalkonwiak.snipmood.detect.ChatScanner
import io.github.michalkonwiak.snipmood.render.RebuildOptions
import io.github.michalkonwiak.snipmood.render.TranscriptRenderer
import io.github.michalkonwiak.snipmood.importing.openGeneratedSession
import java.io.ByteArrayOutputStream
import java.io.IOException
import io.github.michalkonwiak.snipmood.core.FeedReader
import io.github.michalkonwiak.snipmood.core.MediaLocator
import io.github.michalkonwiak.snipmood.render.PostCardRenderer
import io.github.michalkonwiak.snipmood.core.DocumentReader
import io.github.michalkonwiak.snipmood.core.Pixels
import io.github.michalkonwiak.snipmood.core.ScreenClassifier
import io.github.michalkonwiak.snipmood.core.ScreenKind
import io.github.michalkonwiak.snipmood.core.TextBlock
import io.github.michalkonwiak.snipmood.render.TextCardRenderer
import io.github.michalkonwiak.snipmood.export.exportRegion
import io.github.michalkonwiak.snipmood.render.RenderExecutor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.shows
import io.github.michalkonwiak.snipmood.core.contentMapping
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.core.RenderTarget
import java.time.Duration
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import java.time.Instant
import kotlin.math.ceil
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SaveOutcome { SAVED_TO_GALLERY, SAVED_TO_FILE, FAILED }

enum class RebuildMode { CHAT, POST, TEXT }

/** A feed post being rebuilt: the media cut from the source and the caption the user can edit. */
data class PostDraft(val media: Bitmap, val caption: String)

/**
 * Where removed things go back to after something is inserted at [at]. Each place counts in the list as it was when the
 * thing was removed, so the insertion is carried from the latest removal back to the earliest.
 */
internal fun shifted(places: List<Int>, at: Int): List<Int> {
	var insertion = at
	return places.asReversed().map { place ->
		if (insertion <= place) {
			place + 1
		} else {
			insertion += 1
			place
		}
	}.asReversed()
}

/** Something removed while correcting a rebuild, and where it was. */
sealed interface Removed {
	data class FromChat(val index: Int, val item: TranscriptItem) : Removed

	data class FromText(val index: Int, val block: TextBlock) : Removed
}

/** Rebuild mode (ADR-0007): read the chat, let the user review the transcript, then draw it as a neutral image. */
sealed interface RebuildState {
	data object Closed : RebuildState

	data object Scanning : RebuildState

	/**
	 * Both readings are kept, so the user can switch between them: a chat with a large shared photo can look like a
	 * post. [post] is null when the screenshot has no media region.
	 */
	data class Review(
		val transcript: Transcript,
		val post: PostDraft?,
		val blocks: List<TextBlock>,
		val mode: RebuildMode,
		val options: RebuildOptions,
		val preview: Bitmap? = null,
		/** The user corrected something, so leaving would lose it. */
		val edited: Boolean = false,
		/** [preview] shows this very draft, not the one before the last change. */
		val previewReady: Boolean = false,
		/** Everything removed, the latest last, to bring back in any mode. */
		val removed: List<Removed> = emptyList(),
		/** What was read, before any correction. */
		val read: Reading = Reading(transcript, blocks, post?.caption),
	) : RebuildState {
		/** The modes whose content differs from what was read. */
		val corrected: List<RebuildMode>
			get() = listOfNotNull(
				RebuildMode.CHAT.takeIf { transcript != read.transcript },
				RebuildMode.POST.takeIf { post?.caption != read.caption },
				RebuildMode.TEXT.takeIf { blocks != read.blocks },
			)
	}

	data class Reading(val transcript: Transcript, val blocks: List<TextBlock>, val caption: String?)

	data object Failed : RebuildState
}

sealed interface HomeState {
	data object Starting : HomeState

	data class Idle(val resumable: SessionId?, val thumbnail: Bitmap? = null) : HomeState

	/** [held] is the edit on screen before. Work already running on it goes on, so it can come back when the import fails. */
	data class Importing(val held: Open? = null) : HomeState

	data class Open(
		val session: SessionState,
		val previews: Previews,
		val exportFailure: FailureReason? = null,
		val selected: RegionId? = null,
		val fill: OpaqueColor = OpaqueColor.Black,
		val cropping: Boolean = false,
		val exportView: Bitmap? = null,
		val showingExport: Boolean = false,
		val saveOutcome: SaveOutcome? = null,
		val detection: DetectionRun = DetectionRun.NotRun,
		val rebuild: RebuildState = RebuildState.Closed,
		/** The history when cropping began, to go back to when the user leaves without finishing. */
		val cropStart: EditHistory? = null,
		/** A style being dragged or typed, shown but not yet part of the history. */
		val styleDraft: Style? = null,
		/** True for an image Rebuild drew: work worth keeping even before the first edit. */
		val rebuilt: Boolean = false,
		val keptUntil: Instant? = null,
		val saving: Boolean = false,
		/** "Keep for later" is storing the edit; nothing else changes it meanwhile. */
		val leaving: Boolean = false,
		val leaveFailed: Boolean = false,
		/** The answers given in this review, the latest last, to take back. One answer may settle several suggestions. */
		val answers: List<Set<FindingId>> = emptyList(),
		/** My Identity changed after the review on screen was made. */
		val rulesChanged: Boolean = false,
		/** The export was written but its preview could not be read. */
		val exportHidden: Boolean = false,
		val exportLoading: Boolean = false,
	) : HomeState {
		fun displayed(document: EditDocument): EditDocument {
			val styled = styleDraft?.let { document.copy(style = it) } ?: document
			return if (cropping) styled.copy(crop = null) else styled
		}

		/** Closing or replacing this would lose something. */
		val worthKeeping: Boolean get() = rebuilt || styleDraft != null || (rebuild as? RebuildState.Review)?.edited == true || (underlying?.current?.revision ?: 0) > 0

		/** The edit itself, also while it is being exported and cannot be changed. */
		private val underlying: EditHistory? get() = history ?: (session as? SessionState.Exporting)?.editing?.history

		val history: EditHistory?
			get() = when (session) {
				is SessionState.Editing -> session.history
				is SessionState.Exported -> session.editing.history
				else -> null
			}

		val sessionId: SessionId
			get() = when (session) {
				is SessionState.Editing -> session.source.sessionId
				is SessionState.Exporting -> session.editing.source.sessionId
				is SessionState.Exported -> session.editing.source.sessionId
				else -> error("open screen without an open session: $session")
			}

		val sourceSize: ImageSize
			get() = when (session) {
				is SessionState.Editing -> session.source.size
				is SessionState.Exporting -> session.editing.source.size
				is SessionState.Exported -> session.editing.source.size
				else -> error("open screen without an open session: $session")
			}
	}

	data class Failed(val reason: FailureReason, val resumable: SessionId? = null, val thumbnail: Bitmap? = null) : HomeState
}

/** The edit on screen, or the one held while an import decides whether to replace it. */
internal fun HomeState.openOrHeld(): HomeState.Open? = when (this) {
	is HomeState.Open -> this
	is HomeState.Importing -> held
	HomeState.Starting, is HomeState.Idle, is HomeState.Failed -> null
}

internal fun HomeState.withOpen(change: (HomeState.Open) -> HomeState.Open): HomeState = when (this) {
	is HomeState.Open -> change(this)
	is HomeState.Importing -> copy(held = held?.let(change))
	HomeState.Starting, is HomeState.Idle, is HomeState.Failed -> this
}

/** The held edit after the import that would have replaced it failed, in the editor, where the failure is said. */
internal fun HomeState.Open.afterFailedImport(reason: FailureReason): HomeState.Open = copy(exportFailure = reason, showingExport = false)

class MainViewModel(application: Application) : AndroidViewModel(application) {
	private val store = SessionStore(application.noBackupFilesDir, application.cacheDir)
	private val settings = AppSettings(application)
	private val mutableAppearance = MutableStateFlow(settings.appearance())
	val appearance: StateFlow<Appearance> = mutableAppearance.asStateFlow()

	fun setAppearance(appearance: Appearance) {
		settings.setAppearance(appearance)
		mutableAppearance.value = appearance
	}

	private val mutableHiddenInRecents = MutableStateFlow(settings.isHiddenInRecents())
	val hiddenInRecents: StateFlow<Boolean> = mutableHiddenInRecents.asStateFlow()

	fun setHiddenInRecents(hidden: Boolean) {
		settings.setHiddenInRecents(hidden)
		mutableHiddenInRecents.value = hidden
	}

	private var exportJob: Job? = null
	private var detectionJob: Job? = null
	private val phoneRegions = listOf(Locale.getDefault().country, "PL").filter { it.isNotEmpty() }.distinct()
	private val smartHide = SmartHide(timeoutMillis = 10_000)

	/** Every detector Smart Hide runs. My Identity rules only change the text detector; the others always run. */
	private fun detectors(rules: List<PrivacyRule>?): List<Detector> = listOf(
		if (rules.isNullOrEmpty()) TextDetector(getApplication<Application>(), phoneRegions)
		else TextDetector(getApplication<Application>(), phoneRegions, rules),
		QrDetector(),
		BarcodeDetector(),
		FaceDetector(getApplication<Application>()),
		AvatarDetector(),
	)
	private val identityStore = IdentityRuleStore(application.noBackupFilesDir)
	private var identityJob: Job? = null
	private val mutableIdentity = MutableStateFlow<IdentityState>(IdentityState.Closed)
	val identity: StateFlow<IdentityState> = mutableIdentity.asStateFlow()

	/** What is being typed. In memory only: it outlives a rotation but is never written to the system's saved state. */
	val identityForm = IdentityForm()
	private val captionTypeface: Typeface = ResourcesCompat.getFont(application, R.font.atkinson_hyperlegible_bold) ?: Typeface.DEFAULT
	private val mutableState = MutableStateFlow<HomeState>(HomeState.Starting)
	val state: StateFlow<HomeState> = mutableState.asStateFlow()
	private val mutableFirstRunVisible = MutableStateFlow(false)
	val firstRunVisible: StateFlow<Boolean> = mutableFirstRunVisible.asStateFlow()
	private var pendingImport: Uri? = null

	init {
		viewModelScope.launch {
			val (kept, firstRunSeen) = withContext(Dispatchers.IO) { store.sweep(Instant.now()) to settings.isFirstRunSeen() }
			mutableFirstRunVisible.value = !firstRunSeen
			val thumbnail = kept?.let { id -> withContext(Dispatchers.IO) { resumeThumbnail(id, store, THUMBNAIL_SIDE, captionTypeface) } }
			SafeLog.info(LogEvent.SWEEP_DONE, if (kept == null) 0 else 1)
			mutableState.value = HomeState.Idle(resumable = kept, thumbnail = thumbnail)
			dropExpired()
			pendingImport?.let { pendingImport = null; import(it) }
		}
	}

	private val mutableReplacement = MutableStateFlow<Uri?>(null)

	/** A screenshot waiting for the user to say whether it may replace the edit in progress. */
	val replacement: StateFlow<Uri?> = mutableReplacement.asStateFlow()

	fun import(uri: Uri) {
		val current = mutableState.value
		if (current is HomeState.Importing) return
		if (current == HomeState.Starting) {
			pendingImport = uri
			return
		}
		if (current is HomeState.Open) {
			if (current.worthKeeping) mutableReplacement.value = uri else load(uri)
			return
		}
		val kept = resumable(current)
		viewModelScope.launch {
			val edited = kept != null && withContext(Dispatchers.IO) { store.readDocument(kept) != null }
			if (edited) mutableReplacement.value = uri else load(uri)
		}
	}

	fun replaceEdit() {
		val uri = mutableReplacement.value ?: return
		mutableReplacement.value = null
		load(uri)
	}

	fun keepEdit() {
		mutableReplacement.value = null
	}

	private fun resumable(state: HomeState): SessionId? = when (state) {
		is HomeState.Idle -> state.resumable
		is HomeState.Failed -> state.resumable
		is HomeState.Open -> state.sessionId
		HomeState.Starting, is HomeState.Importing -> null
	}

	private fun load(uri: Uri) {
		open { maxSide -> openSession(uri, getApplication<Application>().contentResolver, store, maxSide, settings.lastPreset(), captionTypeface) }
	}

	fun showFirstRun() {
		mutableFirstRunVisible.value = true
	}

	fun dismissFirstRun() {
		mutableFirstRunVisible.value = false
		viewModelScope.launch(Dispatchers.IO) { settings.markFirstRunSeen() }
	}

	private var expiryJob: Job? = null

	/** Home never offers an edit past the time the user was told, even while it stays open. */
	fun dropExpired() {
		val state = mutableState.value
		if (state !is HomeState.Idle && state !is HomeState.Failed) return
		val id = resumable(state) ?: return
		expiryJob?.cancel()
		expiryJob = viewModelScope.launch {
			val left = Duration.between(Instant.now(), withContext(Dispatchers.IO) { store.keptUntil(id) })
			if (!left.isNegative) delay(left.toMillis() + 1)
			val now = mutableState.value
			if ((now !is HomeState.Idle && now !is HomeState.Failed) || resumable(now) != id) return@launch
			deleteInBackground(id)
			// What else Home has to say, such as a failed import, stays.
			mutableState.value = if (now is HomeState.Failed) now.copy(resumable = null, thumbnail = null) else HomeState.Idle(resumable = null)
		}
	}

	fun resume() {
		val id = resumable(mutableState.value) ?: return
		if (!store.keptUntil(id).isAfter(Instant.now())) return dropExpired()
		open(replaces = false) { maxSide -> openStoredSession(id, store, maxSide, captionTypeface = captionTypeface) }
	}

	fun close() {
		val open = mutableState.value as? HomeState.Open ?: return
		detectionJob?.cancel()
		deleteInBackground(open.sessionId)
		mutableState.value = HomeState.Idle(resumable = null)
	}

	/** The user stays, after storing the edit failed. */
	fun stay() = updateOpen { it.copy(leaveFailed = false) }

	/** Goes back to Home and keeps the edit, so it can be continued. */
	fun leave() {
		commitDraft()
		val open = mutableState.value as? HomeState.Open ?: return
		val document = open.history?.current ?: return
		if (open.leaving) return
		detectionJob?.cancel()
		val id = open.sessionId
		mutableState.value = open.copy(leaving = true, leaveFailed = false)
		viewModelScope.launch {
			// Home offers the edit only once its last change is stored. After the changes already on their way, in order.
			val stored = !open.worthKeeping || SessionWrites.scope.async {
				try {
					store.writeDocument(id, DocumentCodec.encode(document))
					true
				} catch (_: IOException) {
					false
				}
			}.await()
			val current = mutableState.value
			if (current.openOrHeld()?.sessionId != id) return@launch
			// The import that began meanwhile decides what comes next.
			if (!stored || current is HomeState.Importing) {
				updateOpen { it.copy(leaving = false, leaveFailed = !stored) }
				return@launch
			}
			mutableState.value = HomeState.Idle(resumable = id)
			dropExpired()
			// From the edit in memory, so the thumbnail never waits for or differs from the last cover.
			val thumbnail = withContext(Dispatchers.Default) {
				val full = open.previews.base
				val scale = (THUMBNAIL_SIDE.toFloat() / maxOf(full.width, full.height)).coerceAtMost(1f)
				val small = Bitmap.createScaledBitmap(full, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1), true)
				Previews.burned(small, document, template = true, captionTypeface)
			}
			(mutableState.value as? HomeState.Idle)?.takeIf { it.resumable == id }?.let { mutableState.value = it.copy(thumbnail = thumbnail) }
		}
	}

	fun export() {
		commitDraft()
		val open = mutableState.value as? HomeState.Open ?: return
		if (open.detection != DetectionRun.NotRun) return
		val exporting = (open.session.on(SessionEvent.ExportRequested) as? Transition.Moved)?.state as? SessionState.Exporting ?: return
		mutableState.value = open.copy(session = exporting, exportFailure = null)
		val metrics = getApplication<Application>().resources.displayMetrics
		val screenSide = maxOf(metrics.widthPixels, metrics.heightPixels)
		val started = System.nanoTime()
		exportJob = viewModelScope.launch {
			val result = withContext(Dispatchers.Default) {
				val outcome = exportSession(exporting, store, captionTypeface) { !isActive }
				val view = (outcome as? ExportResult.Exported)?.let { exported ->
					(SourceDecoder.decode(store.exportFile(exported.artifact), screenSide) as? DecodeResult.Decoded)?.bitmap
				}
				outcome to view
			}
			val (outcome, view) = result
			val current = mutableState.value.openOrHeld() ?: return@launch
			if (current.session != exporting) return@launch
			val event = when (outcome) {
				is ExportResult.Exported -> SessionEvent.ExportSucceeded(outcome.artifact)
				is ExportResult.Failed -> SessionEvent.ExportFailed(outcome.reason)
				ExportResult.Cancelled -> SessionEvent.ExportCancelled
			}
			val next = (exporting.on(event) as Transition.Moved).state
			val shown = when (next) {
				is SessionState.Failed -> {
					SafeLog.warn(LogEvent.EXPORT_FAILED, next.reason.ordinal.toLong())
					current.copy(session = next.resume!!, exportFailure = next.reason)
				}
				is SessionState.Exported -> {
					val size = next.artifact.size
					SafeLog.info(LogEvent.EXPORT_DONE, (System.nanoTime() - started) / 1_000_000, size.width.toLong(), size.height.toLong())
					current.copy(session = next, exportFailure = null, exportView = view, showingExport = view != null, exportHidden = view == null, saveOutcome = null)
				}
				else -> current.copy(session = next)
			}
			updateOpen { shown }
		}
	}

	/** Makes the file again from the same edit, when the one on disk cannot be read. */
	fun regenerateExport() {
		updateOpen { open ->
			val exported = open.session as? SessionState.Exported ?: return@updateOpen open
			open.copy(session = exported.editing, exportHidden = false, exportLoading = false)
		}
		export()
	}

	fun cancelExport() {
		val open = mutableState.value as? HomeState.Open ?: return
		val exporting = open.session as? SessionState.Exporting ?: return
		exportJob?.cancel()
		val editing = (exporting.on(SessionEvent.ExportCancelled) as Transition.Moved).state
		mutableState.value = open.copy(session = editing)
		SafeLog.info(LogEvent.EXPORT_CANCELLED)
	}

	fun saveToGallery() = save(SaveOutcome.SAVED_TO_GALLERY) { artifact -> saveToGallery(getApplication<Application>().contentResolver, store, artifact, LocalDateTime.now()) }

	fun saveToDocument(target: Uri) = save(SaveOutcome.SAVED_TO_FILE) { artifact -> saveToDocument(getApplication<Application>().contentResolver, store, artifact, target) }

	private fun save(success: SaveOutcome, block: (ExportArtifact) -> SaveResult) {
		val open = mutableState.value as? HomeState.Open ?: return
		val artifact = (open.session as? SessionState.Exported)?.artifact ?: return
		if (open.saving) return
		mutableState.value = open.copy(saving = true)
		viewModelScope.launch {
			val result = withContext(Dispatchers.IO) { block(artifact) }
			SafeLog.info(LogEvent.EXPORT_SAVED, if (result is SaveResult.Saved) 1 else 0)
			updateOpen { current ->
				val stillCurrent = (current.session as? SessionState.Exported)?.artifact == artifact
				if (stillCurrent) current.copy(saving = false, saveOutcome = if (result is SaveResult.Saved) success else SaveOutcome.FAILED) else current.copy(saving = false)
			}
		}
	}

	override fun onCleared() {
		smartHide.close()
		super.onCleared()
	}

	fun onBackground() {
		if (mutableState.value.openOrHeld()?.detection is DetectionRun.Running) closeDetection()
		val current = (mutableState.value.openOrHeld()?.session as? SessionState.Exported)?.artifact
		SessionWrites.scope.launch { store.deleteExportsExcept(current) }
	}

	fun showExport(visible: Boolean) {
		val open = mutableState.value as? HomeState.Open ?: return
		val artifact = (open.session as? SessionState.Exported)?.artifact
		if (!visible || artifact == null || open.exportView != null) {
			updateOpen { it.copy(showingExport = visible && it.session is SessionState.Exported && it.exportView != null) }
			return
		}
		// The file is there but could not be shown. Try again from the file.
		mutableState.value = open.copy(exportLoading = true)
		val metrics = getApplication<Application>().resources.displayMetrics
		viewModelScope.launch {
			val side = maxOf(metrics.widthPixels, metrics.heightPixels)
			val view = withContext(Dispatchers.Default) { (SourceDecoder.decode(store.exportFile(artifact), side) as? DecodeResult.Decoded)?.bitmap }
			updateOpen { current ->
				val same = (current.session as? SessionState.Exported)?.artifact == artifact
				if (same) current.copy(exportView = view, showingExport = view != null, exportHidden = view == null, exportLoading = false) else current.copy(exportLoading = false)
			}
		}
	}

	private val mutableSettingsVisible = MutableStateFlow(false)
	val settingsVisible: StateFlow<Boolean> = mutableSettingsVisible.asStateFlow()

	fun showSettings() {
		mutableSettingsVisible.value = true
	}

	fun closeSettings() {
		mutableSettingsVisible.value = false
	}

	fun showIdentity() {
		if (mutableIdentity.value is IdentityState.Updating) return
		// A finished review waits underneath; a check that is still running would use the old rules.
		if ((mutableState.value as? HomeState.Open)?.detection is DetectionRun.Running) closeDetection()
		loadIdentity(IdentityState.Loading, operation = identityStore::read)
	}

	fun closeIdentity() {
		// A change is always seen through, so a new check is known to use it.
		if (mutableIdentity.value is IdentityState.Updating) return
		identityJob?.cancel()
		identityForm.clear()
		mutableIdentity.value = IdentityState.Closed
	}

	fun saveIdentity(id: RuleId?, kind: RuleKind, value: String): Boolean {
		val ready = mutableIdentity.value as? IdentityState.Ready ?: return false
		val rule = (if (id == null) PrivacyRule.create(kind, value) else PrivacyRule.restore(id, kind, value)) ?: return false
		loadIdentity(IdentityState.Updating(ready.rules), onStored = identityForm::clear) { identityStore.save(rule) }
		return true
	}

	fun deleteIdentity(id: RuleId) {
		val ready = mutableIdentity.value as? IdentityState.Ready ?: return
		loadIdentity(IdentityState.Updating(ready.rules), onStored = { if (identityForm.editing == id) identityForm.clear() }) { identityStore.delete(id) }
	}

	private fun loadIdentity(busy: IdentityState, onStored: () -> Unit = {}, operation: () -> List<PrivacyRule>) {
		identityJob?.cancel()
		mutableIdentity.value = busy
		identityJob = viewModelScope.launch {
			val rules = readIdentity(operation)
			mutableIdentity.value = when {
				rules != null -> IdentityState.Ready(rules)
				// A change that failed leaves the rules and what was typed as they were.
				busy is IdentityState.Updating -> IdentityState.Ready(busy.rules, saveFailed = true)
				else -> IdentityState.Failed
			}
			if (rules != null) onStored()
			if (rules != null && busy is IdentityState.Updating) updateOpen { it.copy(rulesChanged = it.detection is DetectionRun.Completed) }
		}
	}

	private suspend fun readIdentity(operation: () -> List<PrivacyRule>): List<PrivacyRule>? = try {
		withContext(Dispatchers.IO) { operation() }
	} catch (failure: CancellationException) {
		throw failure
	} catch (_: Exception) {
		null
	}

	fun scan() {
		commitDraft()
		val open = mutableState.value as? HomeState.Open ?: return
		val document = open.history?.current ?: return
		if (open.cropping || open.showingExport || open.detection is DetectionRun.Running) return
		val running = DetectionRun.Running(Instant.now())
		val source = store.sourceFile(open.sessionId)
		mutableState.value = open.copy(detection = running, selected = null, rulesChanged = false, answers = emptyList())
		detectionJob = viewModelScope.launch {
			val rules = readIdentity(identityStore::read)
			val run = runInterruptible(Dispatchers.Default) {
				when (val decoded = SourceDecoder.decode(source)) {
					is DecodeResult.Decoded -> smartHide.run(decoded.bitmap, detectors(rules))
					is DecodeResult.Failed -> DetectionRun.Failed(DetectionFailure.ENGINE_ERROR)
				}
			}
			val result = if (rules == null && run is DetectionRun.Completed) {
				val category = SensitiveCategory.MY_IDENTITY_MATCH
				run.copy(coverage = run.coverage.copy(failed = run.coverage.failed + category, notEvaluated = run.coverage.notEvaluated - category))
			} else run
			updateOpen { current ->
				if (current.sessionId != open.sessionId || current.detection !== running) return@updateOpen current
				// What is cropped away or already under covers is not a suggestion.
				val shown = current.history?.current ?: document
				val visible = if (result is DetectionRun.Completed) result.copy(findings = result.findings.filter { shown.shows(it.rect) }) else result
				current.copy(detection = visible)
			}
		}
	}

	private var rebuildJob: Job? = null
	private var rebuildPreviewJob: Job? = null

	/** [person] is the word for an anonymous speaker in the interface language, such as "Person" or "Osoba". */
	fun startRebuild(person: String = "Person") {
		commitDraft()
		val open = mutableState.value as? HomeState.Open ?: return
		if (open.rebuild != RebuildState.Closed || open.detection != DetectionRun.NotRun) return
		val source = store.sourceFile(open.sessionId)
		val document = open.history?.current ?: return
		mutableState.value = open.copy(rebuild = RebuildState.Scanning, selected = null, exportFailure = null)
		rebuildJob = viewModelScope.launch {
			val review = runInterruptible(Dispatchers.Default) {
				when (val decoded = SourceDecoder.decode(source)) {
					is DecodeResult.Decoded -> try {
						read(asEdited(decoded.bitmap, document), document, person)
					} catch (failure: InterruptedException) {
						throw failure
					} catch (_: Exception) {
						null
					}
					is DecodeResult.Failed -> null
				}
			}
			SafeLog.info(LogEvent.REBUILD_READ, review?.transcript?.items?.size?.toLong() ?: -1, if (review?.post != null) 1 else 0)
			updateOpen { current ->
				if (current.sessionId != open.sessionId || current.rebuild != RebuildState.Scanning) return@updateOpen current
				current.copy(rebuild = review ?: RebuildState.Failed)
			}
			if (review != null) editRebuild { it }
		}
	}

	/**
	 * The pixels layout is judged by. A cover says nothing about the app behind it, so it is neither background nor photo:
	 * the page color comes from the rest, and the covers are filled with it.
	 */
	private fun layoutPixels(bitmap: Bitmap, document: EditDocument): IntArray {
		val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
		val mapping = contentMapping(document.sourceSize, document.crop, document.rotation)
		val covered = BooleanArray(pixels.size)
		for (region in document.redactions) {
			val r = mapping.toOutput(region.rect)
			for (y in r.top.toInt().coerceAtLeast(0) until ceil(r.bottom).toInt().coerceAtMost(bitmap.height)) {
				val from = r.left.toInt().coerceIn(0, bitmap.width)
				val to = ceil(r.right).toInt().coerceIn(from, bitmap.width)
				covered.fill(true, y * bitmap.width + from, y * bitmap.width + to)
			}
		}
		var count = 0
		val open = IntArray(pixels.size)
		for (i in pixels.indices) if (!covered[i]) open[count++] = pixels[i]
		if (count == 0 || count == pixels.size) return pixels
		val page = Pixels.pageColor(open.copyOf(count))
		for (i in pixels.indices) if (covered[i]) pixels[i] = page
		return pixels
	}

	/** The screenshot as the user left it. Covered and cropped parts are gone before Rebuild reads a single pixel. */
	private fun asEdited(source: Bitmap, document: EditDocument): Bitmap =
		RenderExecutor.execute(planRender(document, RenderTarget.Preview(ImageSize(source.width, source.height), template = false)), source, captionTypeface)

	/** Reads the screenshot both as a chat and, when it has a media region, as a feed post. */
	private fun read(bitmap: Bitmap, document: EditDocument, person: String): RebuildState.Review {
		val size = ImageSize(bitmap.width, bitmap.height)
		val lines = ChatScanner(getApplication()).scan(bitmap)
		val pixels = layoutPixels(bitmap, document)
		val media = MediaLocator.find(pixels, bitmap.width, bitmap.height)
			?.takeIf { it.width.toLong() * it.height >= size.width.toLong() * size.height * MIN_MEDIA_SHARE }
		val post = media?.let { rect ->
			PostDraft(Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width, rect.height), FeedReader.read(lines, rect, size).caption)
		}
		val page = OpaqueColor(Pixels.pageColor(pixels))
		val onWallpaper = lines.any { it.ground != LineGround.Unknown }
		val avatars = if (onWallpaper) RimLocator.find(pixels, bitmap.width, bitmap.height) else emptyList()
		val mode = when (ScreenClassifier.classify(lines, size, page, media, avatars = avatars)) {
			ScreenKind.CHAT -> RebuildMode.CHAT
			ScreenKind.POST -> if (post != null) RebuildMode.POST else RebuildMode.TEXT
			ScreenKind.HOME, ScreenKind.TEXT -> RebuildMode.TEXT
		}
		return RebuildState.Review(ChatReader.read(lines, size), post, DocumentReader.read(lines, size), mode, RebuildOptions(person = person))
	}

	/** Applies a change to the review and redraws the preview in the background. */
	fun editRebuild(change: (RebuildState.Review) -> RebuildState.Review) {
		var changed: RebuildState.Review? = null
		updateOpen { current ->
			val review = current.rebuild as? RebuildState.Review ?: return@updateOpen current
			val result = change(review).copy(preview = review.preview)
			val next = (if (result == review) review else result.copy(edited = true)).copy(previewReady = false)
			changed = next
			current.copy(rebuild = next)
		}
		val review = changed ?: return
		rebuildPreviewJob?.cancel()
		rebuildPreviewJob = viewModelScope.launch {
			val preview = withContext(Dispatchers.Default) { draw(review) }
			updateOpen { current ->
				val now = current.rebuild as? RebuildState.Review ?: return@updateOpen current
				if (now.copy(preview = null) != review.copy(preview = null)) current else current.copy(rebuild = now.copy(preview = preview, previewReady = true))
			}
		}
	}

	private fun draw(review: RebuildState.Review): Bitmap {
		val post = review.post
		return when {
			review.mode == RebuildMode.POST && post != null -> PostCardRenderer.render(post.media, post.caption, review.options, captionTypeface).bitmap
			review.mode == RebuildMode.TEXT -> TextCardRenderer.render(review.blocks, review.options, captionTypeface).bitmap
			else -> TranscriptRenderer.render(review.transcript, review.options, captionTypeface).bitmap
		}
	}

	fun closeRebuild() {
		rebuildJob?.cancel()
		rebuildPreviewJob?.cancel()
		updateOpen { it.copy(rebuild = RebuildState.Closed) }
	}

	/** Puts the last removed message or block back where it was and shows the reading it belongs to. */
	fun undoRemoval() = editRebuild { review ->
		val last = review.removed.lastOrNull() ?: return@editRebuild review
		val rest = review.copy(removed = review.removed.dropLast(1))
		when (last) {
			is Removed.FromChat -> {
				val items = review.transcript.items.toMutableList().apply { add(last.index.coerceAtMost(size), last.item) }
				rest.copy(transcript = Transcript(items), mode = RebuildMode.CHAT)
			}
			is Removed.FromText -> rest.copy(blocks = review.blocks.toMutableList().apply { add(last.index.coerceAtMost(size), last.block) }, mode = RebuildMode.TEXT)
		}
	}

	/** Adds a message at [index] and keeps removed ones able to go back to their own places. */
	fun insertMessage(index: Int, message: TranscriptItem.Message) = editRebuild { review ->
		val chat = review.removed.filterIsInstance<Removed.FromChat>()
		val places = shifted(chat.map { it.index }, index).iterator()
		review.copy(
			transcript = Transcript(review.transcript.items.toMutableList().apply { add(index, message) }),
			removed = review.removed.map { if (it is Removed.FromChat) it.copy(index = places.next()) else it },
		)
	}

	/** Draws the reviewed transcript and opens it as a new session. The original session is deleted, as on import. */
	fun applyRebuild() {
		val open = mutableState.value as? HomeState.Open ?: return
		val review = open.rebuild as? RebuildState.Review ?: return
		val drawn = review.preview?.takeIf { review.previewReady } ?: return
		if (review.mode == RebuildMode.CHAT && review.transcript.items.isEmpty()) return
		if (review.mode == RebuildMode.TEXT && review.blocks.none { it.text.isNotBlank() }) return
		rebuildJob?.cancel()
		rebuildPreviewJob?.cancel()
		detectionJob?.cancel()
		SafeLog.info(LogEvent.REBUILD_APPLIED, review.transcript.items.size.toLong(), review.mode.ordinal.toLong())
		open(rebuilt = true) { maxSide ->
			val png = ByteArrayOutputStream().use { out ->
				drawn.compress(Bitmap.CompressFormat.PNG, 100, out)
				out.toByteArray()
			}
			openGeneratedSession(png, store, maxSide, settings.lastPreset(), captionTypeface)
		}
	}

	fun closeDetection() {
		detectionJob?.cancel()
		updateOpen { it.copy(detection = DetectionRun.NotRun, answers = emptyList()) }
	}

	fun acceptFinding(id: FindingId) = acceptFindings { it.id == id }

	/** Covers exactly the suggestions the user was shown. */
	fun acceptAll(ids: Set<FindingId>) = acceptFindings { it.id in ids }

	private fun acceptFindings(select: (DetectionFinding) -> Boolean) {
		val open = mutableState.value as? HomeState.Open ?: return
		val run = open.detection as? DetectionRun.Completed ?: return
		val history = open.history ?: return
		val commands = run.findings.filter { it.decision == UserDecision.Pending && select(it) }.associate { finding ->
			val region = RegionId.random()
			finding.id to EditCommand.AddRegion(region, finding.rect, RedactionMethod.SolidFill(open.fill), RegionOrigin.FromFinding(finding.id))
		}
		if (commands.isEmpty()) return
		val next = history.commit(commands.values.toList()).changedOrNull() ?: return
		val decided = run.findings.map { finding ->
			commands[finding.id]?.let { finding.copy(decision = UserDecision.Accepted(it.id)) } ?: finding
		}
		applyHistory(open.copy(detection = run.copy(findings = decided), answers = open.answers.plusElement(commands.keys)), next)
	}

	fun rejectFinding(id: FindingId) = updateOpen { open ->
		val run = open.detection as? DetectionRun.Completed ?: return@updateOpen open
		if (run.findings.none { it.id == id && it.decision == UserDecision.Pending }) return@updateOpen open
		open.copy(
			detection = run.copy(findings = run.findings.map { if (it.id == id) it.copy(decision = UserDecision.Rejected) else it }),
			answers = open.answers.plusElement(setOf(id)),
		)
	}

	/** Takes back the last answer in the review: what it covered is uncovered, and it is asked again. */
	fun undoAnswer() {
		val open = mutableState.value as? HomeState.Open ?: return
		val run = open.detection as? DetectionRun.Completed ?: return
		val last = open.answers.lastOrNull() ?: return
		val covered = run.findings.any { it.id in last && it.decision is UserDecision.Accepted }
		val asked = open.copy(
			detection = run.copy(findings = run.findings.map { if (it.id in last) it.copy(decision = UserDecision.Pending) else it }),
			answers = open.answers.dropLast(1),
		)
		if (!covered) {
			mutableState.value = asked
			return
		}
		// Nothing but answers changes the edit during a review, so its last step is this answer.
		applyHistory(asked, open.history?.undo() ?: return)
	}

	fun onGesture(result: GestureResult) {
		val open = mutableState.value as? HomeState.Open ?: return
		if (open.detection != DetectionRun.NotRun) return
		if (open.cropping) {
			result.asCropCommand()?.let { command -> edit { it.commit(command).changedOrNull() } }
			return
		}
		when (result) {
			is GestureResult.Command -> {
				edit { it.commit(result.command).changedOrNull() }
				result.select?.let { id -> updateOpen { open -> if (open.history?.current?.redactions?.any { it.id == id } == true) open.copy(selected = id) else open } }
			}
			is GestureResult.Select -> updateOpen { it.copy(selected = result.regionId) }
			GestureResult.Nothing -> Unit
		}
	}

	fun undo() {
		commitDraft()
		edit { it.undo() }
	}

	fun redo() = edit { it.redo() }

	fun deleteSelected() {
		val id = (mutableState.value as? HomeState.Open)?.selected ?: return
		edit { it.commit(EditCommand.RemoveRegion(id)).changedOrNull() }
	}

	/** Sets the color for new covers, and recolors the selected cover. */
	fun selectFill(color: OpaqueColor) {
		updateOpen { it.copy(fill = color) }
		val id = (mutableState.value as? HomeState.Open)?.selected ?: return
		edit { it.commit(EditCommand.SetMethod(id, RedactionMethod.SolidFill(color))).changedOrNull() }
	}

	fun rotate() = edit { it.commit(EditCommand.Rotate(QuarterTurn.R90)).changedOrNull() }

	fun resetCrop() = edit { it.commit(EditCommand.SetCrop(null)).changedOrNull() }

	fun selectPreset(preset: PresetId) {
		commitDraft()
		edit { it.commit(EditCommand.SelectPreset(preset)).changedOrNull() }
		viewModelScope.launch(Dispatchers.IO) { settings.setLastPreset(preset) }
	}

	fun setStyle(style: Style) {
		updateOpen { it.copy(styleDraft = null) }
		edit { it.commit(EditCommand.SetStyle(style)).changedOrNull() } ?: showCurrent()
	}

	/** Shows [style] without an undo step, while a slider moves or a caption is typed. [setStyle] ends it. */
	fun previewStyle(style: Style) {
		updateOpen { if (it.detection == DetectionRun.NotRun && !it.cropping && !it.leaving) it.copy(styleDraft = style.takeIf { draft -> draft != it.history?.current?.style }) else it }
		showCurrent()
	}

	private fun showCurrent() {
		val open = mutableState.value as? HomeState.Open ?: return
		val document = open.history?.current ?: return
		rerender(open.displayed(document), template = !open.cropping)
	}

	/** Starts cropping, or ends it and keeps the crop as one undo step. */
	fun setCropping(cropping: Boolean) {
		commitDraft()
		val open = mutableState.value as? HomeState.Open ?: return
		val history = open.history ?: return
		if (open.cropping == cropping || open.detection != DetectionRun.NotRun) return
		if (cropping) {
			mutableState.value = open.copy(cropping = true, selected = null, cropStart = history, styleDraft = null)
			showCurrent()
			return
		}
		val start = open.cropStart ?: history
		val crop = history.current.crop
		mutableState.value = open.copy(cropping = false, cropStart = null)
		restore(start)
		if (crop != start.current.crop) edit { it.commit(EditCommand.SetCrop(crop)).changedOrNull() } else showCurrent()
	}

	/** Leaves cropping with the crop from before. */
	fun cancelCropping() {
		val open = mutableState.value as? HomeState.Open ?: return
		val start = open.cropStart ?: return
		mutableState.value = open.copy(cropping = false, cropStart = null)
		restore(start)
		showCurrent()
	}

	/** Puts an earlier history of this same session back. */
	private fun restore(history: EditHistory) = updateOpen { open ->
		val editing = open.session as? SessionState.Editing ?: return@updateOpen open
		saveDocument(editing.source.sessionId, history.current)
		open.copy(session = editing.copy(history = history))
	}

	private fun updateOpen(change: (HomeState.Open) -> HomeState.Open) {
		mutableState.value = mutableState.value.withOpen(change)
	}

	/** A style still being typed or dragged becomes part of the edit before anything that depends on it. */
	private fun commitDraft() {
		(mutableState.value as? HomeState.Open)?.styleDraft?.let(::setStyle)
	}

	private fun edit(change: (EditHistory) -> EditHistory?): EditHistory? {
		val open = mutableState.value as? HomeState.Open ?: return null
		if (open.detection != DetectionRun.NotRun || open.leaving) return null
		val next = change(open.history ?: return null) ?: return null
		applyHistory(open, next)
		return next
	}

	private fun applyHistory(open: HomeState.Open, next: EditHistory) {
		val editing = (open.session.on(SessionEvent.EditApplied(next)) as? Transition.Moved)?.state as? SessionState.Editing ?: return
		val document = next.current
		val selected = open.selected?.takeIf { id -> document.redactions.any { it.id == id } }
		mutableState.value = open.copy(session = editing, exportFailure = null, selected = selected, exportView = null, showingExport = false, exportHidden = false)
		SafeLog.info(LogEvent.EDIT_APPLIED, document.revision, document.redactions.size.toLong())
		val sessionId = editing.source.sessionId
		saveDocument(sessionId, document)
		// The editor preview has no covers (ADR-0009), so a change to the covers alone needs no new render.
		val before = open.history?.current
		if (before == null || open.displayed(before).withoutCovers() != open.displayed(document).withoutCovers()) {
			rerender(open.displayed(document), template = !open.cropping)
		}
	}

	/** Stores the edit in the background. A full disk is said on screen; the edit itself goes on in memory. */
	private fun saveDocument(id: SessionId, document: EditDocument) {
		SessionWrites.scope.launch {
			try {
				store.writeDocument(id, DocumentCodec.encode(document))
			} catch (_: IOException) {
				withContext(Dispatchers.Main) { updateOpen { if (it.sessionId == id) it.copy(exportFailure = FailureReason.StorageFull) else it } }
			}
		}
	}

	private class Wanted(val displayed: EditDocument, val template: Boolean)

	private var wanted: Wanted? = null
	private var renderJob: Job? = null

	/** Renders the newest request and drops the ones it overtakes, so dragging a slider never builds a queue. */
	private fun rerender(displayed: EditDocument, template: Boolean) {
		wanted = Wanted(displayed, template)
		if (renderJob?.isActive == true) return
		renderJob = viewModelScope.launch {
			while (true) {
				val next = wanted ?: break
				wanted = null
				val open = mutableState.value.openOrHeld() ?: break
				val started = System.nanoTime()
				val previews = withContext(Dispatchers.Default) { open.previews.rerender(next.displayed, next.template) }
				SafeLog.info(LogEvent.PREVIEW_RENDERED, (System.nanoTime() - started) / 1_000_000, previews.rendered.width.toLong(), previews.rendered.height.toLong())
				updateOpen { current ->
					val document = current.history?.current
					// The canvas draws covers at the geometry of the preview it has, so an overtaken style may show in between.
					val sameView = current.sessionId == open.sessionId && current.cropping == !next.template && document != null &&
						current.displayed(document).withoutCovers().copy(style = next.displayed.style) == next.displayed.withoutCovers()
					if (sameView) current.copy(previews = previews) else current
				}
			}
		}
	}

	private fun HistoryOutcome.changedOrNull(): EditHistory? = (this as? HistoryOutcome.Changed)?.history

	/** A part of the exported file at full resolution, for looking closely. */
	suspend fun exportDetail(artifact: ExportArtifact, part: PixelRect): Bitmap? =
		withContext(Dispatchers.IO) { exportRegion(store.exportFile(artifact), part) }

	fun shareIntent(context: Context, artifact: ExportArtifact): Intent = shareIntent(context, store, artifact)

	/**
	 * Opens an image. The edit it replaces is deleted only once the new one is open, and comes back when it cannot be.
	 */
	private fun open(replaces: Boolean = true, rebuilt: Boolean = false, block: (Int) -> OpenResult) {
		val before = mutableState.value
		mutableState.value = HomeState.Importing(before as? HomeState.Open)
		val metrics = getApplication<Application>().resources.displayMetrics
		val previewMaxSide = maxOf(metrics.widthPixels, metrics.heightPixels)
		viewModelScope.launch {
			val (result, storedRebuild) = withContext(Dispatchers.IO) {
				// A full disk or a memory limit is a failure like any other: the edit before it comes back.
				val opened = try {
					block(previewMaxSide)
				} catch (_: IOException) {
					OpenResult.Failed(FailureReason.StorageFull)
				} catch (_: OutOfMemoryError) {
					OpenResult.Failed(FailureReason.OutOfMemory)
				}
				val document = (opened as? OpenResult.Opened)?.editing?.history?.current
				// Only a rebuilt image is stored before its first edit.
				opened to (!replaces && document?.revision == 0L && store.readDocument(opened.editing.source.sessionId) != null)
			}
			mutableState.value = when (result) {
				is OpenResult.Opened -> {
					val size = result.editing.source.size
					SafeLog.info(LogEvent.IMPORT_OPENED, size.width.toLong(), size.height.toLong(), result.editing.source.byteLength)
					for (job in listOf(exportJob, detectionJob, rebuildJob, rebuildPreviewJob)) job?.cancel()
					if (replaces) resumable(before)?.let(::deleteInBackground)
					HomeState.Open(result.editing, result.previews, rebuilt = rebuilt || storedRebuild, keptUntil = store.keptUntil(result.editing.source.sessionId))
				}
				is OpenResult.Failed -> {
					SafeLog.warn(LogEvent.IMPORT_FAILED, result.reason.ordinal.toLong())
					when {
						before is HomeState.Open -> (mutableState.value.openOrHeld() ?: before).afterFailedImport(result.reason)
						!replaces -> HomeState.Failed(result.reason)
						else -> {
							// An edit that expired while the import ran never comes back, not even for a moment.
							val kept = resumable(before)?.takeIf { store.keptUntil(it).isAfter(Instant.now()) }
							val thumbnail = (before as? HomeState.Idle)?.thumbnail ?: (before as? HomeState.Failed)?.thumbnail
							HomeState.Failed(result.reason, kept, thumbnail.takeIf { kept != null })
						}
					}
				}
			}
			// The time may have passed while the import ran.
			dropExpired()
		}
	}

	private fun deleteInBackground(id: SessionId) {
		SessionWrites.scope.launch { store.delete(id) }
	}
}

private const val THUMBNAIL_SIDE = 480

/** A media region must cover this share of the screenshot before the screenshot is read as a post. */
private const val MIN_MEDIA_SHARE = 0.2
