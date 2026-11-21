package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RenderPlanTest {
	private val size = ImageSize(1080, 2400)
	private val red = OpaqueColor(0xFFFF0000.toInt())
	private val document = EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, byteLength = 1)).copy(
		redactions = listOf(
			RedactionRegion(RegionId("a"), PixelRect.within(size, 11, 21, 101, 51)!!, RedactionMethod.SolidFill(OpaqueColor.Black)),
			RedactionRegion(RegionId("b"), PixelRect.within(size, 500, 600, 700, 900)!!, RedactionMethod.SolidFill(red)),
		),
	)

	@Test
	fun `export plan keeps the source size and the exact redaction rects in order`() {
		val plan = planRender(document, RenderTarget.Export)
		assertEquals(size, plan.inputSize)
		assertEquals(ImageSize(1080, 1920), plan.outputSize)
		assertEquals(document.redactions.map { Redaction(it.rect, (it.method as RedactionMethod.SolidFill).color) }, plan.redactions)
	}

	@Test
	fun `preview plan scales redactions outward into the preview raster`() {
		val preview = ImageSize(540, 1200)
		val plan = planRender(document, RenderTarget.Preview(preview, template = false))
		assertEquals(preview, plan.inputSize)
		assertEquals(preview, plan.outputSize)
		assertEquals(PixelRect.within(preview, 5, 10, 51, 26), plan.redactions[0].rect)
		assertEquals(PixelRect.within(preview, 250, 300, 350, 450), plan.redactions[1].rect)
	}

	@Test
	fun `crop and rotation set the output size and the crop scales with the preview`() {
		val crop = PixelRect.within(size, 100, 200, 900, 1400)!!
		val rotated = document.copy(crop = crop, rotation = QuarterTurn.R90)
		val export = planRender(rotated, RenderTarget.Export)
		assertEquals(crop, export.crop)
		assertEquals(ImageSize(1080, 1920), export.outputSize)
		assertEquals(ImageSize(1200, 800), planRender(rotated, RenderTarget.Preview(size, template = false)).outputSize)
		val preview = planRender(rotated, RenderTarget.Preview(ImageSize(540, 1200), template = false))
		assertEquals(PixelRect.within(ImageSize(540, 1200), 50, 100, 450, 700), preview.crop)
		assertEquals(ImageSize(600, 400), preview.outputSize)
	}

	@Test
	fun `preview template scales the canvas to the preview resolution`() {
		val preview = planRender(document, RenderTarget.Preview(ImageSize(540, 1200)))
		val composition = preview.composition!!
		assertEquals(ImageSize(1080, 1920), planRender(document, RenderTarget.Export).composition!!.canvas)
		assertEquals(ImageSize(675, 1200), composition.canvas)
		assertEquals(ImageSize(675, 1200), preview.outputSize)
	}
}
