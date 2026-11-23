package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.core.EditCommand
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.GestureResult
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.CROP_REGION_ID
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.Nudge
import io.github.michalkonwiak.snipmood.core.centeredCoverRect
import io.github.michalkonwiak.snipmood.core.nudged
import io.github.michalkonwiak.snipmood.core.asCropCommand
import io.github.michalkonwiak.snipmood.core.asCropEditing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class EditorCanvasTest {
	@get:Rule
	val compose = createComposeRule()

	private val size = ImageSize(1000, 2000)
	private val a = RegionId("a")
	private val region = RedactionRegion(a, PixelRect.within(size, 100, 200, 300, 400)!!, RedactionMethod.SolidFill(OpaqueColor.Black))
	private val document = EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, 1)).copy(redactions = listOf(region))
	private val results = mutableListOf<GestureResult>()

	private fun show(selected: RegionId?) {
		val rendered = Bitmap.createBitmap(250, 500, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(200, 205, 215)) }
		compose.setContent {
			EditorCanvas(rendered, document, selected, OpaqueColor.Black, "editor", { results += it }, Modifier.size(250.dp, 500.dp))
		}
	}

	private fun node() = compose.onNodeWithContentDescription("editor")

	@Test
	fun oneSwipeAddsExactlyOneRegion() {
		show(selected = null)
		node().performTouchInput { swipe(percentOffset(0.5f, 0.5f), percentOffset(0.7f, 0.6f), durationMillis = 300) }
		compose.waitForIdle()
		assertEquals(1, results.size)
		val add = (results.single() as GestureResult.Command).command as EditCommand.AddRegion
		assertTrue("rect ${add.rect}", add.rect.left in 495..505 && add.rect.top in 995..1005 && add.rect.right in 695..705 && add.rect.bottom in 1195..1205)
	}

	@Test
	fun draggingTheSelectedRegionMovesItWithOneCommand() {
		show(selected = a)
		node().performTouchInput { swipe(percentOffset(0.2f, 0.15f), percentOffset(0.4f, 0.25f), durationMillis = 300) }
		compose.waitForIdle()
		val update = (results.single() as GestureResult.Command).command as EditCommand.UpdateRegion
		assertEquals(a, update.id)
		assertEquals(200, update.rect.width)
		assertTrue("rect ${update.rect}", update.rect.left in 295..305 && update.rect.top in 395..405)
	}

	@Test
	fun draggingACornerResizesWithOneCommand() {
		show(selected = a)
		node().performTouchInput { swipe(percentOffset(0.3f, 0.2f), percentOffset(0.5f, 0.3f), durationMillis = 300) }
		compose.waitForIdle()
		val update = (results.single() as GestureResult.Command).command as EditCommand.UpdateRegion
		assertTrue("rect ${update.rect}", update.rect.left == 100 && update.rect.top == 200 && update.rect.right in 495..505 && update.rect.bottom in 595..605)
	}

	@Test
	fun tappingARegionSelectsIt() {
		show(selected = null)
		node().performTouchInput { click(percentOffset(0.2f, 0.15f)) }
		compose.waitForIdle()
		assertEquals(listOf(GestureResult.Select(a)), results)
	}

	@Test
	fun droppingACoverOnTheTrashDeletesIt() {
		show(selected = null)
		// The trash is centered 64 dp above the bottom of the 500 dp canvas.
		node().performTouchInput { swipe(percentOffset(0.2f, 0.15f), percentOffset(0.5f, 436f / 500f), durationMillis = 400) }
		compose.waitForIdle()
		assertEquals(listOf<GestureResult>(GestureResult.Command(EditCommand.RemoveRegion(a))), results)
	}

	@Test
	fun theTrashShowsWhileACoverIsDragged() {
		show(selected = null)
		node().performTouchInput {
			down(percentOffset(0.2f, 0.15f))
			moveTo(percentOffset(0.35f, 0.5f))
			moveTo(percentOffset(0.5f, 0.6f))
		}
		compose.waitForIdle()
		compose.onRoot().captureRoboImage("src/test/snapshots/EditorTrashShown.png")
		node().performTouchInput { moveTo(percentOffset(0.5f, 436f / 500f)) }
		compose.waitForIdle()
		compose.onRoot().captureRoboImage("src/test/snapshots/EditorTrashActive.png")
		node().performTouchInput { up() }
	}

		@Test
	fun aDoubleTapZoomsInAndFitToScreenZoomsBackOut() {
		show(selected = null)
		node().performTouchInput { doubleClick(percentOffset(0.6f, 0.6f)) }
		compose.waitForIdle()
		assertTrue(zoomState(), zoomState().startsWith("Zoom 250%"))
		assertTrue("a double tap never edits: $results", results.none { it is GestureResult.Command })
		compose.onNodeWithContentDescription("Fit to screen").performClick()
		compose.waitForIdle()
		assertTrue(zoomState(), zoomState().startsWith("Zoom 100%"))
		assertEquals(0, compose.onAllNodesWithContentDescription("Fit to screen").fetchSemanticsNodes().size)
	}

	@Test
	fun aPinchZoomsIn() {
		show(selected = null)
		node().performTouchInput { pinch(center - Offset(10f, 0f), center - Offset(150f, 0f), center + Offset(10f, 0f), center + Offset(150f, 0f)) }
		compose.waitForIdle()
		val percent = Regex("Zoom (\\d+)%").find(zoomState())!!.groupValues[1].toInt()
		assertTrue(zoomState(), percent > 300)
	}

	private fun zoomState(): String = node().fetchSemanticsNode().config[SemanticsProperties.StateDescription]

		/**
	 * The canvas changes size while editing, for example when selecting a cover adds the Delete button below it. Touch
	 * handling starts once, so it must not keep reading a transform from before the change.
	 */
	@Test
	fun gesturesStillWorkAfterTheCanvasChangesSize() {
		val rendered = Bitmap.createBitmap(250, 500, Bitmap.Config.ARGB_8888)
		var height by mutableStateOf(500.dp)
		compose.setContent {
			EditorCanvas(rendered, document, a, OpaqueColor.Black, "editor", { results += it }, Modifier.size(250.dp, height))
		}
		// The first touch starts touch handling at the original size.
		node().performTouchInput { click(percentOffset(0.95f, 0.95f)) }
		compose.waitForIdle()
		height = 400.dp
		compose.waitForIdle()
		results.clear()

		// At 250 by 400 dp the 1000 by 2000 image fits at 0.2 dp per pixel, 25 dp from the left. Region a's middle is
		// at (65, 60) dp. A drag of 40 dp is 200 source pixels.
		node().performTouchInput { swipe(Offset(65.dp.toPx(), 60.dp.toPx()), Offset(105.dp.toPx(), 100.dp.toPx()), durationMillis = 300) }
		compose.waitForIdle()
		val update = (results.single() as GestureResult.Command).command as EditCommand.UpdateRegion
		assertTrue("rect ${update.rect}", update.rect.left in 295..305 && update.rect.top in 395..405 && update.rect.width == 200)

		node().performTouchInput { pinch(center - Offset(10f, 0f), center - Offset(150f, 0f), center + Offset(10f, 0f), center + Offset(150f, 0f)) }
		compose.waitForIdle()
		val percent = Regex("Zoom (\\d+)%").find(zoomState())!!.groupValues[1].toInt()
		assertTrue(zoomState(), percent > 300)
	}

		@Test
	fun twoFingersOnACoverScaleItWithOneCommandAndDoNotZoom() {
		show(selected = null)
		// Region a is 25 to 75 dp by 50 to 100 dp. The fingers spread to twice the distance around its middle.
		node().performTouchInput {
			val y = 75.dp.toPx()
			pinch(Offset(40.dp.toPx(), y), Offset(30.dp.toPx(), y), Offset(60.dp.toPx(), y), Offset(70.dp.toPx(), y))
		}
		compose.waitForIdle()
		val update = (results.single() as GestureResult.Command).command as EditCommand.UpdateRegion
		assertTrue("rect ${update.rect}", update.rect.width in 395..405 && update.rect.height in 395..405 && update.rect.left in 0..5 && update.rect.top in 95..105)
		assertTrue(zoomState(), zoomState().startsWith("Zoom 100%"))
	}

	@Test
	fun whileZoomedInMovingAroundNeverEditsAndEndsWithTheZoom() {
		show(selected = null)
		node().performTouchInput { doubleClick(percentOffset(0.5f, 0.5f)) }
		compose.waitForIdle()
		results.clear()
		compose.onNodeWithContentDescription("Move around").performClick()
		node().performTouchInput { swipe(percentOffset(0.6f, 0.6f), percentOffset(0.3f, 0.3f), 300) }
		compose.waitForIdle()
		assertTrue("$results", results.none { it is GestureResult.Command })
		compose.onNodeWithContentDescription("Cover again").performClick()
		node().performTouchInput { swipe(percentOffset(0.6f, 0.6f), percentOffset(0.3f, 0.3f), 300) }
		compose.waitForIdle()
		assertTrue("$results", results.any { it is GestureResult.Command })
	}

	@Test
	fun pinchingNeverEdits() {
		show(selected = null)
		node().performTouchInput { pinch(center - Offset(10f, 0f), center - Offset(150f, 0f), center + Offset(10f, 0f), center + Offset(150f, 0f)) }
		compose.waitForIdle()
		assertTrue("results $results", results.isEmpty())
	}

	@Test
	fun swipeOnARotatedCanvasStoresTheRectInSourceSpace() {
		val rotated = document.copy(redactions = emptyList(), rotation = QuarterTurn.R90)
		val rendered = Bitmap.createBitmap(500, 250, Bitmap.Config.ARGB_8888)
		compose.setContent {
			EditorCanvas(rendered, rotated, null, OpaqueColor.Black, "editor", { results += it }, Modifier.size(400.dp, 200.dp))
		}
		node().performTouchInput { swipe(percentOffset(0.1f, 0.2f), percentOffset(0.2f, 0.3f), durationMillis = 300) }
		compose.waitForIdle()
		val rect = ((results.single() as GestureResult.Command).command as EditCommand.AddRegion).rect
		assertTrue("rect $rect", rect.left in 195..205 && rect.right in 295..305 && rect.top in 1595..1605 && rect.bottom in 1795..1805)
	}

	@Test
	fun cropModeCornerDragResizesTheCrop() {
		val cropping = document.copy(redactions = emptyList()).asCropEditing()
		val rendered = Bitmap.createBitmap(250, 500, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(200, 205, 215)) }
		compose.setContent {
			EditorCanvas(rendered, cropping, CROP_REGION_ID, OpaqueColor.Black, "editor", { results += it }, Modifier.size(250.dp, 500.dp), dimOutsideSelection = true)
		}
		node().performTouchInput { swipe(percentOffset(0.999f, 0.999f), percentOffset(0.5f, 0.5f), durationMillis = 300) }
		compose.waitForIdle()
		val command = results.single().asCropCommand() as EditCommand.SetCrop
		val crop = command.crop!!
		assertTrue("crop $crop", crop.left == 0 && crop.top == 0 && crop.right in 495..505 && crop.bottom in 995..1005)
	}

	@Test
	fun accessibilityActionsAddSelectAndNudgeACover() {
		show(selected = null)
		compose.runOnIdle { node().runCustomAction("Add cover") }
		val add = (results[0] as GestureResult.Command).command as EditCommand.AddRegion
		assertEquals(document.centeredCoverRect(), add.rect)
		assertEquals(GestureResult.Select(add.id), results[1])
	}

	@Test
	fun accessibilityMoveNudgesTheSelectedCover() {
		show(selected = a)
		compose.runOnIdle { node().runCustomAction("Move cover up") }
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, document.nudged(region.rect, Nudge.UP)!!)), results.single())
	}

	@Test
	fun moveActionsAppearOnlyWithASelection() {
		show(selected = null)
		val labels = node().fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
		assertEquals(listOf("Add cover", "Cover 1, top left"), labels)
	}
}

fun SemanticsNodeInteraction.runCustomAction(label: String) {
	val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == label }
	action.action()
}
