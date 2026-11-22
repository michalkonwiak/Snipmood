package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.AvatarLocator
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory

/**
 * Proposes covers for round profile pictures, found by shape with [AvatarLocator]. It finds avatars that hold no face,
 * which [FaceDetector] cannot, and read-receipt avatars too small for a face model. Each cover is grown by a few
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
		return AvatarLocator.find(pixels, width, height).mapNotNull { rect ->
			val pad = maxOf(2, rect.width / 20)
			PixelRect.within(bounds, (rect.left - pad).coerceAtLeast(0), (rect.top - pad).coerceAtLeast(0), (rect.right + pad).coerceAtMost(width), (rect.bottom + pad).coerceAtMost(height))
				?.let { DetectionFinding(FindingId.random(), SensitiveCategory.AVATAR, it, DetectionConfidence.HIGH, ref) }
		}
	}

	public companion object {
		public val REF: DetectorRef = DetectorRef("avatar.shape", "1")
	}
}
