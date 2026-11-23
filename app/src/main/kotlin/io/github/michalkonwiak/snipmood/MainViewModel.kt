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
import io.github.michalkonwiak.snipmood.identity.IdentityRuleStore
import io.github.michalkonwiak.snipmood.identity.IdentityState
import kotlinx.coroutines.CancellationException
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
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
import io.github.michalkonwiak.snipmood.core.Transcript
import io.github.michalkonwiak.snipmood.detect.ChatScanner
import io.github.michalkonwiak.snipmood.render.RebuildOptions
import io.github.michalkonwiak.snipmood.render.TranscriptRenderer
import io.github.michalkonwiak.snipmood.importing.openGeneratedSession
import java.io.ByteArrayOutputStream
import io.github.michalkonwiak.snipmood.core.FeedReader
import io.github.michalkonwiak.snipmood.core.MediaLocator
import io.github.michalkonwiak.snipmood.render.PostCardRenderer
import io.github.michalkonwiak.snipmood.core.DocumentReader
import io.github.michalkonwiak.snipmood.core.Pixels
import io.github.michalkonwiak.snipmood.core.ScreenClassifier
import io.github.michalkonwiak.snipmood.core.ScreenKind
import io.github.michalkonwiak.snipmood.core.TextBlock
import io.github.michalkonwiak.snipmood.render.TextCardRenderer
import java.time.Instant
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

/** Rebuild mode (ADR-0007): read the chat, let the user review the transcript, then draw it as a neutral image. */
sealed interface RebuildState {
	data object Closed : RebuildState

	data object Reading : RebuildState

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
	) : RebuildState

	data object Failed : RebuildState
}

sealed interface HomeState {
	data object Starting : HomeState

	data class Idle(val resumable: SessionId?, val thumbnail: Bitmap? = null) : HomeState

	data object Importing : HomeState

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
	) : HomeState {
		fun displayed(document: EditDocument): EditDocument = if (cropping) document.copy(crop = null) else document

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

	data class Failed(val reason: FailureReason) : HomeState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
	private val store = SessionStore(application.noBackupFilesDir, application.cacheDir)
	private val settings = AppSettings(application)
	private val mutableAppearance = MutableStateFlow(settings.appearance())
	val appearance: StateFlow<Appearance> = mutableAppearance.asStateFlow()

	fun setAppearance(appearance: Appearance) {
		settings.setAppearance(appearance)
		mutableAppearance.value = appearance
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
			pendingImport?.let { pendingImport = null; import(it) }
		}
	}

	fun import(uri: Uri) {
		when (val current = mutableState.value) {
			HomeState.Starting -> {
				pendingImport = uri
				return
			}
			HomeState.Importing -> return
			is HomeState.Idle -> current.resumable?.let(::deleteInBackground)
			is HomeState.Open -> {
				detectionJob?.cancel()
				deleteInBackground(current.sessionId)
			}
			is HomeState.Failed -> Unit
		}
		open { maxSide -> openSession(uri, getApplication<Application>().contentResolver, store, maxSide, settings.lastPreset(), captionTypeface) }
	}

	fun showFirstRun() {
		mutableFirstRunVisible.value = true
	}

	fun dismissFirstRun() {
		mutableFirstRunVisible.value = false
		viewModelScope.launch(Dispatchers.IO) { settings.markFirstRunSeen() }
	}

	fun resume() {
		val id = (mutableState.value as? HomeState.Idle)?.resumable ?: return
		open { maxSide -> openStoredSession(id, store, maxSide, captionTypeface = captionTypeface) }
	}

	fun close() {
		val open = mutableState.value as? HomeState.Open ?: return
		detectionJob?.cancel()
		deleteInBackground(open.sessionId)
		mutableState.value = HomeState.Idle(resumable = null)
	}

	/** Goes back to Home and keeps the edit, so it can be continued. */
	fun leave() {
		val open = mutableState.value as? HomeState.Open ?: return
		if (open.history == null) return
		detectionJob?.cancel()
		val id = open.sessionId
		mutableState.value = HomeState.Idle(resumable = id)
		viewModelScope.launch {
			val thumbnail = withContext(Dispatchers.IO) { resumeThumbnail(id, store, THUMBNAIL_SIDE, captionTypeface) }
			(mutableState.value as? HomeState.Idle)?.takeIf { it.resumable == id }?.let { mutableState.value = it.copy(thumbnail = thumbnail) }
		}
	}

	fun export() {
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
			val current = mutableState.value as? HomeState.Open ?: return@launch
			if (current.session != exporting) return@launch
			val event = when (outcome) {
				is ExportResult.Exported -> SessionEvent.ExportSucceeded(outcome.artifact)
				is ExportResult.Failed -> SessionEvent.ExportFailed(outcome.reason)
				ExportResult.Cancelled -> SessionEvent.ExportCancelled
			}
			val next = (exporting.on(event) as Transition.Moved).state
			mutableState.value = when (next) {
				is SessionState.Failed -> {
					SafeLog.warn(LogEvent.EXPORT_FAILED, next.reason.ordinal.toLong())
					current.copy(session = next.resume!!, exportFailure = next.reason)
				}
				is SessionState.Exported -> {
					val size = next.artifact.size
					SafeLog.info(LogEvent.EXPORT_DONE, (System.nanoTime() - started) / 1_000_000, size.width.toLong(), size.height.toLong())
					current.copy(session = next, exportFailure = null, exportView = view, showingExport = view != null, saveOutcome = null)
				}
				else -> current.copy(session = next)
			}
		}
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
		val artifact = ((mutableState.value as? HomeState.Open)?.session as? SessionState.Exported)?.artifact ?: return
		viewModelScope.launch {
			val result = withContext(Dispatchers.IO) { block(artifact) }
			SafeLog.info(LogEvent.EXPORT_SAVED, if (result is SaveResult.Saved) 1 else 0)
			updateOpen { open ->
				val stillCurrent = (open.session as? SessionState.Exported)?.artifact == artifact
				if (stillCurrent) open.copy(saveOutcome = if (result is SaveResult.Saved) success else SaveOutcome.FAILED) else open
			}
		}
	}

	override fun onCleared() {
		smartHide.close()
		super.onCleared()
	}

	fun onBackground() {
		if ((mutableState.value as? HomeState.Open)?.detection is DetectionRun.Running) closeDetection()
		val current = ((mutableState.value as? HomeState.Open)?.session as? SessionState.Exported)?.artifact
		SessionWrites.scope.launch { store.deleteExportsExcept(current) }
	}

	fun showExport(visible: Boolean) = updateOpen { open ->
		open.copy(showingExport = visible && open.session is SessionState.Exported && open.exportView != null)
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
		closeDetection()
		loadIdentity(IdentityState.Loading, identityStore::read)
	}

	fun closeIdentity() {
		identityJob?.cancel()
		mutableIdentity.value = IdentityState.Closed
	}

	fun saveIdentity(id: RuleId?, kind: RuleKind, value: String): Boolean {
		val ready = mutableIdentity.value as? IdentityState.Ready ?: return false
		val rule = (if (id == null) PrivacyRule.create(kind, value) else PrivacyRule.restore(id, kind, value)) ?: return false
		loadIdentity(IdentityState.Updating(ready.rules)) { identityStore.save(rule) }
		return true
	}

	fun deleteIdentity(id: RuleId) {
		val ready = mutableIdentity.value as? IdentityState.Ready ?: return
		loadIdentity(IdentityState.Updating(ready.rules)) { identityStore.delete(id) }
	}

	private fun loadIdentity(busy: IdentityState, operation: () -> List<PrivacyRule>) {
		identityJob?.cancel()
		mutableIdentity.value = busy
		identityJob = viewModelScope.launch {
			val rules = readIdentity(operation)
			mutableIdentity.value = if (rules == null) IdentityState.Failed else IdentityState.Ready(rules)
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
		val open = mutableState.value as? HomeState.Open ?: return
		val document = open.history?.current ?: return
		if (open.cropping || open.showingExport || open.detection is DetectionRun.Running) return
		val running = DetectionRun.Running(Instant.now())
		val source = store.sourceFile(open.sessionId)
		mutableState.value = open.copy(detection = running, selected = null)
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
				val crop = document.crop
				val visible = if (result is DetectionRun.Completed && crop != null) {
					result.copy(findings = result.findings.filter { it.rect.intersect(crop) != null })
				} else {
					result
				}
				current.copy(detection = visible)
			}
		}
	}

	private var rebuildJob: Job? = null
	private var rebuildPreviewJob: Job? = null

	/** [person] is the word for an anonymous speaker in the interface language, such as "Person" or "Osoba". */
	fun startRebuild(person: String = "Person") {
		val open = mutableState.value as? HomeState.Open ?: return
		if (open.rebuild != RebuildState.Closed || open.detection != DetectionRun.NotRun) return
		val source = store.sourceFile(open.sessionId)
		mutableState.value = open.copy(rebuild = RebuildState.Reading, selected = null)
		rebuildJob = viewModelScope.launch {
			val review = runInterruptible(Dispatchers.Default) {
				when (val decoded = SourceDecoder.decode(source)) {
					is DecodeResult.Decoded -> try {
						read(decoded.bitmap, person)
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
				if (current.sessionId != open.sessionId || current.rebuild != RebuildState.Reading) return@updateOpen current
				current.copy(rebuild = review ?: RebuildState.Failed)
			}
			if (review != null) editRebuild { it }
		}
	}

	/** Reads the screenshot both as a chat and, when it has a media region, as a feed post. */
	private fun read(bitmap: Bitmap, person: String): RebuildState.Review {
		val size = ImageSize(bitmap.width, bitmap.height)
		val lines = ChatScanner(getApplication()).scan(bitmap)
		val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
		val media = MediaLocator.find(pixels, bitmap.width, bitmap.height)
			?.takeIf { it.width.toLong() * it.height >= size.width.toLong() * size.height * MIN_MEDIA_SHARE }
		val post = media?.let { rect ->
			PostDraft(Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width, rect.height), FeedReader.read(lines, rect, size).caption)
		}
		val page = OpaqueColor(Pixels.pageColor(pixels))
		val mode = when (ScreenClassifier.classify(lines, size, page, media)) {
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
			val next = change(review).copy(preview = review.preview)
			changed = next
			current.copy(rebuild = next)
		}
		val review = changed ?: return
		rebuildPreviewJob?.cancel()
		rebuildPreviewJob = viewModelScope.launch {
			val preview = withContext(Dispatchers.Default) { draw(review) }
			updateOpen { current ->
				val now = current.rebuild as? RebuildState.Review ?: return@updateOpen current
				if (now.copy(preview = null) != review.copy(preview = null)) current else current.copy(rebuild = now.copy(preview = preview))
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

	/** Draws the reviewed transcript and opens it as a new session. The original session is deleted, as on import. */
	fun applyRebuild() {
		val open = mutableState.value as? HomeState.Open ?: return
		val review = open.rebuild as? RebuildState.Review ?: return
		if (review.mode == RebuildMode.CHAT && review.transcript.items.isEmpty()) return
		if (review.mode == RebuildMode.TEXT && review.blocks.none { it.text.isNotBlank() }) return
		rebuildJob?.cancel()
		rebuildPreviewJob?.cancel()
		detectionJob?.cancel()
		deleteInBackground(open.sessionId)
		SafeLog.info(LogEvent.REBUILD_APPLIED, review.transcript.items.size.toLong(), review.mode.ordinal.toLong())
		open { maxSide ->
			val png = ByteArrayOutputStream().use { out ->
				draw(review).compress(Bitmap.CompressFormat.PNG, 100, out)
				out.toByteArray()
			}
			openGeneratedSession(png, store, maxSide, settings.lastPreset(), captionTypeface)
		}
	}

	fun closeDetection() {
		detectionJob?.cancel()
		updateOpen { it.copy(detection = DetectionRun.NotRun) }
	}

	fun acceptFinding(id: FindingId) = acceptFindings { it.id == id }

	fun acceptHighConfidence() = acceptFindings { it.confidence == DetectionConfidence.HIGH }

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
		applyHistory(open.copy(detection = run.copy(findings = decided)), next)
	}

	fun rejectFinding(id: FindingId) = updateOpen { open ->
		val run = open.detection as? DetectionRun.Completed ?: return@updateOpen open
		open.copy(detection = run.copy(findings = run.findings.map {
			if (it.id == id && it.decision == UserDecision.Pending) it.copy(decision = UserDecision.Rejected) else it
		}))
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

	fun undo() = edit { it.undo() }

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
		edit { it.commit(EditCommand.SelectPreset(preset)).changedOrNull() }
		viewModelScope.launch(Dispatchers.IO) { settings.setLastPreset(preset) }
	}

	fun setStyle(style: Style) = edit { it.commit(EditCommand.SetStyle(style)).changedOrNull() }

	fun setCropping(cropping: Boolean) {
		val open = mutableState.value as? HomeState.Open ?: return
		val document = open.history?.current ?: return
		if (open.cropping == cropping || open.detection != DetectionRun.NotRun) return
		val next = open.copy(cropping = cropping, selected = null)
		mutableState.value = next
		rerender(next.displayed(document), template = !next.cropping)
	}

	private fun updateOpen(change: (HomeState.Open) -> HomeState.Open) {
		val open = mutableState.value as? HomeState.Open ?: return
		mutableState.value = change(open)
	}

	private fun edit(change: (EditHistory) -> EditHistory?) {
		val open = mutableState.value as? HomeState.Open ?: return
		if (open.detection != DetectionRun.NotRun) return
		val history = open.history ?: return
		val next = change(history) ?: return
		applyHistory(open, next)
	}

	private fun applyHistory(open: HomeState.Open, next: EditHistory) {
		val editing = (open.session.on(SessionEvent.EditApplied(next)) as? Transition.Moved)?.state as? SessionState.Editing ?: return
		val document = next.current
		val selected = open.selected?.takeIf { id -> document.redactions.any { it.id == id } }
		mutableState.value = open.copy(session = editing, exportFailure = null, selected = selected, exportView = null, showingExport = false)
		SafeLog.info(LogEvent.EDIT_APPLIED, document.revision, document.redactions.size.toLong())
		val sessionId = editing.source.sessionId
		SessionWrites.scope.launch { store.writeDocument(sessionId, DocumentCodec.encode(document)) }
		// The editor preview has no covers (ADR-0009), so a change to the covers alone needs no new render.
		val before = open.history?.current
		if (before == null || open.displayed(before).withoutCovers() != open.displayed(document).withoutCovers()) {
			rerender(open.displayed(document), template = !open.cropping)
		}
	}

	private fun rerender(displayed: EditDocument, template: Boolean) {
		val base = (mutableState.value as? HomeState.Open)?.previews ?: return
		viewModelScope.launch {
			val started = System.nanoTime()
			val previews = withContext(Dispatchers.Default) { base.rerender(displayed, template) }
			SafeLog.info(LogEvent.PREVIEW_RENDERED, (System.nanoTime() - started) / 1_000_000, previews.rendered.width.toLong(), previews.rendered.height.toLong())
			val current = mutableState.value as? HomeState.Open ?: return@launch
			val document = current.history?.current ?: return@launch
			// Only covers may have changed since the render started: they are drawn live, so the render is still current.
			if (current.cropping == !template && current.displayed(document).withoutCovers() == displayed.withoutCovers()) mutableState.value = current.copy(previews = previews)
		}
	}

	private fun HistoryOutcome.changedOrNull(): EditHistory? = (this as? HistoryOutcome.Changed)?.history

	fun shareIntent(context: Context, artifact: ExportArtifact): Intent = shareIntent(context, store, artifact)

	private fun open(block: (Int) -> OpenResult) {
		mutableState.value = HomeState.Importing
		val metrics = getApplication<Application>().resources.displayMetrics
		val previewMaxSide = maxOf(metrics.widthPixels, metrics.heightPixels)
		viewModelScope.launch {
			val result = withContext(Dispatchers.IO) { block(previewMaxSide) }
			mutableState.value = when (result) {
				is OpenResult.Opened -> {
					val size = result.editing.source.size
					SafeLog.info(LogEvent.IMPORT_OPENED, size.width.toLong(), size.height.toLong(), result.editing.source.byteLength)
					HomeState.Open(result.editing, result.previews)
				}
				is OpenResult.Failed -> {
					SafeLog.warn(LogEvent.IMPORT_FAILED, result.reason.ordinal.toLong())
					HomeState.Failed(result.reason)
				}
			}
		}
	}

	private fun deleteInBackground(id: SessionId) {
		SessionWrites.scope.launch { store.delete(id) }
	}
}

private const val THUMBNAIL_SIDE = 480

/** A media region must cover this share of the screenshot before the screenshot is read as a post. */
private const val MIN_MEDIA_SHARE = 0.2
