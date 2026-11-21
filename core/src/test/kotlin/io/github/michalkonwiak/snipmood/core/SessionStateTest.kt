package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SessionStateTest {
	private val id = SessionId("session-a")
	private val source = SourceImage(id, ImageSize(1080, 2400), SourceFormat.PNG, byteLength = 1_000_000)
	private val editing = SessionState.Editing(source, EditHistory.start(source))
	private val editedHistory = (editing.history.commit(EditCommand.Rotate(QuarterTurn.R90)) as HistoryOutcome.Changed).history
	private val edited = editing.copy(history = editedHistory)
	private val artifact = ExportArtifact(id, documentRevision = 0, ImageSize(1080, 1920), sha256 = "00", fileName = "a.png")
	private val exporting = SessionState.Exporting(editing)
	private val exported = SessionState.Exported(editing, artifact)
	private val failedWithResume = SessionState.Failed(FailureReason.RenderFailed, resume = editing)
	private val failedOnImport = SessionState.Failed(FailureReason.CorruptImage, resume = null)

	private val states: Map<String, SessionState> = mapOf(
		"Importing" to SessionState.Importing(id),
		"Editing" to editing,
		"Exporting" to exporting,
		"Exported" to exported,
		"FailedWithResume" to failedWithResume,
		"FailedOnImport" to failedOnImport,
		"Closed" to SessionState.Closed,
	)

	private val events: Map<String, SessionEvent> = mapOf(
		"ImportSucceeded" to SessionEvent.ImportSucceeded(source),
		"ImportFailed" to SessionEvent.ImportFailed(FailureReason.CorruptImage),
		"EditApplied" to SessionEvent.EditApplied(editedHistory),
		"ExportRequested" to SessionEvent.ExportRequested,
		"ExportSucceeded" to SessionEvent.ExportSucceeded(artifact),
		"ExportFailed" to SessionEvent.ExportFailed(FailureReason.RenderFailed),
		"ExportCancelled" to SessionEvent.ExportCancelled,
		"Dismiss" to SessionEvent.Dismiss,
		"Close" to SessionEvent.Close,
	)

	private val allowed: Map<Pair<String, String>, SessionState> = buildMap {
		put("Importing" to "ImportSucceeded", editing)
		put("Importing" to "ImportFailed", failedOnImport)
		put("Editing" to "EditApplied", edited)
		put("Editing" to "ExportRequested", exporting)
		put("Exporting" to "ExportSucceeded", exported)
		put("Exporting" to "ExportFailed", failedWithResume)
		put("Exporting" to "ExportCancelled", editing)
		put("Exported" to "EditApplied", edited)
		put("FailedWithResume" to "Dismiss", editing)
		put("FailedOnImport" to "Dismiss", SessionState.Closed)
		for (state in states.keys - "Closed") put(state to "Close", SessionState.Closed)
	}

	@Test
	fun `every state and event pair moves to the documented state or is rejected`() {
		for ((stateName, state) in states) {
			for ((eventName, event) in events) {
				val expected = allowed[stateName to eventName]
				val actual = state.on(event)
				val message = "$stateName + $eventName"
				if (expected == null) {
					assertEquals(Transition.Rejected(state, event), actual, message)
				} else {
					assertEquals(Transition.Moved(expected), actual, message)
				}
			}
		}
	}

	@Test
	fun `import result for another session is rejected`() {
		val other = source.copy(sessionId = SessionId("session-b"))
		val importing = SessionState.Importing(id)
		assertEquals(Transition.Rejected(importing, SessionEvent.ImportSucceeded(other)), importing.on(SessionEvent.ImportSucceeded(other)))
	}

	@Test
	fun `export of a stale revision is rejected`() {
		val stale = SessionEvent.ExportSucceeded(artifact.copy(documentRevision = 7))
		assertEquals(Transition.Rejected(exporting, stale), exporting.on(stale))
	}

	@Test
	fun `an edit that does not raise the revision is rejected`() {
		val same = SessionEvent.EditApplied(editing.history)
		assertEquals(Transition.Rejected(editing, same), editing.on(same))
	}

	@Test
	fun `source outside the limits cannot be constructed`() {
		assertThrows(IllegalArgumentException::class.java) {
			SourceImage(id, ImageSize(6000, 6000), SourceFormat.PNG, byteLength = 1)
		}
		assertThrows(IllegalArgumentException::class.java) {
			SourceImage(id, ImageSize(100, 100), SourceFormat.PNG, byteLength = SourceLimits.MAX_SOURCE_BYTES + 1)
		}
	}

	@Test
	fun `opaque color rejects translucent values`() {
		assertThrows(IllegalArgumentException::class.java) { OpaqueColor(0x80000000.toInt()) }
	}
}
