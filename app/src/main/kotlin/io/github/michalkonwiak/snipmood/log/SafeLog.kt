package io.github.michalkonwiak.snipmood.log

import android.util.Log

enum class LogEvent {
	APP_STARTED,
	IMPORT_OPENED,
	IMPORT_FAILED,
	SWEEP_DONE,
	EXPORT_DONE,
	EXPORT_FAILED,
	EXPORT_CANCELLED,
	EXPORT_SAVED,
	EDIT_APPLIED,
	PREVIEW_RENDERED,
	CONTACT_SAVED,
	CONTACT_REMOVED,
	HANDOFF_OPENED,
	HANDOFF_FAILED,
}

object SafeLog {
	private const val TAG = "Snipmood"

	fun info(event: LogEvent, vararg values: Long) {
		Log.i(TAG, format(event, values))
	}

	fun warn(event: LogEvent, vararg values: Long) {
		Log.w(TAG, format(event, values))
	}

	fun debug(event: LogEvent, vararg values: Long) {
		Log.d(TAG, format(event, values))
	}

	private fun format(event: LogEvent, values: LongArray): String =
		if (values.isEmpty()) event.name else "${event.name} ${values.joinToString(" ")}"
}
