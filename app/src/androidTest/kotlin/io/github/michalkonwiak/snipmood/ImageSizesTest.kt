package io.github.michalkonwiak.snipmood

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The image sizes of the device matrix, with the app sent to the background while editing and while exporting. */
@RunWith(AndroidJUnit4::class)
class ImageSizesTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val exportsDir = File(context.cacheDir, "exports")

	@Before
	fun setUp() {
		cleanUp()
		AppSettings(context).markFirstRunSeen()
	}

	@After
	fun cleanUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
	}

	@Test
	fun size720x1600() = opensAndExports(720, 1600)

	@Test
	fun size1080x2400() = opensAndExports(1080, 2400)

	@Test
	fun size1440x3200() = opensAndExports(1440, 3200)

	@Test
	fun scrollingCapture1080x12000() = opensAndExports(1080, 12000)

	@Test
	fun justUnderTheLimit4999x5000() = opensAndExports(4999, 5000)

	private fun opensAndExports(width: Int, height: Int) {
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("white-${width}x$height.png"))
		ActivityScenario.launch<MainActivity>(share).use { scenario ->
			compose.waitUntil(60_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			compose.onNodeWithContentDescription("Imported screenshot").runCustomAction("Add cover")
			compose.waitForIdle()
			scenario.moveToState(Lifecycle.State.CREATED)
			scenario.moveToState(Lifecycle.State.RESUMED)
			compose.onNodeWithText("Export").performClick()
			scenario.moveToState(Lifecycle.State.CREATED)
			scenario.moveToState(Lifecycle.State.RESUMED)
			compose.waitUntil(60_000) { compose.onAllNodesWithTextCount("Share") == 1 || compose.onAllNodesWithTextCount("Export") == 1 }
			// Leaving may cancel an export. Nothing is lost, and it can be made again.
			if (compose.onAllNodesWithTextCount("Export") == 1) compose.onNodeWithText("Export").performClick()
			compose.waitUntil(60_000) { compose.onAllNodesWithTextCount("Share") == 1 }
			val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
			BitmapFactory.decodeFile(exportsDir.walkTopDown().single { it.isFile }.path, bounds)
			assertEquals(width, bounds.outWidth)
			assertTrue("content and label: ${bounds.outHeight}", bounds.outHeight > height)
		}
	}
}
