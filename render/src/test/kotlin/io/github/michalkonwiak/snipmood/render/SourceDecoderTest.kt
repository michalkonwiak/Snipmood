package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Color
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.SourceFormat
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SourceDecoderTest {
	@get:Rule
	val folder = TemporaryFolder()

	private fun file(bytes: ByteArray): File = folder.newFile().apply { writeBytes(bytes) }

	@Test
	fun inspectsAndDecodesEachRasterFormatFromItsBytes() {
		val image = Fixtures.quadrants(40, 20)
		val cases = mapOf(
			SourceFormat.PNG to Fixtures.encode(image, Bitmap.CompressFormat.PNG),
			SourceFormat.JPEG to Fixtures.encode(image, Bitmap.CompressFormat.JPEG),
			SourceFormat.WEBP to Fixtures.encode(image, Bitmap.CompressFormat.WEBP_LOSSLESS),
		)
		for ((format, bytes) in cases) {
			val source = file(bytes)
			assertEquals(format.name, SourceInspection.Ready(format, ImageSize(40, 20)), SourceDecoder.inspect(source))
			val decoded = SourceDecoder.decode(source) as DecodeResult.Decoded
			assertEquals(format.name, 40, decoded.bitmap.width)
			assertTrue(format.name, decoded.bitmap.isMutable)
			assertEquals(format.name, Bitmap.Config.ARGB_8888, decoded.bitmap.config)
		}
	}

	@Test
	fun formatComesFromMagicBytesNotFromTheFileName() {
		val png = folder.newFile("screenshot.jpg").apply { writeBytes(Fixtures.encode(Fixtures.quadrants(8, 8), Bitmap.CompressFormat.PNG)) }
		assertEquals(SourceInspection.Ready(SourceFormat.PNG, ImageSize(8, 8)), SourceDecoder.inspect(png))
	}

	@Test
	fun heifBrandsAreRecognized() {
		val heic = ByteArray(4) + "ftypheic".toByteArray() + ByteArray(8)
		assertEquals(SourceFormat.HEIF, SourceDecoder.detectFormat(file(heic)))
		val avif = ByteArray(4) + "ftypavif".toByteArray() + ByteArray(8)
		assertEquals(null, SourceDecoder.detectFormat(file(avif)))
	}

	@Test
	fun everyExifOrientationDecodesIntoSourceSpace() {
		val jpeg = Fixtures.encode(Fixtures.quadrants(40, 20), Bitmap.CompressFormat.JPEG)
		val expectedTopLeft = mapOf(
			1 to Fixtures.TOP_LEFT, 2 to Fixtures.TOP_RIGHT, 3 to Fixtures.BOTTOM_RIGHT, 4 to Fixtures.BOTTOM_LEFT,
			5 to Fixtures.TOP_LEFT, 6 to Fixtures.BOTTOM_LEFT, 7 to Fixtures.BOTTOM_RIGHT, 8 to Fixtures.TOP_RIGHT,
		)
		for ((orientation, color) in expectedTopLeft) {
			val source = file(Fixtures.withExifOrientation(jpeg, orientation))
			val expectedSize = if (orientation >= 5) ImageSize(20, 40) else ImageSize(40, 20)
			assertEquals("orientation $orientation", SourceInspection.Ready(SourceFormat.JPEG, expectedSize), SourceDecoder.inspect(source))
			val bitmap = (SourceDecoder.decode(source) as DecodeResult.Decoded).bitmap
			assertEquals("orientation $orientation size", expectedSize, ImageSize(bitmap.width, bitmap.height))
			assertClose("orientation $orientation corner", color, bitmap.getPixel(1, 1))
		}
	}

	@Test
	fun previewDecodeIsBoundedByMaxSide() {
		val source = file(Fixtures.encode(Fixtures.quadrants(400, 1000), Bitmap.CompressFormat.PNG))
		val preview = (SourceDecoder.decode(source, maxSide = 250) as DecodeResult.Decoded).bitmap
		assertEquals(ImageSize(100, 250), ImageSize(preview.width, preview.height))
		val small = (SourceDecoder.decode(source, maxSide = 5000) as DecodeResult.Decoded).bitmap
		assertEquals(ImageSize(400, 1000), ImageSize(small.width, small.height))
	}

	@Test
	fun headerOverThePixelLimitIsTooLargeBeforeAllocation() {
		for ((width, height) in listOf(50_000 to 50_000, 6_000 to 5_000, 5_000 to 5_001)) {
			val source = file(Fixtures.pngHeaderOnly(width, height))
			assertEquals("${width}x$height", SourceInspection.Rejected(FailureReason.TooLarge), SourceDecoder.inspect(source))
			assertEquals("${width}x$height", DecodeResult.Failed(FailureReason.TooLarge), SourceDecoder.decode(source))
		}
	}

	@Test
	fun headerExactlyAtThePixelLimitIsAccepted() {
		val source = file(Fixtures.pngHeaderOnly(5_000, 5_000))
		assertEquals(SourceInspection.Ready(SourceFormat.PNG, ImageSize(5_000, 5_000)), SourceDecoder.inspect(source))
	}

	@Test
	fun malformedFilesFailWithoutCrashing() {
		val png = Fixtures.encode(Fixtures.quadrants(64, 64), Bitmap.CompressFormat.PNG)
		val corpus = mapOf(
			"empty" to ByteArray(0),
			"text" to "not an image at all, just text".toByteArray(),
			"truncated header" to png.copyOfRange(0, 20),
			"png magic then garbage" to png.copyOfRange(0, 8) + ByteArray(200) { (it * 37).toByte() },
			"gif" to "GIF89a".toByteArray() + ByteArray(32),
			"jpeg magic only" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(40),
		)
		for ((name, bytes) in corpus) {
			val source = file(bytes)
			val inspection = SourceDecoder.inspect(source)
			assertTrue("$name: $inspection", inspection is SourceInspection.Rejected)
			val decode = SourceDecoder.decode(source)
			if (decode is DecodeResult.Decoded) error("$name decoded unexpectedly")
		}
		val truncatedData = file(png.copyOfRange(0, png.size / 2))
		val result = SourceDecoder.decode(truncatedData)
		assertTrue("truncated data: $result", result is DecodeResult.Failed || result is DecodeResult.Decoded)
	}

	private fun assertClose(message: String, expected: Int, actual: Int) {
		val distance = listOf(Color::red, Color::green, Color::blue).sumOf { channel -> kotlin.math.abs(channel(expected) - channel(actual)) }
		assertTrue("$message: expected ${Integer.toHexString(expected)}, was ${Integer.toHexString(actual)}", distance < 60)
	}
}
