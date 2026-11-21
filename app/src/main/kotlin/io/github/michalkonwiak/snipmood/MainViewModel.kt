package io.github.michalkonwiak.snipmood

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.importing.OpenResult
import io.github.michalkonwiak.snipmood.importing.openSession
import io.github.michalkonwiak.snipmood.log.LogEvent
import io.github.michalkonwiak.snipmood.log.SafeLog
import io.github.michalkonwiak.snipmood.session.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface HomeState {
	data object Idle : HomeState

	data object Importing : HomeState

	class Editing(val session: SessionState.Editing, val preview: Bitmap) : HomeState

	data class Failed(val reason: FailureReason) : HomeState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
	private val store = SessionStore(application.noBackupFilesDir)
	private val mutableState = MutableStateFlow<HomeState>(HomeState.Idle)
	val state: StateFlow<HomeState> = mutableState.asStateFlow()

	fun import(uri: Uri) {
		if (mutableState.value == HomeState.Importing) return
		mutableState.value = HomeState.Importing
		val metrics = getApplication<Application>().resources.displayMetrics
		val previewMaxSide = maxOf(metrics.widthPixels, metrics.heightPixels)
		viewModelScope.launch {
			val result = withContext(Dispatchers.IO) {
				openSession(uri, getApplication<Application>().contentResolver, store, previewMaxSide)
			}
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
}
