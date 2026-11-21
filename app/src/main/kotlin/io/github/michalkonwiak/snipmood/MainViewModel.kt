package io.github.michalkonwiak.snipmood

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.michalkonwiak.snipmood.importing.ImportResult
import io.github.michalkonwiak.snipmood.importing.importSource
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

	data class Done(val result: ImportResult) : HomeState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
	private val store = SessionStore(application.noBackupFilesDir)
	private val mutableState = MutableStateFlow<HomeState>(HomeState.Idle)
	val state: StateFlow<HomeState> = mutableState.asStateFlow()

	fun import(uri: Uri) {
		if (mutableState.value == HomeState.Importing) return
		mutableState.value = HomeState.Importing
		viewModelScope.launch {
			val result = withContext(Dispatchers.IO) { importSource(uri, getApplication<Application>().contentResolver, store) }
			when (result) {
				is ImportResult.Copied -> SafeLog.info(LogEvent.IMPORT_COPIED, result.byteLength)
				is ImportResult.Failed -> SafeLog.warn(LogEvent.IMPORT_FAILED, result.reason.ordinal.toLong())
			}
			mutableState.value = HomeState.Done(result)
		}
	}
}
