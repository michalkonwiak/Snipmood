package io.github.michalkonwiak.snipmood.ui

import androidx.annotation.StringRes
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.FailureReason

@StringRes
fun FailureReason.messageRes(): Int = when (this) {
	FailureReason.UnsupportedFormat -> R.string.failure_unsupported_format
	FailureReason.TooLarge -> R.string.failure_too_large
	FailureReason.CorruptImage -> R.string.failure_corrupt_image
	FailureReason.ReadDenied -> R.string.failure_read_denied
	FailureReason.OutOfMemory -> R.string.failure_out_of_memory
	FailureReason.StorageFull -> R.string.failure_storage_full
	FailureReason.SourceLost -> R.string.failure_source_lost
	FailureReason.DocumentUnreadable -> R.string.failure_document_unreadable
	FailureReason.RenderFailed -> R.string.failure_render_failed
}

fun FailureReason.diagnosticCode(): String = when (this) {
	FailureReason.UnsupportedFormat -> "E-IMP-FORMAT"
	FailureReason.TooLarge -> "E-IMP-TOO-LARGE"
	FailureReason.CorruptImage -> "E-IMP-CORRUPT"
	FailureReason.ReadDenied -> "E-IMP-DENIED"
	FailureReason.OutOfMemory -> "E-MEM"
	FailureReason.StorageFull -> "E-STORAGE"
	FailureReason.SourceLost -> "E-SRC-LOST"
	FailureReason.DocumentUnreadable -> "E-DOC"
	FailureReason.RenderFailed -> "E-RENDER"
}
