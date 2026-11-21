package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.Background
import io.github.michalkonwiak.snipmood.core.ContentMapping
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.Style
import io.github.michalkonwiak.snipmood.core.ViewPoint
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.core.previewSize
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderConsistencyTest {
	private val seed = TestSeed.value

	private fun screenshot(random: Random, size: ImageSize): Bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).apply {
		val blockColors = IntArray(16) { 0xFF000000.toInt() or random.nextInt(0x1000000) }
		for (y in 0 until size.height) for (x in 0 until size.width) setPixel(x, y, blockColors[(y / 24 * 3 + x / 24) % 16])
	}

	private fun document(random: Random, size: ImageSize): EditDocument {
		val regions = (0 until random.nextInt(1, 4)).mapNotNull { n ->
			val w = random.nextInt(20, size.width / 2)
			val h = random.nextInt(20, size.height / 2)
			val left = random.nextInt(size.width - w)
			val top = random.nextInt(size.height - h)
			PixelRect.within(size, left, top, left + w, top + h)?.let { RedactionRegion(RegionId("r$n"), it, RedactionMethod.SolidFill(OpaqueColor(0xFFFE00FE.toInt()))) }
		}
		val crop = if (random.nextBoolean()) null else PixelRect.within(size, random.nextInt(size.width / 4), random.nextInt(size.height / 4), size.width, size.height)
		return EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, 1)).copy(
			redactions = regions,
			crop = crop,
			rotation = QuarterTurn.entries[random.nextInt(4)],
			preset = PresetId.entries[random.nextInt(3)],
			style = Style(Background.Solid(OpaqueColor(0xFF202830.toInt())), random.nextInt(0, 150) / 1000f, 0f, shadow = false, caption = null),
		)
	}

	@Test
	fun previewMatchesTheDownscaledExportAndKeepsEveryCoverSolid() {
		val random = Random(seed + 11)
		repeat(25) { case ->
			val size = ImageSize(random.nextInt(200, 600), random.nextInt(200, 600))
			val doc = document(random, size)
			val source = screenshot(random, size)
			val export = RenderExecutor.execute(planRender(doc, RenderTarget.Export), source)
			val previewRaster = previewSize(size, random.nextInt(150, 600))
			val base = Bitmap.createScaledBitmap(source, previewRaster.width, previewRaster.height, true)
			val plan = planRender(doc, RenderTarget.Preview(previewRaster))
			val preview = RenderExecutor.execute(plan, base)
			val message = "seed $seed case $case"
			val composition = plan.composition!!
			assertEquals(message, composition.canvas, ImageSize(preview.width, preview.height))
			val shrunk = Bitmap.createScaledBitmap(export, preview.width, preview.height, true)
			var total = 0L
			for (y in 0 until preview.height) for (x in 0 until preview.width) {
				val a = preview.getPixel(x, y)
				val b = shrunk.getPixel(x, y)
				total += abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
			}
			val mean = total.toDouble() / (preview.width * preview.height * 3)
			assertTrue("$message mean difference $mean", mean < 12.0)
			val mapping = ContentMapping(plan.crop, plan.rotation, composition.placement)
			for (redaction in plan.redactions) {
				val r = redaction.rect
				for (y in 0 until preview.height) for (x in 0 until preview.width) {
					val pre = mapping.toSource(ViewPoint(x + 0.5f, y + 0.5f))
					val deepInside = pre.x >= r.left + 1.5f && pre.x < r.right - 1.5f && pre.y >= r.top + 1.5f && pre.y < r.bottom - 1.5f
					val inCrop = pre.x >= plan.crop.left + 1.5f && pre.x < plan.crop.right - 1.5f && pre.y >= plan.crop.top + 1.5f && pre.y < plan.crop.bottom - 1.5f
					if (deepInside && inCrop) assertEquals("$message preview ($x, $y)", redaction.color.argb, preview.getPixel(x, y))
				}
			}
		}
	}

	@Test
	fun templateRendersAreByteIdenticalWhenRepeated() {
		val random = Random(seed + 12)
		repeat(10) { case ->
			val size = ImageSize(random.nextInt(100, 400), random.nextInt(100, 400))
			val doc = document(random, size)
			val source = screenshot(random, size)
			fun png() = java.io.ByteArrayOutputStream().also { PngEncoder.encode(RenderExecutor.execute(planRender(doc, RenderTarget.Export), source), it) }.toByteArray()
			assertTrue("seed $seed case $case", png().contentEquals(png()))
		}
	}
}
