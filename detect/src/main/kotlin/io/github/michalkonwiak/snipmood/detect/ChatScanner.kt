package io.github.michalkonwiak.snipmood.detect

import android.content.Context
import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.BubbleLocator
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
		val read = lines.mapNotNull { line ->
			val words = line.words
			val box = PixelRect.within(size, words.minOf { it.box.left }, words.minOf { it.box.top }, words.maxOf { it.box.right }, words.maxOf { it.box.bottom })
				?: return@mapNotNull null
			ChatLine(line.text, box, backgroundAround(source, box))
		}
		val pixels = IntArray(size.width * size.height).also { source.getPixels(it, 0, size.width, 0, 0, size.width, size.height) }
		if (!BubbleLocator.hasWallpaper(pixels, size.width, size.height)) return read
		return read.zip(BubbleLocator.grounds(pixels, size.width, size.height, read)) { line, ground -> line.copy(ground = ground) }
	}

	/**
	 * The most common color inside the line's box: the bubble or page behind the text, because letters cover only a
	 * minority of the box. Sampling outside the box does not work, since OCR boxes reach almost to the bubble's edge
	 * and a ring around them lands on the page. Colors are bucketed by their top four bits per channel, and the
	 * bucket's average is returned.
	 */
	private fun backgroundAround(source: Bitmap, box: PixelRect): OpaqueColor {
		val counts = HashMap<Int, IntArray>()
		for (y in box.top until box.bottom step STEP) for (x in box.left until box.right step STEP) {
			val pixel = source.getPixel(x, y)
			val r = pixel shr 16 and 0xFF
			val g = pixel shr 8 and 0xFF
			val b = pixel and 0xFF
			val sums = counts.getOrPut((r shr 4 shl 8) or (g shr 4 shl 4) or (b shr 4)) { IntArray(4) }
			sums[0]++
			sums[1] += r
			sums[2] += g
			sums[3] += b
		}
		val best = counts.values.maxByOrNull { it[0] } ?: return OpaqueColor(0xFFFFFFFF.toInt())
		val n = best[0]
		return OpaqueColor((0xFF shl 24) or (best[1] / n shl 16) or (best[2] / n shl 8) or (best[3] / n))
	}

	private companion object {
		const val STEP = 3
	}
}
