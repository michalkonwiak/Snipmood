package io.github.michalkonwiak.snipmood

import android.content.Intent
import android.os.Process
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import java.io.FileInputStream
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LogScanTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val instrumentation = InstrumentationRegistry.getInstrumentation()
	private val context = instrumentation.targetContext
	private val captionMarker = "CaptionMarker7Q2"
	private val fileMarker = "FileMarker9X4"

	@Before
	fun setUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		File(context.cacheDir, "exports").deleteRecursively()
		AppSettings(context).markFirstRunSeen()
		AppSettings(context).setLastPreset(PresetId.STORY_9_16)
		shell("logcat -c")
	}

	@After
	fun cleanUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		File(context.cacheDir, "exports").deleteRecursively()
	}

	@Test
	fun fullFlowWritesNoUserContentToLogcat() {
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("$fileMarker-white-540x1200.png"))
		ActivityScenario.launch<MainActivity>(share).use {
			compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400)
			}
			compose.onNodeWithText("Caption").performClick()
			compose.onNode(hasText("Caption") and hasSetTextAction()).performTextInput("Zażółć $captionMarker gęślą")
			compose.onNode(hasText("Caption") and hasSetTextAction()).performImeAction()
			compose.onNodeWithText("Export").performClick()
			compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithTextCount("Share") == 1 }
		}
		val log = shell("logcat -d --pid=${Process.myPid()}")
		assertTrue("logcat captured nothing, so the scan proves nothing", log.contains("Snipmood"))
		for (marker in listOf(captionMarker, fileMarker, "Zażółć", "gęślą")) {
			val hits = log.lines().filter { it.contains(marker) }
			assertTrue("user content '$marker' found in logcat:\n${hits.joinToString("\n")}", hits.isEmpty())
		}
	}

	private fun shell(command: String): String {
		val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
		return FileInputStream(descriptor.fileDescriptor).bufferedReader().use { it.readText() }.also { descriptor.close() }
	}
}
