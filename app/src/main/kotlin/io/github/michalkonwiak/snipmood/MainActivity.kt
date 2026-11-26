package io.github.michalkonwiak.snipmood

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import io.github.michalkonwiak.snipmood.export.canSaveToGallery
import io.github.michalkonwiak.snipmood.export.galleryFileName
import java.time.LocalDateTime
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.michalkonwiak.snipmood.editor.EditorActions
import io.github.michalkonwiak.snipmood.help.ContactActions
import io.github.michalkonwiak.snipmood.help.Handoff
import io.github.michalkonwiak.snipmood.help.callBackIntent
import io.github.michalkonwiak.snipmood.help.dialIntent
import io.github.michalkonwiak.snipmood.identity.IdentityActions
import io.github.michalkonwiak.snipmood.log.LogEvent
import io.github.michalkonwiak.snipmood.log.SafeLog
import io.github.michalkonwiak.snipmood.settings.Appearance
import io.github.michalkonwiak.snipmood.settings.Languages
import io.github.michalkonwiak.snipmood.settings.SettingsActions

class MainActivity : ComponentActivity() {
	private val viewModel: MainViewModel by viewModels()

	override fun attachBaseContext(newBase: Context) {
		super.attachBaseContext(Languages.wrap(newBase))
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		applySystemBars(viewModel.appearance.value)
		// Before the first frame, so the recent apps list never holds an unprotected one.
		hideInRecents(viewModel.hiddenInRecents.value)
		SafeLog.info(LogEvent.APP_STARTED)
		if (savedInstanceState == null) sharedImage(intent)?.let(viewModel::import)
		// A language change recreates the activity, so reading it once here keeps it current.
		val language = Languages.current(this)
		setContent {
			val state = viewModel.state.collectAsStateWithLifecycle().value
			val appearance = viewModel.appearance.collectAsStateWithLifecycle().value
			LaunchedEffect(appearance) { applySystemBars(appearance) }
			val firstRunVisible = viewModel.firstRunVisible.collectAsStateWithLifecycle().value
			val identity = viewModel.identity.collectAsStateWithLifecycle().value
			val settingsVisible = viewModel.settingsVisible.collectAsStateWithLifecycle().value
			val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(viewModel::import) }
			val saveAsFile = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri -> uri?.let(viewModel::saveToDocument) }
			val askForFile = { saveAsFile.launch(galleryFileName(LocalDateTime.now())) }
			SnipmoodApp(
				firstRunVisible = firstRunVisible,
				appearance = appearance,
				onAppearance = viewModel::setAppearance,
				identity = identity,
				identityActions = IdentityActions(
					open = viewModel::showIdentity,
					close = viewModel::closeIdentity,
					save = viewModel::saveIdentity,
					delete = viewModel::deleteIdentity,
					form = viewModel.identityForm,
				),
				contact = viewModel.contact.collectAsStateWithLifecycle().value,
				contactVisible = viewModel.contactVisible.collectAsStateWithLifecycle().value,
				contactActions = ContactActions(
					open = viewModel::showContact,
					close = viewModel::closeContact,
					retry = viewModel::retryContact,
					save = viewModel::saveContact,
					remove = viewModel::removeContact,
					call = { handoff(Handoff.CALL, dialIntent(it.phone)) },
					askToCallBack = { handoff(Handoff.ASK_TO_CALL_BACK, callBackIntent(it.phone, getString(R.string.help_call_back_text))) },
					form = viewModel.contactForm,
				),
				legalVisible = viewModel.legalVisible.collectAsStateWithLifecycle().value,
				onCloseLegal = viewModel::closeLegal,
				settingsVisible = settingsVisible,
				settings = SettingsActions(
					language = language,
					open = viewModel::showSettings,
					close = viewModel::closeSettings,
					openLegal = viewModel::showLegal,
					setLanguage = { Languages.set(this, it) },
					hiddenInRecents = viewModel.hiddenInRecents.collectAsStateWithLifecycle().value,
					setHiddenInRecents = { hidden ->
						viewModel.setHiddenInRecents(hidden)
						hideInRecents(hidden)
					},
				),
				onFirstRunDone = viewModel::dismissFirstRun,
				onShowFirstRun = viewModel::showFirstRun,
				state = state,
				onPickScreenshot = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
				onResume = viewModel::resume,
				onClose = viewModel::close,
				onLeave = viewModel::leave,
				exportDetail = viewModel::exportDetail,
				replacing = viewModel.replacement.collectAsStateWithLifecycle().value != null,
				onReplace = viewModel::replaceEdit,
				onKeepEdit = viewModel::keepEdit,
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
					onCancelCrop = viewModel::cancelCropping,
					onRegenerate = viewModel::regenerateExport,
					onShowExport = viewModel::showExport,
					onCancelExport = viewModel::cancelExport,
					onSave = { if (canSaveToGallery()) viewModel.saveToGallery() else askForFile() },
					onSaveAsFile = askForFile,
					onScan = viewModel::scan,
					onCloseDetection = viewModel::closeDetection,
					onAcceptFinding = viewModel::acceptFinding,
					onRejectFinding = viewModel::rejectFinding,
					onUndoAnswer = viewModel::undoAnswer,
					onAcceptAll = viewModel::acceptAll,
					onStay = viewModel::stay,
				),
			)
		}
	}

	/** Opens the other app, or reports that the phone has none. Nothing is called or sent from here. */
	private fun handoff(handoff: Handoff, intent: Intent): Boolean = try {
		startActivity(intent)
		SafeLog.info(LogEvent.HANDOFF_OPENED, handoff.ordinal.toLong())
		true
	} catch (_: ActivityNotFoundException) {
		SafeLog.warn(LogEvent.HANDOFF_FAILED, handoff.ordinal.toLong())
		false
	}

	private fun hideInRecents(hidden: Boolean) {
		if (hidden) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
	}

	private fun applySystemBars(appearance: Appearance) {
		val light = when (appearance) {
			Appearance.LIGHT -> true
			Appearance.DARK -> false
			Appearance.SYSTEM -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
		}
		val style = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK) else SystemBarStyle.dark(Color.TRANSPARENT)
		enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
	}

	override fun onStart() {
		super.onStart()
		viewModel.dropExpired()
	}

	override fun onStop() {
		super.onStop()
		if (!isChangingConfigurations) viewModel.onBackground()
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
