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
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.Caption
import io.github.michalkonwiak.snipmood.core.ContentMapping
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.Style
import io.github.michalkonwiak.snipmood.core.layout
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.settings.AppSettings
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
	private val inserted = mutableListOf<Uri>()

	@Before
	fun setUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
		AppSettings(context).markFirstRunSeen()
		AppSettings(context).setLastPreset(PresetId.STORY_9_16)
	}

	@After
	fun cleanUp() {
		inserted.forEach { context.contentResolver.delete(it, null, null) }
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
			val placement = defaultPlacement(ImageSize(540, 1200))
			val cover = assertSolidCover(output, placement)
			assertTrue("cover too small: $cover", cover.width() > placement.width / 10)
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
			assertEquals(1080, output.width)
			assertEquals(1920, output.height)
			val placement = defaultPlacement(ImageSize(540, 1200), QuarterTurn.R90)
			assertTrue("rotated placement $placement", placement.width > placement.height)
			assertSolidCover(output, placement)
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
			val source = ImageSize(540, 1200)
			val step = 540 / 40
			val expected = run {
				ContentMapping(PixelRect.within(source, 0, 0, 540, 1200)!!, QuarterTurn.R0, defaultPlacement(source))
					.toOutput(PixelRect.within(source, 180, 550 - 5 * step, 360, 650 - 5 * step)!!)
			}
			val cover = assertSolidCover(output, defaultPlacement(source))
			assertTrue("cover $cover vs $expected", kotlin.math.abs(cover.left - expected.left) <= 2 && kotlin.math.abs(cover.top - expected.top) <= 2 && kotlin.math.abs(cover.right - expected.right) <= 2 && kotlin.math.abs(cover.bottom - expected.bottom) <= 2)
		}
	}

	@Test
	fun squarePresetExportsASquareAndIsRememberedForTheNextScreenshot() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.4f, 0.4f), percentOffset(0.6f, 0.5f), durationMillis = 400)
			}
			compose.onNodeWithText("Style").performClick()
			compose.onNodeWithText("Square").performClick()
			val output = export()
			assertEquals(1080, output.width)
			assertEquals(1080, output.height)
			assertSolidCover(output, defaultPlacement(ImageSize(540, 1200), preset = PresetId.SQUARE_1_1))
		}
		exportsDir.deleteRecursively()
		openWhiteScreenshot {
			val output = export()
			assertEquals(1080, output.height)
		}
	}

	@Test
	fun captionIsDrawnInTheExportBelowTheScreenshot() {
		openWhiteScreenshot {
			compose.onNodeWithText("Style").performClick()
			compose.onNodeWithText("Caption").performScrollTo().performTextInput("Zażółć gęślą jaźń")
			compose.onNodeWithText("Caption").performImeAction()
			compose.waitForIdle()
			val output = export()
			val document = EditDocument.empty(SourceImage(SessionId("expected"), ImageSize(540, 1200), SourceFormat.PNG, 1))
				.copy(style = Style.Default.copy(caption = Caption("Zażółć gęślą jaźń")))
			val band = layout(document).caption!!
			var light = 0
			for (y in band.top.toInt() until band.bottom.toInt()) for (x in band.left.toInt() until band.right.toInt()) {
				if (Color.red(output.getPixel(x, y)) > 200) light++
			}
			assertTrue("caption pixels: $light", light > 1000)
		}
	}

	@Test
	fun exportOpensThePreviewAndAnEditMakesItStale() {
		openWhiteScreenshot {
			export()
			compose.onNodeWithText("Covered areas are solid color in this image.").assertExists()
			compose.onNodeWithContentDescription("Exported image").assertExists()
			compose.onNodeWithText("Back").performClick()
			compose.onNodeWithText("View export").assertExists()
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400)
			}
			compose.waitForIdle()
			assertEquals(0, compose.onAllNodesWithTextCount("View export"))
			assertEquals(1, compose.onAllNodesWithTextCount("Export"))
		}
	}

	@Test
	fun undoneCoverIsNotInTheExport() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400)
			}
			compose.onNodeWithText("Undo").performClick()
			assertEquals(null, blackBoundsIn(export(), innerArea(defaultPlacement(ImageSize(540, 1200)))))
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
		inserted += uri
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

}

fun SemanticsNodeInteraction.runCustomAction(label: String) {
	val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == label }
	action.action()
}
