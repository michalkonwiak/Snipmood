package io.github.michalkonwiak.snipmood.core

import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map
import io.kotest.property.checkAll
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GeometryTest {
	private val fraction = Arb.int(1..10_000).map { it / 10_000f }

	private fun rectIn(size: ImageSize, a: Int, b: Int, c: Int, d: Int): PixelRect? =
		PixelRect.within(size, a % (size.width + 1), b % (size.height + 1), c % (size.width + 1), d % (size.height + 1))

	@Test
	fun `T-GEO-OUTWARD scaled rect covers every target pixel whose center lies in the source rect`() = runTest {
		val n = Arb.int(0..100_000)
		checkAll(10_000, Arb.int(1..120), Arb.int(1..120), fraction, fraction, n, n, n, n) { w, h, fx, fy, a, b, c, d ->
			val size = ImageSize(w, h)
			val rect = rectIn(size, a, b, c, d) ?: return@checkAll
			val target = ImageSize(ceil(w * fx.toDouble()).toInt().coerceIn(1, w), ceil(h * fy.toDouble()).toInt().coerceIn(1, h))
			val scaled = rect.scaledOutward(size, target)
			val sx = target.width.toDouble() / w
			val sy = target.height.toDouble() / h
			for (y in 0 until target.height) for (x in 0 until target.width) {
				val cx = (x + 0.5) / sx
				val cy = (y + 0.5) / sy
				if (cx >= rect.left && cx < rect.right && cy >= rect.top && cy < rect.bottom) {
					assertTrue(x >= scaled.left && x < scaled.right && y >= scaled.top && y < scaled.bottom, "pixel ($x, $y) of $rect to $target -> $scaled")
				}
			}
			assertTrue(scaled.left >= rect.left * sx - 1 && scaled.right <= rect.right * sx + 1)
		}
	}

	@Test
	fun `same size keeps the rect unchanged`() {
		val size = ImageSize(1080, 2400)
		val rect = PixelRect.within(size, 13, 27, 501, 999)!!
		assertEquals(rect, rect.scaledOutward(size, size))
	}

	@Test
	fun `preview size keeps the aspect ratio and never grows`() {
		assertEquals(ImageSize(1080, 2400), previewSize(ImageSize(1080, 2400), 4000))
		assertEquals(ImageSize(900, 2000), previewSize(ImageSize(1080, 2400), 2000))
		assertEquals(ImageSize(1, 300), previewSize(ImageSize(2, 3000), 300))
	}

	@Test
	fun `T-GEO-ROTATE maps a cropped rect for every quarter turn`() {
		val size = ImageSize(1000, 2000)
		val crop = PixelRect.within(size, 100, 200, 500, 1000)!!
		val region = PixelRect.within(size, 110, 230, 150, 300)!!
		val placement = FloatRect(0f, 0f, 400f, 800f)
		val expected = mapOf(
			QuarterTurn.R0 to FloatRect(10f, 30f, 50f, 100f),
			QuarterTurn.R90 to FloatRect(700f, 10f, 770f, 50f),
			QuarterTurn.R180 to FloatRect(350f, 700f, 390f, 770f),
			QuarterTurn.R270 to FloatRect(30f, 350f, 100f, 390f),
		)
		for ((turn, rect) in expected) {
			val rotatedPlacement = if (turn == QuarterTurn.R90 || turn == QuarterTurn.R270) FloatRect(0f, 0f, 800f, 400f) else placement
			assertEquals(rect, ContentMapping(crop, turn, rotatedPlacement).toOutput(region), turn.name)
		}
	}

	@Test
	fun `forward and inverse mappings agree`() = runTest {
		checkAll(10_000, Arb.int(16..3000), Arb.int(16..3000), Arb.enum<QuarterTurn>(), fraction, fraction) { w, h, turn, fx, fy ->
			val size = ImageSize(w, h)
			val crop = PixelRect.within(size, w / 4, h / 4, w, h)!!
			val mapping = ContentMapping(crop, turn, FloatRect(37f, 11f, 1037f, 911f))
			val point = ViewPoint(crop.left + fx * crop.width, crop.top + fy * crop.height)
			val back = mapping.toSource(mapping.toOutput(point))
			assertTrue(abs(back.x - point.x) < 0.01f * maxOf(1f, w / 1000f) && abs(back.y - point.y) < 0.01f * maxOf(1f, h / 1000f), "$point -> $back")
		}
	}

	@Test
	fun `T-GEO-PROP-BOUNDS every region drawn by a gesture lies inside the image`() = runTest {
		val coordinate = Arb.int(-2000..4000).map { it.toFloat() }
		checkAll(10_000, Arb.int(1..6000), Arb.int(1..6000), Arb.int(1_000..8_000), coordinate, coordinate, coordinate, coordinate) { w, h, zoom, x1, y1, x2, y2 ->
			val size = ImageSize(w, h)
			val view = ViewTransform.fit(size, ViewportSize(1080f, 1900f)).zoomedBy(zoom / 1000f, ViewPoint(540f, 950f))
			val rect = EditorProjection.of(view, size, null, QuarterTurn.R0).toSourceRect(ViewPoint(x1, y1), ViewPoint(x2, y2)) ?: return@checkAll
			assertTrue(rect.left >= 0 && rect.top >= 0 && rect.right <= w && rect.bottom <= h && rect.width > 0 && rect.height > 0)
		}
	}

	@Test
	fun `T-GEO-PROP-COVER output pixels whose pre-image is in a region are inside its mapped rect`() = runTest {
		val n = Arb.int(0..100_000)
		checkAll(10_000, Arb.int(16..90), Arb.int(16..90), Arb.enum<QuarterTurn>(), Arb.int(20..90), n, n, n, n) { w, h, turn, out, a, b, c, d ->
			val size = ImageSize(w, h)
			val region = rectIn(size, a, b, c, d) ?: return@checkAll
			val crop = PixelRect.within(size, (a + b) % (w / 2), (c + d) % (h / 2), w, h)!!
			val output = ImageSize(out, out + 7)
			val placement = FloatRect(3f, 5f, output.width - 2f, output.height - 4f)
			val mapping = ContentMapping(crop, turn, placement)
			val mapped = mapping.toOutput(region).outwardPixels(output) ?: return@checkAll
			for (y in 0 until output.height) for (x in 0 until output.width) {
				val pre = mapping.toSource(ViewPoint(x + 0.5f, y + 0.5f))
				val inCrop = pre.x >= crop.left && pre.x < crop.right && pre.y >= crop.top && pre.y < crop.bottom
				val inRegion = pre.x >= region.left && pre.x < region.right && pre.y >= region.top && pre.y < region.bottom
				val inPlacement = x + 0.5f >= placement.left && x + 0.5f < placement.right && y + 0.5f >= placement.top && y + 0.5f < placement.bottom
				if (inCrop && inRegion && inPlacement) {
					assertTrue(x >= mapped.left && x < mapped.right && y >= mapped.top && y < mapped.bottom, "($x, $y) $turn $region -> $mapped")
				}
			}
		}
	}
}
