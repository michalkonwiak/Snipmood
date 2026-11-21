package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.core.ImageSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ZoomableImageTest {
	@get:Rule
	val compose = createComposeRule()

	private fun show() {
		val preview = Bitmap.createBitmap(270, 600, Bitmap.Config.ARGB_8888)
		compose.setContent {
			ZoomableImage(preview, ImageSize(1080, 2400), "shot", Modifier.size(300.dp, 500.dp))
		}
	}

	private fun zoomPercent(): Int {
		val node = compose.onNodeWithContentDescription("shot").fetchSemanticsNode()
		return Regex("""Zoom (\d+)%""").find(node.config[SemanticsProperties.StateDescription])!!.groupValues[1].toInt()
	}

	@Test
	fun opensFittedAtOneHundredPercent() {
		show()
		compose.onNodeWithContentDescription("shot").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Zoom 100%"))
	}

	@Test
	fun pinchOutZoomsInAndStopsAtEightTimes() {
		show()
		compose.onNodeWithContentDescription("shot").performTouchInput {
			pinch(center - Offset(20f, 0f), center - Offset(200f, 0f), center + Offset(20f, 0f), center + Offset(200f, 0f))
		}
		val afterOne = zoomPercent()
		assertTrue("zoom after pinch was $afterOne", afterOne > 150)
		repeat(4) {
			compose.onNodeWithContentDescription("shot").performTouchInput {
				pinch(center - Offset(10f, 0f), center - Offset(300f, 0f), center + Offset(10f, 0f), center + Offset(300f, 0f))
			}
		}
		assertTrue("zoom was ${zoomPercent()}", zoomPercent() == 800)
	}

	@Test
	fun onlyTwoFingerGesturesReachTheTransform() {
		var calls = 0
		compose.setContent {
			Box(Modifier.size(300.dp).testTag("area").pointerInput(Unit) { detectTwoFingerTransform { _, _, _ -> calls++ } })
		}
		compose.onNodeWithTag("area").performTouchInput { swipe(center, center + Offset(120f, 120f)) }
		compose.waitForIdle()
		assertEquals(0, calls)
		compose.onNodeWithTag("area").performTouchInput {
			pinch(center - Offset(10f, 0f), center - Offset(100f, 0f), center + Offset(10f, 0f), center + Offset(100f, 0f))
		}
		compose.waitForIdle()
		assertTrue("calls after pinch: $calls", calls > 0)
	}
}
