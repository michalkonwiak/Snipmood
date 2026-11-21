package io.github.michalkonwiak.snipmood

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.michalkonwiak.snipmood.editor.EditorActions
import io.github.michalkonwiak.snipmood.log.LogEvent
import io.github.michalkonwiak.snipmood.log.SafeLog

class MainActivity : ComponentActivity() {
	private val viewModel: MainViewModel by viewModels()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		SafeLog.info(LogEvent.APP_STARTED)
		if (savedInstanceState == null) sharedImage(intent)?.let(viewModel::import)
		setContent {
			val state = viewModel.state.collectAsStateWithLifecycle().value
			val firstRunVisible = viewModel.firstRunVisible.collectAsStateWithLifecycle().value
			val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(viewModel::import) }
			SnipmoodApp(
				firstRunVisible = firstRunVisible,
				onFirstRunDone = viewModel::dismissFirstRun,
				onShowFirstRun = viewModel::showFirstRun,
				state = state,
				onPickScreenshot = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
				onResume = viewModel::resume,
				onClose = viewModel::close,
				onExport = viewModel::export,
				onShare = { artifact -> startActivity(viewModel.shareIntent(this, artifact)) },
				editor = EditorActions(
					onGesture = viewModel::onGesture,
					onUndo = viewModel::undo,
					onRedo = viewModel::redo,
					onDelete = viewModel::deleteSelected,
					onFill = viewModel::selectFill,
					onRotate = viewModel::rotate,
					onCropping = viewModel::setCropping,
					onResetCrop = viewModel::resetCrop,
					onPreset = viewModel::selectPreset,
					onStyle = viewModel::setStyle,
					onShowExport = viewModel::showExport,
					onCancelExport = viewModel::cancelExport,
				),
			)
		}
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		sharedImage(intent)?.let(viewModel::import)
	}

	private fun sharedImage(intent: Intent): Uri? {
		if (intent.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return null
		return IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
	}
}
