package io.github.michalkonwiak.snipmood

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.FirstRunStore
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DrawAndExportTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val exportsDir = File(context.cacheDir, "exports")
	private var inserted: Uri? = null

	@Before
	fun setUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
		FirstRunStore(context).markSeen()
	}

	@After
	fun cleanUp() {
		inserted?.let { context.contentResolver.delete(it, null, null) }
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
	}

	@Test
	fun drawnCoverIsASolidRectangleInTheExportedPng() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400)
			}
			val output = export()
			val black = blackBounds(output)!!
			for (y in 0 until output.height) for (x in 0 until output.width) {
				val inside = x >= black.left && x < black.right && y >= black.top && y < black.bottom
				assertEquals("pixel ($x, $y)", if (inside) Color.BLACK else Color.WHITE, output.getPixel(x, y))
			}
			assertTrue("cover too small: $black", black.width() * black.height() > output.width * output.height / 50)
		}
	}

	@Test
	fun rotatedExportKeepsTheCoverAsASolidRectangle() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400)
			}
			compose.onNodeWithText("Rotate").performClick()
			val output = export()
			assertEquals(1200, output.width)
			assertEquals(540, output.height)
			val black = blackBounds(output)!!
			for (y in 0 until output.height) for (x in 0 until output.width) {
				val inside = x >= black.left && x < black.right && y >= black.top && y < black.bottom
				assertEquals("pixel ($x, $y)", if (inside) Color.BLACK else Color.WHITE, output.getPixel(x, y))
			}
		}
	}

	@Test
	fun coverAddedAndMovedWithAccessibilityActionsIsExported() {
		openWhiteScreenshot {
			val canvas = compose.onNodeWithContentDescription("Imported screenshot")
			compose.runOnIdle { canvas.runCustomAction("Add cover") }
			compose.waitForIdle()
			repeat(5) {
				compose.runOnIdle { compose.onNodeWithContentDescription("Imported screenshot").runCustomAction("Move cover up") }
				compose.waitForIdle()
			}
			val output = export()
			val black = blackBounds(output)!!
			val step = 540 / 40
			assertEquals(android.graphics.Rect(180, 550 - 5 * step, 360, 650 - 5 * step), black)
		}
	}

	@Test
	fun undoneCoverIsNotInTheExport() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400)
			}
			compose.onNodeWithText("Undo").performClick()
			assertEquals(null, blackBounds(export()))
		}
	}

	private fun openWhiteScreenshot(body: () -> Unit) {
		val bitmap = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
		val values = ContentValues().apply {
			put(MediaStore.Images.Media.DISPLAY_NAME, "snipmood-draw-${System.nanoTime()}.png")
			put(MediaStore.Images.Media.MIME_TYPE, "image/png")
			put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnipmoodTest")
		}
		val uri = context.contentResolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
		inserted = uri
		context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, uri)
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(share).use {
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			body()
		}
	}

	private fun export(): Bitmap {
		compose.onNodeWithText("Export").performClick()
		compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Share") == 1 }
		val file = exportsDir.walkTopDown().single { it.isFile }
		return BitmapFactory.decodeFile(file.path)
	}

	private fun blackBounds(bitmap: Bitmap): android.graphics.Rect? {
		var bounds: android.graphics.Rect? = null
		for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
			if (bitmap.getPixel(x, y) == Color.BLACK) {
				bounds = (bounds ?: android.graphics.Rect(x, y, x + 1, y + 1)).apply { union(x, y) ; right = maxOf(right, x + 1); bottom = maxOf(bottom, y + 1) }
			}
		}
		return bounds
	}
}

fun SemanticsNodeInteraction.runCustomAction(label: String) {
	val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == label }
	action.action()
}
