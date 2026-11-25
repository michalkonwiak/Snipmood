package io.github.michalkonwiak.snipmood.core

/** What the strip under an exported copy says. It never says which parts are hidden or how many. */
enum class ExportLabel { COPY, COPY_WITH_HIDDEN_PARTS }

/** The strip under the content. [content] is where the screenshot goes, at its own size. */
data class LabelStrip(val label: ExportLabel, val canvas: ImageSize, val content: PixelRect, val area: PixelRect, val textSize: Float)

/** A cropped image narrower than this gets side margins, so the label stays readable. */
const val MIN_EXPORT_WIDTH: Int = 400
const val LABEL_MAX_LINES: Int = 2
private const val LABEL_TEXT_FRACTION = 0.028f
private const val LABEL_STRIP_LINES = 3.6f

fun exportLabel(document: EditDocument): ExportLabel {
	val crop = document.crop
	val cropped = crop != null && (crop.width < document.sourceSize.width || crop.height < document.sourceSize.height)
	return if (cropped || document.redactions.isNotEmpty()) ExportLabel.COPY_WITH_HIDDEN_PARTS else ExportLabel.COPY
}

internal fun labelStrip(document: EditDocument): LabelStrip {
	val content = contentSize(document.sourceSize, document.crop, document.rotation)
	val width = maxOf(content.width, MIN_EXPORT_WIDTH)
	val textSize = (LABEL_TEXT_FRACTION * width).coerceIn(16f, 64f)
	val canvas = ImageSize(width, content.height + (textSize * LABEL_STRIP_LINES).toInt())
	val left = (width - content.width) / 2
	return LabelStrip(
		label = exportLabel(document),
		canvas = canvas,
		content = PixelRect.within(canvas, left, 0, left + content.width, content.height)!!,
		area = PixelRect.within(canvas, 0, content.height, width, canvas.height)!!,
		textSize = textSize,
	)
}
