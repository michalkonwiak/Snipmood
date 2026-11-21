package io.github.michalkonwiak.snipmood.core

sealed interface RenderTarget {
	data class Preview(val size: ImageSize) : RenderTarget

	data object Export : RenderTarget
}

data class Redaction(val rect: PixelRect, val color: OpaqueColor)

data class RenderPlan(
	val inputSize: ImageSize,
	val redactions: List<Redaction>,
	val crop: PixelRect,
	val outputSize: ImageSize,
)

fun planRender(document: EditDocument, target: RenderTarget): RenderPlan {
	val inputSize = when (target) {
		is RenderTarget.Preview -> target.size
		RenderTarget.Export -> document.sourceSize
	}
	require(inputSize.width <= document.sourceSize.width && inputSize.height <= document.sourceSize.height) {
		"preview $inputSize is larger than the source ${document.sourceSize}"
	}
	val redactions = document.redactions.map { region ->
		val color = when (val method = region.method) {
			is RedactionMethod.SolidFill -> method.color
		}
		Redaction(region.rect.scaledOutward(document.sourceSize, inputSize), color)
	}
	val crop = PixelRect.within(inputSize, 0, 0, inputSize.width, inputSize.height)!!
	return RenderPlan(inputSize, redactions, crop, outputSize = inputSize)
}
