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
	val rotation: QuarterTurn,
	val strip: LabelStrip?,
) {
	val outputSize: ImageSize get() = strip?.canvas ?: contentSize(inputSize, crop, rotation)
}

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
	val crop = document.crop?.scaledOutward(document.sourceSize, inputSize)
		?: PixelRect.within(inputSize, 0, 0, inputSize.width, inputSize.height)!!
	val strip = if (target == RenderTarget.Export) labelStrip(document) else null
	return RenderPlan(inputSize, redactions, crop, document.rotation, strip)
}
