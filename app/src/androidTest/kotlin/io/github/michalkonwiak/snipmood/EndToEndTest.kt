package io.github.michalkonwiak.snipmood

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.isInternal
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import java.nio.ByteBuffer
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EndToEndTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val sessionsDir = File(context.noBackupFilesDir, "sessions")
	private val exportsDir = File(context.cacheDir, "exports")
	private val allowedChunks = setOf("IHDR", "PLTE", "IDAT", "IEND", "sRGB", "gAMA", "cHRM", "iCCP", "pHYs", "sBIT")

	@Before
	fun setUp() {
		sessionsDir.deleteRecursively()
		exportsDir.deleteRecursively()
		AppSettings(context).markFirstRunSeen()
		AppSettings(context).setLastPreset(PresetId.STORY_9_16)
	}

	@After
	fun cleanUp() {
		sessionsDir.deleteRecursively()
		exportsDir.deleteRecursively()
	}

	private fun share(name: String): Intent = Intent(Intent.ACTION_SEND)
		.setClass(context, MainActivity::class.java)
		.setType("image/png")
		.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri(name))

	private fun waitForEditor() {
		compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
	}

	@Test
	fun mainFlowSharesACoveredSquareWithoutMetadata() {
		Intents.init()
		try {
			intending(not(isInternal())).respondWith(ActivityResult(Activity.RESULT_OK, null))
			ActivityScenario.launch<MainActivity>(share("white-540x1200.png")).use {
				waitForEditor()
				compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
					swipe(percentOffset(0.4f, 0.4f), percentOffset(0.6f, 0.5f), durationMillis = 400)
				}
				compose.onNodeWithText("Style").performClick()
				compose.onNodeWithText("Square").performClick()
				compose.onNodeWithText("Export").performClick()
				compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithTextCount("Share") == 1 }
				compose.onNodeWithText("Share").performClick()
				compose.waitForIdle()
				val chooser = Intents.getIntents().last { it.action == Intent.ACTION_CHOOSER }
				val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
				val stream = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
				assertEquals("${context.packageName}.exports", stream.authority)
				val bytes = context.contentResolver.openInputStream(stream)!!.use { it.readBytes() }
				assertTrue("unexpected chunks ${pngChunks(bytes) - allowedChunks}", allowedChunks.containsAll(pngChunks(bytes)))
				val output = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
				assertEquals(1080, output.width)
				assertEquals(1080, output.height)
				assertSolidCover(output, defaultPlacement(ImageSize(540, 1200), preset = PresetId.SQUARE_1_1))
				intended(hasAction(Intent.ACTION_CHOOSER))
			}
		} finally {
			Intents.release()
		}
	}

	@Test
	fun pickerFlowImportsTheChosenImage() {
		Intents.init()
		try {
			intending(not(isInternal())).respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(FixtureProvider.uri("green-300x600.png"))))
			ActivityScenario.launch(MainActivity::class.java).use {
				compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Pick a screenshot") == 1 }
				compose.onNodeWithText("Pick a screenshot").performClick()
				waitForEditor()
				val source = sessionsDir.listFiles()!!.single().resolve("source")
				assertTrue(source.readBytes().contentEquals(FixtureProvider.fixturePng("green-300x600.png")))
			}
		} finally {
			Intents.release()
		}
	}

	@Test
	fun closingWithoutExportLeavesNothingAfterTheAppGoesToTheBackground() {
		ActivityScenario.launch<MainActivity>(share("white-540x1200.png")).use { scenario ->
			waitForEditor()
			compose.onNodeWithText("Close").performClick()
			compose.waitForIdle()
			scenario.moveToState(Lifecycle.State.CREATED)
			Thread.sleep(500)
			assertEquals(emptyList<File>(), sessionsDir.walkTopDown().filter { it.isFile }.toList())
			assertEquals(emptyList<File>(), exportsDir.walkTopDown().filter { it.isFile }.toList())
		}
	}

	private fun pngChunks(png: ByteArray): Set<String> {
		val buffer = ByteBuffer.wrap(png).apply { position(8) }
		val types = mutableSetOf<String>()
		while (buffer.remaining() >= 12) {
			val length = buffer.int
			types += String(ByteArray(4).also { buffer.get(it) }, Charsets.US_ASCII)
			buffer.position(buffer.position() + length + 4)
		}
		return types
	}
}
