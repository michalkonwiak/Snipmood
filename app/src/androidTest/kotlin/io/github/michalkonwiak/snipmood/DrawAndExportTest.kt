package io.github.michalkonwiak.snipmood

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.ContentMapping
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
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
	}

	@After
	fun cleanUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
	}

	@Test
	fun toolsAndExportControlsRemainReachable() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").assertIsDisplayed()
			for (tool in listOf("Smart Hide", "Crop", "Rotate")) compose.onNodeWithText(tool).performScrollTo().assertIsDisplayed()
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
			val placement = contentArea(ImageSize(540, 1200))
			val cover = assertSolidCover(output, placement)
			assertTrue("cover too small: $cover", cover.width() > placement.width / 10)
		}
	}

	@Test
	fun aCoverMovesWithOneDragAndResizesFromItsEdge() {
		openWhiteScreenshot {
			val canvas = compose.onNodeWithContentDescription("Imported screenshot")
			val shown = canvas.fetchSemanticsNode().boundsInRoot
			canvas.performTouchInput { swipe(onImage(0.3f, 0.3f), onImage(0.7f, 0.5f), durationMillis = 400) }
			val placement = contentArea(ImageSize(540, 1200))
			val drawn = assertSolidCover(exportAgain(), placement)

			// Deselect with a tap on empty space, then drag the cover's body: no tap on the cover first.
			compose.onNodeWithContentDescription("Back").performClick()
			canvas.performTouchInput { click(onImage(0.5f, 0.85f)) }
			canvas.performTouchInput { swipe(onImage(0.5f, 0.4f), onImage(0.5f, 0.6f), durationMillis = 400) }
			val moved = assertSolidCover(exportAgain(), placement)
			assertTrue("moved down: $drawn to $moved", moved.top - drawn.top > placement.height / 8)
			assertTrue("same size: $drawn and $moved", kotlin.math.abs(moved.width() - drawn.width()) <= 2 && kotlin.math.abs(moved.height() - drawn.height()) <= 2)

			// On a small image this cover is too thin for side handles: a finger moves it, and zooming in gives it handles.
			val density = context.resources.displayMetrics.density
			if (minOf(shown.width / 540f, shown.height / 1200f) * drawn.width() < 96 * density) return@openWhiteScreenshot

			// The moved cover is selected, so its right edge handle narrows it without changing its left edge or height.
			compose.onNodeWithContentDescription("Back").performClick()
			canvas.performTouchInput { swipe(onImage(0.7f, 0.6f), onImage(0.55f, 0.6f), durationMillis = 400) }
			val narrower = assertSolidCover(exportAgain(), placement)
			assertTrue("narrower: $moved to $narrower", moved.width() - narrower.width() > placement.width / 8)
			assertTrue("same left and height: $moved and $narrower", kotlin.math.abs(narrower.left - moved.left) <= 2 && kotlin.math.abs(narrower.height() - moved.height()) <= 2)

			// Widening past the image stops at the image edge.
			compose.onNodeWithContentDescription("Back").performClick()
			canvas.performTouchInput { swipe(onImage(0.55f, 0.6f), onImage(0.98f, 0.6f), durationMillis = 400) }
			val widest = assertSolidCover(exportAgain(), placement)
			assertTrue("stops at the image: $widest in $placement", widest.right <= kotlin.math.ceil(placement.right).toInt() && widest.right > narrower.right)
		}
	}

	@Test
	fun aCoverDroppedOnTheTrashIsGoneAndUndoBringsItBack() {
		openWhiteScreenshot {
			val canvas = compose.onNodeWithContentDescription("Imported screenshot")
			canvas.performTouchInput { swipe(onImage(0.3f, 0.3f), onImage(0.7f, 0.5f), durationMillis = 400) }
			// The trash appears 64 dp above the bottom of the canvas while a cover is dragged.
			canvas.performTouchInput { swipe(onImage(0.5f, 0.4f), Offset(width / 2f, height - 64.dp.toPx()), durationMillis = 600) }
			compose.waitForIdle()
			val placement = contentArea(ImageSize(540, 1200))
			assertEquals(null, blackBoundsIn(exportAgain(), innerArea(placement)))
			compose.onNodeWithContentDescription("Back").performClick()
			compose.onNodeWithContentDescription("Undo").performClick()
			assertSolidCover(exportAgain(), placement)
		}
	}

	/** A point on the 540 by 1200 fixture, which may fill only part of the canvas. */
	private fun TouchInjectionScope.onImage(x: Float, y: Float): Offset {
		val scale = minOf(width / 540f, height / 1200f)
		return Offset((width - 540 * scale) / 2 + x * 540 * scale, (height - 1200 * scale) / 2 + y * 1200 * scale)
	}

	/** Exports and reads the newest file, since an earlier export of this session may still be on disk. */
	private fun exportAgain(): Bitmap {
		// By name and not by time: Android 9 reports whole seconds.
		val before = exportsDir.walkTopDown().filter { it.isFile }.map { it.name }.toSet()
		compose.onNodeWithText("Export").performClick()
		compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Share") == 1 }
		val file = exportsDir.walkTopDown().single { it.isFile && it.name !in before }
		return BitmapFactory.decodeFile(file.path)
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
			assertTrue("content and label: ${output.height}", output.height > 540)
			val placement = contentArea(ImageSize(540, 1200), QuarterTurn.R90)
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
				ContentMapping(PixelRect.within(source, 0, 0, 540, 1200)!!, QuarterTurn.R0, contentArea(source))
					.toOutput(PixelRect.within(source, 180, 550 - 5 * step, 360, 650 - 5 * step)!!)
			}
			val cover = assertSolidCover(output, contentArea(source))
			assertTrue("cover $cover vs $expected", kotlin.math.abs(cover.left - expected.left) <= 2 && kotlin.math.abs(cover.top - expected.top) <= 2 && kotlin.math.abs(cover.right - expected.right) <= 2 && kotlin.math.abs(cover.bottom - expected.bottom) <= 2)
		}
	}

	@Test
	fun theExportIsTheScreenshotItselfWithALabelUnderIt() {
		openWhiteScreenshot {
			compose.onNodeWithContentDescription("Imported screenshot").performTouchInput {
				swipe(percentOffset(0.4f, 0.4f), percentOffset(0.6f, 0.5f), durationMillis = 400)
			}
			val output = export()
			assertEquals(540, output.width)
			assertSolidCover(output, contentArea(ImageSize(540, 1200)))
			var light = 0
			for (y in 1200 until output.height) for (x in 0 until output.width) if (Color.red(output.getPixel(x, y)) > 200) light++
			assertTrue("label pixels: $light", light > 300)
			assertTrue("the label is on its own strip", Color.red(output.getPixel(2, output.height - 2)) < 60)
		}
	}

	@Test
	fun exportOpensThePreviewAndAnEditMakesItStale() {
		openWhiteScreenshot {
			export()
			compose.onNodeWithText("This is the exact file. Is anything private still visible?").assertExists()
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
			assertEquals(null, blackBoundsIn(export(), innerArea(contentArea(ImageSize(540, 1200)))))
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
