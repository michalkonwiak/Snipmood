package io.github.michalkonwiak.snipmood

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecoveryTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val exportsDir = File(context.cacheDir, "exports")
	private val sessionsDir = File(context.noBackupFilesDir, "sessions")
	private var inserted: Uri? = null

	@Before
	fun setUp() {
		sessionsDir.deleteRecursively()
		exportsDir.deleteRecursively()
		AppSettings(context).markFirstRunSeen()
	}

	@After
	fun cleanUp() {
		inserted?.let { context.contentResolver.delete(it, null, null) }
		sessionsDir.deleteRecursively()
		exportsDir.deleteRecursively()
	}

	@Test
	fun threeCoversSurviveTheScreenGoingAwayAndExportAfterContinue() {
		ActivityScenario.launch<MainActivity>(shareWhiteScreenshot()).use {
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			for (band in listOf(0.1f, 0.4f, 0.7f)) {
				compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
					swipe(percentOffset(0.3f, band), percentOffset(0.7f, band + 0.1f), durationMillis = 300)
				}
			}
		}
		ActivityScenario.launch(MainActivity::class.java).use {
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Continue editing") == 1 }
			compose.onNodeWithContentDescription("Your last edit").assertIsDisplayed()
			compose.onNodeWithText("Continue editing").performClick()
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			compose.onNodeWithText("Export").performClick()
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Share") == 1 }
			val output = BitmapFactory.decodeFile(exportsDir.walkTopDown().single { it.isFile }.path)
			val column = output.width / 2
			val bands = (0 until output.height).map { output.getPixel(column, it) == Color.BLACK }
			val runs = bands.zipWithNext().count { (previous, next) -> !previous && next } + if (bands.first()) 1 else 0
			assertEquals("separate covers down the middle column", 3, runs)
		}
	}

	private fun shareWhiteScreenshot(): Intent {
		val bitmap = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
		val values = ContentValues().apply {
			put(MediaStore.Images.Media.DISPLAY_NAME, "snipmood-recovery-${System.nanoTime()}.png")
			put(MediaStore.Images.Media.MIME_TYPE, "image/png")
			put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnipmoodTest")
		}
		val uri = context.contentResolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
		inserted = uri
		context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
		return Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, uri)
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
	}
}
