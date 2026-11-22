package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the bundled models on a synthetic screenshot. The identifiers are fake by construction. */
@RunWith(AndroidJUnit4::class)
class TextDetectorTest {
	private val context = InstrumentationRegistry.getInstrumentation().targetContext

	private data class Ink(val left: Int, val top: Int, val right: Int, val bottom: Int)

	/** Draws each line on white and returns the ink bounds of each line, measured from the pixels. */
	private fun screenshot(lines: List<String>): Pair<Bitmap, List<Ink>> {
		val bitmap = Bitmap.createBitmap(1080, 200 + lines.size * 160, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawColor(Color.WHITE)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			color = Color.BLACK
			textSize = 44f
			typeface = Typeface.DEFAULT_BOLD
		}
		val inks = lines.mapIndexed { index, text ->
			val baseline = 150f + index * 160
			canvas.drawText(text, 60f, baseline, paint)
			inkIn(bitmap, (baseline - 80).toInt(), (baseline + 40).toInt())
		}
		return bitmap to inks
	}

	private fun inkIn(bitmap: Bitmap, top: Int, bottom: Int): Ink {
		var left = bitmap.width
		var right = -1
		var inkTop = bottom
		var inkBottom = -1
		for (y in top until bottom) for (x in 0 until bitmap.width) {
			if (bitmap.getPixel(x, y) != Color.WHITE) {
				left = minOf(left, x)
				right = maxOf(right, x)
				inkTop = minOf(inkTop, y)
				inkBottom = maxOf(inkBottom, y)
			}
		}
		return Ink(left, inkTop, right + 1, inkBottom + 1)
	}

	@Test
	fun findsAnEmailAndAPhoneAndCoversEveryInkPixel() {
		val (bitmap, inks) = screenshot(listOf("jan.kowalski@example.com", "+44 7700 900123"))
		val run = SmartHide(20_000).use { it.run(bitmap, listOf(TextDetector(context, listOf("PL")))) }
		run as DetectionRun.Completed
		assertTrue(SensitiveCategory.EMAIL in run.coverage.evaluated)
		val email = run.findings.single { it.category == SensitiveCategory.EMAIL }.rect
		val phone = run.findings.single { it.category == SensitiveCategory.PHONE }.rect
		for ((rect, ink) in listOf(email to inks[0], phone to inks[1])) {
			assertTrue(
				"finding $rect must contain ink $ink",
				rect.left <= ink.left && rect.top <= ink.top && rect.right >= ink.right && rect.bottom >= ink.bottom,
			)
		}
		assertEquals(TextDetector.REF, run.findings.first().detector)
	}

	@Test
	fun ordinaryPolishTextHasNoFindingsButCountsAsEvaluated() {
		val (bitmap, _) = screenshot(listOf("Zażółć gęślą jaźń", "Świetnie, do jutra"))
		val run = SmartHide(20_000).use { it.run(bitmap, listOf(TextDetector(context, listOf("PL")))) }
		run as DetectionRun.Completed
		assertTrue(run.findings.isEmpty())
		assertTrue(SensitiveCategory.HANDLE in run.coverage.evaluated)
		assertTrue(SensitiveCategory.FACE in run.coverage.notEvaluated)
	}
}
