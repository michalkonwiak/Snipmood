package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertTrue
import kotlinx.coroutines.test.runTest
import io.kotest.property.checkAll
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.boolean
import io.kotest.property.Arb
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
		assertEquals(ImageSize(1080, 2508), plan.outputSize)
		assertEquals(document.redactions.map { Redaction(it.rect, (it.method as RedactionMethod.SolidFill).color) }, plan.redactions)
	}

	@Test
	fun `preview plan scales redactions outward into the preview raster`() {
		val preview = ImageSize(540, 1200)
		val plan = planRender(document, RenderTarget.Preview(preview))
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
		assertEquals(ImageSize(1200, 800 + 120), export.outputSize)
		assertEquals(ImageSize(1200, 800), planRender(rotated, RenderTarget.Preview(size)).outputSize)
		val preview = planRender(rotated, RenderTarget.Preview(ImageSize(540, 1200)))
		assertEquals(PixelRect.within(ImageSize(540, 1200), 50, 100, 450, 700), preview.crop)
		assertEquals(ImageSize(600, 400), preview.outputSize)
	}

	@Test
	fun `the label sits under the content, outside it, for every size, crop, and turn`() = runTest {
		checkAll(5_000, Arb.int(16..5000), Arb.int(16..5000), Arb.enum<QuarterTurn>(), Arb.boolean()) { w, h, turn, cropped ->
			val source = ImageSize(w, h)
			val crop = if (cropped) PixelRect.within(source, 0, 0, maxOf(16, w / 2), maxOf(16, h / 2)) else null
			val strip = planRender(document.copy(sourceSize = source, redactions = emptyList(), crop = crop, rotation = turn), RenderTarget.Export).strip!!
			val content = contentSize(source, crop, turn)
			assertEquals(content, ImageSize(strip.content.width, strip.content.height))
			assertEquals(maxOf(content.width, MIN_EXPORT_WIDTH), strip.canvas.width)
			assertEquals(strip.content.bottom, strip.area.top)
			assertEquals(strip.canvas.height, strip.area.bottom)
			assertTrue(strip.area.height > strip.textSize * LABEL_MAX_LINES)
		}
	}

	@Test
	fun `the label says that parts are hidden only when they are`() {
		val plain = document.copy(redactions = emptyList())
		assertEquals(ExportLabel.COPY, exportLabel(plain))
		assertEquals(ExportLabel.COPY, exportLabel(plain.copy(rotation = QuarterTurn.R180, crop = PixelRect.within(size, 0, 0, 1080, 2400))))
		assertEquals(ExportLabel.COPY_WITH_HIDDEN_PARTS, exportLabel(document))
		assertEquals(ExportLabel.COPY_WITH_HIDDEN_PARTS, exportLabel(plain.copy(crop = PixelRect.within(size, 0, 0, 1080, 2399))))
	}
}
