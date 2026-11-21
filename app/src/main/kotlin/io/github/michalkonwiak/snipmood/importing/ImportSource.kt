package io.github.michalkonwiak.snipmood.importing

import android.content.ContentResolver
import android.net.Uri
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.SessionId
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
