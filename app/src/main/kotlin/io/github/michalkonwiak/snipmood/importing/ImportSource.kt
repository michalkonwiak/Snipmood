package io.github.michalkonwiak.snipmood.importing

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import io.github.michalkonwiak.snipmood.core.DocumentCodec
import io.github.michalkonwiak.snipmood.core.DocumentDecoding
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.PresetId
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

fun openSession(
	uri: Uri,
	resolver: ContentResolver,
	store: SessionStore,
	previewMaxSide: Int,
	defaultPreset: PresetId = PresetId.STORY_9_16,
	captionTypeface: Typeface = Typeface.DEFAULT,
): OpenResult =
	when (val result = importSource(uri, resolver, store)) {
		is ImportResult.Copied -> openStoredSession(result.sessionId, store, previewMaxSide, defaultPreset, captionTypeface)
		is ImportResult.Failed -> OpenResult.Failed(result.reason)
	}

/**
 * Opens image bytes the app made itself, such as a rebuilt chat, as a new session through the session store. The
 * document is stored with it, because the image is nowhere else. Either both are written or nothing is.
 */
fun openGeneratedSession(
	png: ByteArray,
	store: SessionStore,
	previewMaxSide: Int,
	defaultPreset: PresetId = PresetId.STORY_9_16,
	captionTypeface: Typeface = Typeface.DEFAULT,
	saveDocument: (SessionId, String) -> Unit = store::writeDocument,
): OpenResult {
	val (id, copied) = try {
		val id = store.create()
		id to store.copySource(id, png.inputStream())
	} catch (_: IOException) {
		// The store removes what it had written.
		return OpenResult.Failed(FailureReason.StorageFull)
	}
	return when (copied) {
		is CopyResult.Copied -> {
			val opened = openStoredSession(id, store, previewMaxSide, defaultPreset, captionTypeface)
			if (opened !is OpenResult.Opened) return opened
			try {
				saveDocument(id, DocumentCodec.encode(opened.editing.history.current))
				opened
			} catch (_: IOException) {
				store.delete(id)
				OpenResult.Failed(FailureReason.StorageFull)
			}
		}
		CopyResult.TooLarge -> {
			store.delete(id)
			OpenResult.Failed(FailureReason.TooLarge)
		}
	}
}

fun openStoredSession(
	id: SessionId,
	store: SessionStore,
	previewMaxSide: Int,
	defaultPreset: PresetId = PresetId.STORY_9_16,
	captionTypeface: Typeface = Typeface.DEFAULT,
): OpenResult {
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
	val imported = (SessionState.Importing(id).on(SessionEvent.ImportSucceeded(source)) as Transition.Moved).state as SessionState.Editing
	val opened = when (val saved = restoredDocument(id, store, source)) {
		null -> imported.copy(history = EditHistory.of(imported.history.current.copy(preset = defaultPreset)))
		is RestoredDocument.Restored -> imported.copy(history = EditHistory.of(saved.document))
		RestoredDocument.Unreadable -> return OpenResult.Failed(FailureReason.DocumentUnreadable).also { store.delete(id) }
	}
	return OpenResult.Opened(opened, Previews.render(preview, opened.history.current, template = true, captionTypeface))
}

sealed interface RestoredDocument {
	data class Restored(val document: EditDocument) : RestoredDocument

	data object Unreadable : RestoredDocument
}

fun restoredDocument(id: SessionId, store: SessionStore, source: SourceImage): RestoredDocument? {
	val json = store.readDocument(id) ?: return null
	val document = (DocumentCodec.decode(json) as? DocumentDecoding.Decoded)?.document ?: return RestoredDocument.Unreadable
	val matches = document.sourceSize == source.size && document.sourceFormat == source.format
	return if (matches) RestoredDocument.Restored(document) else RestoredDocument.Unreadable
}

fun resumeThumbnail(id: SessionId, store: SessionStore, maxSide: Int, captionTypeface: Typeface = Typeface.DEFAULT): Bitmap? {
	val file = store.sourceFile(id)
	val ready = SourceDecoder.inspect(file) as? SourceInspection.Ready ?: return null
	val source = SourceImage(id, ready.size, ready.format, file.length())
	val document = when (val saved = restoredDocument(id, store, source)) {
		null -> EditDocument.empty(source)
		is RestoredDocument.Restored -> saved.document
		RestoredDocument.Unreadable -> return null
	}
	val base = (SourceDecoder.decode(file, maxSide) as? DecodeResult.Decoded)?.bitmap ?: return null
	return Previews.burned(base, document, template = true, captionTypeface)
}
