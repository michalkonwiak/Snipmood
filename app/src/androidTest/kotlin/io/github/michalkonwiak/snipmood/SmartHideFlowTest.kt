package io.github.michalkonwiak.snipmood

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.DocumentCodec
import io.github.michalkonwiak.snipmood.core.DocumentDecoding
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.RegionOrigin
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmartHideFlowTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val sessions = File(context.noBackupFilesDir, "sessions")
	private val exports = File(context.cacheDir, "exports")

	@Before
	fun startWithEmptyStorage() {
		clearStorage()
		AppSettings(context).markFirstRunSeen()
		AppSettings(context).setLastPreset(PresetId.STORY_9_16)
	}

	@After
	fun clearStorage() {
		sessions.deleteRecursively()
		exports.deleteRecursively()
	}

	@Test
	fun bulkAcceptanceCoversOnlyTheRemainingHighConfidenceText() {
		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("smart-hide.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use {
			compose.waitUntil(15_000) { compose.onAllNodesWithTextCount("Smart Hide") == 1 }
			click("Export")
			val original = readNewExport(emptySet())
			compose.onNodeWithContentDescription("Back").performClick()
			click("Smart Hide")
			compose.waitUntil(20_000) { compose.onAllNodesWithTextCount("Email") == 1 }
			compose.onNodeWithText("1 of 3", substring = true).assertIsDisplayed()
			compose.onNodeWithText("Checked 9 of 10 kinds of details").performScrollTo().assertIsDisplayed()
			compose.onNodeWithText("Reject").performScrollTo().performClick()
			compose.onNodeWithText("1 of 2", substring = true).assertIsDisplayed()
			// A slip is taken back, and the same suggestion is asked again: after a skip, and after a cover.
			compose.onNodeWithContentDescription("Undo last answer").performClick()
			compose.onNodeWithText("Email").assertIsDisplayed()
			compose.onNodeWithText("1 of 3", substring = true).assertIsDisplayed()
			compose.onNodeWithText("Reject").performScrollTo().performClick()
			compose.onNodeWithContentDescription("Next").performClick()
			compose.onNodeWithText("2 of 2", substring = true).assertIsDisplayed()
			compose.onNodeWithText("Accept").performScrollTo().performClick()
			compose.onNodeWithContentDescription("Undo last answer").performClick()
			compose.onNodeWithText("2 of 2", substring = true).assertIsDisplayed()
			compose.onNodeWithText("Show the 1 likelier suggestion").performScrollTo().performClick()
			compose.onNodeWithText("Cover this spot?").assertIsDisplayed()
			compose.onNodeWithText("Left to check after that: 1").assertIsDisplayed()
			click("Cover 1")
			compose.onNodeWithText("Link").performScrollTo().assertIsDisplayed()
			compose.onNodeWithContentDescription("Finish review").performClick()
			// One suggestion is left, and the app says so before it lets it go.
			compose.onNodeWithText("1 suggestion stays uncovered").assertIsDisplayed()
			click("Leave uncovered")
			val previousPaths = exportedFiles().toSet()
			click("Export")
			val updated = readNewExport(previousPaths)
			assertExpectedCovers(original, updated)

			val stored = sessions.walkTopDown().single { it.isFile && it.name == "document.json" }
			val restored = (DocumentCodec.decode(stored.readText()) as DocumentDecoding.Decoded).document
			assertTrue(restored.redactions.single().origin is RegionOrigin.FromFinding)
		}
	}

	private fun click(text: String) = compose.onNodeWithText(text).performClick()

	private fun exportedFiles(): List<File> = exports.walkTopDown().filter { it.isFile && it.extension == "png" }.toList()

	private fun readNewExport(previousFiles: Set<File>): Bitmap {
		compose.waitUntil(15_000) { compose.onAllNodesWithTextCount("Share") == 1 }
		return BitmapFactory.decodeFile(exportedFiles().single { it !in previousFiles }.path)
	}

	private fun assertExpectedCovers(original: Bitmap, updated: Bitmap) {
		assertEquals(original.width, updated.width)
		assertEquals(original.height, updated.height)
		val placement = defaultPlacement(ImageSize(1080, 640))
		val widthScale = placement.width / 1080f
		val heightScale = placement.height / 640f
		val yStart = floor(placement.top + 240 * heightScale).toInt()
		val yEnd = ceil(placement.top + 370 * heightScale).toInt()
		val inkLeft = floor(placement.left + 40 * widthScale).toInt()
		val inkRight = ceil(placement.left + 900 * widthScale).toInt()
		val inkTop = floor(placement.top + 270 * heightScale).toInt()
		val inkBottom = ceil(placement.top + 330 * heightScale).toInt()
		val changedBounds = Rect()
		var changed = 0
		var ink = 0
		for (y in 0 until original.height) for (x in 0 until original.width) {
			val before = original.getPixel(x, y)
			val after = updated.getPixel(x, y)
			if (before != after) {
				assertTrue("export changed outside the accepted line", y in yStart until yEnd)
				changedBounds.union(x, y, x + 1, y + 1)
				changed++
			}
			if (x in inkLeft until inkRight && y in inkTop until inkBottom && before != Color.WHITE) {
				assertEquals("text pixel escaped the accepted cover", Color.BLACK, after)
				ink++
			}
		}
		assertTrue("fixture must contain text and acceptance must change pixels", ink > 100 && changed > 100)
		changedBounds.inset(2, 2)
		assertTrue("cover must have an interior", !changedBounds.isEmpty)
		for (y in changedBounds.top until changedBounds.bottom) for (x in changedBounds.left until changedBounds.right) {
			assertEquals("cover interior must be opaque", Color.BLACK, updated.getPixel(x, y))
		}
	}
}
