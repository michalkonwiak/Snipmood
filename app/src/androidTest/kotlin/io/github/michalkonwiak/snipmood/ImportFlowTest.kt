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
			compose.onNodeWithText("Continue editing").performClick()
			waitForImport()
			compose.onNodeWithContentDescription("Close").performClick()
			compose.onNodeWithText("Discard").performClick()
			compose.waitUntil(5_000) { sessionsDir.listFiles().orEmpty().isEmpty() }
			compose.waitUntil(5_000) { compose.onAllNodesWithTextCount("Continue editing") == 0 }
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
}
