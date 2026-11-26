package io.github.michalkonwiak.snipmood

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.michalkonwiak.snipmood.core.CloseContact
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RuleId
import io.github.michalkonwiak.snipmood.core.RuleKind
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import io.github.michalkonwiak.snipmood.help.CloseContactStore
import io.github.michalkonwiak.snipmood.help.ContactForm
import io.github.michalkonwiak.snipmood.help.ContactState
import io.github.michalkonwiak.snipmood.help.contact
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
import io.github.michalkonwiak.snipmood.core.QuarterTurn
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
import io.github.michalkonwiak.snipmood.export.labelText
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
import java.io.IOException
import io.github.michalkonwiak.snipmood.export.exportRegion
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.shows
import java.time.Duration
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
		/** The history when cropping began, to go back to when the user leaves without finishing. */
		val cropStart: EditHistory? = null,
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
			return if (cropping) document.copy(crop = null) else document
		}

		/** Closing or replacing this would lose something. */
		val worthKeeping: Boolean get() = (underlying?.current?.revision ?: 0) > 0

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
	private val contactStore = CloseContactStore(application.noBackupFilesDir)
	private var contactJob: Job? = null
	private val mutableContact = MutableStateFlow<ContactState>(ContactState.Loading)
	val contact: StateFlow<ContactState> = mutableContact.asStateFlow()
	private val mutableContactVisible = MutableStateFlow(false)
	val contactVisible: StateFlow<Boolean> = mutableContactVisible.asStateFlow()
	val contactForm = ContactForm()
	private val mutableState = MutableStateFlow<HomeState>(HomeState.Starting)
	val state: StateFlow<HomeState> = mutableState.asStateFlow()
	private val mutableFirstRunVisible = MutableStateFlow(false)
	val firstRunVisible: StateFlow<Boolean> = mutableFirstRunVisible.asStateFlow()
	private var pendingImport: Uri? = null

	init {
		loadContact(ContactState.Loading) { contactStore.read() }
		viewModelScope.launch {
			val (kept, firstRunSeen) = withContext(Dispatchers.IO) { store.sweep(Instant.now()) to settings.isFirstRunSeen() }
			mutableFirstRunVisible.value = !firstRunSeen
			val thumbnail = kept?.let { id -> withContext(Dispatchers.IO) { resumeThumbnail(id, store, THUMBNAIL_SIDE) } }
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
		open { maxSide -> openSession(uri, getApplication<Application>().contentResolver, store, maxSide) }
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
		open(replaces = false) { maxSide -> openStoredSession(id, store, maxSide) }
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
				Previews.burned(small, document)
			}
			(mutableState.value as? HomeState.Idle)?.takeIf { it.resumable == id }?.let { mutableState.value = it.copy(thumbnail = thumbnail) }
		}
	}

	fun export() {
		val open = mutableState.value as? HomeState.Open ?: return
		if (open.detection != DetectionRun.NotRun) return
		val exporting = (open.session.on(SessionEvent.ExportRequested) as? Transition.Moved)?.state as? SessionState.Exporting ?: return
		mutableState.value = open.copy(session = exporting, exportFailure = null)
		val labels = labelText(getApplication<Application>())
		val metrics = getApplication<Application>().resources.displayMetrics
		val screenSide = maxOf(metrics.widthPixels, metrics.heightPixels)
		val started = System.nanoTime()
		exportJob = viewModelScope.launch {
			val result = withContext(Dispatchers.Default) {
				val outcome = exportSession(exporting, store, labels) { !isActive }
				val view = (outcome as? ExportResult.Exported)?.let { exported ->
					(SourceDecoder.decode(store.exportFile(exported.artifact), screenSide, maxPixels = Long.MAX_VALUE) as? DecodeResult.Decoded)?.bitmap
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
		val exporting = mutableState.value.openOrHeld()?.session as? SessionState.Exporting ?: return
		exportJob?.cancel()
		val editing = (exporting.on(SessionEvent.ExportCancelled) as Transition.Moved).state
		updateOpen { it.copy(session = editing) }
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
		// An export stops here too, so none of these files is still being written.
		cancelExport()
		val stale = store.exportsExcept(current)
		SessionWrites.scope.launch { stale.forEach { it.delete() } }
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
			val view = withContext(Dispatchers.Default) { (SourceDecoder.decode(store.exportFile(artifact), side, maxPixels = Long.MAX_VALUE) as? DecodeResult.Decoded)?.bitmap }
			updateOpen { current ->
				val same = (current.session as? SessionState.Exported)?.artifact == artifact
				if (same) current.copy(exportView = view, showingExport = view != null, exportHidden = view == null, exportLoading = false) else current.copy(exportLoading = false)
			}
		}
	}

	private val mutableSettingsVisible = MutableStateFlow(false)
	val settingsVisible: StateFlow<Boolean> = mutableSettingsVisible.asStateFlow()

	private val mutableLegalVisible = MutableStateFlow(false)
	val legalVisible: StateFlow<Boolean> = mutableLegalVisible.asStateFlow()

	fun showLegal() {
		mutableLegalVisible.value = true
	}

	fun closeLegal() {
		mutableLegalVisible.value = false
	}

	fun showSettings() {
		mutableSettingsVisible.value = true
	}

	fun closeSettings() {
		mutableSettingsVisible.value = false
	}

	fun showContact() {
		if (mutableContact.value is ContactState.Updating) return
		contactForm.fill(mutableContact.value.contact)
		mutableContactVisible.value = true
		if (mutableContact.value == ContactState.Unavailable) retryContact()
	}

	fun closeContact() {
		if (mutableContact.value is ContactState.Updating) return
		contactForm.fill(null)
		mutableContactVisible.value = false
		(mutableContact.value as? ContactState.Ready)?.let { mutableContact.value = it.copy(saveFailed = false) }
	}

	fun retryContact() {
		loadContact(ContactState.Loading, onStored = { contactForm.fill(it) }) { contactStore.read() }
	}

	fun saveContact(name: String, phone: String): Boolean {
		val ready = mutableContact.value as? ContactState.Ready ?: return false
		val contact = CloseContact.create(name, phone) ?: return false
		loadContact(ContactState.Updating(ready.contact), onStored = { closeContact() }) {
			contactStore.save(contact).also { SafeLog.info(LogEvent.CONTACT_SAVED) }
		}
		return true
	}

	fun removeContact() {
		val ready = mutableContact.value as? ContactState.Ready ?: return
		loadContact(ContactState.Updating(ready.contact), onStored = { contactForm.fill(null) }) {
			contactStore.delete().also { SafeLog.info(LogEvent.CONTACT_REMOVED) }
		}
	}

	/** A failed change keeps the contact and what was typed. A failed read leaves the file alone and offers to try again. */
	private fun loadContact(busy: ContactState, onStored: (CloseContact?) -> Unit = {}, operation: () -> CloseContact?) {
		contactJob?.cancel()
		mutableContact.value = busy
		contactJob = viewModelScope.launch {
			val result = try {
				Result.success(withContext(Dispatchers.IO) { operation() })
			} catch (failure: CancellationException) {
				throw failure
			} catch (failure: Exception) {
				Result.failure(failure)
			}
			mutableContact.value = when {
				result.isSuccess -> ContactState.Ready(result.getOrNull())
				busy is ContactState.Updating -> ContactState.Ready(busy.contact, saveFailed = true)
				else -> ContactState.Unavailable
			}
			if (result.isSuccess) onStored(result.getOrNull())
		}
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

	private fun showCurrent() {
		val open = mutableState.value as? HomeState.Open ?: return
		val document = open.history?.current ?: return
		rerender(open.displayed(document))
	}

	/** Starts cropping, or ends it and keeps the crop as one undo step. */
	fun setCropping(cropping: Boolean) {
		val open = mutableState.value as? HomeState.Open ?: return
		val history = open.history ?: return
		if (open.cropping == cropping || open.detection != DetectionRun.NotRun) return
		if (cropping) {
			mutableState.value = open.copy(cropping = true, selected = null, cropStart = history)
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
			rerender(open.displayed(document))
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

	private var wanted: EditDocument? = null
	private var renderJob: Job? = null

	/** Renders the newest request and drops the ones it overtakes, so a burst of edits never builds a queue. */
	private fun rerender(displayed: EditDocument) {
		wanted = displayed
		if (renderJob?.isActive == true) return
		renderJob = viewModelScope.launch {
			while (true) {
				val next = wanted ?: break
				wanted = null
				val open = mutableState.value.openOrHeld() ?: break
				val started = System.nanoTime()
				val previews = withContext(Dispatchers.Default) { open.previews.rerender(next) }
				SafeLog.info(LogEvent.PREVIEW_RENDERED, (System.nanoTime() - started) / 1_000_000, previews.rendered.width.toLong(), previews.rendered.height.toLong())
				updateOpen { current ->
					val document = current.history?.current
					val sameView = current.sessionId == open.sessionId && document != null &&
						current.displayed(document).withoutCovers() == next.withoutCovers()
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
	private fun open(replaces: Boolean = true, block: (Int) -> OpenResult) {
		val before = mutableState.value
		mutableState.value = HomeState.Importing(before as? HomeState.Open)
		val metrics = getApplication<Application>().resources.displayMetrics
		val previewMaxSide = maxOf(metrics.widthPixels, metrics.heightPixels)
		viewModelScope.launch {
			val result = withContext(Dispatchers.IO) {
				// A full disk or a memory limit is a failure like any other: the edit before it comes back.
				try {
					block(previewMaxSide)
				} catch (_: IOException) {
					OpenResult.Failed(FailureReason.StorageFull)
				} catch (_: OutOfMemoryError) {
					OpenResult.Failed(FailureReason.OutOfMemory)
				}
			}
			mutableState.value = when (result) {
				is OpenResult.Opened -> {
					val size = result.editing.source.size
					SafeLog.info(LogEvent.IMPORT_OPENED, size.width.toLong(), size.height.toLong(), result.editing.source.byteLength)
					for (job in listOf(exportJob, detectionJob)) job?.cancel()
					if (replaces) resumable(before)?.let(::deleteInBackground)
					HomeState.Open(result.editing, result.previews, keptUntil = store.keptUntil(result.editing.source.sessionId))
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
