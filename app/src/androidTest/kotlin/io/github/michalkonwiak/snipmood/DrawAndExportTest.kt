package io.github.michalkonwiak.snipmood

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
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

	@Before
	fun setUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
		AppSettings(context).markFirstRunSeen()
		AppSettings(context).setLastPreset(PresetId.STORY_9_16)
	}

	@After
	fun cleanUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
	}

	@Test
	fun styleAndExportControlsRemainReachable() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").assertIsDisplayed()
			val image = compose.onNodeWithContentDescription("Imported screenshot").fetchSemanticsNode().boundsInRoot
			for ((panel, control) in listOf("Format" to "Square", "Background" to "Sunset gradient", "Frame" to "Shadow", "Caption" to "0/120", "Cover" to "Smart Hide")) {
				compose.onNodeWithText(panel).performClick()
				compose.waitForIdle()
				assertTrue("$panel shows $control", compose.onAllNodesWithTextCount(control) + compose.onAllNodesWithContentDescriptionCount(control) == 1)
				val now = compose.onNodeWithContentDescription("Imported screenshot").fetchSemanticsNode().boundsInRoot
				assertTrue("$panel moved the image: $image to $now", now == image)
			}
			compose.onNodeWithText("Export").assertIsDisplayed()
			export()
			compose.onNodeWithContentDescription("Exported image").assertIsDisplayed()
			compose.onNodeWithText("Share").assertIsDisplayed()
			compose.onNodeWithText("Save as file").performScrollTo().assertIsDisplayed()
		}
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
	fun aCoverMovesWithOneDragAndResizesFromItsEdge() {
		openWhiteScreenshot {
			val canvas = compose.onNodeWithContentDescription("Imported screenshot")
			canvas.performTouchInput { swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400) }
			val placement = defaultPlacement(ImageSize(540, 1200))
			val drawn = assertSolidCover(exportAgain(), placement)

			// Deselect with a tap on empty space, then drag the cover's body: no tap on the cover first.
			compose.onNodeWithContentDescription("Back").performClick()
			canvas.performTouchInput { click(percentOffset(0.5f, 0.85f)) }
			canvas.performTouchInput { swipe(percentOffset(0.5f, 0.4f), percentOffset(0.5f, 0.6f), durationMillis = 400) }
			val moved = assertSolidCover(exportAgain(), placement)
			assertTrue("moved down: $drawn to $moved", moved.top - drawn.top > placement.height / 8)
			assertTrue("same size: $drawn and $moved", kotlin.math.abs(moved.width() - drawn.width()) <= 2 && kotlin.math.abs(moved.height() - drawn.height()) <= 2)

			// The moved cover is selected, so its right edge handle narrows it without changing its left edge or height.
			compose.onNodeWithContentDescription("Back").performClick()
			canvas.performTouchInput { swipe(percentOffset(0.7f, 0.6f), percentOffset(0.55f, 0.6f), durationMillis = 400) }
			val narrower = assertSolidCover(exportAgain(), placement)
			assertTrue("narrower: $moved to $narrower", moved.width() - narrower.width() > placement.width / 8)
			assertTrue("same left and height: $moved and $narrower", kotlin.math.abs(narrower.left - moved.left) <= 2 && kotlin.math.abs(narrower.height() - moved.height()) <= 2)

			// Widening past the image stops at the image edge.
			compose.onNodeWithContentDescription("Back").performClick()
			canvas.performTouchInput { swipe(percentOffset(0.55f, 0.6f), percentOffset(0.98f, 0.6f), durationMillis = 400) }
			val widest = assertSolidCover(exportAgain(), placement)
			assertTrue("stops at the image: $widest in $placement", widest.right <= kotlin.math.ceil(placement.right).toInt() && widest.right > narrower.right)
		}
	}

	@Test
	fun aCoverDroppedOnTheTrashIsGoneAndUndoBringsItBack() {
		openWhiteScreenshot {
			val canvas = compose.onNodeWithContentDescription("Imported screenshot")
			canvas.performTouchInput { swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400) }
			// The trash appears 64 dp above the bottom of the canvas while a cover is dragged.
			canvas.performTouchInput { swipe(percentOffset(0.5f, 0.4f), Offset(width / 2f, height - 64.dp.toPx()), durationMillis = 600) }
			compose.waitForIdle()
			val placement = defaultPlacement(ImageSize(540, 1200))
			assertEquals(null, blackBoundsIn(exportAgain(), innerArea(placement)))
			compose.onNodeWithContentDescription("Back").performClick()
			compose.onNodeWithContentDescription("Undo").performClick()
			assertSolidCover(exportAgain(), placement)
		}
	}

	/** Exports and reads the newest file, since an earlier export of this session may still be on disk. */
	private fun exportAgain(): Bitmap {
		compose.onNodeWithText("Export").performClick()
		compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Share") == 1 }
		val file = exportsDir.walkTopDown().filter { it.isFile }.maxBy { it.lastModified() }
		return BitmapFactory.decodeFile(file.path)
	}

	@Test
	fun rotatedExportKeepsTheCoverAsASolidRectangle() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.3f, 0.3f), percentOffset(0.7f, 0.5f), durationMillis = 400)
			}
			compose.onNodeWithText("Format").performClick()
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
			compose.onNodeWithText("Format").performClick()
			compose.onNodeWithText("Square").performClick()
			val output = export()
			assertEquals(1080, output.width)
			assertEquals(1080, output.height)
			assertSolidCover(output, defaultPlacement(ImageSize(540, 1200), preset = PresetId.SQUARE_1_1))
		}
		exportsDir.deleteRecursively()
		openWhiteScreenshot(replacing = true) {
			val output = export()
			assertEquals(1080, output.height)
		}
	}

	@Test
	fun captionIsDrawnInTheExportBelowTheScreenshot() {
		openWhiteScreenshot {
			compose.onNodeWithText("Caption").performClick()
			compose.onNode(hasText("Caption") and hasSetTextAction()).performTextInput("Zażółć gęślą jaźń")
			compose.onNode(hasText("Caption") and hasSetTextAction()).performImeAction()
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
	fun aCaptionStillBeingTypedIsInTheExport() {
		openWhiteScreenshot {
			compose.onNodeWithText("Caption").performClick()
			compose.onNode(hasText("Caption") and hasSetTextAction()).performTextInput("Zażółć gęślą jaźń")
			// No Done, no other panel: straight to Export.
			val output = export()
			val document = EditDocument.empty(SourceImage(SessionId("expected"), ImageSize(540, 1200), SourceFormat.PNG, 1))
				.copy(style = Style.Default.copy(caption = Caption("Zażółć gęślą jaźń")))
			val band = layout(document).caption!!
			val light = (band.top.toInt() until band.bottom.toInt()).sumOf { y -> (band.left.toInt() until band.right.toInt()).count { x -> Color.red(output.getPixel(x, y)) > 200 } }
			assertTrue("caption pixels: $light", light > 1000)
			compose.onNodeWithContentDescription("Back").performClick()
			compose.onNodeWithContentDescription("Undo").performClick()
			compose.waitForIdle()
			// One undo step takes the whole caption away.
			compose.onNodeWithText("Caption").performClick()
			assertEquals(1, compose.onAllNodesWithTextCount("0/120"))
		}
	}

	@Test
	fun exportOpensThePreviewAndAnEditMakesItStale() {
		openWhiteScreenshot {
			export()
			compose.onNodeWithText("This is the exact file. Check all of it and the edges of your covers.").assertExists()
			compose.onNodeWithContentDescription("Exported image").assertExists()
			compose.onNodeWithContentDescription("Back").performClick()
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
			compose.onNodeWithContentDescription("Undo").performClick()
			assertEquals(null, blackBoundsIn(export(), innerArea(defaultPlacement(ImageSize(540, 1200)))))
		}
	}

	private fun openWhiteScreenshot(replacing: Boolean = false, body: () -> Unit) {
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("white-540x1200.png"))
		ActivityScenario.launch<MainActivity>(share).use {
			if (replacing) {
				compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithTextCount("Open the new one") == 1 }
				compose.onNodeWithText("Open the new one").performClick()
			}
			compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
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
