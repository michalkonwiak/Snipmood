package io.github.michalkonwiak.snipmood

import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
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
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.session.SessionStore
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The editor driven by touch events sent through the system, as on a phone (see [RealTouch]). */
@RunWith(AndroidJUnit4::class)
class RealTouchEditorTest {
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

	/** One session, as a person edits: no export in between, which would build a new canvas and hide stale state. */
	@Test
	fun aCoverStaysWhereItIsDroppedAndAPinchZooms() {
		open {
			val before = canvasBounds()
			RealTouch.drag(before.at(0.35f, 0.3f), before.at(0.65f, 0.4f))
			compose.waitForIdle()
			val drawn = cover()
			val canvas = canvasBounds()
			assertTrue("selecting a cover moved the image: $before to $canvas", before == canvas)
			// Start on the cover as it is drawn now, and move by a known distance on screen.
			val from = onScreen(canvas, drawn.centerX(), drawn.centerY())
			val to = from + Offset(0f, canvas.height * 0.2f)
			RealTouch.drag(from, to)
			compose.waitForIdle()
			val moved = cover()
			val target = onScreen(canvas, moved.centerX(), moved.centerY())
			val report = "canvas $before then $canvas, drawn $drawn, moved $moved, dropped at $to, cover now at $target"
			assertTrue(report, (target - to).getDistance() < 6f && moved.width() == drawn.width() && moved.height() == drawn.height())

			RealTouch.pinch(canvas.at(0.5f, 0.85f), startGap = 100f, endGap = 600f)
			compose.waitForIdle()
			val state = compose.onNodeWithContentDescription("Imported screenshot").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
			assertTrue("$state; $report", Regex("Zoom (\\d+)%").find(state)!!.groupValues[1].toInt() > 200)
			assertTrue("the pinch edited: ${cover()} from $moved", cover() == moved)
		}
	}

	@Test
	fun afterAPinchACoverStillFollowsTheFinger() {
		open {
			val before = canvasBounds()
			RealTouch.drag(before.at(0.35f, 0.4f), before.at(0.65f, 0.55f))
			compose.waitForIdle()
			val drawn = cover()
			val canvas = canvasBounds()
			val center = onScreen(canvas, drawn.centerX(), drawn.centerY())
			// The pinch keeps its center still, so the cover's middle stays under it at any zoom.
			// Both fingers start beside the cover, so they zoom the image.
			RealTouch.pinch(center, startGap = canvas.width * 0.6f, endGap = canvas.width * 0.95f)
			compose.waitForIdle()
			val state = compose.onNodeWithContentDescription("Imported screenshot").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
			val zoom = Regex("Zoom (\\d+)%").find(state)!!.groupValues[1].toInt() / 100f
			RealTouch.drag(center, center + Offset(0f, 150f))
			compose.waitForIdle()
			val moved = cover()
			val onScreenPixels = (moved.centerY() - drawn.centerY()) * zoom * defaultPlacement(ImageSize(540, 1200)).height / 1200f * minOf(canvas.width / 1080f, canvas.height / 1920f)
			val report = "visible zoom $zoom, drawn $drawn, moved $moved, dragged 150 px and the cover went $onScreenPixels px"
			assertTrue(report, zoom > 1.3f && kotlin.math.abs(onScreenPixels - 150f) < 8f && moved.width() == drawn.width() && moved.height() == drawn.height())
		}
	}

	@Test
	fun twoFingersOnACoverScaleItAndAColorRecolorsIt() {
		open {
			val canvas = canvasBounds()
			RealTouch.drag(canvas.at(0.35f, 0.4f), canvas.at(0.65f, 0.55f))
			compose.waitForIdle()
			val drawn = cover()
			RealTouch.pinch(onScreen(canvas, drawn.centerX(), drawn.centerY()), startGap = 160f, endGap = 100f)
			compose.waitForIdle()
			val scaled = cover()
			assertTrue("$drawn to $scaled", scaled.width() < drawn.width() * 0.75f && scaled.width() > drawn.width() * 0.5f)
			assertTrue("centered: $drawn to $scaled", kotlin.math.abs(scaled.centerX() - drawn.centerX()) < 6 && kotlin.math.abs(scaled.centerY() - drawn.centerY()) < 6)

			compose.onNodeWithContentDescription("Red cover").performScrollTo().performClick()
			compose.waitForIdle()
			assertTrue("${fill()}", fill() == 0xFFD32F2F.toInt())
			compose.onNodeWithContentDescription("Undo").performClick()
			compose.waitForIdle()
			assertTrue("${fill()}", fill() == 0xFF000000.toInt() && cover() == scaled)
		}
	}

	@Test
	fun aCoverHeldAgainstTheEdgeWhileZoomedInScrollsTheView() {
		open {
			val canvas = canvasBounds()
			RealTouch.drag(canvas.at(0.45f, 0.2f), canvas.at(0.55f, 0.25f))
			compose.waitForIdle()
			val drawn = cover()
			RealTouch.pinch(onScreen(canvas, drawn.centerX(), drawn.centerY()), startGap = canvas.width * 0.5f, endGap = canvas.width * 0.95f)
			compose.waitForIdle()
			// Hold the cover against the bottom left, away from the trash. A still finger keeps scrolling the view.
			val hold = canvas.at(0.08f, 0.99f)
			RealTouch.drag(onScreen(canvas, drawn.centerX(), drawn.centerY()), hold)
			compose.waitForIdle()
			val quick = cover()
			compose.onNodeWithContentDescription("Undo").performClick()
			compose.waitForIdle()
			compose.onNodeWithContentDescription("Fit to screen").performClick()
			compose.waitForIdle()
			RealTouch.pinch(onScreen(canvas, drawn.centerX(), drawn.centerY()), startGap = canvas.width * 0.5f, endGap = canvas.width * 0.95f)
			compose.waitForIdle()
			RealTouch.drag(onScreen(canvas, drawn.centerX(), drawn.centerY()), hold) { compose.mainClock.advanceTimeBy(700) }
			compose.waitForIdle()
			val held = cover()
			assertTrue("held $held should be well below quick $quick", held.top > quick.top + 80)
		}
	}

	/** Where a source point is on screen while the whole Story canvas is fitted into [canvas]. */
	private fun onScreen(canvas: Rect, x: Int, y: Int): Offset {
		val placement = defaultPlacement(ImageSize(540, 1200))
		val scale = minOf(canvas.width / 1080f, canvas.height / 1920f)
		val left = canvas.left + (canvas.width - 1080f * scale) / 2
		val top = canvas.top + (canvas.height - 1920f * scale) / 2
		return Offset(left + (placement.left + x * placement.width / 540f) * scale, top + (placement.top + y * placement.height / 1200f) * scale)
	}

	/** The only cover in the stored document. The document is written in the background after each edit. */
	private fun region(): RedactionRegion {
		val store = SessionStore(context.noBackupFilesDir, context.cacheDir)
		fun read() = File(context.noBackupFilesDir, "sessions").listFiles().orEmpty().singleOrNull()?.let { store.readDocument(SessionId(it.name)) }
			?.let { (DocumentCodec.decode(it) as? DocumentDecoding.Decoded)?.document?.redactions?.singleOrNull() }
		compose.waitUntil(5_000) { read() != null }
		Thread.sleep(500)
		return read()!!
	}

	private fun cover(): android.graphics.Rect = region().rect.let { android.graphics.Rect(it.left, it.top, it.right, it.bottom) }

	private fun fill(): Int = when (val method = region().method) {
		is RedactionMethod.SolidFill -> method.color.argb
	}

	private fun Rect.at(x: Float, y: Float) = Offset(left + width * x, top + height * y)

	private fun canvasBounds(): Rect = compose.onNodeWithContentDescription("Imported screenshot").fetchSemanticsNode().boundsInWindow

	private fun open(body: () -> Unit) {
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("white-540x1200.png"))
		ActivityScenario.launch<MainActivity>(share).use {
			compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			compose.waitForIdle()
			body()
		}
	}
}
