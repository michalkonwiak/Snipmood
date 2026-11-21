package io.github.michalkonwiak.snipmood.core

import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ImageSizePropertyTest {
	@Test
	fun `pixel count equals width times height for every positive size`() = runTest {
		checkAll(10_000, Arb.int(1..100_000), Arb.int(1..100_000)) { width, height ->
			assertEquals(width.toLong() * height.toLong(), ImageSize(width, height).pixelCount)
		}
	}
}
