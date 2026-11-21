package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RenderPlanTest {
	private val document = EditDocument.empty(SourceImage(SessionId("s"), ImageSize(1080, 2400), SourceFormat.PNG, byteLength = 1))

	@Test
	fun `export of an empty document keeps the source size`() {
		val plan = planRender(document, RenderTarget.Export)
		assertEquals(ImageSize(1080, 2400), plan.outputSize)
		assertEquals(ImageSize(1080, 2400), plan.inputSize)
		assertEquals(PixelRect.within(ImageSize(1080, 2400), 0, 0, 1080, 2400), plan.crop)
	}

	@Test
	fun `preview plan scales the input and output`() {
		val plan = planRender(document, RenderTarget.Preview(0.5f))
		assertEquals(ImageSize(540, 1200), plan.inputSize)
		assertEquals(ImageSize(540, 1200), plan.outputSize)
	}
}
