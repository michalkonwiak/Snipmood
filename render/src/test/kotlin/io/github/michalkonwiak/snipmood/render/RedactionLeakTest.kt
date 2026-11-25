package io.github.michalkonwiak.snipmood.render

import io.github.michalkonwiak.snipmood.core.ExportLabel
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.ViewPoint
import io.github.michalkonwiak.snipmood.core.contentMapping
import io.github.michalkonwiak.snipmood.core.contentSize
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.core.scaledOutward
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RedactionLeakTest {
	private val seed = TestSeed.value
	private val fills = listOf(0xFFFE00FE.toInt(), 0xFFFD10FD.toInt(), 0xFFFC20FC.toInt()).map(::OpaqueColor)

	private fun coordinateImage(size: ImageSize): Bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).apply {
		val pixels = IntArray(size.width * size.height) { i -> 0xFF000000.toInt() or ((i / size.width) * 4096 + i % size.width) }
		setPixels(pixels, 0, size.width, 0, 0, size.width, size.height)
	}

	private fun randomDocument(random: Random, size: ImageSize): EditDocument {
		val base = EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, byteLength = 1))
		val regions = (0 until random.nextInt(1, 6)).mapNotNull { n ->
			val rect = PixelRect.within(size, random.nextInt(size.width), random.nextInt(size.height), random.nextInt(size.width + 1), random.nextInt(size.height + 1))
			rect?.let { RedactionRegion(RegionId("r$n"), it, RedactionMethod.SolidFill(fills[n % fills.size])) }
		}
		return base.copy(redactions = regions)
	}

	private fun roundTrip(bitmap: Bitmap): Bitmap {
		val png = ByteArrayOutputStream().also { PngEncoder.encode(bitmap, it) }.toByteArray()
		return BitmapFactory.decodeByteArray(png, 0, png.size)
	}

	private fun pixels(bitmap: Bitmap): IntArray =
		IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }

	@Test
	fun exportReplacesEveryRedactedPixelAndKeepsEveryOtherPixel() {
		val random = Random(seed + 1)
		repeat(60) { case ->
			val size = ImageSize(random.nextInt(1, 300), random.nextInt(1, 300))
			val document = randomDocument(random, size)
			val source = coordinateImage(size)
			val original = pixels(source)
			val output = pixels(roundTrip(RenderExecutor.execute(planRender(document, RenderTarget.Export).copy(strip = null), source)))
			val secret = HashSet<Int>()
			for (y in 0 until size.height) for (x in 0 until size.width) {
				val i = y * size.width + x
				val top = document.redactions.lastOrNull { x >= it.rect.left && x < it.rect.right && y >= it.rect.top && y < it.rect.bottom }
				if (top == null) {
					assertEquals("seed $seed case $case pixel ($x, $y) changed", original[i], output[i])
				} else {
					assertEquals("seed $seed case $case pixel ($x, $y) leaked", (top.method as RedactionMethod.SolidFill).color.argb, output[i])
					secret += original[i]
				}
			}
			assertFalse("seed $seed case $case: a secret pixel value appears in the output", output.any { it in secret })
			assertArrayEquals("seed $seed case $case: input bitmap was modified", original, pixels(source))
		}
	}

	@Test
	fun previewReplacesEveryPixelOfTheOutwardScaledRedaction() {
		val random = Random(seed + 2)
		repeat(60) { case ->
			val size = ImageSize(random.nextInt(2, 400), random.nextInt(2, 400))
			val preview = ImageSize(random.nextInt(1, size.width + 1), random.nextInt(1, size.height + 1))
			val document = randomDocument(random, size)
			val base = Bitmap.createScaledBitmap(coordinateImage(size), preview.width, preview.height, true)
			val output = pixels(RenderExecutor.execute(planRender(document, RenderTarget.Preview(preview)), base))
			for (region in document.redactions) {
				val rect = region.rect.scaledOutward(size, preview)
				for (y in rect.top until rect.bottom) for (x in rect.left until rect.right) {
					val top = document.redactions.last { r ->
						r.rect.scaledOutward(size, preview).let { x >= it.left && x < it.right && y >= it.top && y < it.bottom }
					}
					assertEquals("seed $seed case $case preview pixel ($x, $y)", (top.method as RedactionMethod.SolidFill).color.argb, output[y * preview.width + x])
				}
			}
		}
	}

	@Test
	fun cropAndRotationMapEveryOutputPixelToItsSourcePixelOrItsCover() {
		val random = Random(seed + 3)
		repeat(80) { case ->
			val size = ImageSize(random.nextInt(16, 260), random.nextInt(16, 260))
			val crop = PixelRect.within(size, random.nextInt(size.width - 15), random.nextInt(size.height - 15), size.width, size.height)
				?.let { PixelRect.within(size, it.left, it.top, (it.left + 16 + random.nextInt(size.width - it.left - 15)), (it.top + 16 + random.nextInt(size.height - it.top - 15))) }
			val rotation = QuarterTurn.entries[random.nextInt(4)]
			val document = randomDocument(random, size).copy(crop = crop, rotation = rotation)
			val source = coordinateImage(size)
			val output = roundTrip(RenderExecutor.execute(planRender(document, RenderTarget.Export).copy(strip = null), source))
			assertEquals("seed $seed case $case size", contentSize(size, crop, rotation), ImageSize(output.width, output.height))
			val mapping = contentMapping(size, crop, rotation)
			val pixels = pixels(output)
			for (y in 0 until output.height) for (x in 0 until output.width) {
				val pre = mapping.toSource(ViewPoint(x + 0.5f, y + 0.5f))
				val sx = pre.x.toInt()
				val sy = pre.y.toInt()
				val top = document.redactions.lastOrNull { sx >= it.rect.left && sx < it.rect.right && sy >= it.rect.top && sy < it.rect.bottom }
				val expected = top?.let { (it.method as RedactionMethod.SolidFill).color.argb } ?: (0xFF000000.toInt() or (sy * 4096 + sx))
				assertEquals("seed $seed case $case $rotation crop $crop output ($x, $y) from ($sx, $sy)", expected, pixels[y * output.width + x])
			}
		}
	}

	@Test
	fun coveredPixelsCannotInfluenceAnyExportPixel() {
		val random = Random(seed + 4)
		repeat(40) { case ->
			val size = ImageSize(random.nextInt(16, 220), random.nextInt(16, 220))
			val crop = if (random.nextBoolean()) null else PixelRect.within(size, random.nextInt(size.width / 2), random.nextInt(size.height / 2), size.width, size.height)
			val document = randomDocument(random, size).copy(
				crop = crop,
				rotation = QuarterTurn.entries[random.nextInt(4)],
			)
			val noiseA = Random(seed + case)
			val noiseB = Random(seed + case + 10_000)
			val a = coordinateImage(size).withNoiseInside(document, noiseA)
			val b = coordinateImage(size).withNoiseInside(document, noiseB)
			val plan = planRender(document, RenderTarget.Export)
			val pngA = ByteArrayOutputStream().also { PngEncoder.encode(RenderExecutor.execute(plan, a, TestLabels.english, reuseInput = case % 2 == 0), it) }.toByteArray()
			val pngB = ByteArrayOutputStream().also { PngEncoder.encode(RenderExecutor.execute(plan, b, TestLabels.english, reuseInput = case % 2 == 0), it) }.toByteArray()
			assertArrayEquals("seed $seed case $case: covered pixels changed the export", pngA, pngB)
		}
	}

	private fun Bitmap.withNoiseInside(document: EditDocument, noise: Random): Bitmap = apply {
		for (region in document.redactions) for (y in region.rect.top until region.rect.bottom) for (x in region.rect.left until region.rect.right) {
			setPixel(x, y, 0xFF000000.toInt() or noise.nextInt(0x1000000))
		}
	}

	@Test
	fun theExportIsThePlainContentWithALabelUnderIt() {
		val random = Random(seed + 6)
		repeat(20) { case ->
			val size = ImageSize(random.nextInt(16, 700), random.nextInt(16, 300))
			val document = randomDocument(random, size).copy(rotation = QuarterTurn.entries[case % 4])
			val plan = planRender(document, RenderTarget.Export)
			val strip = plan.strip!!
			val output = RenderExecutor.execute(plan, coordinateImage(size), TestLabels.english)
			val bare = RenderExecutor.execute(plan.copy(strip = null), coordinateImage(size))
			assertEquals(strip.canvas, ImageSize(output.width, output.height))
			val inside = Bitmap.createBitmap(output, strip.content.left, strip.content.top, strip.content.width, strip.content.height)
			assertArrayEquals("seed $seed case $case content", pixels(bare), pixels(inside))
			val below = Bitmap.createBitmap(output, strip.area.left, strip.area.top, strip.area.width, strip.area.height)
			assertTrue("seed $seed case $case label", pixels(below).count { it == 0xFFFFFFFF.toInt() } > 100)
		}
	}

	@Test
	fun bothLabelsFitTheirStripAtEveryWidth() {
		for (width in listOf(16, 400, 540, 720, 1080, 1440, 2400, 5000)) for (label in ExportLabel.entries) for (labels in listOf(TestLabels.english, TestLabels.polish)) {
			val document = EditDocument.empty(SourceImage(SessionId("s"), ImageSize(width, 16), SourceFormat.PNG, 1))
			val plan = planRender(document, RenderTarget.Export).let { it.copy(strip = it.strip!!.copy(label = label)) }
			val output = RenderExecutor.execute(plan, coordinateImage(document.sourceSize), labels)
			val area = plan.strip!!.area
			fun row(y: Int) = (0 until output.width).all { output.getPixel(it, y) == 0xFF1B1B2F.toInt() }
			assertTrue("$label at $width touches the strip's edge", row(area.top) && row(area.bottom - 1))
			assertTrue("$label at $width has no text", !row((area.top + area.bottom) / 2) || !row(area.top + area.height / 3))
		}
	}

	@Test
	fun aTransparentPixelIsWhiteInTheExport() {
		val source = Bitmap.createBitmap(500, 20, Bitmap.Config.ARGB_8888)
		val document = EditDocument.empty(SourceImage(SessionId("s"), ImageSize(500, 20), SourceFormat.PNG, 1))
		val output = RenderExecutor.execute(planRender(document, RenderTarget.Export), source, TestLabels.english)
		assertEquals(0xFFFFFFFF.toInt(), output.getPixel(250, 10))
	}

	@Test
	fun identicalInputsRenderIdenticalPngBytes() {
		val size = ImageSize(240, 180)
		val document = randomDocument(Random(seed + 5), size)
		val source = coordinateImage(size)
		fun png() = ByteArrayOutputStream().also { PngEncoder.encode(RenderExecutor.execute(planRender(document, RenderTarget.Export).copy(strip = null), source), it) }.toByteArray()
		assertArrayEquals(png(), png())
	}
}
