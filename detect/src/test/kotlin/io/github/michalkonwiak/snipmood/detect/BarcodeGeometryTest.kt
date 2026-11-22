package io.github.michalkonwiak.snipmood.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeGeometryTest {
	/** Builds a line from a pattern of '#' (black) and '.' (white) modules, [module] pixels each. */
	private fun line(pattern: String, module: Int) = BooleanArray(pattern.length * module) { pattern[it / module] == '#' }

	@Test
	fun aBullseyeIsFoundAtItsCenterEvenWhenItsOuterRingTouchesData() {
		// The bullseye spans columns 4 to 12 with its center at column 8, and its last ring merges with the data
		// module at column 13, as in a real compact Aztec row. Columns 2 to 10 alternate too but are not centered.
		val found = BarcodeGeometry.bullseyesInLine(line("..#.#.#.#.#.##..", 6))
		assertTrue(found.any { (center, module) -> center in 6 * 8 until 6 * 9 && module in 5f..7f })
	}

	@Test
	fun textLikeRunsAreNotBullseyes() {
		assertTrue(BarcodeGeometry.bullseyesInLine(line("..###..#....##.#####...#..", 4)).isEmpty())
	}

	@Test
	fun windowsReachTheEdge() {
		assertEquals(listOf(0), BarcodeGeometry.windowStarts(500, 540))
		val starts = BarcodeGeometry.windowStarts(2400, 540)
		assertEquals(2400 - 540, starts.last())
		assertTrue(starts.zipWithNext().all { (a, b) -> b - a <= 180 })
	}
}
