package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.aztec.AztecReader
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.datamatrix.DataMatrixReader
import com.google.zxing.pdf417.PDF417Reader
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Finds the 2D codes on boarding passes, tickets, and parcel labels: Aztec, PDF417, and Data Matrix. QR codes are
 * [QrDetector]'s job. A code counts only if it decodes, and the decoded payload is dropped at once.
 *
 * ZXing's Aztec and Data Matrix detectors look from the middle of the image, so they miss a code anywhere else on a
 * screenshot. Aztec codes are therefore located first by their bullseye: through its center, a row and a column read
 * nine black and white runs of equal length. The reader then gets a crop centered there. Data Matrix is searched in
 * overlapping square windows. PDF417 is read from the whole image, because its reader scans for start patterns.
 *
 * The cover is the box around ZXing's corner or pattern points, grown by 15% of its longer side on every edge.
 */
public class BarcodeDetector : Detector {
	override val ref: DetectorRef = REF
	override val categories: Set<SensitiveCategory> = setOf(SensitiveCategory.BARCODE)

	override fun detect(source: Bitmap): List<DetectionFinding> {
		val bounds = ImageSize(source.width, source.height)
		val pixels = IntArray(source.width * source.height).also { source.getPixels(it, 0, source.width, 0, 0, source.width, source.height) }
		val luminance = RGBLuminanceSource(source.width, source.height, pixels)
		val covers = mutableListOf<PixelRect>()
		fun add(result: Result?, left: Int, top: Int) {
			val rect = result?.let { cover(it, left, top, bounds) } ?: return
			if (covers.none { it.holdsMostOf(rect) }) covers += rect
		}
		for (pass in listOf(luminance, luminance.invert())) {
			val matrix = HybridBinarizer(pass).blackMatrix
			for ((cx, cy, module) in bullseyes(matrix)) {
				if (Thread.currentThread().isInterrupted) throw InterruptedException()
				// The crop stays centered on the bullseye, because the Aztec detector starts from the crop's middle.
				val half = minOf((module * AZTEC_HALF_MODULES).roundToInt(), cx, cy, pass.width - cx, pass.height - cy)
				if (half < module * AZTEC_MIN_HALF_MODULES) continue
				add(read(AztecReader(), pass.crop(cx - half, cy - half, 2 * half, 2 * half)), cx - half, cy - half)
			}
			add(read(PDF417Reader(), pass), 0, 0)
			for ((left, top, side) in windows(pass.width, pass.height)) {
				if (Thread.currentThread().isInterrupted) throw InterruptedException()
				add(read(DataMatrixReader(), pass.crop(left, top, side, side)), left, top)
			}
		}
		return covers.map { DetectionFinding(FindingId.random(), SensitiveCategory.BARCODE, it, DetectionConfidence.HIGH, ref) }
	}

	private fun read(reader: com.google.zxing.Reader, luminance: LuminanceSource): Result? = try {
		reader.decode(BinaryBitmap(HybridBinarizer(luminance)), HINTS)
	} catch (_: ReaderException) {
		null
	}

	private fun cover(result: Result, left: Int, top: Int, bounds: ImageSize): PixelRect? {
		val points = result.resultPoints.orEmpty().filterNotNull()
		if (points.size < 2) return null
		val minX = points.minOf { it.x } + left
		val minY = points.minOf { it.y } + top
		val maxX = points.maxOf { it.x } + left
		val maxY = points.maxOf { it.y } + top
		val pad = max(maxX - minX, maxY - minY) * PAD_FRACTION
		return PixelRect.within(
			bounds,
			floor(minX - pad).toInt().coerceAtLeast(0),
			floor(minY - pad).toInt().coerceAtLeast(0),
			ceil(maxX + pad).toInt().coerceAtMost(bounds.width),
			ceil(maxY + pad).toInt().coerceAtMost(bounds.height),
		)
	}

	/** Square windows (left, top, side) of the full and half width, overlapping by two thirds. */
	private fun windows(width: Int, height: Int): List<Triple<Int, Int, Int>> {
		val result = mutableListOf<Triple<Int, Int, Int>>()
		for (side in listOf(min(width, height), min(width, height) / 2)) {
			if (side < MIN_WINDOW) continue
			result += BarcodeGeometry.windowStarts(height, side).flatMap { top -> BarcodeGeometry.windowStarts(width, side).map { left -> Triple(left, top, side) } }
		}
		return result
	}

	/** Centers and module sizes of Aztec bullseyes, checked across a row and down a column. */
	private fun bullseyes(matrix: BitMatrix): List<Triple<Int, Int, Float>> {
		val found = mutableListOf<Triple<Int, Int, Float>>()
		val row = BooleanArray(matrix.width)
		for (y in 0 until matrix.height step 2) {
			for (x in 0 until matrix.width) row[x] = matrix[x, y]
			for ((cx, module) in BarcodeGeometry.bullseyesInLine(row)) {
				val column = BooleanArray(matrix.height) { matrix[cx, it] }
				val cy = BarcodeGeometry.bullseyesInLine(column).firstOrNull { (center, m) -> abs(center - y) <= module && abs(m - module) <= module / 2 }?.first ?: continue
				if (found.none { abs(it.first - cx) < 4 * module && abs(it.second - cy) < 4 * module }) found += Triple(cx, cy, module)
			}
		}
		return found
	}

	private fun PixelRect.holdsMostOf(other: PixelRect): Boolean {
		val w = max(0, min(right, other.right) - max(left, other.left))
		val h = max(0, min(bottom, other.bottom) - max(top, other.top))
		return w.toLong() * h * 2 >= (other.right - other.left).toLong() * (other.bottom - other.top)
	}

	public companion object {
		public val REF: DetectorRef = DetectorRef("barcode.zxing", "3.5.4-bullseye")
		private const val PAD_FRACTION = 0.15f
		private const val MIN_WINDOW = 120

		// A crop of 2 x 80 modules holds the largest Aztec symbols a phone screen can show legibly.
		private const val AZTEC_HALF_MODULES = 80f
		private const val AZTEC_MIN_HALF_MODULES = 8f
		private val HINTS = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.AZTEC, BarcodeFormat.PDF_417, BarcodeFormat.DATA_MATRIX))
	}
}

/** Pure run-length geometry for [BarcodeDetector], testable without bitmaps. */
internal object BarcodeGeometry {
	/**
	 * Centers of Aztec bullseyes along one line of black (true) and white pixels: nine alternating runs that start and
	 * end black, the inner seven of nearly equal length. Returns the middle of the center run and the mean run length.
	 */
	fun bullseyesInLine(line: BooleanArray): List<Pair<Int, Float>> {
		val starts = mutableListOf<Int>()
		val lengths = mutableListOf<Int>()
		val colors = mutableListOf<Boolean>()
		var x = 0
		while (x < line.size) {
			val start = x
			while (x < line.size && line[x] == line[start]) x++
			starts += start
			lengths += x - start
			colors += line[start]
		}
		val result = mutableListOf<Pair<Int, Float>>()
		for (i in 0..lengths.size - 9) {
			if (!colors[i]) continue
			// The outermost ring often merges with a black data module next to it, so only the inner seven runs must
			// match. The outer two only have to be at least half a module.
			val inner = lengths.subList(i + 1, i + 8)
			val mean = inner.sum() / 7f
			if (mean < 1.5f || inner.any { abs(it - mean) > mean * 0.5f }) continue
			if (lengths[i] < mean * 0.5f || lengths[i + 8] < mean * 0.5f) continue
			result += (starts[i + 4] + lengths[i + 4] / 2) to mean
		}
		return result
	}

	/** Window starts that cover [length] with windows of [side], overlapping by two thirds, the last at the edge. */
	fun windowStarts(length: Int, side: Int): List<Int> {
		if (length <= side) return listOf(0)
		val step = max(1, side / 3)
		return (generateSequence(0) { it + step }.takeWhile { it + side < length } + (length - side)).toList()
	}
}
