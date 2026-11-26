package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the bundled YuNet model on a screenshot with synthetic faces from the SFHQ sample grid (MIT, generated, no real
 * person). The grid is fetched by hash into the test APK at build time and never committed.
 */
@RunWith(AndroidJUnit4::class)
class FaceDetectorTest {
	private val instrumentation = InstrumentationRegistry.getInstrumentation()
	private val grid: Bitmap = instrumentation.context.assets.open("sfhq-grid.jpg").use { BitmapFactory.decodeStream(it) }

	/** Cells of the 8 by 4 grid, between its dark title strips and borders. */
	private fun face(column: Int, row: Int): Bitmap {
		val left = 11 + column * 456
		val top = 31 + row * 485
		return Bitmap.createBitmap(grid, left, top, 448, 448)
	}

	private fun run(screen: Bitmap): DetectionRun.Completed =
		SmartHide(30_000).use { it.run(screen, listOf(FaceDetector(instrumentation.targetContext))) } as DetectionRun.Completed

	private fun coverage(label: Rect, rect: PixelRect): Float {
		val w = maxOf(0, minOf(label.right, rect.right) - maxOf(label.left, rect.left))
		val h = maxOf(0, minOf(label.bottom, rect.bottom) - maxOf(label.top, rect.top))
		return w * h / (label.width() * label.height()).toFloat()
	}

	@Test
	fun aFacePhotoAndAFaceAvatarAreBothCovered() {
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(screen)
		canvas.drawColor(Color.WHITE)
		val photo = Rect(60, 700, 420, 1060)
		canvas.drawBitmap(face(2, 0), null, photo, Paint(Paint.FILTER_BITMAP_FLAG))
		val avatar = Rect(40, 95, 130, 185)
		canvas.save()
		canvas.clipPath(Path().apply { addOval(avatar.left.toFloat(), avatar.top.toFloat(), avatar.right.toFloat(), avatar.bottom.toFloat(), Path.Direction.CW) })
		canvas.drawBitmap(face(7, 0), null, avatar, Paint(Paint.FILTER_BITMAP_FLAG))
		canvas.restore()

		val run = run(screen)
		assertTrue(SensitiveCategory.FACE in run.coverage.evaluated)
		assertTrue(SensitiveCategory.AVATAR in run.coverage.notEvaluated)
		val faceRegion = Rect(photo.left + 72, photo.top + 65, photo.right - 72, photo.bottom - 36)
		assertTrue("photo face not covered: ${run.findings}", run.findings.any { coverage(faceRegion, it.rect) >= 0.9f })
		assertTrue("avatar not covered: ${run.findings}", run.findings.any { coverage(avatar, it.rect) >= 0.9f })
		assertEquals(2, run.findings.size)
	}

	@Test
	fun aFaceInAnAvatarIsSuggestedOnceWhenBothDetectorsRun() {
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(screen)
		canvas.drawColor(Color.WHITE)
		val photo = Rect(60, 700, 420, 1060)
		canvas.drawBitmap(face(2, 0), null, photo, Paint(Paint.FILTER_BITMAP_FLAG))
		val avatar = Rect(40, 95, 170, 225)
		canvas.save()
		canvas.clipPath(Path().apply { addOval(avatar.left.toFloat(), avatar.top.toFloat(), avatar.right.toFloat(), avatar.bottom.toFloat(), Path.Direction.CW) })
		canvas.drawBitmap(face(7, 0), null, avatar, Paint(Paint.FILTER_BITMAP_FLAG))
		canvas.restore()
		canvas.drawText("Sample Person", 200f, 150f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 44f })

		val run = SmartHide(30_000).use { it.run(screen, listOf(FaceDetector(instrumentation.targetContext), AvatarDetector())) } as DetectionRun.Completed
		val onAvatar = run.findings.filter { coverage(avatar, it.rect) > 0f }
		assertEquals("avatar findings: ${run.findings}", 1, onAvatar.size)
		assertEquals(SensitiveCategory.AVATAR, onAvatar.single().category)
		assertTrue(coverage(avatar, onAvatar.single().rect) >= 0.9f)
		assertEquals(listOf(SensitiveCategory.FACE), run.findings.filter { coverage(photo, it.rect) > 0.5f }.map { it.category })
	}

	@Test
	fun aScreenWithoutFacesHasNoFindingsButIsChecked() {
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(screen)
		canvas.drawColor(Color.WHITE)
		canvas.drawText("Zażółć gęślą jaźń, see you at 18:30", 60f, 400f, Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 44f })
		val run = run(screen)
		assertTrue(run.findings.isEmpty())
		assertTrue(SensitiveCategory.FACE in run.coverage.evaluated)
	}
}
