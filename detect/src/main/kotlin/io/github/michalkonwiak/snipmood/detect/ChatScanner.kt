package io.github.michalkonwiak.snipmood.detect

import android.content.Context
import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.ChatLine
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect

/**
 * Reads a chat screenshot's text lines with the color behind each one, for [io.github.michalkonwiak.snipmood.core.ChatReader]
 * (ADR-0007). It uses the same bundled OCR as [TextDetector] and returns text only to the caller, which keeps it in
 * memory for the review.
 */
public class ChatScanner(context: Context) {
	private val assets = context.applicationContext.assets

	/** Blocks for about as long as text detection. Call it off the main thread. */
	public fun scan(source: Bitmap): List<ChatLine> {
		fun asset(name: String): ByteArray = assets.open(name).use { it.readBytes() }
		val dictionary = PaddleTextRecognizer.dictionaryFromYaml(asset("rec-latin.yml").decodeToString())
		val lines = PaddleTextRecognizer.open(asset("det.onnx"), asset("rec-latin.onnx"), dictionary).use { it.recognize(source) }
		val size = ImageSize(source.width, source.height)
		return lines.mapNotNull { line ->
			val words = line.words
			val box = PixelRect.within(size, words.minOf { it.box.left }, words.minOf { it.box.top }, words.maxOf { it.box.right }, words.maxOf { it.box.bottom })
				?: return@mapNotNull null
			ChatLine(line.text, box, backgroundAround(source, box))
		}
	}

	/**
	 * The most common color in a thin ring just outside the line: the bubble or page behind the text. Colors are
	 * bucketed by their top four bits per channel, and the bucket's average is returned.
	 */
	private fun backgroundAround(source: Bitmap, box: PixelRect): OpaqueColor {
		val counts = HashMap<Int, IntArray>()
		fun sample(x: Int, y: Int) {
			if (x !in 0 until source.width || y !in 0 until source.height) return
			val pixel = source.getPixel(x, y)
			val r = pixel shr 16 and 0xFF
			val g = pixel shr 8 and 0xFF
			val b = pixel and 0xFF
			val bucket = (r shr 4 shl 8) or (g shr 4 shl 4) or (b shr 4)
			val sums = counts.getOrPut(bucket) { IntArray(4) }
			sums[0]++
			sums[1] += r
			sums[2] += g
			sums[3] += b
		}
		for (x in box.left until box.right step STEP) {
			sample(x, box.top - RING)
			sample(x, box.bottom + RING - 1)
		}
		for (y in box.top until box.bottom step STEP) {
			sample(box.left - RING, y)
			sample(box.right + RING - 1, y)
		}
		val best = counts.values.maxByOrNull { it[0] } ?: return OpaqueColor(0xFFFFFFFF.toInt())
		val n = best[0]
		return OpaqueColor((0xFF shl 24) or (best[1] / n shl 16) or (best[2] / n shl 8) or (best[3] / n))
	}

	private companion object {
		const val RING = 6
		const val STEP = 3
	}
}
