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
	private fun screenshot(lines: List<String>, spacing: Int = 160): Pair<Bitmap, List<Ink>> {
		val bitmap = Bitmap.createBitmap(1080, 200 + lines.size * spacing, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawColor(Color.WHITE)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
			color = Color.BLACK
			textSize = 44f
			typeface = Typeface.DEFAULT_BOLD
		}
		val inks = lines.mapIndexed { index, text ->
			val baseline = 150f + index * spacing
			canvas.drawText(text, 60f, baseline, paint)
			inkIn(bitmap, (baseline - spacing / 2).toInt(), (baseline + spacing / 4).toInt())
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
	fun findsACodeUnderItsLabelAndAWrappedAccountNumber() {
		val (bitmap, inks) = screenshot(listOf("Twój kod to 482913", "Konto 61 1090 1014 0000", "0712 1981 2874"), spacing = 76)
		val run = SmartHide(20_000).use { it.run(bitmap, listOf(TextDetector(context, listOf("PL")))) } as DetectionRun.Completed
		val code = run.findings.single { it.category == SensitiveCategory.ONE_TIME_CODE }.rect
		assertTrue("$code must reach ${inks[0]}", code.right >= inks[0].right && code.top <= inks[0].top && code.bottom >= inks[0].bottom)
		val account = run.findings.filter { it.category == SensitiveCategory.ACCOUNT_NUMBER }.map { it.rect }.sortedBy { it.top }
		assertEquals(2, account.size)
		for ((rect, ink) in account.zip(inks.drop(1))) {
			assertTrue("$rect must reach $ink", rect.right >= ink.right && rect.top <= ink.top && rect.bottom >= ink.bottom)
		}
	}

	@Test
	fun findsAPeselAnAddressAPasswordAndNoPhoneInADate() {
		val (bitmap, inks) = screenshot(listOf("PESEL 44051401359", "ul. Kwiatowa 12/3", "Termin 24.11.2026", "Hasło: Kot2026!"))
		val run = SmartHide(20_000).use { it.run(bitmap, listOf(TextDetector(context, listOf("PL")))) } as DetectionRun.Completed
		val pesel = run.findings.single { it.category == SensitiveCategory.PESEL }.rect
		val address = run.findings.single { it.category == SensitiveCategory.ADDRESS }.rect
		assertTrue("$pesel must reach ${inks[0]}", pesel.right >= inks[0].right && pesel.top <= inks[0].top && pesel.bottom >= inks[0].bottom)
		assertTrue("$address must contain ${inks[1]}", address.left <= inks[1].left && address.right >= inks[1].right && address.top <= inks[1].top && address.bottom >= inks[1].bottom)
		assertTrue("date read as a phone: ${run.findings}", run.findings.none { it.category == SensitiveCategory.PHONE })
		val password = run.findings.single { it.category == SensitiveCategory.PASSWORD }.rect
		assertTrue("$password must reach ${inks[3]}", password.right >= inks[3].right && password.top <= inks[3].top && password.bottom >= inks[3].bottom)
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
