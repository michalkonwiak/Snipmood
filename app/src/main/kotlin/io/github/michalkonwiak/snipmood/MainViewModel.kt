package io.github.michalkonwiak.snipmood

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.importing.OpenResult
import io.github.michalkonwiak.snipmood.importing.openSession
import io.github.michalkonwiak.snipmood.importing.openStoredSession
import io.github.michalkonwiak.snipmood.log.LogEvent
import io.github.michalkonwiak.snipmood.log.SafeLog
import io.github.michalkonwiak.snipmood.session.SessionStore
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface HomeState {
	data object Starting : HomeState

	data class Idle(val resumable: SessionId?) : HomeState

	data object Importing : HomeState

	class Editing(val session: SessionState.Editing, val preview: Bitmap) : HomeState

	data class Failed(val reason: FailureReason) : HomeState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
	private val store = SessionStore(application.noBackupFilesDir, application.cacheDir)
	private val mutableState = MutableStateFlow<HomeState>(HomeState.Starting)
	val state: StateFlow<HomeState> = mutableState.asStateFlow()
	private var pendingImport: Uri? = null

	init {
		viewModelScope.launch {
			val kept = withContext(Dispatchers.IO) { store.sweep(Instant.now()) }
			SafeLog.info(LogEvent.SWEEP_DONE, if (kept == null) 0 else 1)
			mutableState.value = HomeState.Idle(resumable = kept)
			pendingImport?.let { pendingImport = null; import(it) }
		}
	}

	fun import(uri: Uri) {
		when (val current = mutableState.value) {
			HomeState.Starting -> {
				pendingImport = uri
				return
			}
			HomeState.Importing -> return
			is HomeState.Idle -> current.resumable?.let(::deleteInBackground)
			is HomeState.Editing -> deleteInBackground(current.session.source.sessionId)
			is HomeState.Failed -> Unit
		}
		open { maxSide -> openSession(uri, getApplication<Application>().contentResolver, store, maxSide) }
	}

	fun resume() {
		val id = (mutableState.value as? HomeState.Idle)?.resumable ?: return
		open { maxSide -> openStoredSession(id, store, maxSide) }
	}

	fun close() {
		val editing = mutableState.value as? HomeState.Editing ?: return
		deleteInBackground(editing.session.source.sessionId)
		mutableState.value = HomeState.Idle(resumable = null)
	}

	private fun open(block: (Int) -> OpenResult) {
		mutableState.value = HomeState.Importing
		val metrics = getApplication<Application>().resources.displayMetrics
		val previewMaxSide = maxOf(metrics.widthPixels, metrics.heightPixels)
		viewModelScope.launch {
			val result = withContext(Dispatchers.IO) { block(previewMaxSide) }
			mutableState.value = when (result) {
				is OpenResult.Opened -> {
					val size = result.editing.source.size
					SafeLog.info(LogEvent.IMPORT_OPENED, size.width.toLong(), size.height.toLong(), result.editing.source.byteLength)
					HomeState.Editing(result.editing, result.preview)
				}
				is OpenResult.Failed -> {
					SafeLog.warn(LogEvent.IMPORT_FAILED, result.reason.ordinal.toLong())
					HomeState.Failed(result.reason)
				}
			}
		}
	}

	private fun deleteInBackground(id: SessionId) {
		viewModelScope.launch(Dispatchers.IO) { store.delete(id) }
	}
}
