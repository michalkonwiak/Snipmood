package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs

/**
 * Finds the media region of a feed post screenshot from its pixels alone (ADR-0007). The page background is the most
 * common color. A media row is one where nearly every pixel differs from the page; text, icons, and chat bubbles leave
 * much of a row at the page color. The media is the tallest band of media rows, and its sides are the columns that
 * differ from the page inside that band.
 */
object MediaLocator {
	private const val ROW_BUSY = 0.75f
	private const val COLUMN_BUSY = 0.5f
	private const val MIN_HEIGHT_FRACTION = 0.12f
	private const val MAX_GAP_ROWS = 4
	private const val SAME = 36

	/** [argb] holds [width] by [height] pixels, row by row. Returns null when no band is tall enough. */
	fun find(argb: IntArray, width: Int, height: Int): PixelRect? {
		require(argb.size == width * height) { "pixel count does not match the size" }
		val page = pageColor(argb)
		fun differs(pixel: Int) = distance(pixel, page) > SAME
		val busy = BooleanArray(height) { y ->
			var count = 0
			for (x in 0 until width step 2) if (differs(argb[y * width + x])) count++
			count >= (width + 1) / 2 * ROW_BUSY
		}
		var best: IntRange? = null
		var start = -1
		var lastOn = -1
		fun close() {
			if (start >= 0 && (best == null || lastOn - start + 1 > best!!.count())) best = start..lastOn
			start = -1
		}
		for (y in 0 until height) {
			if (busy[y]) {
				if (start < 0) start = y
				lastOn = y
			} else if (start >= 0 && y - lastOn > MAX_GAP_ROWS) {
				close()
			}
		}
		close()
		val band = best?.takeIf { it.count() >= height * MIN_HEIGHT_FRACTION } ?: return null
		val columns = (0 until width).filter { x ->
			var count = 0
			for (y in band step 2) if (differs(argb[y * width + x])) count++
			count >= (band.count() + 1) / 2 * COLUMN_BUSY
		}
		if (columns.isEmpty()) return null
		return PixelRect.within(ImageSize(width, height), columns.first(), band.first, columns.last() + 1, band.last + 1)
	}

	/** The most common color, bucketed by the top four bits of each channel and averaged within the bucket. */
	private fun pageColor(argb: IntArray): Int {
		val counts = HashMap<Int, LongArray>()
		for (i in argb.indices step 7) {
			val p = argb[i]
			val key = (p shr 20 and 0xF shl 8) or (p shr 12 and 0xF shl 4) or (p shr 4 and 0xF)
			val sums = counts.getOrPut(key) { LongArray(4) }
			sums[0]++
			sums[1] += (p shr 16 and 0xFF).toLong()
			sums[2] += (p shr 8 and 0xFF).toLong()
			sums[3] += (p and 0xFF).toLong()
		}
		val s = counts.values.maxBy { it[0] }
		return (0xFF shl 24) or ((s[1] / s[0]).toInt() shl 16) or ((s[2] / s[0]).toInt() shl 8) or (s[3] / s[0]).toInt()
	}

	private fun distance(a: Int, b: Int): Int =
		abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
}
