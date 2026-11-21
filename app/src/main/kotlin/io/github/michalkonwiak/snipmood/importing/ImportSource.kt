package io.github.michalkonwiak.snipmood.importing

import android.content.ContentResolver
import android.net.Uri
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.SessionEvent
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.Transition
import io.github.michalkonwiak.snipmood.core.on
import io.github.michalkonwiak.snipmood.editor.Previews
import io.github.michalkonwiak.snipmood.render.DecodeResult
import io.github.michalkonwiak.snipmood.render.SourceDecoder
import io.github.michalkonwiak.snipmood.render.SourceInspection
import io.github.michalkonwiak.snipmood.session.CopyResult
import io.github.michalkonwiak.snipmood.session.SessionStore
import java.io.FileNotFoundException
import java.io.IOException

sealed interface ImportResult {
	data class Copied(val sessionId: SessionId, val byteLength: Long) : ImportResult

	data class Failed(val reason: FailureReason) : ImportResult
}

fun importSource(uri: Uri, resolver: ContentResolver, store: SessionStore): ImportResult {
	if (uri.scheme != ContentResolver.SCHEME_CONTENT) return ImportResult.Failed(FailureReason.ReadDenied)
	val id = store.create()
	return try {
		val input = resolver.openInputStream(uri) ?: throw FileNotFoundException()
		when (val copy = input.use { store.copySource(id, it) }) {
			is CopyResult.Copied -> ImportResult.Copied(id, copy.byteLength)
			CopyResult.TooLarge -> ImportResult.Failed(FailureReason.TooLarge)
		}
	} catch (_: RuntimeException) {
		store.delete(id)
		ImportResult.Failed(FailureReason.ReadDenied)
	} catch (_: FileNotFoundException) {
		store.delete(id)
		ImportResult.Failed(FailureReason.ReadDenied)
	} catch (failure: IOException) {
		store.delete(id)
		ImportResult.Failed(if (failure.message.orEmpty().contains("ENOSPC")) FailureReason.StorageFull else FailureReason.CorruptImage)
	}
}

sealed interface OpenResult {
	class Opened(val editing: SessionState.Editing, val previews: Previews) : OpenResult

	data class Failed(val reason: FailureReason) : OpenResult
}

fun openSession(uri: Uri, resolver: ContentResolver, store: SessionStore, previewMaxSide: Int): OpenResult =
	when (val result = importSource(uri, resolver, store)) {
		is ImportResult.Copied -> openStoredSession(result.sessionId, store, previewMaxSide)
		is ImportResult.Failed -> OpenResult.Failed(result.reason)
	}

fun openStoredSession(id: SessionId, store: SessionStore, previewMaxSide: Int): OpenResult {
	val file = store.sourceFile(id)
	val ready = when (val inspection = SourceDecoder.inspect(file)) {
		is SourceInspection.Ready -> inspection
		is SourceInspection.Rejected -> return OpenResult.Failed(inspection.reason).also { store.delete(id) }
	}
	val preview = when (val decoded = SourceDecoder.decode(file, previewMaxSide)) {
		is DecodeResult.Decoded -> decoded.bitmap
		is DecodeResult.Failed -> return OpenResult.Failed(decoded.reason).also { store.delete(id) }
	}
	val source = SourceImage(id, ready.size, ready.format, file.length())
	val editing = SessionState.Importing(id).on(SessionEvent.ImportSucceeded(source))
	val opened = (editing as Transition.Moved).state as SessionState.Editing
	return OpenResult.Opened(opened, Previews.render(preview, opened.history.current))
}
