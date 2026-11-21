package io.github.michalkonwiak.snipmood

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FirstRunTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val inserted = mutableListOf<Uri>()

	@Before
	fun resetFirstRun() {
		context.getSharedPreferences("snipmood_settings", Context.MODE_PRIVATE).edit().clear().commit()
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
	}

	@After
	fun cleanUp() {
		inserted.forEach { context.contentResolver.delete(it, null, null) }
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
	}

	@Test
	fun shownOnFirstLaunchOnly() {
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Got it")
			compose.onNodeWithText("Your screenshots stay on your phone. Snipmood has no internet access.").assertIsDisplayed()
			compose.onNodeWithText("Got it").performClick()
			compose.onNodeWithText("Pick a screenshot").assertIsDisplayed()
		}
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Pick a screenshot")
			assertEquals(0, compose.onAllNodesWithTextCount("Got it"))
		}
	}

	@Test
	fun sharedImageOpensRightAfterFirstRun() {
		val uri = insertImage()
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, uri)
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(share).use {
			waitForText("Got it")
			compose.onNodeWithText("Got it").performClick()
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
		}
	}

	@Test
	fun canBeReopenedFromHome() {
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Got it")
			compose.onNodeWithText("Got it").performClick()
			compose.onNodeWithText("How Snipmood handles your screenshots").performClick()
			compose.onNodeWithText("Check before you post. Snipmood can miss things.").assertIsDisplayed()
		}
	}

	private fun waitForText(text: String) {
		compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithTextCount(text) == 1 }
	}

	private fun insertImage(): Uri {
		val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
		val values = ContentValues().apply {
			put(MediaStore.Images.Media.DISPLAY_NAME, "snipmood-first-run-${System.nanoTime()}.png")
			put(MediaStore.Images.Media.MIME_TYPE, "image/png")
			put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnipmoodTest")
		}
		val uri = context.contentResolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
		inserted += uri
		context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
		return uri
	}
}
