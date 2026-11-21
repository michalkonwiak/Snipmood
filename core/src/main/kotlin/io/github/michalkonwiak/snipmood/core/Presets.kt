package io.github.michalkonwiak.snipmood.core

import kotlin.math.roundToInt

sealed interface CanvasRule {
	data class Fixed(val width: Int, val height: Int) : CanvasRule

	data class FitWidth(val width: Int, val maxHeight: Int) : CanvasRule
}

data class TransformationPreset(val id: PresetId, val canvas: CanvasRule)

object Presets {
	val all: List<TransformationPreset> = listOf(
		TransformationPreset(PresetId.STORY_9_16, CanvasRule.Fixed(1080, 1920)),
		TransformationPreset(PresetId.SQUARE_1_1, CanvasRule.Fixed(1080, 1080)),
		TransformationPreset(PresetId.CHAT_CARD, CanvasRule.FitWidth(1080, maxHeight = 2400)),
	)

	fun of(id: PresetId): TransformationPreset = all.single { it.id == id }
}

data class Layout(val canvas: ImageSize, val placement: FloatRect, val cornerRadius: Float, val caption: FloatRect?)

const val CAPTION_BAND_FRACTION: Float = 0.16f
const val CAPTION_TEXT_FRACTION: Float = 0.045f

fun layout(document: EditDocument): Layout {
	val content = contentSize(document.sourceSize, document.crop, document.rotation)
	val rule = Presets.of(document.preset).canvas
	val width = when (rule) {
		is CanvasRule.Fixed -> rule.width
		is CanvasRule.FitWidth -> rule.width
	}
	val padding = document.style.paddingFraction * width
	val band = if (document.style.caption != null) CAPTION_BAND_FRACTION * width else 0f
	val availableWidth = width - 2 * padding
	val (canvas, scale) = when (rule) {
		is CanvasRule.Fixed -> {
			val scale = minOf(availableWidth / content.width, (rule.height - 2 * padding - band) / content.height)
			ImageSize(rule.width, rule.height) to scale
		}
		is CanvasRule.FitWidth -> {
			val fitWidthScale = availableWidth / content.width
			val naturalHeight = (content.height * fitWidthScale + 2 * padding + band).roundToInt()
			if (naturalHeight <= rule.maxHeight) {
				ImageSize(rule.width, naturalHeight.coerceAtLeast(1)) to fitWidthScale
			} else {
				ImageSize(rule.width, rule.maxHeight) to (rule.maxHeight - 2 * padding - band) / content.height
			}
		}
	}
	val placedWidth = content.width * scale
	val placedHeight = content.height * scale
	val left = (canvas.width - placedWidth) / 2f
	val top = padding + (canvas.height - 2 * padding - band - placedHeight) / 2f
	val placement = FloatRect(left, top, left + placedWidth, top + placedHeight)
	val caption = if (band > 0f) FloatRect(padding, canvas.height - padding - band, canvas.width - padding, canvas.height - padding) else null
	return Layout(canvas, placement, document.style.cornerRadiusFraction * placedWidth, caption)
}

fun Background.prefersDarkText(): Boolean {
	fun luminance(color: OpaqueColor): Double {
		val r = (color.argb shr 16 and 0xFF) / 255.0
		val g = (color.argb shr 8 and 0xFF) / 255.0
		val b = (color.argb and 0xFF) / 255.0
		return 0.2126 * r + 0.7152 * g + 0.0722 * b
	}
	val value = when (this) {
		is Background.Solid -> luminance(color)
		is Background.LinearGradient -> (luminance(start) + luminance(end)) / 2
	}
	return value > 0.55
}
