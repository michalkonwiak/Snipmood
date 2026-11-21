package io.github.michalkonwiak.snipmood.core

data class SourceImage(
	val sessionId: SessionId,
	val size: ImageSize,
	val format: SourceFormat,
	val byteLength: Long,
) {
	init {
		require(byteLength in 1..SourceLimits.MAX_SOURCE_BYTES) { "byteLength $byteLength is outside the source limit" }
		require(size.pixelCount <= SourceLimits.MAX_SOURCE_PIXELS) { "size $size is over the pixel limit" }
	}
}

data class EditDocument(
	val sourceSize: ImageSize,
	val sourceFormat: SourceFormat,
	val revision: Long,
) {
	companion object {
		fun empty(source: SourceImage): EditDocument = EditDocument(source.size, source.format, revision = 0)
	}
}

data class EditHistory(val current: EditDocument) {
	fun accepts(next: EditHistory): Boolean =
		next.current.sourceSize == current.sourceSize && next.current.revision > current.revision

	companion object {
		fun start(source: SourceImage): EditHistory = EditHistory(EditDocument.empty(source))
	}
}

data class ExportArtifact(
	val sessionId: SessionId,
	val documentRevision: Long,
	val size: ImageSize,
	val sha256: String,
	val fileName: String,
)

enum class FailureReason {
	UnsupportedFormat,
	TooLarge,
	CorruptImage,
	ReadDenied,
	OutOfMemory,
	StorageFull,
	SourceLost,
	DocumentUnreadable,
	RenderFailed,
}

sealed interface SessionState {
	data class Importing(val sessionId: SessionId) : SessionState

	data class Editing(val source: SourceImage, val history: EditHistory) : SessionState

	data class Exporting(val editing: Editing) : SessionState {
		val revision: Long get() = editing.history.current.revision
	}

	data class Exported(val editing: Editing, val artifact: ExportArtifact) : SessionState

	data class Failed(val reason: FailureReason, val resume: Editing?) : SessionState

	data object Closed : SessionState
}

sealed interface SessionEvent {
	data class ImportSucceeded(val source: SourceImage) : SessionEvent

	data class ImportFailed(val reason: FailureReason) : SessionEvent

	data class EditApplied(val history: EditHistory) : SessionEvent

	data object ExportRequested : SessionEvent

	data class ExportSucceeded(val artifact: ExportArtifact) : SessionEvent

	data class ExportFailed(val reason: FailureReason) : SessionEvent

	data object ExportCancelled : SessionEvent

	data object Dismiss : SessionEvent

	data object Close : SessionEvent
}

sealed interface Transition {
	data class Moved(val state: SessionState) : Transition

	data class Rejected(val from: SessionState, val event: SessionEvent) : Transition
}

fun SessionState.on(event: SessionEvent): Transition {
	if (this is SessionState.Closed) return Transition.Rejected(this, event)
	if (event is SessionEvent.Close) return Transition.Moved(SessionState.Closed)
	val next: SessionState? = when (this) {
		is SessionState.Importing -> when (event) {
			is SessionEvent.ImportSucceeded ->
				if (event.source.sessionId == sessionId) SessionState.Editing(event.source, EditHistory.start(event.source)) else null
			is SessionEvent.ImportFailed -> SessionState.Failed(event.reason, resume = null)
			else -> null
		}
		is SessionState.Editing -> when (event) {
			is SessionEvent.EditApplied -> if (history.accepts(event.history)) copy(history = event.history) else null
			is SessionEvent.ExportRequested -> SessionState.Exporting(this)
			else -> null
		}
		is SessionState.Exporting -> when (event) {
			is SessionEvent.ExportSucceeded ->
				if (event.artifact.sessionId == editing.source.sessionId && event.artifact.documentRevision == revision) {
					SessionState.Exported(editing, event.artifact)
				} else {
					null
				}
			is SessionEvent.ExportFailed -> SessionState.Failed(event.reason, resume = editing)
			is SessionEvent.ExportCancelled -> editing
			else -> null
		}
		is SessionState.Exported -> when (event) {
			is SessionEvent.EditApplied ->
				if (editing.history.accepts(event.history)) editing.copy(history = event.history) else null
			else -> null
		}
		is SessionState.Failed -> when (event) {
			is SessionEvent.Dismiss -> resume ?: SessionState.Closed
			else -> null
		}
		is SessionState.Closed -> null
	}
	return if (next == null) Transition.Rejected(this, event) else Transition.Moved(next)
}
