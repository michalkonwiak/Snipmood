package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NativeGraphicsSpikeTest {
	@Test
	fun decodeFillEncodeRoundTripKeepsExactPixels() {
		val source = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
		for (y in 0 until 48) for (x in 0 until 64) source.setPixel(x, y, Color.rgb(x * 4, y * 5, 77))
		val sourcePng = ByteArrayOutputStream().also { source.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

		var headerWidth = 0
		val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(sourcePng))) { decoder, info, _ ->
			headerWidth = info.size.width
			decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
			decoder.isMutableRequired = true
		}
		assertEquals(64, headerWidth)

		val paint = Paint().apply { color = Color.BLACK; isAntiAlias = false }
		Canvas(decoded).drawRect(10f, 8f, 30f, 20f, paint)
		val outputPng = ByteArrayOutputStream().also { decoded.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
		val output = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(outputPng))) { decoder, _, _ ->
			decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
		}

		for (y in 0 until 48) for (x in 0 until 64) {
			val inside = x in 10 until 30 && y in 8 until 20
			val expected = if (inside) Color.BLACK else Color.rgb(x * 4, y * 5, 77)
			assertEquals("pixel ($x, $y)", expected, output.getPixel(x, y))
		}
	}
}
