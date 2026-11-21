package io.github.michalkonwiak.snipmood.core

import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PixelRectTest {
	private val size = ImageSize(100, 50)

	@Test
	fun `keeps a rect that is already inside`() {
		val rect = PixelRect.within(size, 10, 5, 20, 15)!!
		assertEquals(listOf(10, 5, 20, 15), listOf(rect.left, rect.top, rect.right, rect.bottom))
	}

	@Test
	fun `clamps a rect that crosses the image edge`() {
		assertEquals(PixelRect.within(size, 90, 40, 100, 50), PixelRect.within(size, 90, 40, 130, 70))
	}

	@Test
	fun `normalizes a rect drawn from bottom right to top left`() {
		assertEquals(PixelRect.within(size, 10, 5, 20, 15), PixelRect.within(size, 20, 15, 10, 5))
	}

	@Test
	fun `rejects empty and fully outside rects`() {
		assertNull(PixelRect.within(size, 10, 5, 10, 15))
		assertNull(PixelRect.within(size, 120, 5, 140, 15))
		assertNull(PixelRect.within(size, -20, -10, 0, 0))
	}

	@Test
	fun `every created rect is non-empty and inside the image`() = runTest {
		val coordinate = Arb.int(-500..500)
		checkAll(10_000, Arb.int(1..400), Arb.int(1..400), coordinate, coordinate, coordinate, coordinate) { w, h, l, t, r, b ->
			val rect = PixelRect.within(ImageSize(w, h), l, t, r, b) ?: return@checkAll
			assertTrue(rect.left in 0 until rect.right && rect.right <= w)
			assertTrue(rect.top in 0 until rect.bottom && rect.bottom <= h)
		}
	}
}
