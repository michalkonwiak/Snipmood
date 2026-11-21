package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

object Fixtures {
	val TOP_LEFT = Color.RED
	val TOP_RIGHT = Color.GREEN
	val BOTTOM_LEFT = Color.BLUE
	val BOTTOM_RIGHT = Color.WHITE

	fun quadrants(width: Int, height: Int): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
		for (y in 0 until height) for (x in 0 until width) {
			val right = x >= width / 2
			val bottom = y >= height / 2
			setPixel(
				x,
				y,
				when {
					!right && !bottom -> TOP_LEFT
					right && !bottom -> TOP_RIGHT
					!right -> BOTTOM_LEFT
					else -> BOTTOM_RIGHT
				},
			)
		}
	}

	fun encode(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int = 100): ByteArray =
		ByteArrayOutputStream().also { bitmap.compress(format, quality, it) }.toByteArray()

	fun withExifOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
		require(jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte())
		val tiff = ByteBuffer.allocate(26).apply {
			put(byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0, 42))
			putInt(8)
			putShort(1)
			putShort(0x0112)
			putShort(3)
			putInt(1)
			putShort(orientation.toShort())
			putShort(0)
			putInt(0)
		}.array()
		val payload = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
		val length = payload.size + 2
		val app1 = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + payload
		return jpeg.copyOfRange(0, 2) + app1 + jpeg.copyOfRange(2, jpeg.size)
	}

	fun pngHeaderOnly(width: Int, height: Int): ByteArray {
		val ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height).put(byteArrayOf(8, 6, 0, 0, 0)).array()
		val firstRow = ByteArrayOutputStream().also { out -> DeflaterOutputStream(out).use { it.write(ByteArray(1 + 4 * 16)) } }.toByteArray()
		return byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
			chunk("IHDR", ihdr) + chunk("IDAT", firstRow) + chunk("IEND", ByteArray(0))
	}

	private fun chunk(type: String, data: ByteArray): ByteArray {
		val typeBytes = type.toByteArray(Charsets.US_ASCII)
		val crc = CRC32().apply { update(typeBytes); update(data) }.value.toInt()
		return ByteBuffer.allocate(12 + data.size).putInt(data.size).put(typeBytes).put(data).putInt(crc).array()
	}
}
