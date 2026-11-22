package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AvatarLocatorTest {
	private val w = 1080
	private val h = 2400
	private val page = 0xFF000000.toInt()

	private fun canvas() = IntArray(w * h) { page }

	private fun IntArray.disk(cx: Int, cy: Int, r: Int, color: (Int, Int) -> Int) {
		for (y in cy - r..cy + r) for (x in cx - r..cx + r) if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) this[y * w + x] = color(x, y)
	}

	private fun IntArray.rect(l: Int, t: Int, r: Int, b: Int, color: Int) {
		for (y in t until b) for (x in l until r) this[y * w + x] = color
	}

	private val photo = { x: Int, y: Int -> (0xFF shl 24) or ((90 + x % 100) shl 16) or ((60 + y % 120) shl 8) or 140 }

	@Test
	fun photoSilhouetteAndReceiptAvatarsAreFound() {
		val px = canvas()
		px.disk(80, 400, 40, photo)
		px.disk(80, 700, 40) { _, _ -> 0xFF8A8A8E.toInt() }
		px.disk(80, 690, 14) { _, _ -> 0xFFDADADE.toInt() }
		px.disk(1000, 1000, 22, photo)
		val found = AvatarLocator.find(px, w, h)
		assertEquals(3, found.size, "$found")
		assertTrue(found.any { it.left in 38..42 && it.top in 358..362 && it.right in 119..123 })
	}

	@Test
	fun hollowLettersBubblesAndInputIconsAreNot() {
		val px = canvas()
		// A round letter: a ring with the page in its middle.
		px.disk(200, 300, 30) { _, _ -> 0xFFFFFFFF.toInt() }
		px.disk(200, 300, 18) { _, _ -> page }
		// A short bubble with text: a filled rounded rectangle.
		px.rect(150, 600, 330, 690, 0xFF333335.toInt())
		// A round icon inside the input field at the bottom.
		px.disk(60, 2330, 36) { _, _ -> 0xFF186BF7.toInt() }
		assertTrue(AvatarLocator.find(px, w, h).isEmpty())
	}
}
