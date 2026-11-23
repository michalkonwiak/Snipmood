package io.github.michalkonwiak.snipmood

import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.DocumentCodec
import io.github.michalkonwiak.snipmood.core.DocumentDecoding
import io.github.michalkonwiak.snipmood.core.ImageSize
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

			RealTouch.pinch(canvas.center, startGap = 100f, endGap = 600f)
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
			RealTouch.pinch(center, startGap = 200f, endGap = 600f)
			compose.waitForIdle()
			val state = compose.onNodeWithContentDescription("Imported screenshot").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
			val zoom = Regex("Zoom (\\d+)%").find(state)!!.groupValues[1].toInt() / 100f
			RealTouch.drag(center, center + Offset(0f, 150f))
			compose.waitForIdle()
			val moved = cover()
			val onScreenPixels = (moved.centerY() - drawn.centerY()) * zoom * defaultPlacement(ImageSize(540, 1200)).height / 1200f * minOf(canvas.width / 1080f, canvas.height / 1920f)
			val report = "visible zoom $zoom, drawn $drawn, moved $moved, dragged 150 px and the cover went $onScreenPixels px"
			assertTrue(report, zoom > 1.5f && kotlin.math.abs(onScreenPixels - 150f) < 8f && moved.width() == drawn.width() && moved.height() == drawn.height())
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

	/** The only cover in the stored document. */
	private fun cover(): android.graphics.Rect {
		val store = SessionStore(context.noBackupFilesDir, context.cacheDir)
		fun read() = File(context.noBackupFilesDir, "sessions").listFiles().orEmpty().singleOrNull()?.let { store.readDocument(SessionId(it.name)) }
			?.let { (DocumentCodec.decode(it) as? DocumentDecoding.Decoded)?.document?.redactions?.singleOrNull()?.rect }
		// The document is written in the background after each edit.
		compose.waitUntil(5_000) { read() != null }
		Thread.sleep(500)
		return read()!!.let { android.graphics.Rect(it.left, it.top, it.right, it.bottom) }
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
