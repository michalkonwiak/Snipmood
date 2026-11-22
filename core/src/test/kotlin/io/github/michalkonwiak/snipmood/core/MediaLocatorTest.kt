package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MediaLocatorTest {
	private val w = 540
	private val h = 1200
	private val white = 0xFFFFFFFF.toInt()

	private fun canvas(color: Int = white) = IntArray(w * h) { color }

	private fun IntArray.fill(left: Int, top: Int, right: Int, bottom: Int, color: (Int, Int) -> Int) {
		for (y in top until bottom) for (x in left until right) this[y * w + x] = color(x, y)
	}

	/** Text-like rows: short dark runs separated by page color. */
	private fun IntArray.text(top: Int, width: Int = 400) = fill(20, top, 20 + width, top + 20) { x, _ -> if (x % 14 < 8) 0xFF101010.toInt() else white }

	private val photo = { x: Int, y: Int -> (0xFF shl 24) or ((80 + y % 120) shl 16) or ((40 + x % 160) shl 8) or 150 }

	@Test
	fun theMediaOfAFeedPostIsFoundAndTheTextIsNot() {
		val pixels = canvas()
		pixels.text(40, 200)
		pixels.text(120, 160)
		pixels.fill(0, 180, w, 720, photo)
		pixels.text(760, 200)
		pixels.text(800)
		pixels.text(840)
		for (i in 0 until 5) pixels.fill(40 + i * 100, 1120, 70 + i * 100, 1150) { _, _ -> 0xFF101010.toInt() }
		assertEquals(PixelRect.within(ImageSize(w, h), 0, 180, w, 720), MediaLocator.find(pixels, w, h))
	}

	@Test
	fun aChatWithBubblesHasNoMedia() {
		val pixels = canvas(0xFFF5F5F8.toInt())
		for (i in 0 until 12) {
			val top = 100 + i * 85
			if (i % 2 == 0) pixels.fill(20, top, 300, top + 60) { _, _ -> 0xFFE1E1E8.toInt() } else pixels.fill(260, top, 520, top + 60) { _, _ -> 0xFF466EF0.toInt() }
		}
		assertNull(MediaLocator.find(pixels, w, h))
	}

	@Test
	fun aFramedPhotoKeepsItsSideMargins() {
		val pixels = canvas(0xFF0C0C0E.toInt())
		pixels.fill(30, 300, 510, 800, photo)
		val rect = MediaLocator.find(pixels, w, h)!!
		assertEquals(30, rect.left)
		assertEquals(510, rect.right)
		assertTrue(rect.top in 298..302 && rect.bottom in 798..802)
	}
}
