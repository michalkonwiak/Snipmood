package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceLimits
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

public sealed interface SourceInspection {
	public data class Ready(val format: SourceFormat, val size: ImageSize) : SourceInspection

	public data class Rejected(val reason: FailureReason) : SourceInspection
}

public sealed interface DecodeResult {
	public class Decoded(public val bitmap: Bitmap) : DecodeResult

	public data class Failed(val reason: FailureReason) : DecodeResult
}

public object SourceDecoder {
	public fun inspect(file: File): SourceInspection {
		val format = detectFormat(file) ?: return SourceInspection.Rejected(FailureReason.UnsupportedFormat)
		var header: ImageDecoder.ImageInfo? = null
		var animated = false
		var width = 0
		var height = 0
		try {
			ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { _, info, _ ->
				header = info
				animated = info.isAnimated
				width = info.size.width
				height = info.size.height
				throw HeaderRead()
			}
		} catch (_: HeaderRead) {
		} catch (_: IOException) {
			return SourceInspection.Rejected(FailureReason.CorruptImage)
		} catch (_: RuntimeException) {
			return SourceInspection.Rejected(FailureReason.CorruptImage)
		}
		if (header == null || width <= 0 || height <= 0) return SourceInspection.Rejected(FailureReason.CorruptImage)
		if (animated) return SourceInspection.Rejected(FailureReason.UnsupportedFormat)
		if (width.toLong() * height > SourceLimits.MAX_SOURCE_PIXELS) return SourceInspection.Rejected(FailureReason.TooLarge)
		return SourceInspection.Ready(format, ImageSize(width, height))
	}

	public fun decode(file: File, maxSide: Int? = null): DecodeResult = try {
		val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
			decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
			decoder.isMutableRequired = true
			if (info.size.width.toLong() * info.size.height > SourceLimits.MAX_SOURCE_PIXELS) throw TooLarge()
			if (maxSide != null) {
				val scale = maxSide.toFloat() / maxOf(info.size.width, info.size.height)
				if (scale < 1f) {
					decoder.setTargetSize(
						(info.size.width * scale).roundToInt().coerceAtLeast(1),
						(info.size.height * scale).roundToInt().coerceAtLeast(1),
					)
				}
			}
		}
		DecodeResult.Decoded(bitmap)
	} catch (_: TooLarge) {
		DecodeResult.Failed(FailureReason.TooLarge)
	} catch (_: OutOfMemoryError) {
		DecodeResult.Failed(FailureReason.OutOfMemory)
	} catch (_: IOException) {
		DecodeResult.Failed(FailureReason.CorruptImage)
	} catch (_: RuntimeException) {
		DecodeResult.Failed(FailureReason.CorruptImage)
	}

	internal fun detectFormat(file: File): SourceFormat? {
		val head = ByteArray(16)
		val read = file.inputStream().use { it.read(head) }
		if (read < 12) return null
		return when {
			head.startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> SourceFormat.PNG
			head.startsWith(0xFF, 0xD8, 0xFF) -> SourceFormat.JPEG
			head.ascii(0, 4) == "RIFF" && head.ascii(8, 12) == "WEBP" -> SourceFormat.WEBP
			head.ascii(4, 8) == "ftyp" && head.ascii(8, 12) in HEIF_BRANDS -> SourceFormat.HEIF
			else -> null
		}
	}

	private val HEIF_BRANDS = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1")

	private fun ByteArray.startsWith(vararg bytes: Int): Boolean = bytes.indices.all { this[it] == bytes[it].toByte() }

	private fun ByteArray.ascii(from: Int, to: Int): String = String(this, from, to - from, Charsets.US_ASCII)

	private class HeaderRead : RuntimeException()

	private class TooLarge : RuntimeException()
}
