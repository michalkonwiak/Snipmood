package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.ResultPoint
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.detector.MultiDetector
import com.google.zxing.qrcode.decoder.Decoder
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Finds readable QR codes with ZXing. A code counts only if it decodes, so random patterns are not proposed. The
 * decoded payload is dropped at once: it is never returned, stored, or logged.
 *
 * ZXing reports the centers of the three finder patterns. Each center is 3.5 modules from the code's outer edge, so
 * the cover is the box around the three centers and the implied fourth corner, grown by four modules times sqrt(2)
 * so a rotated code is still covered.
 */
public class QrDetector : Detector {
	override val ref: DetectorRef = REF
	override val categories: Set<SensitiveCategory> = setOf(SensitiveCategory.QR_CODE)

	override fun detect(source: Bitmap): List<DetectionFinding> {
		val width = source.width
		val height = source.height
		val pixels = IntArray(width * height).also { source.getPixels(it, 0, width, 0, 0, width, height) }
		val matrix = HybridBinarizer(RGBLuminanceSource(width, height, pixels)).blackMatrix
		val detected = try {
			MultiDetector(matrix).detectMulti(mapOf(DecodeHintType.TRY_HARDER to true))
		} catch (_: NotFoundException) {
			return emptyList()
		}
		val bounds = ImageSize(width, height)
		return detected.mapNotNull { code ->
			try {
				Decoder().decode(code.bits)
			} catch (_: ReaderException) {
				return@mapNotNull null
			}
			// ZXing orders the finders bottom-left, top-left, top-right. The fourth corner is implied.
			val (bottomLeft, topLeft, topRight) = code.points
			val implied = ResultPoint(topRight.x + bottomLeft.x - topLeft.x, topRight.y + bottomLeft.y - topLeft.y)
			val finders = listOf(bottomLeft, topLeft, topRight, implied)
			val dimension = code.bits.width
			val span = hypot(topRight.x - topLeft.x, topRight.y - topLeft.y)
			val module = span / (dimension - 7)
			val margin = MARGIN_MODULES * module * sqrt(2f)
			val rect = PixelRect.within(
				bounds,
				floor(finders.minOf { it.x } - margin).toInt().coerceAtLeast(0),
				floor(finders.minOf { it.y } - margin).toInt().coerceAtLeast(0),
				ceil(finders.maxOf { it.x } + margin).toInt().coerceAtMost(width),
				ceil(finders.maxOf { it.y } + margin).toInt().coerceAtMost(height),
			) ?: return@mapNotNull null
			DetectionFinding(FindingId.random(), SensitiveCategory.QR_CODE, rect, DetectionConfidence.HIGH, ref)
		}
	}

	public companion object {
		public val REF: DetectorRef = DetectorRef("qr.zxing", "3.5.4")
		private const val MARGIN_MODULES = 4f
	}
}
