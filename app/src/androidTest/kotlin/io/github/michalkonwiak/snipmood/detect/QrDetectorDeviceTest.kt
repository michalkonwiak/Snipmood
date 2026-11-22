package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The QR detector on a real device, through SmartHide. The code is generated here and carries a fake marker. */
@RunWith(AndroidJUnit4::class)
class QrDetectorDeviceTest {
	@Test
	fun aQrCodeInAScreenshotIsCoveredWithoutKeepingItsPayload() {
		val module = 7
		val matrix = QRCodeWriter().encode("https://example.com/QRDEVICEMARKER", BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		Canvas(screen).drawColor(Color.WHITE)
		val left = 300
		val top = 1200
		for (y in 0 until matrix.height * module) for (x in 0 until matrix.width * module) {
			if (matrix[x / module, y / module]) screen.setPixel(left + x, top + y, Color.BLACK)
		}
		val run = SmartHide(10_000).use { it.run(screen, listOf(QrDetector())) }
		run as DetectionRun.Completed
		assertTrue(SensitiveCategory.QR_CODE in run.coverage.evaluated)
		val rect = run.findings.single().rect
		val right = left + matrix.width * module
		val bottom = top + matrix.height * module
		assertTrue("cover $rect must contain the code", rect.left <= left && rect.top <= top && rect.right >= right && rect.bottom >= bottom)
		assertFalse(run.toString().contains("QRDEVICEMARKER"))
	}

	/** Dot modules defeat the full-size pass and need the smoothed half-size pass, which Robolectric cannot reproduce. */
	@Test
	fun aCodeDrawnWithDotModulesIsCovered() {
		val module = 10f
		val matrix = QRCodeWriter().encode("https://example.com/QRDOTMARKER", BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
		val screen = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(screen)
		canvas.drawColor(Color.WHITE)
		val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 20, 40) }
		for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
			if (matrix[x, y]) canvas.drawCircle(200 + (x + 0.5f) * module, 700 + (y + 0.5f) * module, module * 0.42f, ink)
		}
		val rect = SmartHide(10_000).use { it.run(screen, listOf(QrDetector())) }.let { (it as DetectionRun.Completed).findings.single().rect }
		val side = (matrix.width * module).toInt()
		assertTrue("cover $rect must contain the code", rect.left <= 200 && rect.top <= 700 && rect.right >= 200 + side && rect.bottom >= 700 + side)
	}
}
