package io.github.michalkonwiak.snipmood.core

import kotlin.math.ceil
import kotlin.math.roundToInt

sealed interface RenderTarget {
	data class Preview(val scale: Float) : RenderTarget {
		init {
			require(scale > 0f && scale <= 1f) { "preview scale must be in (0, 1], was $scale" }
		}
	}

	data object Export : RenderTarget
}

data class RenderPlan(
	val inputSize: ImageSize,
	val crop: PixelRect,
	val outputSize: ImageSize,
)

fun planRender(document: EditDocument, target: RenderTarget): RenderPlan {
	val scale = when (target) {
		is RenderTarget.Preview -> target.scale
		RenderTarget.Export -> 1f
	}
	val inputSize = scaled(document.sourceSize, scale)
	val crop = PixelRect.within(inputSize, 0, 0, inputSize.width, inputSize.height)!!
	val outputSize = when (target) {
		is RenderTarget.Preview -> inputSize
		RenderTarget.Export -> document.sourceSize
	}
	return RenderPlan(inputSize, crop, outputSize)
}

private fun scaled(size: ImageSize, scale: Float): ImageSize =
	if (scale == 1f) size else ImageSize(ceil(size.width * scale).roundToInt().coerceAtLeast(1), ceil(size.height * scale).roundToInt().coerceAtLeast(1))
