package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import com.google.zxing.Binarizer
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.ResultPoint
import com.google.zxing.common.GlobalHistogramBinarizer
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Finds readable QR codes with ZXing, including light-on-dark and dot-module styles. A code counts only if it decodes, so random patterns are not proposed. The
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
		val bounds = ImageSize(source.width, source.height)
		val full = luminance(source)
		val half = luminance(Bitmap.createScaledBitmap(source, max(1, source.width / 2), max(1, source.height / 2), true), 0.5f)
		// Styled codes defeat a single pass: light-on-dark codes need the inverted image, and dot modules binarize
		// better from a smoothed half-size image with a global threshold. Each pass costs tens of milliseconds.
		// Blurring (half size and back) merges dot modules into solid ones. A quarter-size copy helps large dots.
		val blurred = luminance(Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(source, max(1, source.width / 2), max(1, source.height / 2), true), source.width, source.height, true), 1f)
		val quarter = luminance(Bitmap.createScaledBitmap(source, max(1, source.width / 4), max(1, source.height / 4), true), 0.25f)
		val passes = listOf(
			HybridBinarizer(full) to 1f,
			HybridBinarizer(full.invert()) to 1f,
			GlobalHistogramBinarizer(half.source) to half.scale,
			GlobalHistogramBinarizer(half.source.invert()) to half.scale,
			GlobalHistogramBinarizer(blurred.source) to blurred.scale,
			HybridBinarizer(blurred.source) to blurred.scale,
			GlobalHistogramBinarizer(quarter.source) to quarter.scale,
		)
		val covers = mutableListOf<PixelRect>()
		for ((binarizer, scale) in passes) {
			if (Thread.currentThread().isInterrupted) throw InterruptedException()
			for (rect in decodedCovers(binarizer, scale, bounds)) {
				if (covers.none { it.overlapsMostOf(rect) }) covers += rect
			}
		}
		return covers.map { DetectionFinding(FindingId.random(), SensitiveCategory.QR_CODE, it, DetectionConfidence.HIGH, ref) }
	}

	private class Scaled(val source: LuminanceSource, val scale: Float)

	private fun luminance(bitmap: Bitmap): RGBLuminanceSource {
		val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
		return RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
	}

	private fun luminance(bitmap: Bitmap, scale: Float): Scaled = Scaled(luminance(bitmap), scale)

	/** Covers, in source pixels, of every code that decodes. [scale] maps binarized pixels to source pixels. */
	private fun decodedCovers(binarizer: Binarizer, scale: Float, bounds: ImageSize): List<PixelRect> {
		val detected = try {
			// A flat image makes the global binarizer itself throw NotFoundException.
			MultiDetector(binarizer.blackMatrix).detectMulti(mapOf(DecodeHintType.TRY_HARDER to true))
		} catch (_: NotFoundException) {
			return emptyList()
		}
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
			val span = hypot(topRight.x - topLeft.x, topRight.y - topLeft.y)
			val module = span / (code.bits.width - 7)
			val margin = MARGIN_MODULES * module * sqrt(2f)
			PixelRect.within(
				bounds,
				floor((finders.minOf { it.x } - margin) / scale).toInt().coerceAtLeast(0),
				floor((finders.minOf { it.y } - margin) / scale).toInt().coerceAtLeast(0),
				ceil((finders.maxOf { it.x } + margin) / scale).toInt().coerceAtMost(bounds.width),
				ceil((finders.maxOf { it.y } + margin) / scale).toInt().coerceAtMost(bounds.height),
			)
		}
	}

	/** True when this cover holds at least half of [other]: the same code found by two passes. */
	private fun PixelRect.overlapsMostOf(other: PixelRect): Boolean {
		val w = max(0, min(right, other.right) - max(left, other.left))
		val h = max(0, min(bottom, other.bottom) - max(top, other.top))
		return w.toLong() * h * 2 >= (other.right - other.left).toLong() * (other.bottom - other.top)
	}

	public companion object {
		public val REF: DetectorRef = DetectorRef("qr.zxing", "3.5.4-passes7")
		private const val MARGIN_MODULES = 4f
	}
}
