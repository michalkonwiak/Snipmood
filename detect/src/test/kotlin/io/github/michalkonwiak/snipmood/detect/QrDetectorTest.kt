package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** QR codes are generated here with the ZXing encoder, so no image is committed. Payloads are fake markers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QrDetectorTest {
	private fun code(payload: String, module: Int): Bitmap {
		val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
		val bitmap = Bitmap.createBitmap(matrix.width * module, matrix.height * module, Bitmap.Config.ARGB_8888)
		for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
			bitmap.setPixel(x, y, if (matrix[x / module, y / module]) Color.BLACK else Color.WHITE)
		}
		return bitmap
	}

	private fun screenshot(vararg codes: Triple<Bitmap, Float, Float>, degrees: Float = 0f): Bitmap {
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(screen)
		canvas.drawColor(Color.WHITE)
		for ((bitmap, x, y) in codes) {
			val matrix = Matrix().apply {
				postRotate(degrees, bitmap.width / 2f, bitmap.height / 2f)
				postTranslate(x, y)
			}
			canvas.drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
		}
		return screen
	}

	/** Every dark pixel lies inside the rect. */
	private fun covers(rect: PixelRect, screen: Bitmap): Boolean {
		for (y in 0 until screen.height step 2) for (x in 0 until screen.width step 2) {
			if (Color.red(screen.getPixel(x, y)) < 128 && !(x >= rect.left && x < rect.right && y >= rect.top && y < rect.bottom)) return false
		}
		return true
	}

	@Test
	fun anUprightCodeIsCoveredWholeByOneHighConfidenceFinding() {
		val screen = screenshot(Triple(code("snipmood-test-QRMARKER-1", 8), 200f, 600f))
		val finding = QrDetector().detect(screen).single()
		assertEquals(SensitiveCategory.QR_CODE, finding.category)
		assertTrue("cover ${finding.rect} misses code pixels", covers(finding.rect, screen))
		assertFalse(finding.toString().contains("QRMARKER"))
	}

	@Test
	fun aRotatedCodeIsStillCoveredWhole() {
		val screen = screenshot(Triple(code("snipmood-test-QRMARKER-2", 8), 300f, 900f), degrees = 30f)
		val finding = QrDetector().detect(screen).single()
		assertTrue("cover ${finding.rect} misses code pixels", covers(finding.rect, screen))
	}

	@Test
	fun twoCodesGiveTwoFindings() {
		val screen = screenshot(Triple(code("snipmood-test-QRMARKER-3", 6), 100f, 300f), Triple(code("snipmood-test-QRMARKER-4", 6), 500f, 1500f))
		val findings = QrDetector().detect(screen)
		assertEquals(2, findings.size)
		assertTrue(findings.zipWithNext().none { (a, b) -> a.rect.left < b.rect.right && b.rect.left < a.rect.right && a.rect.top < b.rect.bottom && b.rect.top < a.rect.bottom })
	}

	@Test
	fun aLightOnDarkCodeIsFound() {
		val dark = Color.rgb(18, 18, 22)
		val inverted = code("snipmood-test-QRMARKER-5", 8).let { source ->
			Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).also { out ->
				for (y in 0 until source.height) for (x in 0 until source.width) out.setPixel(x, y, if (source.getPixel(x, y) == Color.BLACK) Color.WHITE else dark)
			}
		}
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		Canvas(screen).apply { drawColor(dark); drawBitmap(inverted, 200f, 600f, null) }
		val finding = QrDetector().detect(screen).single()
		assertTrue(finding.rect.left <= 200 && finding.rect.top <= 600 && finding.rect.right >= 200 + inverted.width && finding.rect.bottom >= 600 + inverted.height)
	}

	@Test
	fun noCodeAndNoiseGiveNothing() {
		assertTrue(QrDetector().detect(screenshot()).isEmpty())
		val noise = Bitmap.createBitmap(540, 540, Bitmap.Config.ARGB_8888)
		val random = Random(7)
		for (y in 0 until 540) for (x in 0 until 540) noise.setPixel(x, y, if (random.nextBoolean()) Color.BLACK else Color.WHITE)
		assertTrue(QrDetector().detect(noise).isEmpty())
	}
}
