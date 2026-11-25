package io.github.michalkonwiak.snipmood.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import io.github.michalkonwiak.snipmood.core.PixelRect
import android.graphics.Bitmap
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import java.io.File
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.render.DecodeResult
import io.github.michalkonwiak.snipmood.render.LabelText
import io.github.michalkonwiak.snipmood.render.PngEncoder
import io.github.michalkonwiak.snipmood.render.RenderExecutor
import io.github.michalkonwiak.snipmood.render.SourceDecoder
import io.github.michalkonwiak.snipmood.session.SessionStore
import java.io.IOException

import java.security.MessageDigest

sealed interface ExportResult {
	data class Exported(val artifact: ExportArtifact) : ExportResult

	data class Failed(val reason: FailureReason) : ExportResult

	data object Cancelled : ExportResult
}

fun exportSession(
	exporting: SessionState.Exporting,
	store: SessionStore,
	labels: LabelText,
	isCancelled: () -> Boolean = { false },
): ExportResult {
	val source = exporting.editing.source
	val input = when (val decoded = SourceDecoder.decode(store.sourceFile(source.sessionId))) {
		is DecodeResult.Decoded -> decoded.bitmap
		is DecodeResult.Failed -> return ExportResult.Failed(decoded.reason)
	}
	if (isCancelled()) return ExportResult.Cancelled
	val file = store.newExportFile(source.sessionId)
	return try {
		val plan = planRender(exporting.editing.history.current, RenderTarget.Export)
		val output = RenderExecutor.execute(plan, input, labels, reuseInput = true)
		if (isCancelled()) return ExportResult.Cancelled.also { file.delete() }
		file.outputStream().use { PngEncoder.encode(output, it) }
		if (isCancelled()) return ExportResult.Cancelled.also { file.delete() }
		ExportResult.Exported(
			ExportArtifact(source.sessionId, exporting.revision, ImageSize(output.width, output.height), sha256(file), file.name),
		)
	} catch (_: OutOfMemoryError) {
		file.delete()
		ExportResult.Failed(FailureReason.OutOfMemory)
	} catch (failure: IOException) {
		file.delete()
		ExportResult.Failed(if (failure.message.orEmpty().contains("ENOSPC")) FailureReason.StorageFull else FailureReason.RenderFailed)
	} catch (_: RuntimeException) {
		file.delete()
		ExportResult.Failed(FailureReason.RenderFailed)
	}
}

fun sha256(file: java.io.File): String {
	val digest = MessageDigest.getInstance("SHA-256")
	file.inputStream().use { stream ->
		val buffer = ByteArray(64 * 1024)
		while (true) {
			val read = stream.read(buffer)
			if (read < 0) break
			digest.update(buffer, 0, read)
		}
	}
	return digest.digest().joinToString("") { "%02x".format(it) }
}

fun exportUri(context: Context, store: SessionStore, artifact: ExportArtifact): Uri =
	FileProvider.getUriForFile(context, "${context.packageName}.exports", store.exportFile(artifact))

fun shareIntent(context: Context, store: SessionStore, artifact: ExportArtifact): Intent {
	val uri = exportUri(context, store, artifact)
	val send = Intent(Intent.ACTION_SEND)
		.setType("image/png")
		.putExtra(Intent.EXTRA_STREAM, uri)
		.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
	send.clipData = ClipData.newRawUri(null, uri)
	return Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** Decodes [part] of an exported PNG, or null when it cannot be read any more. */
@Suppress("DEPRECATION")
fun exportRegion(file: File, part: PixelRect): Bitmap? = try {
	val decoder = BitmapRegionDecoder.newInstance(file.path, false)
	try {
		decoder?.decodeRegion(Rect(part.left, part.top, part.right, part.bottom), null)
	} finally {
		decoder?.recycle()
	}
} catch (_: IOException) {
	null
}
