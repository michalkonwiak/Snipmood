package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ImageSizeTest {
	@Test
	fun `pixel count does not overflow for large sizes`() {
		assertEquals(2_500_000_000L, ImageSize(50_000, 50_000).pixelCount)
	}

	@Test
	fun `rejects empty sizes`() {
		assertThrows<IllegalArgumentException> { ImageSize(0, 10) }
	}
}
