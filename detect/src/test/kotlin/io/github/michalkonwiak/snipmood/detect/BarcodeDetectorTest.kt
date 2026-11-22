package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Codes are generated with the ZXing writers, so no image is committed. Payloads are fake boarding pass markers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BarcodeDetectorTest {
	private val payload = "M1EXAMPLE/TEST       BARCODEMARKER CAGKRKFR 4425 176Y009F0076 100"

	/** Draws the code at (x, y) with [module]-pixel modules on [background] and returns the screen. */
	private fun screen(format: BarcodeFormat, module: Int, ink: Int = Color.BLACK, background: Int = Color.WHITE, x: Int = 150, y: Int = 700): Bitmap {
		val matrix = MultiFormatWriter().encode(payload, format, 0, 0)
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		screen.eraseColor(background)
		for (j in 0 until matrix.height * module) for (i in 0 until matrix.width * module) {
			if (matrix[i / module, j / module]) screen.setPixel(x + i, y + j, ink)
		}
		return screen
	}

	private fun coversAllInk(rect: PixelRect, screen: Bitmap, background: Int): Boolean {
		for (y in 0 until screen.height step 2) for (x in 0 until screen.width step 2) {
			if (screen.getPixel(x, y) != background && !(x >= rect.left && x < rect.right && y >= rect.top && y < rect.bottom)) return false
		}
		return true
	}

	private fun check(format: BarcodeFormat, module: Int) {
		val screen = screen(format, module)
		val finding = BarcodeDetector().detect(screen).single()
		assertEquals(SensitiveCategory.BARCODE, finding.category)
		assertTrue("$format cover ${finding.rect} misses ink", coversAllInk(finding.rect, screen, Color.WHITE))
		assertFalse(finding.toString().contains("BARCODEMARKER"))
	}

	@Test
	fun anAztecCodeLikeABoardingPassIsCovered() = check(BarcodeFormat.AZTEC, 8)

	@Test
	fun aPdf417CodeIsCovered() = check(BarcodeFormat.PDF_417, 3)

	@Test
	fun aDataMatrixCodeIsCovered() = check(BarcodeFormat.DATA_MATRIX, 8)

	@Test
	fun aLightOnDarkAztecCodeIsCovered() {
		val dark = Color.rgb(16, 40, 120)
		val screen = screen(BarcodeFormat.AZTEC, 8, ink = Color.WHITE, background = dark)
		val finding = BarcodeDetector().detect(screen).single()
		assertTrue(coversAllInk(finding.rect, screen, dark))
	}

	@Test
	fun qrCodesAndBlankScreensAreNotReported() {
		assertTrue(BarcodeDetector().detect(screen(BarcodeFormat.QR_CODE, 8)).isEmpty())
		assertTrue(BarcodeDetector().detect(Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }).isEmpty())
	}
}
