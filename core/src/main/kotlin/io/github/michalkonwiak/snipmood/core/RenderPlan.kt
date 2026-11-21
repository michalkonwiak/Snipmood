package io.github.michalkonwiak.snipmood.core

import kotlin.math.roundToInt

sealed interface RenderTarget {
	data class Preview(val size: ImageSize, val template: Boolean = true) : RenderTarget

	data object Export : RenderTarget
}

data class Redaction(val rect: PixelRect, val color: OpaqueColor)

data class CaptionBox(val text: String, val area: FloatRect, val textSize: Float, val color: OpaqueColor)

data class Composition(
	val canvas: ImageSize,
	val placement: FloatRect,
	val cornerRadius: Float,
	val background: Background,
	val shadow: Boolean,
	val caption: CaptionBox?,
)

data class RenderPlan(
	val inputSize: ImageSize,
	val redactions: List<Redaction>,
	val crop: PixelRect,
	val rotation: QuarterTurn,
	val composition: Composition?,
) {
	val outputSize: ImageSize get() = composition?.canvas ?: contentSize(inputSize, crop, rotation)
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
	val composition = when (target) {
		RenderTarget.Export -> composition(document, scale = 1f)
		is RenderTarget.Preview -> if (target.template) composition(document, previewCanvasScale(document, inputSize)) else null
	}
	return RenderPlan(inputSize, redactions, crop, document.rotation, composition)
}

private fun composition(document: EditDocument, scale: Float): Composition {
	val full = layout(document)
	val p = full.placement
	return Composition(
		canvas = ImageSize((full.canvas.width * scale).roundToInt().coerceAtLeast(1), (full.canvas.height * scale).roundToInt().coerceAtLeast(1)),
		placement = FloatRect(p.left * scale, p.top * scale, p.right * scale, p.bottom * scale),
		cornerRadius = full.cornerRadius * scale,
		background = document.style.background,
		shadow = document.style.shadow,
		caption = full.caption?.let { area ->
			CaptionBox(
				text = document.style.caption!!.text,
				area = FloatRect(area.left * scale, area.top * scale, area.right * scale, area.bottom * scale),
				textSize = CAPTION_TEXT_FRACTION * full.canvas.width * scale,
				color = if (document.style.background.prefersDarkText()) OpaqueColor(0xFF111111.toInt()) else OpaqueColor(0xFFFFFFFF.toInt()),
			)
		},
	)
}

private fun previewCanvasScale(document: EditDocument, preview: ImageSize): Float {
	val canvas = layout(document).canvas
	return minOf(1f, maxOf(preview.width, preview.height).toFloat() / maxOf(canvas.width, canvas.height))
}
