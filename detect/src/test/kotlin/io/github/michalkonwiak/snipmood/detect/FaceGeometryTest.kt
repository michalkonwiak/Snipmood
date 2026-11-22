package io.github.michalkonwiak.snipmood.detect

import io.github.michalkonwiak.snipmood.core.ImageSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceGeometryTest {
	private fun box(l: Float, t: Float, r: Float, b: Float, score: Float = 0.9f) = FaceGeometry.Box(l, t, r, b, score)

	@Test
	fun tilesCoverTheWholeHeightWithOverlapAndEndAtTheEdge() {
		assertEquals(listOf(0), FaceGeometry.tileStarts(500, 640))
		for (length in listOf(641, 1000, 1422, 3000)) {
			val starts = FaceGeometry.tileStarts(length, 640)
			assertEquals(0, starts.first())
			assertEquals(length - 640, starts.last())
			assertTrue(starts.zipWithNext().all { (a, b) -> b > a && b - a <= 480 })
		}
	}

	@Test
	fun coverIsASquareOneAndAHalfTimesTheFaceCenteredAndClipped() {
		val rect = FaceGeometry.cover(box(100f, 200f, 200f, 320f), ImageSize(1080, 2400))!!
		assertTrue(rect.right - rect.left in 191..193)
		assertTrue(kotlin.math.abs((rect.right - rect.left) - (rect.bottom - rect.top)) <= 1)
		assertTrue(rect.left <= 100 && rect.right >= 200 && rect.top <= 200 && rect.bottom >= 320)
		val clipped = FaceGeometry.cover(box(0f, 0f, 50f, 50f), ImageSize(1080, 2400))!!
		assertEquals(0, clipped.left)
		assertEquals(0, clipped.top)
	}

	@Test
	fun overlappingDetectionsFromNeighbouringTilesCollapseToTheBestOne() {
		val kept = FaceGeometry.suppress(listOf(box(0f, 0f, 100f, 100f, 0.7f), box(5f, 5f, 105f, 105f, 0.9f), box(400f, 400f, 500f, 500f, 0.8f)), 0.3f)
		assertEquals(listOf(0.9f, 0.8f), kept.map { it.score })
	}
}
