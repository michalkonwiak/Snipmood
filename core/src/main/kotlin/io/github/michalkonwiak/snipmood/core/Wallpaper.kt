package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs

object Wallpaper {
	/** With less than this share of the sides near one color, the screen has a wallpaper. */
	private const val FLAT = 0.5f
	private const val NEAR = 20

	/**
	 * A page shows its color along both sides of the screen, whatever the pictures and bubbles between them. A wallpaper
	 * reaches the sides. Covers rarely do, so they hardly change the answer.
	 */
	fun isPresent(argb: IntArray, width: Int, height: Int): Boolean {
		require(argb.size == width * height) { "pixel count does not match the size" }
		val side = width / 100
		val sides = IntArray((height - height / 5).coerceAtLeast(1) * 2) { i ->
			val y = (height / 10 + i / 2).coerceAtMost(height - 1)
			argb[y * width + if (i % 2 == 0) side else width - 1 - side]
		}
		val page = Pixels.pageColor(sides)
		return sides.count { distance(it, page) <= NEAR } < sides.size * FLAT
	}

	private fun distance(a: Int, b: Int): Int =
		abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
}
