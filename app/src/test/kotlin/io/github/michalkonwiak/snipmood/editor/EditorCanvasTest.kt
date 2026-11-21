package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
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
		val rendered = Bitmap.createBitmap(250, 500, Bitmap.Config.ARGB_8888)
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
	fun pinchingNeverEdits() {
		show(selected = null)
		node().performTouchInput { pinch(center - Offset(10f, 0f), center - Offset(150f, 0f), center + Offset(10f, 0f), center + Offset(150f, 0f)) }
		compose.waitForIdle()
		assertTrue("results $results", results.isEmpty())
	}
}
