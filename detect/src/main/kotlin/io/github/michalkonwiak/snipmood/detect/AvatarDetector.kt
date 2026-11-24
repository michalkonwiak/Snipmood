package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.AvatarLocator
import io.github.michalkonwiak.snipmood.core.BubbleLocator
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.RimLocator
import io.github.michalkonwiak.snipmood.core.SensitiveCategory

/**
 * Proposes covers for round profile pictures, found by shape with [AvatarLocator]. It finds avatars that hold no face,
 * which [FaceDetector] cannot, over a wallpaper with [RimLocator], and read-receipt avatars too small for a face model. Each cover is grown by a few
 * pixels, so anti-aliased edges are hidden too.
 */
public class AvatarDetector : Detector {
	override val ref: DetectorRef = REF
	override val categories: Set<SensitiveCategory> = setOf(SensitiveCategory.AVATAR)

	override fun detect(source: Bitmap): List<DetectionFinding> {
		val width = source.width
		val height = source.height
		val pixels = IntArray(width * height).also { source.getPixels(it, 0, width, 0, 0, width, height) }
		val bounds = ImageSize(width, height)
		val byRim = if (BubbleLocator.hasWallpaper(pixels)) RimLocator.find(pixels, width, height) else emptyList()
		val byShape = AvatarLocator.find(pixels, width, height).filter { shape -> byRim.none { it.contains(shape) } }
		return (byRim + byShape).mapNotNull { rect ->
			val pad = maxOf(2, rect.width / 20)
			PixelRect.within(bounds, (rect.left - pad).coerceAtLeast(0), (rect.top - pad).coerceAtLeast(0), (rect.right + pad).coerceAtMost(width), (rect.bottom + pad).coerceAtMost(height))
				?.let { DetectionFinding(FindingId.random(), SensitiveCategory.AVATAR, it, DetectionConfidence.HIGH, ref) }
		}
	}

	private fun PixelRect.contains(other: PixelRect): Boolean {
		val x = (other.left + other.right) / 2
		val y = (other.top + other.bottom) / 2
		return x in left until right && y in top until bottom && other.width <= width * 5 / 4
	}

	public companion object {
		public val REF: DetectorRef = DetectorRef("avatar.shape", "2")
	}
}
