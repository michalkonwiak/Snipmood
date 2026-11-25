package io.github.michalkonwiak.snipmood

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.isInternal
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import org.hamcrest.Matchers.not
import io.github.michalkonwiak.snipmood.settings.AppSettings
import androidx.test.filters.SdkSuppress
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImportFlowTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val sessionsDir = File(context.noBackupFilesDir, "sessions")
	private val inserted = mutableListOf<Uri>()

	@Before
	fun clearSessions() {
		sessionsDir.deleteRecursively()
		AppSettings(context).markFirstRunSeen()
	}

	@After
	fun cleanUp() {
		inserted.forEach { context.contentResolver.delete(it, null, null) }
		sessionsDir.deleteRecursively()
	}

	@Test
	@SdkSuppress(minSdkVersion = 29)
	fun sharedMediaStoreImageIsCopiedIntoOneSession() {
		val (uri, bytes) = insertMediaStoreImage()
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, uri)
			.putExtra(Intent.EXTRA_TEXT, "ignored")
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(share).use {
			waitForImport()
			assertSingleSessionHolds(bytes)
		}
	}

	@Test
	fun pickedImageIsCopiedIntoOneSession() {
		val (uri, bytes) = insertImage()
		Intents.init()
		try {
			intending(not(isInternal())).respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(uri)))
			ActivityScenario.launch(MainActivity::class.java).use {
				compose.onNodeWithText("Pick a screenshot").performClick()
				waitForImport()
				assertSingleSessionHolds(bytes)
			}
		} finally {
			Intents.release()
		}
	}

	@Test
	fun closeDeletesTheSession() {
		val (uri, _) = insertImage()
		ActivityScenario.launch<MainActivity>(shareIntent(uri)).use {
			waitForImport()
			compose.onNodeWithContentDescription("Close").performClick()
			compose.waitUntil(timeoutMillis = 5_000) { sessionsDir.listFiles().orEmpty().isEmpty() }
		}
	}

	@Test
	fun closingAnEditedScreenshotAsksAndCanKeepItForLater() {
		val (uri, _) = insertImage()
		ActivityScenario.launch<MainActivity>(shareIntent(uri)).use {
			waitForImport()
			compose.onNodeWithContentDescription("Imported screenshot").runCustomAction("Add cover")
			compose.waitForIdle()
			compose.onNodeWithContentDescription("Close").performClick()
			compose.onNodeWithText("Keep for later").performClick()
			compose.waitUntil(5_000) { compose.onAllNodesWithTextCount("Continue editing") == 1 }
			assertEquals(1, sessionsDir.listFiles().orEmpty().size)
			// The thumbnail has the cover that was just added, whatever has reached the disk by now.
			if (hasRoomForTheThumbnail()) {
				compose.waitUntil(5_000) { compose.onAllNodesWithContentDescriptionCount("Your last edit") == 1 }
				val thumbnail = compose.onNodeWithContentDescription("Your last edit").captureToImage().asAndroidBitmap()
				val black = (0 until thumbnail.height step 2).sumOf { y -> (0 until thumbnail.width step 2).count { x -> thumbnail.getPixel(x, y) == android.graphics.Color.BLACK } }
				assertTrue("black pixels in the thumbnail: $black", black > 50)
			}
			compose.onNodeWithText("Continue editing").performClick()
			waitForImport()
			compose.onNodeWithContentDescription("Close").performClick()
			compose.onNodeWithText("Discard").performClick()
			compose.waitUntil(5_000) { sessionsDir.listFiles().orEmpty().isEmpty() }
			compose.waitUntil(5_000) { compose.onAllNodesWithTextCount("Continue editing") == 0 }
		}
	}

	@Test
	fun aNewScreenshotAsksBeforeItReplacesAnEditAndABrokenOneReplacesNothing() {
		val (uri, _) = insertImage()
		ActivityScenario.launch<MainActivity>(shareIntent(uri)).use {
			waitForImport()
			compose.onNodeWithContentDescription("Imported screenshot").runCustomAction("Add cover")
			compose.waitForIdle()
			val edited = sessionsDir.listFiles()!!.single().name
			fun share(target: Uri) = context.startActivity(shareIntent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))

			share(FixtureProvider.uri("green-300x600.png"))
			compose.waitUntil(5_000) { compose.onAllNodesWithTextCount("Keep my edit") == 1 }
			compose.onNodeWithText("Keep my edit").performClick()
			compose.waitForIdle()
			assertEquals(listOf(edited), sessionsDir.listFiles()!!.map { it.name })

			share(Uri.parse("content://io.github.michalkonwiak.snipmood.missing/none.png"))
			compose.waitUntil(5_000) { compose.onAllNodesWithTextCount("Open the new one") == 1 }
			compose.onNodeWithText("Open the new one").performClick()
			waitForImport()
			assertTrue(sessionsDir.listFiles()!!.any { it.name == edited })

			share(FixtureProvider.uri("green-300x600.png"))
			compose.waitUntil(5_000) { compose.onAllNodesWithTextCount("Open the new one") == 1 }
			compose.onNodeWithText("Open the new one").performClick()
			waitForImport()
			compose.waitUntil(5_000) { sessionsDir.listFiles()!!.none { it.name == edited } }
		}
	}

	@Test
	fun leavingCropWithoutFinishingKeepsTheOldCrop() {
		ActivityScenario.launch<MainActivity>(shareIntent(FixtureProvider.uri("white-540x1200.png"))).use {
			waitForImport()
			compose.onNodeWithText("Crop").performClick()
			compose.waitForIdle()
			dragTheBottomRightCorner()
			compose.waitForIdle()
			compose.onNodeWithText("Reset crop").assertIsEnabled()
			compose.onNodeWithContentDescription("Close crop").performClick()
			compose.waitForIdle()
			compose.onNodeWithText("Crop").performClick()
			compose.waitForIdle()
			compose.onNodeWithText("Reset crop").assertIsNotEnabled()
			dragTheBottomRightCorner()
			compose.waitForIdle()
			compose.onNodeWithText("Done").performClick()
			compose.waitForIdle()
			// The whole crop is one undo step.
			compose.onNodeWithContentDescription("Undo").assertIsEnabled().performClick()
			compose.waitForIdle()
			compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
		}
	}

	/** The 540 by 1200 image fills the crop canvas's height. */
	private fun dragTheBottomRightCorner() {
		compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
			val corner = androidx.compose.ui.geometry.Offset(width / 2f + height * 0.225f - 4f, height - 4f)
			swipe(corner, corner - androidx.compose.ui.geometry.Offset(120f, 300f), 400)
		}
	}

	@Test
	fun recentSessionCanBeContinuedAfterTheActivityIsRecreated() {
		val (uri, bytes) = insertImage()
		ActivityScenario.launch<MainActivity>(shareIntent(uri)).use { waitForImport() }
		ActivityScenario.launch(MainActivity::class.java).use {
			compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithTextCount("Continue editing") == 1 }
			compose.onNodeWithText("Continue editing").performClick()
			waitForImport()
			assertSingleSessionHolds(bytes)
		}
	}

	@Test
	fun newImportReplacesTheOpenSession() {
		val (first, _) = insertImage()
		val (second, secondBytes) = insertImage()
		ActivityScenario.launch<MainActivity>(shareIntent(first)).use { scenario ->
			waitForImport()
			scenario.onActivity { it.startActivity(shareIntent(second)) }
			compose.waitUntil(timeoutMillis = 10_000) {
				sessionsDir.listFiles().orEmpty().singleOrNull()?.resolve("source")?.takeIf { it.isFile }?.readBytes()?.contentEquals(secondBytes) == true
			}
		}
	}

	private fun shareIntent(uri: Uri): Intent = Intent(Intent.ACTION_SEND)
		.setClass(context, MainActivity::class.java)
		.setType("image/png")
		.putExtra(Intent.EXTRA_STREAM, uri)
		.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

	private fun waitForImport() {
		compose.waitUntil(timeoutMillis = 10_000) {
			compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1
		}
	}

	private fun assertSingleSessionHolds(bytes: ByteArray) {
		val sessions = sessionsDir.listFiles().orEmpty()
		assertEquals(1, sessions.size)
		assertEquals(listOf("source"), sessions.single().list()!!.toList())
		assertArrayEquals(bytes, File(sessions.single(), "source").readBytes())
	}

	private var fixtureCount = 0

	private fun insertImage(): Pair<Uri, ByteArray> {
		val name = if (fixtureCount++ % 2 == 0) "white-32x24.png" else "green-32x24.png"
		return FixtureProvider.uri(name) to FixtureProvider.fixturePng(name)
	}

	private fun insertMediaStoreImage(): Pair<Uri, ByteArray> {
		val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(10, 120, 40 * inserted.size)) }
		val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
		val values = ContentValues().apply {
			put(MediaStore.Images.Media.DISPLAY_NAME, "snipmood-import-test-${System.nanoTime()}.png")
			put(MediaStore.Images.Media.MIME_TYPE, "image/png")
			put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnipmoodTest")
		}
		val uri = context.contentResolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
		inserted += uri
		context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
		return uri to bytes
	}

	/** Home leaves the thumbnail out of a short window. */
	private fun hasRoomForTheThumbnail(): Boolean = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.screenHeightDp >= 720
}
