package io.github.michalkonwiak.snipmood.export

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.session.SessionStore
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

sealed interface SaveResult {
	data class Saved(val uri: Uri) : SaveResult

	data object Failed : SaveResult
}

fun galleryFileName(now: LocalDateTime): String = "Snipmood-${now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.png"

fun canSaveToGallery(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

fun saveToGallery(resolver: ContentResolver, store: SessionStore, artifact: ExportArtifact, now: LocalDateTime): SaveResult {
	check(canSaveToGallery()) { "gallery save needs Android 10 or later, use saveToDocument" }
	val values = ContentValues().apply {
		put(MediaStore.Images.Media.DISPLAY_NAME, galleryFileName(now))
		put(MediaStore.Images.Media.MIME_TYPE, "image/png")
		put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Snipmood")
		put(MediaStore.Images.Media.IS_PENDING, 1)
	}
	val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return SaveResult.Failed
	return try {
		copyVerified(resolver, store, artifact, uri)
		resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
		SaveResult.Saved(uri)
	} catch (_: IOException) {
		resolver.delete(uri, null, null)
		SaveResult.Failed
	} catch (_: RuntimeException) {
		resolver.delete(uri, null, null)
		SaveResult.Failed
	}
}

fun saveToDocument(resolver: ContentResolver, store: SessionStore, artifact: ExportArtifact, target: Uri): SaveResult = try {
	copyVerified(resolver, store, artifact, target)
	SaveResult.Saved(target)
} catch (_: IOException) {
	SaveResult.Failed
} catch (_: RuntimeException) {
	SaveResult.Failed
}

private fun copyVerified(resolver: ContentResolver, store: SessionStore, artifact: ExportArtifact, target: Uri) {
	val bytes = store.exportFile(artifact).readBytes()
	val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
	if (digest != artifact.sha256) throw IOException("export file changed since it was written")
	(resolver.openOutputStream(target, "wt") ?: throw IOException("no output stream")).use { it.write(bytes) }
}
